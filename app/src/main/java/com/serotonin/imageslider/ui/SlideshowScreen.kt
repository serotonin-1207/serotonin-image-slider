package com.serotonin.imageslider.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.content.ContextCompat
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.serotonin.imageslider.service.MusicPlaybackService
import com.serotonin.imageslider.service.MusicPlaybackStatus
import kotlinx.coroutines.delay
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.serotonin.imageslider.domain.model.MediaRecord
import com.serotonin.imageslider.domain.model.PhotoDisplayMode
import com.serotonin.imageslider.core.util.FamilyAges
import com.serotonin.imageslider.core.util.HumanPresenceDetector
import com.serotonin.imageslider.core.util.PresenceTimeout
import com.serotonin.imageslider.core.util.PhotoLocationResolver
import com.serotonin.imageslider.core.util.VideoPlaybackDiagnostics
import com.serotonin.imageslider.core.util.KoreanHolidayCalendar
import com.serotonin.imageslider.core.util.DeviceVolume
import com.serotonin.imageslider.core.util.LiveVolume
import com.serotonin.imageslider.core.util.ScheduleEvaluator
import com.serotonin.imageslider.core.util.SlideshowImageLoader
import com.serotonin.imageslider.core.util.WeatherForecast
import com.serotonin.imageslider.core.util.WeatherForecastRepository
import com.serotonin.imageslider.core.util.WeatherLocationResolver
import com.serotonin.imageslider.core.util.WeeklyBreakSchedule
import com.serotonin.imageslider.control.PlaybackMode
import com.serotonin.imageslider.control.PlaybackModeController
import java.time.Instant
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import android.util.Log

