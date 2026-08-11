package com.serotonin.imageslider.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.serotonin.imageslider.AppContainer
import com.serotonin.imageslider.domain.model.*
import com.serotonin.imageslider.domain.repository.FolderRepository
import com.serotonin.imageslider.domain.repository.SettingsRepository
import com.serotonin.imageslider.domain.repository.MediaRepository
import com.serotonin.imageslider.domain.repository.PlaybackRepository
import com.serotonin.imageslider.data.repository.MediaCountCache
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.serotonin.imageslider.core.util.PlaylistPlanner

data class HomeUiState(
    val isLoading: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val photoFolderCount: Int = 0,
    val musicFolderCount: Int = 0,
    val photoCount: Int = 0,
    val musicCount: Int = 0,
    val inaccessibleCount: Int = 0,
    /** 지난번에 저장해 둔 개수라 아직 최신이 아님. 화면에 갱신 중임을 알린다. */
    val countsAreStale: Boolean = false,
)

class HomeViewModel(
    private val context: android.content.Context,
    settingsRepository: SettingsRepository,
    folders: FolderRepository,
    private val mediaRepository: MediaRepository,
) : ViewModel() {
    /** 지난번 개수를 먼저 보여 주어 스캔이 끝날 때까지 화면이 비어 보이지 않게 한다. */
    private val cached = HomeUiState(
        isLoading = false,
        photoFolderCount = MediaCountCache.lastFolderCount(context, MediaType.PHOTO) ?: 0,
        musicFolderCount = MediaCountCache.lastFolderCount(context, MediaType.MUSIC) ?: 0,
        photoCount = MediaCountCache.lastCount(context, MediaType.PHOTO) ?: 0,
        musicCount = MediaCountCache.lastCount(context, MediaType.MUSIC) ?: 0,
        countsAreStale = MediaCountCache.lastCount(context, MediaType.PHOTO) != null,
    )

    val state: StateFlow<HomeUiState> = combine(settingsRepository.settings, folders.allFolders(), mediaRepository.observe(MediaType.PHOTO), mediaRepository.observe(MediaType.MUSIC)) { settings, list, photos, music ->
        val photoFolders = list.count { it.type == MediaType.PHOTO }
        val musicFolders = list.count { it.type == MediaType.MUSIC }
        MediaCountCache.save(context, MediaType.PHOTO, photos.size, photoFolders)
        MediaCountCache.save(context, MediaType.MUSIC, music.size, musicFolders)
        HomeUiState(
            isLoading = false,
            settings = settings,
            photoFolderCount = photoFolders,
            musicFolderCount = musicFolders,
            photoCount = photos.size,
            musicCount = music.size,
            inaccessibleCount = list.count { it.status != FolderStatus.AVAILABLE },
            countsAreStale = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), cached)
    suspend fun musicItems(): List<MediaRecord> = mediaRepository.items(MediaType.MUSIC)
}

data class FolderUiState(val folders: List<StorageFolder> = emptyList(), val message: String? = null)

class FolderViewModel(private val type: MediaType, private val repository: FolderRepository) : ViewModel() {
    private val message = MutableStateFlow<String?>(null)
    val state: StateFlow<FolderUiState> = combine(repository.folders(type), message) { folders, text -> FolderUiState(folders, text) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FolderUiState())

    fun add(uri: Uri) = launchResult { repository.addFolder(type, uri).getOrThrow() }
    fun regrant(id: Long, uri: Uri) = launchResult { repository.regrant(id, uri).getOrThrow() }
    fun setEnabled(folder: StorageFolder, enabled: Boolean) = launchResult { repository.update(folder.copy(enabled = enabled)) }
    fun setRecursive(folder: StorageFolder, recursive: Boolean) = launchResult { repository.update(folder.copy(includeSubfolders = recursive)) }
    fun refresh(id: Long) = launchResult { repository.refresh(id) }
    fun delete(id: Long) = launchResult { repository.delete(id) }
    fun clearMessage() { message.value = null }

