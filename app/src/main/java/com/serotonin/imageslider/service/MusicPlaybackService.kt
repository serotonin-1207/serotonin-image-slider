package com.serotonin.imageslider.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.serotonin.imageslider.SerotoninApplication
import com.serotonin.imageslider.domain.model.MediaType
import com.serotonin.imageslider.domain.model.RepeatMode
import kotlinx.coroutines.*
import com.serotonin.imageslider.diagnostics.MusicDiagnostics
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.serotonin.imageslider.domain.model.PlaybackState

data class NowPlayingState(val title: String = "", val isPlaying: Boolean = false)

object MusicPlaybackStatus {
    private val mutableState = MutableStateFlow(NowPlayingState())
    val state: StateFlow<NowPlayingState> = mutableState.asStateFlow()
    internal fun update(title: String? = null, isPlaying: Boolean? = null) {
        mutableState.value = mutableState.value.copy(
            title = title ?: mutableState.value.title,
            isPlaying = isPlaying ?: mutableState.value.isPlaying,
        )
    }
}

class MusicPlaybackService : MediaSessionService() {
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var fadeJob: Job? = null
    private var resumeAfterVideo = false

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            setHandleAudioBecomingNoisy(true)
        }
        session = MediaSession.Builder(this, player).build()
        scope.launch {
            // 조절 중에는 임시 값이, 아니면 저장된 설정이 소리를 정한다.
            // 임시 값을 쓰는 덕에 드래그하는 동안 디스크에 쓰지 않아도 소리가 즉시 따라온다.
            kotlinx.coroutines.flow.combine(
                (application as SerotoninApplication).container.settingsRepository.settings
                    .map { it.musicVolumePercent.coerceIn(0, 100) },
                com.serotonin.imageslider.core.util.LiveVolume.music,
            ) { saved, live -> live ?: saved }
                .distinctUntilChanged()
                .collect { percent ->
                    if (player.mediaItemCount > 0 && fadeJob?.isActive != true) {
                        player.volume = percent / 100f
                    }
                }
        }
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                MusicPlaybackStatus.update(isPlaying = isPlaying)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                MusicPlaybackStatus.update(title = mediaItem?.mediaMetadata?.title?.toString().orEmpty())
            }

            override fun onPlayerError(error: PlaybackException) {
                if (player.hasNextMediaItem()) { player.seekToNextMediaItem(); player.prepare(); player.play() }
                else player.stop()
            }
        })
        scope.launch {
            while (isActive) {
                delay(5_000)
                savePosition()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        MusicDiagnostics.record(this, "명령 ${intent?.action?.substringAfterLast('.')} · 현재 ${player.mediaItemCount}곡 · 재생중=${player.isPlaying}")
        when (intent?.action) {
            ACTION_PLAY -> {
                ensureForegroundImmediately()
                if (player.mediaItemCount == 0) scope.launch { loadAndPlay() } else scope.launch { resumeWithVolume() }
            }
            ACTION_TOGGLE -> {
                ensureForegroundImmediately()
                if (player.isPlaying) player.pause() else if (player.mediaItemCount == 0) scope.launch { loadAndPlay() } else player.play()
            }
            ACTION_NEXT -> player.seekToNextMediaItem()
            ACTION_PREVIOUS -> player.seekToPreviousMediaItem()
            ACTION_PAUSE_FOR_VIDEO -> {
                resumeAfterVideo = resumeAfterVideo || player.isPlaying
                player.pause()
            }
            ACTION_RESUME_AFTER_VIDEO -> {
                if (resumeAfterVideo && player.mediaItemCount > 0) player.play()
                resumeAfterVideo = false
            }
            ACTION_REFRESH_LIBRARY -> if (player.mediaItemCount > 0) scope.launch { refreshLibrary() }
            ACTION_STOP -> scope.launch {
                resumeAfterVideo = false
                val duration = (application as SerotoninApplication).container.settingsRepository.settings.first().fadeOutDurationMs
                fadeTo(0f, duration)
                player.stop()
                MusicPlaybackStatus.update(title = "", isPlaying = false)
                stopSelf()
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    /**
     * 재생목록을 읽는 동안 다시 읽지 못하게 막는다.
     *
     * 예약 알람과 슬라이드쇼 화면이 같은 순간에 ACTION_PLAY 를 보내면
     * 재생목록을 두 번 읽어 서로 덮어쓰고 재생이 조용히 멈추는 일이 있었다.
     */
    private val loadMutex = Mutex()

    /**
     * 이미 재생목록이 있을 때 다시 재생한다.
     *
     * **정지는 음량을 0 으로 줄여 놓는다.** 그냥 `play()` 만 부르면 재생은 되는데 소리가 나지 않는다.
     * 예약 시작 직후에 정지 명령이 끼어들면 바로 이 상태가 되어 "음악이 안 나온다"로 나타났다.
     */
    private suspend fun resumeWithVolume() {
        val settings = (application as SerotoninApplication).container.settingsRepository.settings.first()
        player.play()
        fadeTo(settings.musicVolumePercent.coerceIn(0, 100) / 100f, settings.fadeInDurationMs)
        MusicDiagnostics.record(this, "이어서 재생 · 재생중=${player.isPlaying} 음량=${settings.musicVolumePercent}%")
    }

    private suspend fun loadAndPlay() = loadMutex.withLock {
        val container = (application as SerotoninApplication).container
        val settings = container.settingsRepository.settings.first()
        if (!settings.musicEnabled) { MusicDiagnostics.record(this, "음악 기능이 꺼져 있어 중지"); stopSelf(); return@withLock }
        val records = container.mediaRepository.items(MediaType.MUSIC)
        MusicDiagnostics.record(this, "재생목록 ${records.size}곡 읽음")
        if (records.isEmpty()) { MusicDiagnostics.record(this, "음악 파일이 없어 중지"); stopSelf(); return@withLock }
        player.setMediaItems(records.map { record ->
            MediaItem.Builder()
                .setUri(record.uri)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(record.displayName).build())
                .build()
        })
        player.shuffleModeEnabled = settings.musicOrder.name == "SHUFFLE"
        player.repeatMode = when (settings.musicRepeatMode) {
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            RepeatMode.NONE -> Player.REPEAT_MODE_OFF
        }
        player.volume = 0f
        player.prepare()
        if (settings.musicResumeMode.name == "RESUME") {
            val saved = container.playbackRepository.state(MediaType.MUSIC).first()
            val index = records.indexOfFirst { it.uri == saved.currentUri }.takeIf { it >= 0 } ?: saved.currentIndex.coerceIn(0, records.lastIndex)
            player.seekTo(index, saved.positionMs.coerceAtLeast(0))
        }
        player.play()
        fadeTo(settings.musicVolumePercent.coerceIn(0, 100) / 100f, settings.fadeInDurationMs)
        MusicDiagnostics.record(this, "재생 시작 요청 완료 · 재생중=${player.isPlaying} 음량=${settings.musicVolumePercent}%")
    }

    private suspend fun refreshLibrary() {
        val container = (application as SerotoninApplication).container
        val settings = container.settingsRepository.settings.first()
        val records = container.mediaRepository.items(MediaType.MUSIC)
        if (records.isEmpty()) return
        val currentUri = player.currentMediaItem?.localConfiguration?.uri?.toString()
        val currentPosition = player.currentPosition.coerceAtLeast(0)
        val wasPlaying = player.isPlaying
        player.setMediaItems(records.map { record ->
            MediaItem.Builder()
                .setUri(record.uri)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(record.displayName).build())
                .build()
        })
        player.shuffleModeEnabled = settings.musicOrder.name == "SHUFFLE"
        player.repeatMode = when (settings.musicRepeatMode) {
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            RepeatMode.NONE -> Player.REPEAT_MODE_OFF
        }
        val restoredIndex = records.indexOfFirst { it.uri == currentUri }.coerceAtLeast(0)
        player.prepare()
        player.seekTo(restoredIndex, currentPosition)
        if (wasPlaying) player.play()
    }

    private fun ensureForegroundImmediately() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(NOTIFICATION_CHANNEL_ID, "음악 재생", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(com.serotonin.imageslider.R.drawable.ic_launcher_foreground)
            .setContentTitle("세로토닌 이미지 슬라이더")
            .setContentText("음악을 준비하고 있습니다")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        // 백그라운드에서 시작할 때 Android 가 거부하면 예외가 난다.
        // 잡지 않으면 서비스가 조용히 죽어 "예약했는데 음악만 안 나온다"로 나타난다.
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure { error ->
            MusicDiagnostics.record(this, "포그라운드 전환 실패: ${error::class.simpleName} ${error.message}")
        }
    }

    private suspend fun fadeTo(target: Float, durationMs: Long) {
        fadeJob?.cancel()
        val start = player.volume
        val steps = 20
        val job = scope.launch {
            repeat(steps) { step ->
                player.volume = start + (target - start) * (step + 1) / steps
                delay((durationMs / steps).coerceAtLeast(1))
            }
        }
        fadeJob = job
        job.join()
    }

    private fun savePosition() {
        if (!::player.isInitialized || player.mediaItemCount == 0) return
        val container = (application as SerotoninApplication).container
        val state = currentPlaybackState()
        scope.launch(Dispatchers.IO) {
            container.playbackRepository.save(state)
        }
    }

    private fun currentPlaybackState() = PlaybackState(MediaType.MUSIC, player.currentMediaItem?.localConfiguration?.uri?.toString(), player.currentMediaItemIndex, player.currentPosition, paused = !player.isPlaying)

    override fun onDestroy() {
        val finalState = if (::player.isInitialized && player.mediaItemCount > 0) currentPlaybackState() else null
        if (finalState != null) runBlocking(Dispatchers.IO) {
            (application as SerotoninApplication).container.playbackRepository.save(finalState)
        }
        scope.cancel()
        MusicPlaybackStatus.update(title = "", isPlaying = false)
        session.release()
        player.release()
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY = "com.serotonin.imageslider.music.PLAY"
        const val ACTION_TOGGLE = "com.serotonin.imageslider.music.TOGGLE"
        const val ACTION_NEXT = "com.serotonin.imageslider.music.NEXT"
        const val ACTION_PREVIOUS = "com.serotonin.imageslider.music.PREVIOUS"
        const val ACTION_PAUSE_FOR_VIDEO = "com.serotonin.imageslider.music.PAUSE_FOR_VIDEO"
        const val ACTION_RESUME_AFTER_VIDEO = "com.serotonin.imageslider.music.RESUME_AFTER_VIDEO"
        const val ACTION_REFRESH_LIBRARY = "com.serotonin.imageslider.music.REFRESH_LIBRARY"
        const val ACTION_STOP = "com.serotonin.imageslider.music.STOP"
        private const val NOTIFICATION_CHANNEL_ID = "music_playback"
        private const val NOTIFICATION_ID = 1001
        private const val TAG = "SerotoninMusic"

        fun send(context: Context, action: String) {
            val intent = Intent(context, MusicPlaybackService::class.java).setAction(action)
            if (action == ACTION_PLAY || action == ACTION_TOGGLE) ContextCompat.startForegroundService(context, intent) else context.startService(intent)
        }
    }
}