@Composable
fun SlideshowScreen(viewModel: SlideshowViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val music by MusicPlaybackStatus.state.collectAsStateWithLifecycle()
    val playbackMode by PlaybackModeController.mode.collectAsStateWithLifecycle()
    // 조절하는 동안에는 임시 값이 소리를 정한다. 손을 떼면 설정 값으로 돌아간다.
    val liveVideoVolume by LiveVolume.video.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteraction by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var clock by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastPersonSeen by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var presenceStatus by remember { mutableStateOf("사람 감지 준비") }
    var photoMetadata by remember { mutableStateOf(PhotoLocationResolver.PhotoMetadata(null, null)) }
    var weatherForecast by remember { mutableStateOf<WeatherForecast?>(null) }
    var weatherError by remember { mutableStateOf(false) }
    var calendarOffsetX by remember { mutableFloatStateOf(state.settings.calendarOffsetX) }
    var calendarOffsetY by remember { mutableFloatStateOf(state.settings.calendarOffsetY) }
    // 이 영상에서만 유효한 소리 설정. 슬라이드가 바뀌면 저절로 사라져 기본값으로 돌아간다.
    var videoSoundOverride by remember(state.current?.uri) { mutableStateOf<Boolean?>(null) }
    var videoProgress by remember { mutableStateOf<VideoProgress?>(null) }
    // 지우기 확인 창. 대상을 담고 있으면 열려 있는 것이다.
    var deleteConfirmTarget by remember { mutableStateOf<MediaRecord?>(null) }
    var musicDeleteTarget by remember { mutableStateOf<MediaRecord?>(null) }
    var musicListVisible by remember { mutableStateOf(false) }
    val musicTracks by viewModel.musicItems.collectAsStateWithLifecycle()
    val trashMessage by viewModel.trashMessage.collectAsStateWithLifecycle()
    // 태블릿 자체 소리. 옆면 볼륨 버튼으로 바뀔 수도 있어 주기적으로 다시 읽는다.
    var deviceVolume by remember { mutableIntStateOf(DeviceVolume.percent(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_000)
            val current = DeviceVolume.percent(context)
            if (current != deviceVolume) deviceVolume = current
        }
    }
    var videoSeekingTo by remember(state.current?.uri) { mutableStateOf<Float?>(null) }
    val familyMembers = remember(state.settings.familyMembers) {
        if (state.settings.showFamilyAges) FamilyAges.decode(state.settings.familyMembers) else emptyList()
    }
    LaunchedEffect(state.settings.screenProtectionEnabled) {
        while (true) { delay(1_000); clock = System.currentTimeMillis() }
    }
    val cameraGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val personDetectionActive = state.settings.personDetectionEnabled && cameraGranted
    val blackedOut = personDetectionActive && PresenceTimeout.shouldProtect(lastPersonSeen, clock, state.settings.personAbsenceMinutes)
    val dimmed = false
    DisposableEffect(personDetectionActive, lifecycleOwner) {
        val detector = if (personDetectionActive) HumanPresenceDetector.start(
            context = context,
            lifecycleOwner = lifecycleOwner,
            onPersonDetected = {
                val now = System.currentTimeMillis()
                lastPersonSeen = now
                clock = now
                presenceStatus = "사람 감지됨"
            },
            onStatus = { presenceStatus = it },
        ) else null
        if (!personDetectionActive) presenceStatus = if (state.settings.personDetectionEnabled) "카메라 권한 필요" else "사람 감지 꺼짐"
        onDispose { detector?.close() }
    }
    LaunchedEffect(state.settings.showPhotoDate, state.settings.showLocation, state.settings.showFamilyAges, state.current?.uri) {
        photoMetadata = state.current?.takeIf {
            (it.mimeType?.startsWith("image/") == true || it.mimeType?.startsWith("video/") == true) &&
                (state.settings.showPhotoDate || state.settings.showLocation || state.settings.showFamilyAges)
        }?.let { PhotoLocationResolver.resolve(context, it.uri, it.mimeType) } ?: PhotoLocationResolver.PhotoMetadata(null, null)
    }
    LaunchedEffect(state.settings.showCalendar, state.settings.showWeather, state.settings.weatherCity, state.settings.weatherUseDeviceLocation) {
        if (!state.settings.showCalendar || !state.settings.showWeather) {
            weatherForecast = null
            weatherError = false
            return@LaunchedEffect
        }
        while (true) {
            val coordinates = if (state.settings.weatherUseDeviceLocation) WeatherLocationResolver.current(context) else null
            WeatherForecastRepository.forecast(state.settings.weatherCity, coordinates)
                .onSuccess { weatherForecast = it; weatherError = false }
                .onFailure { error ->
                    Log.w("SerotoninWeather", "forecast failed for ${state.settings.weatherCity}", error)
                    weatherError = true
                }
            delay(60 * 60 * 1_000L)
        }
    }
    // 다음에 나올 사진 몇 장을 미리 읽어 둔다. 넘길 때 기다리는 시간이 없어진다.
    LaunchedEffect(state.currentIndex, state.items.size) {
        if (state.items.isEmpty()) return@LaunchedEffect
        val upcoming = (1..3).mapNotNull { step ->
            state.items.getOrNull((state.currentIndex + step) % state.items.size)
                ?.takeIf { it.mimeType?.startsWith("image/") == true }
                ?.uri
        }
        SlideshowImageLoader.prefetch(context, upcoming)
    }
    LaunchedEffect(state.settings.calendarOffsetX, state.settings.calendarOffsetY) {
        calendarOffsetX = state.settings.calendarOffsetX
        calendarOffsetY = state.settings.calendarOffsetY
    }
    val exitSlideshow = {
        MusicPlaybackService.send(context, MusicPlaybackService.ACTION_STOP)
        onBack()
    }
    BackHandler(onBack = exitSlideshow)

    DisposableEffect(state.settings.landscapeOrientation) {
        val activity = context as? Activity
        val previous = activity?.requestedOrientation
        view.keepScreenOn = true
        val window = activity?.window
        if (window != null) WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        // 켜져 있으면 가로로 고정하고, 꺼져 있으면 **태블릿의 자동 회전 스위치를 따른다**.
        // 예전에는 꺼져 있을 때 아무것도 지정하지 않아 매니페스트의 landscape 가 그대로 남았고,
        // 그래서 태블릿을 돌려도 화면이 따라오지 않았다.
        activity?.requestedOrientation = if (state.settings.landscapeOrientation) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_USER
        }
        onDispose {
            view.keepScreenOn = false
            controller?.show(WindowInsetsCompat.Type.systemBars())
            if (window != null) WindowCompat.setDecorFitsSystemWindows(window, true)
            if (previous != null) activity?.requestedOrientation = previous
        }
    }
    DisposableEffect(dimmed, blackedOut) {
        val window = (context as? Activity)?.window
        val oldBrightness = window?.attributes?.screenBrightness ?: -1f
        window?.attributes = window?.attributes?.apply { screenBrightness = if (blackedOut) .01f else if (dimmed) .12f else -1f }
        // Album playback always keeps the display awake. Screen protection is only a visual overlay.
        view.keepScreenOn = true
        onDispose {
            window?.attributes = window?.attributes?.apply { screenBrightness = oldBrightness }
            // 슬라이드쇼를 나가면 화면 켜 두기를 반드시 풀어야 한다.
            // 켠 채로 두면 휴식 시간에도 화면이 꺼지지 않는다.
            view.keepScreenOn = false
        }
    }
    // 음악 시간표를 주기적으로 다시 본다.
    //
    // 예전에는 한 번만 판정하고 끝냈다. 그래서 슬라이드쇼가 시작 시각 직전에 열리면
    // 그 순간의 판정(아직 음악 시간 아님)으로 ACTION_STOP 을 보내고, 키가 바뀌지 않아
    // 다시는 재판정하지 않았다. 사진은 나오는데 음악만 계속 꺼져 있던 원인이다.
    //
    // 또 예약 알람과 같은 순간에 ACTION_PLAY 가 겹쳐 들어가면 재생목록을 두 번 읽어
    // 서로 덮어썼다. 바뀔 때만 보내 중복을 없앤다.
    LaunchedEffect(state.isLoading, playbackMode, state.settings.musicEnabled, state.settings.musicStartTime, state.settings.musicEndTime, state.settings.musicBreakSchedule) {
        // 설정을 아직 못 읽었을 때는 판정하지 않는다.
        //
        // 저장된 설정이 도착하기 전에는 기본값(음악 07:00~22:00)이 들어 있다.
        // 새벽처럼 기본값 밖의 시간에 슬라이드쇼가 열리면 "지금은 음악 시간이 아님"으로 판정해
        // 예약이 막 시작시킨 음악에 정지 명령을 던졌다. 이것이 "예약하면 음악만 안 나온다"의 원인이었다.
        if (state.isLoading) return@LaunchedEffect
        var lastAllowed: Boolean? = null
        while (true) {
            val musicAllowed = state.settings.musicEnabled && (
                playbackMode == PlaybackMode.FORCE_RUNNING ||
                    ScheduleEvaluator.isActive(java.time.ZonedDateTime.now(), state.settings.musicStartTime, state.settings.musicEndTime, state.settings.musicBreakSchedule)
                )
            if (musicAllowed != lastAllowed) {
                lastAllowed = musicAllowed
                MusicPlaybackService.send(context, if (musicAllowed) MusicPlaybackService.ACTION_PLAY else MusicPlaybackService.ACTION_STOP)
            }
            delay(20_000)
        }
    }
    LaunchedEffect(controlsVisible, state.currentIndex) {
        if (controlsVisible) { delay(5_000); controlsVisible = false }
    }
    LaunchedEffect(
        state.isLoading,
        state.settings.operationsEnabled,
        state.settings.photoEnabled,
        state.settings.photoStartTime,
        state.settings.photoEndTime,
        state.settings.photoBreakSchedule,
        playbackMode,
    ) {
        if (state.isLoading) return@LaunchedEffect
        // AlarmManager is the primary stop mechanism. This watchdog also closes a
        // slideshow that is reopened after its end time or survives a missed broadcast.
        while (true) {
            val withinHours = !state.settings.photoEnabled ||
                ScheduleEvaluator.isActive(LocalTime.now(), state.settings.photoStartTime, state.settings.photoEndTime) != false
            val resting = WeeklyBreakSchedule.isOnBreak(java.time.ZonedDateTime.now(), state.settings.photoBreakSchedule)
            val shouldStop = !state.settings.operationsEnabled ||
                playbackMode == PlaybackMode.FORCE_STOPPED ||
                (playbackMode == PlaybackMode.RULES && (!withinHours || resting))
            Log.i("SerotoninGuard", "mode=$playbackMode withinHours=$withinHours resting=$resting enabled=${state.settings.operationsEnabled} shouldStop=$shouldStop")
            if (shouldStop) {
                Log.i("SerotoninGuard", "finishing slideshow")
                MusicPlaybackService.send(context, MusicPlaybackService.ACTION_STOP)
                (context as? Activity)?.finish()
                return@LaunchedEffect
            }
            delay(15_000)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black).clickable {
        lastInteraction = System.currentTimeMillis(); lastPersonSeen = lastInteraction; clock = lastInteraction; controlsVisible = !controlsVisible
    }) {
        when {
            state.isLoading -> Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator(color = Color.White)
                Text("사진을 불러오는 중입니다…", color = Color.White, style = MaterialTheme.typography.titleLarge)
            }
            state.current != null -> {
                val duration = state.settings.transitionDurationMs.toInt().coerceAtLeast(100)
                // 「화려한 랜덤」은 사진이 바뀔 때마다 효과를 하나 고른다.
                // 조각 연출은 덮개를 따로 그리므로 고른 값을 아래 두 곳에 똑같이 넘겨야 한다.
                val effectiveTransition = remember(state.settings.transitionType, state.current?.uri) {
                    if (state.settings.transitionType == FESTIVAL_RANDOM) randomTransitionKey()
                    else state.settings.transitionType
                }
                AnimatedContent(
                    targetState = state.current,
                    contentKey = { it?.uri },
                    transitionSpec = { photoContentTransform(effectiveTransition, duration) },
                    label = "photo-transition",
                ) { media ->
                    media?.let {
                        if (it.mimeType?.startsWith("video/") == true) VideoSlide(
                            media = it,
                            paused = state.paused,
                            soundEnabled = videoSoundOverride ?: state.settings.videoSoundEnabled,
                            volumePercent = liveVideoVolume ?: state.settings.videoVolumePercent,
                            onEnded = viewModel::next,
                            onToggleSound = { videoSoundOverride = !(videoSoundOverride ?: state.settings.videoSoundEnabled) },
                            onProgress = { uri, progress ->
                                // 영상이 바뀔 때 이전 영상의 정리 신호가 늦게 와서
                                // 새 영상의 진행 바를 지우지 않도록 uri 로 확인한다.
                                if (progress != null) videoProgress = progress
                                else if (videoProgress?.uri == uri) videoProgress = null
                            },
                        )
                        else PhotoSlide(
                            media = it,
                            kenBurns = state.settings.kenBurnsEnabled,
                            intervalSeconds = state.settings.photoIntervalSeconds,
                            displayMode = state.settings.photoDisplayMode,
                            paused = state.paused,
                            revealStyle = revealStyleOf(effectiveTransition),
                            revealDurationMs = state.settings.transitionDurationMs.toInt(),
                        )
                    }
                }
                if (controlsVisible) Text(state.current!!.displayName, color = Color.White, modifier = Modifier.align(Alignment.TopCenter).padding(top = 24.dp).background(Color.Black.copy(alpha = .55f), MaterialTheme.shapes.medium).padding(horizontal = 16.dp, vertical = 10.dp))
                if (controlsVisible && state.settings.personDetectionEnabled) {
                    Text("● $presenceStatus", color = if (cameraGranted) Color(0xFFA9E5B4) else Color(0xFFFFC4C4), modifier = Modifier.align(Alignment.TopEnd).padding(24.dp).background(Color.Black.copy(alpha = .48f), MaterialTheme.shapes.medium).padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelMedium)
                }
                val familyAges = remember(familyMembers, photoMetadata.capturedDate) {
                    photoMetadata.capturedDate?.let { FamilyAges.describeAges(familyMembers, it) }.orEmpty()
                }
                // 생일 예고는 알림을 켠 사람만, 축하 문구는 당일에만 나온다.
                // 같은 사람이 둘 다 걸리면 예고 쪽이 이미 당일 문구를 내므로 중복을 걷어낸다.
                val today = remember(clock / 3_600_000L) { Instant.ofEpochMilli(clock).atZone(ZoneId.systemDefault()).toLocalDate() }
                val birthdayNotices = remember(familyMembers, today) { FamilyAges.birthdayNotices(familyMembers, today) }
                // 「생일 전에만 보이기」를 켠 사람은 평소에는 나오지 않고 생일이 다가올 때만 나온다.
                val birthdayCountdowns = remember(familyMembers, today) { FamilyAges.birthdayCountdowns(familyMembers, today) }
                val birthdayNames = remember(familyMembers, today) {
                    if (state.settings.showBirthdayGreeting) {
                        FamilyAges.birthdayNames(familyMembers, today)
                            .filterNot { name -> familyMembers.any { it.name == name && it.birthdayAlert } }
                    } else emptyList()
                }
                if (state.settings.showPhotoDate || state.settings.showLocation ||
                    familyAges.isNotEmpty() || birthdayNames.isNotEmpty() ||
                    birthdayNotices.isNotEmpty() || birthdayCountdowns.isNotEmpty()
                ) {
                    SlideshowInformationOverlay(
                        photoCapturedAt = photoMetadata.capturedAt,
                        yearsAgoToday = photoMetadata.capturedDate
                            ?.takeIf { state.settings.showYearsAgoToday }
                            ?.let { com.serotonin.imageslider.core.util.YearsAgoToday.yearsAgo(it, today) },
                        showPhotoDate = state.settings.showPhotoDate,
                        location = photoMetadata.location.takeIf { state.settings.showLocation },
                        familyAges = familyAges,
                        birthdayNames = birthdayNames,
                        birthdayNotices = birthdayNotices,
                        birthdayCountdowns = birthdayCountdowns,
                        textScalePercent = state.settings.overlayTextSizePercent,
                        modifier = Modifier.align(Alignment.TopStart).padding(24.dp),
                    )
                }
                if (state.settings.showCalendar) {
                    MiniCalendar(
                        nowMillis = clock,
                        scalePercent = state.settings.calendarScalePercent,
                        showResizeControls = controlsVisible,
                        onScaleChange = viewModel::updateCalendarScale,
                        weatherForecast = weatherForecast,
                        weatherEnabled = state.settings.showWeather,
                        weatherError = weatherError,
                        weatherScalePercent = state.settings.weatherScalePercent,
                        modifier = Modifier.align(Alignment.CenterEnd).padding(24.dp)
                            .offset { IntOffset(calendarOffsetX.roundToInt(), calendarOffsetY.roundToInt()) }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragEnd = { viewModel.updateCalendarPosition(calendarOffsetX, calendarOffsetY) },
                                    onDragCancel = { viewModel.updateCalendarPosition(calendarOffsetX, calendarOffsetY) },
                                ) { change, amount ->
                                    change.consume()
                                    calendarOffsetX = (calendarOffsetX + amount.x).coerceIn(-1800f, 300f)
                                    calendarOffsetY = (calendarOffsetY + amount.y).coerceIn(-700f, 700f)
                                }
                            },
                    )
                }
            }
            else -> Text("등록된 사진을 불러오지 못했습니다.\n사진 폴더를 새로고침해 주세요.", color = Color.White, modifier = Modifier.align(Alignment.Center), style = MaterialTheme.typography.headlineSmall)
        }

        if (state.current != null) {
            SlideshowVolumePanel(
                musicVolume = state.settings.musicVolumePercent,
                deviceVolume = deviceVolume,
                onDeviceVolumeChange = { percent ->
                    deviceVolume = percent
                    DeviceVolume.setPercent(context, percent)
                },
                onMusicVolumeChange = viewModel::setMusicVolume,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp),
            )
        }

        if ((state.settings.showNowPlaying && (music.title.isNotBlank() || music.isPlaying)) || (state.settings.showPhotoProgress && state.items.isNotEmpty())) {
            Column(
                Modifier.align(Alignment.BottomCenter)
                    .padding(start = 24.dp, end = 24.dp, bottom = if (controlsVisible) 132.dp else 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.settings.showNowPlaying && (music.title.isNotBlank() || music.isPlaying)) {
                    Surface(color = Color.Black.copy(alpha = .38f), shape = MaterialTheme.shapes.medium) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(Icons.Default.Radio, null, tint = Color.White, modifier = Modifier.size(17.dp))
                            // 곡 제목이 길면 잘려서 무슨 곡인지 알 수 없다. 흘려서 끝까지 보여 준다.
                            Text(
                                if (music.title.isBlank()) "음악 준비 중…" else music.title,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.widthIn(max = 220.dp).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1_200, repeatDelayMillis = 1_600),
                            )
                            CompactRadioButton(Icons.AutoMirrored.Filled.QueueMusic, "음악 목록") { musicListVisible = true }
                            CompactRadioButton(Icons.Default.SkipPrevious, "이전 곡") { MusicPlaybackService.send(context, MusicPlaybackService.ACTION_PREVIOUS) }
                            CompactRadioButton(if (music.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (music.isPlaying) "음악 일시정지" else "음악 재생") { MusicPlaybackService.send(context, MusicPlaybackService.ACTION_TOGGLE) }
                            CompactRadioButton(Icons.Default.SkipNext, "다음 곡") { MusicPlaybackService.send(context, MusicPlaybackService.ACTION_NEXT) }
                            CompactRadioButton(Icons.Default.VolumeDown, "음량 낮추기") { viewModel.adjustMusicVolume(-5) }
                            Text("${state.settings.musicVolumePercent}%", color = Color.White, style = MaterialTheme.typography.labelSmall)
                            CompactRadioButton(Icons.Default.VolumeUp, "음량 높이기") { viewModel.adjustMusicVolume(5) }
                        }
                    }
                }
                if (state.settings.showPhotoProgress && state.items.isNotEmpty()) {
                    Text("${state.currentIndex + 1} / ${state.items.size}", color = Color.White, modifier = Modifier.background(Color.Black.copy(alpha = .38f), MaterialTheme.shapes.small).padding(horizontal = 10.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // 영상 진행 바는 왼쪽 아래에 둔다.
        // 오른쪽은 달력이, 가운데 아래는 음악 미니 라디오가 쓰므로 둘 다 피한다.
        videoProgress?.let { progress ->
            val musicBlockVisible = (state.settings.showNowPlaying && (music.title.isNotBlank() || music.isPlaying)) ||
                (state.settings.showPhotoProgress && state.items.isNotEmpty())
            VideoProgressBar(
                positionMs = progress.positionMs,
                durationMs = progress.durationMs,
                seekingTo = videoSeekingTo,
                onSeekChange = { videoSeekingTo = it },
                onSeekFinished = {
                    videoSeekingTo?.let(progress.seekToFraction)
                    videoSeekingTo = null
                },
                modifier = Modifier.align(Alignment.BottomStart)
                    .fillMaxWidth(.46f)
                    .padding(start = 24.dp)
                    .padding(bottom = (if (controlsVisible) 132.dp else 24.dp) + if (musicBlockVisible) 72.dp else 0.dp),
            )
        }

        if (controlsVisible) {
            Row(
                Modifier.align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = 24.dp)
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(Color.Black.copy(alpha = .72f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ControlButton(Icons.AutoMirrored.Filled.ArrowBack, "나가기", exitSlideshow)
                ControlButton(Icons.Default.SkipPrevious, "이전 사진", viewModel::previous)
                ControlButton(if (state.paused) Icons.Default.PlayArrow else Icons.Default.Pause, if (state.paused) "재생" else "일시정지", viewModel::togglePause)
                ControlButton(Icons.Default.SkipNext, "다음 사진", viewModel::next)
                ControlButton(Icons.Default.VisibilityOff, "현재 항목 숨김", viewModel::hideCurrent)
                ControlButton(Icons.Default.DeleteOutline, "현재 사진 삭제") { deleteConfirmTarget = state.current }
                ControlButton(Icons.Default.MusicNote, "음악 재생") { MusicPlaybackService.send(context, MusicPlaybackService.ACTION_PLAY) }
                ControlButton(Icons.Default.MusicOff, "음악 정지") { MusicPlaybackService.send(context, MusicPlaybackService.ACTION_STOP) }
            }
        }

        // 지우기는 되돌리기 어려운 일이라 반드시 한 번 더 묻는다. 어르신이 쓰는 물건이라
        // 무엇을 지우는지 이름으로 분명히 밝히고, 휴지통에서 되살릴 수 있다는 것도 알린다.
        deleteConfirmTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { deleteConfirmTarget = null },
                icon = { Icon(Icons.Default.DeleteOutline, null) },
                title = { Text(if (target.mimeType?.startsWith("video/") == true) "이 영상을 지울까요?" else "이 사진을 지울까요?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(target.displayName, style = MaterialTheme.typography.titleSmall)
                        Text("태블릿에서 원본이 사라집니다. 30일 동안은 설정 → 진단·백업의 휴지통에서 되돌릴 수 있습니다.")
                    }
                },
                confirmButton = {
                    TextButton(onClick = { deleteConfirmTarget = null; viewModel.deleteCurrent() }) { Text("지우기") }
                },
                dismissButton = { TextButton(onClick = { deleteConfirmTarget = null }) { Text("그만두기") } },
            )
        }

        if (musicListVisible) {
            MusicListDialog(
                tracks = musicTracks,
                playingTitle = music.title,
                onPlay = { index -> MusicPlaybackService.playIndex(context, index) },
                onDelete = { record -> musicDeleteTarget = record },
                onDismiss = { musicListVisible = false },
            )
        }

        musicDeleteTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { musicDeleteTarget = null },
                icon = { Icon(Icons.Default.DeleteOutline, null) },
                title = { Text("이 음악을 지울까요?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(target.displayName, style = MaterialTheme.typography.titleSmall)
                        Text("태블릿에서 원본이 사라집니다. 30일 동안은 설정 → 진단·백업의 휴지통에서 되돌릴 수 있습니다.")
                    }
                },
                confirmButton = {
                    TextButton(onClick = { musicDeleteTarget = null; viewModel.deleteMusic(target) }) { Text("지우기") }
                },
                dismissButton = { TextButton(onClick = { musicDeleteTarget = null }) { Text("그만두기") } },
            )
        }

        trashMessage?.let { message ->
            Text(
                message,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.TopCenter)
                    .padding(top = 84.dp)
                    .background(Color.Black.copy(alpha = .78f), MaterialTheme.shapes.medium)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            )
            LaunchedEffect(message) { delay(4_000); viewModel.clearTrashMessage() }
        }
        if (blackedOut) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                Text("사람 감지 화면 보호 중 · 가까이 오면 자동으로 돌아옵니다", color = Color.White.copy(alpha = .55f), modifier = Modifier.align(Alignment.Center), style = MaterialTheme.typography.titleMedium)
            }
        } else if (dimmed) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .52f)))
        }
    }
}