    private fun launchResult(block: suspend () -> Unit) = viewModelScope.launch {
        runCatching { block() }.onFailure { message.value = it.message ?: "작업을 수행하지 못했습니다." }
    }
}

class SettingsViewModel(private val repository: SettingsRepository, private val mediaRepository: MediaRepository) : ViewModel() {
    val settings = repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    val photoCount = mediaRepository.observe(MediaType.PHOTO).map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val musicCount = mediaRepository.observe(MediaType.MUSIC).map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    private val mutableBackupMessage = MutableStateFlow<String?>(null)
    val backupMessage: StateFlow<String?> = mutableBackupMessage.asStateFlow()
    fun update(transform: (AppSettings) -> AppSettings) = viewModelScope.launch { repository.update(transform(settings.value)) }
    fun restoreHidden() = viewModelScope.launch { mediaRepository.restoreHidden() }
    fun backupJson(): String = com.serotonin.imageslider.backup.SettingsBackupCodec.encode(settings.value)
    fun restoreBackup(text: String) = viewModelScope.launch {
        runCatching { com.serotonin.imageslider.backup.SettingsBackupCodec.decode(text, settings.value) }
            .onSuccess { repository.update(it); mutableBackupMessage.value = "설정을 복원했습니다. 등록 폴더 권한은 기기 보안을 위해 별도로 다시 선택해야 합니다." }
            .onFailure { mutableBackupMessage.value = it.message ?: "백업 파일을 읽지 못했습니다." }
    }
    fun showBackupMessage(message: String) { mutableBackupMessage.value = message }
    fun clearBackupMessage() { mutableBackupMessage.value = null }
    fun applyPreset(name: String) = viewModelScope.launch {
        val current = settings.value
        val preset = when (name) {
            "아침" -> current.copy(photoIntervalSeconds = 12, transitionType = "CROSS_FADE", transitionDurationMs = 1_200, musicVolumePercent = 35, kenBurnsEnabled = true, activePreset = name)
            "저녁" -> current.copy(photoIntervalSeconds = 22, transitionType = "PANORAMA", transitionDurationMs = 2_400, musicVolumePercent = 25, kenBurnsEnabled = true, activePreset = name)
            "행사" -> current.copy(photoIntervalSeconds = 6, transitionType = "LIGHT_BURST", transitionDurationMs = 700, musicVolumePercent = 60, kenBurnsEnabled = false, activePreset = name)
            else -> current.copy(photoIntervalSeconds = 30, transitionType = "ZOOM_IN", transitionDurationMs = 3_200, musicVolumePercent = 25, kenBurnsEnabled = true, activePreset = "잔잔한 감상")
        }
        repository.update(preset)
    }
}

data class SlideshowUiState(
    val items: List<MediaRecord> = emptyList(),
    val isLoading: Boolean = true,
    val currentIndex: Int = 0,
    val paused: Boolean = false,
    val settings: AppSettings = AppSettings(),
) {
    val current: MediaRecord? get() = items.getOrNull(currentIndex)
}