/**
 * 음악 목록 창.
 *
 * 미니 라디오에는 「이전 곡·다음 곡」밖에 없어서 원하는 곡으로 가려면 여러 번 눌러야 했다.
 * 목록을 통째로 보여 주고 눌러서 바로 트는 편이 낫다.
 *
 * 지금 나오는 곡은 제목으로 찾는다. 재생목록 순서와 화면 목록 순서가 같은 저장소에서
 * 나오지만, 무작위 재생 중에는 번호가 아니라 제목으로 맞추는 쪽이 확실하다.
 */
@Composable
private fun MusicListDialog(
    tracks: List<MediaRecord>,
    playingTitle: String,
    onPlay: (Int) -> Unit,
    onDelete: (MediaRecord) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null) },
        title = { Text("음악 목록 · ${tracks.size}곡") },
        text = {
            if (tracks.isEmpty()) {
                Text("음악 파일이 없습니다. 홈 화면에서 음악 폴더를 지정해 주세요.")
            } else {
                androidx.compose.foundation.lazy.LazyColumn(
                    Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(tracks, key = { _, record -> record.uri }) { index, record ->
                        val playing = record.displayName == playingTitle
                        Row(
                            Modifier.fillMaxWidth().clickable { onPlay(index) }.padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                if (playing) Icons.Default.VolumeUp else Icons.Default.PlayArrow,
                                null,
                                tint = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                record.displayName,
                                Modifier.weight(1f),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            IconButton(onClick = { onDelete(record) }) {
                                Icon(Icons.Default.DeleteOutline, "${record.displayName} 지우기", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
}

@Composable
private fun PhotoSlide(
    media: MediaRecord,
    kenBurns: Boolean,
    intervalSeconds: Int,
    displayMode: PhotoDisplayMode,
    paused: Boolean,
    revealStyle: RevealStyle? = null,
    revealDurationMs: Int = 1_400,
) {
    val progress = remember(media.uri) { Animatable(0f) }
    LaunchedEffect(media.uri, kenBurns, intervalSeconds) {
        progress.snapTo(0f)
        if (kenBurns) progress.animateTo(1f, tween(intervalSeconds.coerceAtLeast(3) * 1_000, easing = LinearEasing))
    }
    val direction = if (media.uri.hashCode() % 2 == 0) 1f else -1f

    // 일시정지 중에만 손가락으로 확대·축소하고 옮길 수 있다.
    // 다시 재생하거나 사진이 바뀌면 원래 크기로 돌아온다.
    var zoom by remember(media.uri) { mutableFloatStateOf(1f) }
    var panX by remember(media.uri) { mutableFloatStateOf(0f) }
    var panY by remember(media.uri) { mutableFloatStateOf(0f) }
    LaunchedEffect(paused) { if (!paused) { zoom = 1f; panX = 0f; panY = 0f } }
    val zoomed = paused && zoom > 1.001f

    Box(Modifier.fillMaxSize()) {
        if (displayMode == PhotoDisplayMode.FIT_BLUR) {
            AsyncImage(model = media.uri, contentDescription = null, modifier = Modifier.fillMaxSize().blur(28.dp), contentScale = ContentScale.Crop, alpha = 0.52f)
        }
        AsyncImage(
            model = media.uri,
            contentDescription = media.displayName,
            modifier = Modifier.fillMaxSize()
                .then(
                    if (paused) Modifier.pointerInput(media.uri) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            zoom = (zoom * gestureZoom).coerceIn(1f, 6f)
                            if (zoom <= 1.001f) {
                                panX = 0f; panY = 0f
                            } else {
                                // 확대한 만큼만 움직일 수 있게 가장자리에서 멈춘다.
                                val maxX = size.width * (zoom - 1f) / 2f
                                val maxY = size.height * (zoom - 1f) / 2f
                                panX = (panX + pan.x).coerceIn(-maxX, maxX)
                                panY = (panY + pan.y).coerceIn(-maxY, maxY)
                            }
                        }
                    } else Modifier
                )
                .graphicsLayer {
                    if (zoomed) {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = panX
                        translationY = panY
                    } else if (kenBurns && !paused) {
                        scaleX = 1f + progress.value * .10f
                        scaleY = 1f + progress.value * .10f
                        translationX = direction * progress.value * 28f
                        translationY = -direction * progress.value * 14f
                    }
                },
            contentScale = if (displayMode == PhotoDisplayMode.FILL_CROP) ContentScale.Crop else ContentScale.Fit,
        )
        // 조각 덮개는 사진 위, 안내 문구 아래에 그린다.
        if (revealStyle != null) {
            val reveal = remember(media.uri) { Animatable(0f) }
            LaunchedEffect(media.uri) {
                reveal.snapTo(0f)
                reveal.animateTo(1f, tween(revealDurationMs.coerceAtLeast(200), easing = LinearEasing))
            }
            PhotoRevealOverlay(revealStyle, reveal.value, media.uri.hashCode())
        }
        if (paused) {
            Text(
                if (zoomed) "손가락으로 옮기기 · %.1f배".format(zoom) else "손가락 두 개로 벌리면 사진이 커집니다",
                color = Color.White.copy(alpha = .82f),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 150.dp)
                    .background(Color.Black.copy(alpha = .42f), MaterialTheme.shapes.medium)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun SlideshowInformationOverlay(
    photoCapturedAt: String?,
    yearsAgoToday: Int?,
    showPhotoDate: Boolean,
    location: String?,
    familyAges: List<String>,
    birthdayNames: List<String>,
    birthdayNotices: List<String>,
    birthdayCountdowns: List<String>,
    textScalePercent: Int,
    modifier: Modifier = Modifier,
) {
    val infoTextSize = 16.sp * (textScalePercent.coerceIn(70, 160) / 100f)
    Surface(modifier, color = Color.Black.copy(alpha = .32f), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (showPhotoDate && photoCapturedAt != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(photoCapturedAt, color = Color.White.copy(alpha = .9f), fontSize = infoTextSize)
                    // 오늘과 월·일이 같은 사진에만 붙는다. 촬영 날짜 옆이라 눈에 잘 띈다.
                    if (yearsAgoToday != null) {
                        Text(
                            "🕰 ${com.serotonin.imageslider.core.util.YearsAgoToday.label(yearsAgoToday)}",
                            color = Color(0xFFFFD9A0),
                            fontSize = infoTextSize,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        )
                    }
                }
            }
            if (location != null) Text("📍 $location", color = Color.White.copy(alpha = .9f), fontSize = infoTextSize)
            familyAges.forEach { familyAge ->
                Text(
                    "🎂 $familyAge",
                    color = Color(0xFFFFE2B0),
                    fontSize = infoTextSize,
                )
            }
            birthdayNotices.forEach { notice ->
                Text(notice, color = Color(0xFFFFD59E), fontSize = infoTextSize)
            }
            // 촬영일 나이가 아니라 생일 해의 나이라서 색을 달리해 구분한다.
            birthdayCountdowns.forEach { countdown ->
                Text(countdown, color = Color(0xFFB8E4FF), fontSize = infoTextSize)
            }
            birthdayNames.forEach { name ->
                Text(
                    "🎉 오늘은 ${name}의 생일입니다",
                    color = Color(0xFFFFC9DE),
                    fontSize = infoTextSize,
                )
            }
        }
    }
}

@Composable
private fun MiniCalendar(
    nowMillis: Long,
    scalePercent: Int,
    showResizeControls: Boolean,
    onScaleChange: (Int) -> Unit,
    weatherForecast: WeatherForecast?,
    weatherEnabled: Boolean,
    weatherError: Boolean,
    weatherScalePercent: Int,
    modifier: Modifier = Modifier,
) {
    val date = remember(nowMillis / 86_400_000L) { Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()).toLocalDate() }
    // 앞뒤 달을 넘겨 본 뒤에는 잠시 후 이번 달로 돌아온다.
    // 무인으로 켜 두는 액자라서 지난달이 계속 떠 있으면 곤란하다.
    var monthOffset by remember { mutableIntStateOf(0) }
    LaunchedEffect(monthOffset) {
        if (monthOffset != 0) {
            delay(60_000)
            monthOffset = 0
        }
    }
    val month = remember(date, monthOffset) { YearMonth.from(date).plusMonths(monthOffset.toLong()) }
    val holidays = remember(month.year) { KoreanHolidayCalendar.holidays(month.year) }
    val monthHolidays = remember(month, holidays) { holidays.filterKeys { YearMonth.from(it) == month }.toList().sortedBy { it.first } }
    // java.time uses Monday=1 ... Sunday=7. Convert to a Sunday-first
    // zero-based column index: Sunday=0, Monday=1 ... Saturday=6.
    val leading = month.atDay(1).dayOfWeek.value % 7
    val cells = remember(month) { List(42) { index -> (index - leading + 1).takeIf { it in 1..month.lengthOfMonth() } } }
    val safeScalePercent = scalePercent.coerceIn(50, 200)
    val scale = safeScalePercent / 100f
    val weatherWidthScale = if (weatherEnabled) weatherScalePercent.coerceIn(70, 300) / 100f else 0f
    // 날씨를 크게 하면 8칸이 눌리지 않도록 카드 폭도 함께 넓힌다.
    Surface(modifier.width(224.dp * maxOf(scale, weatherWidthScale)), color = Color.Black.copy(alpha = .28f), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(12.dp * scale), verticalArrangement = Arrangement.spacedBy(4.dp * scale)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { monthOffset -= 1 }, modifier = Modifier.size(34.dp * scale)) {
                    Icon(Icons.Default.ChevronLeft, "지난달", tint = Color.White, modifier = Modifier.size(22.dp * scale))
                }
                Text(
                    "${month.year}년 ${month.monthValue}월",
                    color = Color.White,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 16.sp * scale,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { monthOffset += 1 }, modifier = Modifier.size(34.dp * scale)) {
                    Icon(Icons.Default.ChevronRight, "다음달", tint = Color.White, modifier = Modifier.size(22.dp * scale))
                }
            }
            if (monthOffset != 0) {
                TextButton(onClick = { monthOffset = 0 }, modifier = Modifier.fillMaxWidth()) {
                    Text("이번 달로", color = Color(0xFFBBE1FF), fontSize = 11.sp * scale)
                }
            }
            if (showResizeControls) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { onScaleChange((safeScalePercent - 10).coerceAtLeast(50)) },
                        enabled = safeScalePercent > 50,
                        modifier = Modifier.size(28.dp),
                    ) { Icon(Icons.Default.Remove, "달력 작게", tint = Color.White, modifier = Modifier.size(17.dp)) }
                    Text("$safeScalePercent%", color = Color.White.copy(alpha = .8f), fontSize = 9.sp)
                    IconButton(
                        onClick = { onScaleChange((safeScalePercent + 10).coerceAtMost(200)) },
                        enabled = safeScalePercent < 200,
                        modifier = Modifier.size(28.dp),
                    ) { Icon(Icons.Default.Add, "달력 크게", tint = Color.White, modifier = Modifier.size(17.dp)) }
                }
            }
            Row(Modifier.fillMaxWidth()) { listOf("일", "월", "화", "수", "목", "금", "토").forEach { Text(it, Modifier.weight(1f), color = Color.White.copy(alpha = .72f), fontSize = 10.sp * scale, textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        val today = day == date.dayOfMonth && month == YearMonth.from(date)
                        val cellDate = day?.let(month::atDay)
                        val holiday = cellDate?.let(holidays::get)
                        val sunday = cellDate?.dayOfWeek == java.time.DayOfWeek.SUNDAY
                        Box(Modifier.weight(1f).aspectRatio(1f).then(if (today) Modifier.background(Color.White.copy(alpha = .30f), androidx.compose.foundation.shape.CircleShape) else Modifier), contentAlignment = Alignment.Center) {
                            Text(day?.toString().orEmpty(), color = if (holiday != null || sunday) Color(0xFFFFA8A8) else Color.White.copy(alpha = if (day == null) 0f else 0.94f), fontSize = 11.sp * scale, fontWeight = if (holiday != null) androidx.compose.ui.text.font.FontWeight.Bold else null)
                        }
                    }
                }
            }
            if (monthHolidays.isNotEmpty()) {
                HorizontalDivider(color = Color.White.copy(alpha = .24f))
                monthHolidays.forEach { (holidayDate, name) ->
                    Text("${holidayDate.dayOfMonth}일  $name", color = Color(0xFFFFC0C0), fontSize = 9.sp * scale, maxLines = 1)
                }
            }
            if (weatherEnabled) {
                val weatherScale = weatherScalePercent.coerceIn(70, 300) / 100f
                HorizontalDivider(color = Color.White.copy(alpha = .24f))
                when {
                    weatherForecast != null -> {
                        Text(
                            "${weatherForecast.locationName} · 오늘 시간대별 날씨",
                            color = Color.White.copy(alpha = .88f),
                            fontSize = 12.sp * weatherScale,
                            maxLines = 1,
                        )
                        val currentHourSlot = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()).hour / 3 * 3
                        Row(Modifier.fillMaxWidth()) {
                            weatherForecast.todayHours.forEach { hour ->
                                val current = hour.time.hour == currentHourSlot
                                Column(
                                    Modifier.weight(1f).then(
                                        if (current) Modifier.background(Color.White.copy(alpha = .18f), MaterialTheme.shapes.small) else Modifier
                                    ).padding(vertical = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                ) {
                                    Text("${hour.time.hour}시", color = Color.White.copy(alpha = .85f), fontSize = 10.sp * weatherScale)
                                    Text(WeatherForecastRepository.icon(hour.weatherCode), fontSize = 17.sp * weatherScale)
                                    Text("${hour.temperatureCelsius}°", color = Color.White, fontSize = 12.sp * weatherScale, fontWeight = if (current) androidx.compose.ui.text.font.FontWeight.Bold else null)
                                    Text("비${hour.precipitationProbability}%", color = Color(0xFFB9D9FF), fontSize = 8.sp * weatherScale, maxLines = 1)
                                }
                            }
                        }
                        Text("7일 예보", color = Color.White.copy(alpha = .78f), fontSize = 12.sp * weatherScale)
                        Row(Modifier.fillMaxWidth()) {
                            weatherForecast.days.take(7).forEach { day ->
                                Column(
                                    Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                ) {
                                    Text(day.date.format(DateTimeFormatter.ofPattern("E", Locale.KOREAN)), color = Color.White.copy(alpha = .82f), fontSize = 11.sp * weatherScale)
                                    Text(WeatherForecastRepository.icon(day.weatherCode), fontSize = 18.sp * weatherScale)
                                    Text("${day.highCelsius}°", color = Color(0xFFFFB3A7), fontSize = 11.sp * weatherScale)
                                    Text("${day.lowCelsius}°", color = Color(0xFFB9D9FF), fontSize = 11.sp * weatherScale)
                                }
                            }
                        }
                    }
                    weatherError -> Text("날씨를 불러오지 못했습니다", color = Color.White.copy(alpha = .72f), fontSize = 11.sp * weatherScale)
                    else -> Text("날씨 불러오는 중…", color = Color.White.copy(alpha = .72f), fontSize = 11.sp * weatherScale)
                }
            }
        }
    }
}

@Composable
private fun SlideshowVolumePanel(
    musicVolume: Int,
    deviceVolume: Int,
    onDeviceVolumeChange: (Int) -> Unit,
    onMusicVolumeChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = .46f),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 태블릿 자체 소리. 이것을 올려야 실제로 커진다.
            // 「음악」은 앱 안에서만 줄이는 값이라 100% 로 올려도 이 값이 낮으면 작게 들린다.
            VerticalVolumeControl(
                label = "소리",
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                value = deviceVolume,
                activeColor = Color(0xFFFFD9A0),
                onValueChange = onDeviceVolumeChange,
                onLiveChange = { percent -> percent?.let(onDeviceVolumeChange) },
            )
            VerticalVolumeControl(
                label = "음악",
                icon = Icons.Default.MusicNote,
                value = musicVolume,
                activeColor = Color(0xFFBFD8F2),
                onValueChange = onMusicVolumeChange,
                onLiveChange = LiveVolume::setMusic,
            )
            // 영상 소리 막대는 두지 않는다. 막대가 셋이면 어느 것을 만져야 할지 헷갈린다.
            // 영상 소리는 화면 위 「영상 소리 듣기」 버튼으로 켜고,
            // 크기는 설정 → 사진·영상 → 영상 소리 음량에서 정한다.
        }
    }
}