class SlideshowViewModel(
    private val context: android.content.Context,
    private val mediaRepository: MediaRepository,
    private val settingsRepository: SettingsRepository,
    private val playbackRepository: PlaybackRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SlideshowUiState())
    val state: StateFlow<SlideshowUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            var savedUri = playbackRepository.state(MediaType.PHOTO).first().currentUri
            combine(mediaRepository.observe(MediaType.PHOTO), settingsRepository.settings) { items, settings -> items to settings }
                .collect { (items, settings) ->
                    val previousUri = mutableState.value.current?.uri ?: if (settings.photoResumeMode == ResumeMode.RESUME) savedUri else null
                    val ordered = PlaylistPlanner.order(items, settings.photoOrder)
                    val restored = PlaylistPlanner.restoreIndex(ordered, previousUri)
                    mutableState.update { it.copy(items = ordered, isLoading = false, currentIndex = restored.coerceAtMost((ordered.size - 1).coerceAtLeast(0)), settings = settings) }
                    savedUri = null
                    // 「몇 년 전 오늘」 사진 찾기는 촬영 날짜를 읽어야 해서 시간이 걸린다.
                    // 먼저 평소 재생목록으로 시작하고, 다 찾으면 그때 사이사이에 끼워 넣는다.
                    if (settings.showYearsAgoToday && settings.yearsAgoTodayBoost) weaveYearsAgoToday(ordered)
                }
        }
        viewModelScope.launch {
            com.serotonin.imageslider.remote.SlideshowRemoteControl.commands.collect { command ->
                when (command) {
                    "next" -> next()
                    "previous" -> previous()
                    "toggle" -> togglePause()


                    "hide" -> hideCurrent()
                }
            }
        }
        viewModelScope.launch {
            state.collect { value ->
                com.serotonin.imageslider.remote.SlideshowRemoteControl.update(
                    com.serotonin.imageslider.remote.RemoteSlideshowStatus(true, value.current?.displayName.orEmpty(), value.currentIndex + 1, value.items.size, value.paused, value.current?.mimeType?.startsWith("video/") == true),
                )
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(mutableState.value.settings.photoIntervalSeconds.coerceIn(3, 600) * 1_000L)
                if (!mutableState.value.paused && mutableState.value.current?.mimeType?.startsWith("video/") != true) next()
            }
        }
    }

    /** 오늘과 월·일이 같은 사진을 찾아 재생목록 사이사이에 끼워 넣는다. */
    private var weaveJob: kotlinx.coroutines.Job? = null

    private fun weaveYearsAgoToday(ordered: List<MediaRecord>) {
        weaveJob?.cancel()
        weaveJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val today = java.time.LocalDate.now()
            // 촬영 날짜는 EXIF 를 읽어야 알 수 있다. 결과는 PhotoLocationResolver 가 캐시하므로
            // 하루에 한 번만 실제 비용이 든다. 목록이 바뀌면 위에서 이 작업을 취소한다.
            val matches = ordered.distinctBy { it.uri }.filter { record ->
                val captured = com.serotonin.imageslider.core.util.PhotoLocationResolver
                    .resolve(context, record.uri, record.mimeType).capturedDate
                captured != null && com.serotonin.imageslider.core.util.YearsAgoToday.yearsAgo(captured, today) != null
            }
            if (matches.isEmpty()) return@launch
            val woven = com.serotonin.imageslider.core.util.YearsAgoToday.weave(ordered, matches)
            val currentUri = mutableState.value.current?.uri
            mutableState.update { state ->
                if (state.items.size == ordered.size) {
                    state.copy(items = woven, currentIndex = PlaylistPlanner.restoreIndex(woven, currentUri, state.currentIndex))
                } else state
            }
        }
    }

    fun next() { mutableState.update { state -> if (state.items.isEmpty()) state else state.copy(currentIndex = (state.currentIndex + 1) % state.items.size) }; persist() }
    fun previous() { mutableState.update { state -> if (state.items.isEmpty()) state else state.copy(currentIndex = (state.currentIndex - 1).mod(state.items.size)) }; persist() }
    fun togglePause() { mutableState.update { it.copy(paused = !it.paused) }; persist() }


    fun hideCurrent() = viewModelScope.launch { mutableState.value.current?.uri?.let { mediaRepository.hide(it) } }

    /** 음악 목록 창에 쓴다. 서비스가 안 떠 있어도 목록은 보여야 하므로 저장소에서 직접 읽는다. */
    val musicItems: StateFlow<List<MediaRecord>> = mediaRepository.observe(MediaType.MUSIC)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val mutableTrashMessage = MutableStateFlow<String?>(null)
    val trashMessage: StateFlow<String?> = mutableTrashMessage.asStateFlow()
    fun clearTrashMessage() { mutableTrashMessage.value = null }

    /**
     * 지금 보고 있는 사진·영상을 휴지통으로 보낸다.
     *
     * 목록에서 빼는 일은 따로 하지 않는다. 원본이 사라지면 폴더를 다시 훑을 때
     * 저절로 빠지기 때문이다. 다만 그때까지 없는 사진을 띄우고 있으면 검게 보이므로
     * **먼저 다음 사진으로 넘긴다.**
     */
    fun deleteCurrent() = viewModelScope.launch {
        val target = mutableState.value.current ?: return@launch
        if (mutableState.value.items.size > 1) next()
        val result = withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.serotonin.imageslider.media.MediaTrash
                .moveToTrash(context, target.uri, target.displayName, target.mimeType, MediaType.PHOTO)
        }
        mutableTrashMessage.value = result.fold(
            onSuccess = { "${target.displayName} 을(를) 휴지통으로 보냈습니다. 설정 → 진단·백업에서 되돌릴 수 있습니다." },
            onFailure = { it.message ?: "삭제하지 못했습니다." },
        )
        if (result.isSuccess) {
            com.serotonin.imageslider.upload.WirelessPhotoUploadServer.notifyMediaChanged()
            mutableState.update { state -> state.copy(items = state.items.filterNot { it.uri == target.uri }) }
        }
    }

    /** 음악 한 곡을 휴지통으로 보낸다. 재생 중이던 곡이면 재생목록을 다시 읽어 건너뛴다. */
    fun deleteMusic(record: MediaRecord) = viewModelScope.launch {
        val result = withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.serotonin.imageslider.media.MediaTrash
                .moveToTrash(context, record.uri, record.displayName, record.mimeType, MediaType.MUSIC)
        }
        mutableTrashMessage.value = result.fold(
            onSuccess = { "${record.displayName} 을(를) 휴지통으로 보냈습니다." },
            onFailure = { it.message ?: "삭제하지 못했습니다." },
        )
        if (result.isSuccess) {
            com.serotonin.imageslider.upload.WirelessPhotoUploadServer.notifyMediaChanged()
            com.serotonin.imageslider.service.MusicPlaybackService
                .send(context, com.serotonin.imageslider.service.MusicPlaybackService.ACTION_REFRESH_LIBRARY)
        }
    }
    fun adjustMusicVolume(delta: Int) = viewModelScope.launch {
        val current = mutableState.value.settings
        settingsRepository.update(current.copy(musicVolumePercent = (current.musicVolumePercent + delta).coerceIn(0, 100)))
    }
    fun setMusicVolume(percent: Int) = viewModelScope.launch {
        val current = mutableState.value.settings
        settingsRepository.update(current.copy(musicVolumePercent = percent.coerceIn(0, 100)))
    }
    fun setVideoVolume(percent: Int) = viewModelScope.launch {
        val current = mutableState.value.settings
        settingsRepository.update(current.copy(videoVolumePercent = percent.coerceIn(0, 100)))
    }
    fun updateCalendarPosition(x: Float, y: Float) = viewModelScope.launch {
        val current = mutableState.value.settings
        settingsRepository.update(current.copy(calendarOffsetX = x.coerceIn(-1800f, 300f), calendarOffsetY = y.coerceIn(-700f, 700f)))
    }
    fun updateCalendarScale(percent: Int) = viewModelScope.launch {
        val current = mutableState.value.settings
        settingsRepository.update(current.copy(calendarScalePercent = percent.coerceIn(50, 200)))
    }

    private fun persist() = viewModelScope.launch {
        val value = mutableState.value
        playbackRepository.save(PlaybackState(MediaType.PHOTO, value.current?.uri, value.currentIndex, paused = value.paused))
    }

    override fun onCleared() {
        com.serotonin.imageslider.remote.SlideshowRemoteControl.update(com.serotonin.imageslider.remote.RemoteSlideshowStatus())
        super.onCleared()
    }

}

class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(container.context, container.settingsRepository, container.folderRepository, container.mediaRepository) as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(container.settingsRepository, container.mediaRepository) as T
        modelClass.isAssignableFrom(SlideshowViewModel::class.java) -> SlideshowViewModel(container.context, container.mediaRepository, container.settingsRepository, container.playbackRepository) as T
        else -> error("지원하지 않는 ViewModel: ${modelClass.name}")
    }

    fun folder(type: MediaType) = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = FolderViewModel(type, container.folderRepository) as T
    }
}