@Composable
private fun VerticalVolumeControl(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: Int,
    activeColor: Color,
    onValueChange: (Int) -> Unit,
    onLiveChange: (Int?) -> Unit,
) {
    var interacting by remember { mutableStateOf(false) }
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnLive by rememberUpdatedState(onLiveChange)
    // 드래그 중에는 디스크에 전혀 쓰지 않는다. 화면은 로컬 값으로 그리고,
    // 소리는 임시 값으로 즉시 반영한다. 저장은 손을 뗄 때 딱 한 번만 한다.
    var dragValue by remember { mutableStateOf<Int?>(null) }
    val shown = dragValue ?: value
    // 손을 뗀 뒤 설정이 반영되기 전까지 로컬 값을 유지한다.
    // 곧바로 지우면 화면이 옛 값으로 잠깐 되돌아가 손가락이 미끄러진 것처럼 보인다.
    LaunchedEffect(value) { if (!interacting && dragValue == value) dragValue = null }
    val updateFromY: (Float, Int) -> Unit = { y, height ->
        if (height > 0) {
            val next = ((1f - y / height) * 100f).roundToInt().coerceIn(0, 100)
            dragValue = next
            latestOnLive(next)
        }
    }
    val finishDrag = {
        interacting = false
        dragValue?.let { latestOnValueChange(it) }
        latestOnLive(null)
    }
    val emphasis = if (interacting) 1f else .88f

    Column(
        Modifier.width(52.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = .95f * emphasis), modifier = Modifier.size(24.dp))
        Text("$shown", color = Color.White.copy(alpha = .98f * emphasis), fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        Canvas(
            Modifier
                .width(44.dp)
                .height(150.dp)
                .semantics {
                    contentDescription = "$label 볼륨"
                    stateDescription = "$shown 퍼센트"
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = { offset ->
                            interacting = true
                            updateFromY(offset.y, size.height)
                            tryAwaitRelease()
                            finishDrag()
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset -> interacting = true; updateFromY(offset.y, size.height) },
                        onDragEnd = { finishDrag() },
                        onDragCancel = { finishDrag() },
                    ) { change, _ ->
                        change.consume()
                        updateFromY(change.position.y, size.height)
                    }
                },
        ) {
            val inset = 9.dp.toPx()
            val centerX = size.width / 2f
            val top = inset
            val bottom = size.height - inset
            val activeTop = bottom - (bottom - top) * shown.coerceIn(0, 100) / 100f
            drawLine(
                color = Color.White.copy(alpha = .42f * emphasis),
                start = Offset(centerX, top),
                end = Offset(centerX, bottom),
                strokeWidth = 10.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = activeColor.copy(alpha = 1f * emphasis),
                start = Offset(centerX, activeTop),
                end = Offset(centerX, bottom),
                strokeWidth = 10.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = Color.White.copy(alpha = 1f * emphasis),
                radius = 9.dp.toPx(),
                center = Offset(centerX, activeTop),
            )
        }
        Text(label, color = Color.White.copy(alpha = .95f * emphasis), fontSize = 13.sp)
    }
}

/**
 * 영상 진행 상황. 진행 바는 음악 미니 라디오와 같은 세로 배치 안에 그려야
 * 서로 겹치지 않으므로, 재생 위치를 화면 위쪽으로 올려 보낸다.
 */
private data class VideoProgress(
    val uri: String,
    val positionMs: Long,
    val durationMs: Long,
    val seekToFraction: (Float) -> Unit,
)

@Composable
@android.annotation.SuppressLint("UnsafeOptInUsageError")
private fun VideoSlide(
    media: MediaRecord,
    paused: Boolean,
    soundEnabled: Boolean,
    volumePercent: Int,
    onEnded: () -> Unit,
    onToggleSound: () -> Unit,
    onProgress: (String, VideoProgress?) -> Unit,
) {
    val context = LocalContext.current
    val latestOnEnded by rememberUpdatedState(onEnded)
    val latestSoundEnabled by rememberUpdatedState(soundEnabled)
    val player = remember(media.uri) {
        val renderers = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderers).build().apply {
            var retriedWithoutAudio = false
            setMediaItem(MediaItem.fromUri(media.uri))
            repeatMode = Player.REPEAT_MODE_OFF
            prepare()
            playWhenReady = true
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) { if (playbackState == Player.STATE_ENDED) latestOnEnded() }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    if (!retriedWithoutAudio && latestSoundEnabled) {
                        retriedWithoutAudio = true
                        trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
                        prepare(); play()
                    } else {
                        VideoPlaybackDiagnostics.record(media.displayName, error)
                        latestOnEnded()
                    }
                }
            })
        }
    }
    val audibleVideoSound = soundEnabled && volumePercent > 0
    LaunchedEffect(paused, soundEnabled, volumePercent) {
        player.volume = if (soundEnabled) volumePercent.coerceIn(0, 100) / 100f else 0f
        if (paused) player.pause() else player.play()
    }

    // 소리를 켠 동안에만 배경음악을 멈춘다. 슬라이드가 바뀌거나 소리를 끄면 음악이 다시 나온다.
    DisposableEffect(audibleVideoSound) {
        if (audibleVideoSound) MusicPlaybackService.send(context, MusicPlaybackService.ACTION_PAUSE_FOR_VIDEO)
        onDispose { if (audibleVideoSound) MusicPlaybackService.send(context, MusicPlaybackService.ACTION_RESUME_AFTER_VIDEO) }
    }
    // 플레이어 해제는 화면을 떠날 때만 한다. 소리 전환으로 재생이 끊기면 안 된다.
    DisposableEffect(player) { onDispose { player.release() } }

    // 재생 위치는 화면 아래 공용 배치에서 그리므로 위로 올려 보낸다.
    val latestOnProgress by rememberUpdatedState(onProgress)
    LaunchedEffect(player, media.uri) {
        while (true) {
            val duration = player.duration.takeIf { it > 0L } ?: 0L
            latestOnProgress(
                media.uri,
                if (duration > 0L) VideoProgress(
                    uri = media.uri,
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = duration,
                    seekToFraction = { fraction -> player.seekTo((fraction * duration).toLong()) },
                ) else null,
            )
            delay(250)
        }
    }
    DisposableEffect(media.uri) { onDispose { latestOnProgress(media.uri, null) } }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { PlayerView(it).apply { useController = false; this.player = player } }, modifier = Modifier.fillMaxSize())

        // 영상 위쪽 소리 듣기 버튼. 이 영상에서만 바로 전환된다.
        VideoSoundButton(
            soundEnabled = soundEnabled,
            onClick = onToggleSound,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 84.dp),
        )
    }
}

@Composable
private fun VideoSoundButton(soundEnabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = if (soundEnabled) .62f else .45f),
        shape = MaterialTheme.shapes.extraLarge,
        onClick = onClick,
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(
                if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                contentDescription = null,
                tint = if (soundEnabled) Color(0xFFAEE3F8) else Color.White,
                modifier = Modifier.size(26.dp),
            )
            Text(
                if (soundEnabled) "영상 소리 끄기" else "영상 소리 듣기",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun VideoProgressBar(
    positionMs: Long,
    durationMs: Long,
    seekingTo: Float?,
    onSeekChange: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fraction = seekingTo ?: (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    Surface(modifier, color = Color.Black.copy(alpha = .34f), shape = MaterialTheme.shapes.large) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(formatVideoTime((fraction * durationMs).toLong()), color = Color.White, style = MaterialTheme.typography.labelLarge)
            Slider(
                value = fraction,
                onValueChange = onSeekChange,
                onValueChangeFinished = onSeekFinished,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White.copy(alpha = .85f),
                    inactiveTrackColor = Color.White.copy(alpha = .30f),
                ),
            )
            Text(formatVideoTime(durationMs), color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.labelLarge)
        }
    }
}

private fun formatVideoTime(millis: Long): String {
    val total = (millis / 1000).coerceAtLeast(0)
    val minutes = total / 60
    val seconds = total % 60
    return "%d:%02d".format(minutes, seconds)
}

@Composable
private fun CompactRadioButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(28.dp)) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ControlButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(52.dp)) { Icon(icon, label) }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}
