package com.serotonin.imageslider.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import android.content.Intent
import android.app.AlarmManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.serotonin.imageslider.R
import com.serotonin.imageslider.domain.model.*
import com.serotonin.imageslider.core.util.VideoPlaybackDiagnostics
import com.serotonin.imageslider.core.util.DailyBreak
import com.serotonin.imageslider.core.util.FamilyAges
import com.serotonin.imageslider.core.util.FamilyMember
import com.serotonin.imageslider.core.util.KoreanLunar
import com.serotonin.imageslider.core.util.ScreenOff
import com.serotonin.imageslider.core.util.WeeklyBreakSchedule
import com.serotonin.imageslider.core.util.BatteryGuard
import com.serotonin.imageslider.core.util.VolumeSchedule
import com.serotonin.imageslider.control.BatteryRest
import com.serotonin.imageslider.media.MediaTrash
import com.serotonin.imageslider.upload.WirelessPhotoUploadServer
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.os.StatFs
import android.widget.Toast
import com.serotonin.imageslider.diagnostics.ErrorLogStore
import com.serotonin.imageslider.diagnostics.BootDiagnostics
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val photoCount by viewModel.photoCount.collectAsStateWithLifecycle()
    val musicCount by viewModel.musicCount.collectAsStateWithLifecycle()
    val uploadState by WirelessPhotoUploadServer.state.collectAsStateWithLifecycle()
    val backupMessage by viewModel.backupMessage.collectAsStateWithLifecycle()
    val videoIssue by VideoPlaybackDiagnostics.lastIssue.collectAsStateWithLifecycle()
    val hasErrorLogs by ErrorLogStore.hasLogs.collectAsStateWithLifecycle()
    val batteryStatus by BatteryRest.status.collectAsStateWithLifecycle()
    // 휴지통은 파일이라 흐름으로 오지 않는다. 화면에 들어올 때 한 번 읽고, 바꿀 때마다 다시 읽는다.
    var trashItems by remember { mutableStateOf<List<MediaTrash.Item>>(emptyList()) }
    LaunchedEffect(Unit) {
        // 보관 기간이 지난 것을 먼저 치우고 목록을 만든다.
        withContext(Dispatchers.IO) {
            MediaTrash.purgeExpired(context, viewModel.settings.value.trashRetentionDays)
            trashItems = MediaTrash.list(context)
        }
    }
    fun hasExactAlarmPermission() = Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    fun isBatteryExempt() = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    var exactAlarmGranted by remember { mutableStateOf(hasExactAlarmPermission()) }
    var batteryExempt by remember { mutableStateOf(isBatteryExempt()) }
    var overlayGranted by remember { mutableStateOf(Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(context)) }
    // Android 14 부터 전체화면 알림은 따로 허용받아야 한다. 잠긴 화면에서 슬라이드쇼를 띄우는 마지막 수단이다.
    // 판정은 첫 실행 안내 화면과 어긋나지 않도록 RequiredPermissions 한 곳에서 가져온다.
    fun hasFullScreenIntent() = com.serotonin.imageslider.core.util.RequiredPermissions.fullScreenGranted(context)
    var fullScreenGranted by remember { mutableStateOf(hasFullScreenIntent()) }
    var screenLockGranted by remember { mutableStateOf(com.serotonin.imageslider.core.util.ScreenOff.available(context)) }
    var cameraGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var locationGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> cameraGranted = granted }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        locationGranted = result[Manifest.permission.ACCESS_COARSE_LOCATION] == true || result[Manifest.permission.ACCESS_FINE_LOCATION] == true
    }
    val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(viewModel.backupJson()) } ?: error("파일을 만들 수 없습니다.") }
            .onSuccess { viewModel.showBackupMessage("설정 백업 파일을 저장했습니다.") }
            .onFailure { viewModel.showBackupMessage("백업 저장에 실패했습니다: ${it.message}") }
    }
    val importBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("파일을 열 수 없습니다.") }
            .onSuccess(viewModel::restoreBackup).onFailure { viewModel.showBackupMessage("백업 파일을 읽지 못했습니다: ${it.message}") }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                exactAlarmGranted = hasExactAlarmPermission()
                batteryExempt = isBatteryExempt()
                overlayGranted = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(context)
                fullScreenGranted = hasFullScreenIntent()
                screenLockGranted = ScreenOff.available(context)
                cameraGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                locationGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // 항목이 많아 한 화면에 모두 늘어놓으면 찾기 어렵다. 주제별로 나눠 한 번에 하나만 보여 준다.
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("사진·영상", "전환 효과", "음악", "화면 표시", "시간 예약", "시스템·권한", "진단·백업")
    AppPage(stringResource(R.string.settings), onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.24f),
                    ),
                ),
            ),
        ) {
            PrimaryScrollableTabRow(selectedTabIndex = tab, containerColor = Color.Transparent, edgePadding = 16.dp) {
                tabs.forEachIndexed { index, name ->
                    Tab(
                        selected = index == tab,
                        onClick = { tab = index },
                        text = { Text(name, style = MaterialTheme.typography.titleMedium) },
                    )
                }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              when (tab) {
                0 -> {
                SettingsCard("사진·영상 설정", HelpText.PHOTO) {
                    ToggleRow("사진 기능", settings.photoEnabled) { viewModel.update { s -> s.copy(photoEnabled = it) } }
                    Text("운영 시간과 요일별 휴식은 ‘시간 예약’ 탭에서 설정합니다.", style = MaterialTheme.typography.bodySmall)
                    ChoiceRow("재생 방식", settings.photoOrder, PlaybackOrder.entries) { value -> viewModel.update { it.copy(photoOrder = value) } }
                    ChoiceRow("재시작", settings.photoResumeMode, ResumeMode.entries) { value -> viewModel.update { it.copy(photoResumeMode = value) } }
                    StepperRow("사진 표시 시간", "${settings.photoIntervalSeconds}초", { viewModel.update { it.copy(photoIntervalSeconds = (it.photoIntervalSeconds - 1).coerceAtLeast(3)) } }, { viewModel.update { it.copy(photoIntervalSeconds = (it.photoIntervalSeconds + 1).coerceAtMost(600)) } })
                    Text("전환 효과는 ‘전환 효과’ 탭에서 고릅니다.", style = MaterialTheme.typography.bodySmall)
                    VideoAudioChoiceRow(settings.videoSoundEnabled) { viewModel.update { s -> s.copy(videoSoundEnabled = it, activePreset = "사용자 설정") } }
                    Text(
                        if (settings.videoSoundEnabled) "영상 중에는 배경음악을 잠시 멈추고 영상 소리를 재생합니다. 영상이 끝나면 음악이 이어집니다."
                        else "영상 소리는 끄고, 배경음악이 재생 중이면 계속 들려줍니다. 배경음악이 정지 상태이면 새로 시작하지 않고 영상만 무음으로 재생합니다.",
                        style = MaterialTheme.typography.bodySmall,
                    )


                    Text("슬라이드쇼에서 별 버튼으로 즐겨찾기하고, 숨김 버튼으로 제외할 수 있습니다.", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = viewModel::restoreHidden, modifier = Modifier.fillMaxWidth()) { Text("숨긴 사진·영상 모두 복원 (${settings.hiddenMediaUris.size})") }
                    ToggleRow("사진 진행 표시", settings.showPhotoProgress) { viewModel.update { s -> s.copy(showPhotoProgress = it) } }
                    Text("사진 아래에 ‘전체 장수 중 현재 순서’를 표시합니다.", style = MaterialTheme.typography.bodySmall)
                }
                SettingsCard("사진 표시 품질", HelpText.QUALITY) {
                    ChoiceRow("화면 맞춤", settings.photoDisplayMode, PhotoDisplayMode.entries) { value -> viewModel.update { it.copy(photoDisplayMode = value) } }
                    Text(
                        when (settings.photoDisplayMode) {
                            PhotoDisplayMode.FIT_BLUR -> "사진 전체를 보존하고 빈 공간에는 흐린 사진 배경을 채웁니다. 세로 사진에 권장합니다."
                            PhotoDisplayMode.FIT_BLACK -> "사진을 자르지 않고 원본 비율로 표시하며 빈 공간은 검게 둡니다."
                            PhotoDisplayMode.FILL_CROP -> "화면을 가득 채우며 가장자리 일부가 잘릴 수 있습니다."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text("사진 회전 정보(EXIF)는 자동 보정되며 원본 파일은 변경하지 않습니다.", style = MaterialTheme.typography.bodySmall)
                }
                }
                1 -> {
                SettingsCard("사진 전환 효과", HelpText.TRANSITION) {
                    TransitionChoiceRow(settings.transitionType) { value -> viewModel.update { it.copy(transitionType = value) } }
                }
                SettingsCard("전환 움직임", HelpText.TRANSITION) {
                    StepperRow(
                        "전환 효과 시간",
                        "${formatSeconds(settings.transitionDurationMs)}초",
                        { viewModel.update { it.copy(transitionDurationMs = (it.transitionDurationMs - 200).coerceAtLeast(200)) } },
                        { viewModel.update { it.copy(transitionDurationMs = (it.transitionDurationMs + 200).coerceAtMost(5_000)) } },
                    )
                    ToggleRow("켄 번즈 움직임", settings.kenBurnsEnabled) { viewModel.update { s -> s.copy(kenBurnsEnabled = it, activePreset = "사용자 설정") } }
                    Text("사진이 표시되는 동안 천천히 확대·이동합니다. 영상에는 적용하지 않습니다.", style = MaterialTheme.typography.bodySmall)
                }
                }
                3 -> {
                SettingsCard("사진의 추억 정보·달력", HelpText.MEMORY) {
                    ToggleRow("사진·영상 촬영 날짜·시간", settings.showPhotoDate) { value -> viewModel.update { it.copy(showPhotoDate = value) } }
                    StepperRow(
                        "촬영 날짜·위치 글자 크기", "${settings.overlayTextSizePercent}%",
                        { viewModel.update { it.copy(overlayTextSizePercent = (it.overlayTextSizePercent - 10).coerceAtLeast(70)) } },
                        { viewModel.update { it.copy(overlayTextSizePercent = (it.overlayTextSizePercent + 10).coerceAtMost(160)) } },
                    )
                    ToggleRow("작은 투명 달력", settings.showCalendar) { value -> viewModel.update { it.copy(showCalendar = value) } }
                    if (settings.showCalendar) StepperRow(
                        "달력 크기", "${settings.calendarScalePercent}%",
                        { viewModel.update { it.copy(calendarScalePercent = (it.calendarScalePercent - 10).coerceAtLeast(50)) } },
                        { viewModel.update { it.copy(calendarScalePercent = (it.calendarScalePercent + 10).coerceAtMost(200)) } },
                    )
                    if (settings.showCalendar) ToggleRow("달력 아래 7일 날씨", settings.showWeather) { value -> viewModel.update { it.copy(showWeather = value) } }
                    if (settings.showCalendar && settings.showWeather) OutlinedTextField(
                        value = settings.weatherCity,
                        onValueChange = { value -> viewModel.update { it.copy(weatherCity = value.take(60)) } },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(if (settings.weatherUseDeviceLocation) "GPS 실패 시 사용할 도시" else "날씨 도시") },
                        placeholder = { Text("예: 서울, 부산, 제주") },
                        singleLine = true,
                    )
                    if (settings.showCalendar && settings.showWeather) ToggleRow("태블릿 현재 위치(GPS) 사용", settings.weatherUseDeviceLocation) { enabled ->
                        if (enabled && !locationGranted) locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                        viewModel.update { it.copy(weatherUseDeviceLocation = enabled) }
                    }
                    if (settings.showCalendar && settings.showWeather) StepperRow(
                        "날씨 크기", "${settings.weatherScalePercent}%",
                        { viewModel.update { it.copy(weatherScalePercent = (it.weatherScalePercent - 10).coerceAtLeast(70)) } },
                        { viewModel.update { it.copy(weatherScalePercent = (it.weatherScalePercent + 10).coerceAtMost(300)) } },
                    )
                    if (settings.showCalendar && settings.showWeather) Text("날씨를 크게 하면 달력 카드의 폭도 함께 넓어집니다. 최대 300%까지 키울 수 있습니다.", style = MaterialTheme.typography.bodySmall)
                    if (settings.showCalendar && settings.showWeather) Text(
                        if (settings.weatherUseDeviceLocation && locationGranted) "태블릿의 현재 위치는 날씨에만 사용하며 사진의 촬영 위치와 섞지 않습니다. 인터넷이 끊기면 마지막 예보를 유지합니다."
                        else if (settings.weatherUseDeviceLocation) "위치 권한이 없거나 GPS 위치를 받지 못하면 입력한 도시의 날씨를 사용합니다."
                        else "입력한 도시의 날씨를 사용합니다. 인터넷이 끊기면 마지막 예보를 유지합니다.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (settings.showCalendar) OutlinedButton(onClick = { viewModel.update { it.copy(calendarOffsetX = 0f, calendarOffsetY = 0f) } }, modifier = Modifier.fillMaxWidth()) { Text("달력 위치 초기화") }
                    ToggleRow("사진 촬영 위치(GPS)", settings.showLocation) { value -> viewModel.update { it.copy(showLocation = value) } }
                    Text("사진은 EXIF, 영상은 영상 파일 또는 미디어 보관함에 실제 촬영일이 있을 때 표시합니다. 위치는 사진 EXIF GPS만 사용하며 태블릿 현재 위치는 사용하지 않습니다.", style = MaterialTheme.typography.bodySmall)
                    Text("선택한 정보는 슬라이드쇼 왼쪽 위에 작고 반투명하게 표시됩니다.", style = MaterialTheme.typography.bodySmall)
                }
                SettingsCard("가족 나이 표시", HelpText.FAMILY) {
                    ToggleRow("몇 년 전 오늘 표시", settings.showYearsAgoToday) { value -> viewModel.update { it.copy(showYearsAgoToday = value) } }
                    Text(
                        if (settings.showYearsAgoToday) "오늘과 같은 월·일에 찍은 사진이면 촬영 날짜 옆에 ‘3년 전 오늘’처럼 표시합니다."
                        else "오늘과 같은 날짜에 찍은 사진을 알려 주는 기능입니다.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (settings.showYearsAgoToday) {
                        ToggleRow("그 사진을 더 자주 보여주기", settings.yearsAgoTodayBoost) { value -> viewModel.update { it.copy(yearsAgoTodayBoost = value) } }
                        Text(
                            if (settings.yearsAgoTodayBoost) "사진 ${com.serotonin.imageslider.core.util.YearsAgoToday.WEAVE_INTERVAL}장마다 오늘 날짜의 사진을 한 장씩 더 끼워 넣습니다. 촬영 날짜를 읽어야 해서 슬라이드쇼 시작 직후 잠시 뒤에 반영됩니다."
                            else "차례가 올 때만 나옵니다.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    ToggleRow("사진에 가족 나이 보이기", settings.showFamilyAges) { value -> viewModel.update { it.copy(showFamilyAges = value) } }
                    Text("사진을 찍은 날을 기준으로 각자 몇 살이었는지 한국 나이로 보여줍니다. 촬영 날짜가 없는 사진에는 나오지 않습니다.", style = MaterialTheme.typography.bodySmall)
                    if (settings.showFamilyAges) {
                        FamilyMemberEditor(settings.familyMembers) { value -> viewModel.update { it.copy(familyMembers = value) } }
                        ToggleRow("생일이면 축하 문구 보이기", settings.showBirthdayGreeting) { value -> viewModel.update { it.copy(showBirthdayGreeting = value) } }
                        Text("오늘이 등록한 가족의 생일이면 사진 위에 축하 문구가 함께 나옵니다.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                }
                5 -> {
                SettingsCard("시스템 설정", HelpText.SYSTEM) {
                    ToggleRow("가로 화면으로 고정", settings.landscapeOrientation) { viewModel.update { s -> s.copy(landscapeOrientation = it) } }
                    Text(
                        if (settings.landscapeOrientation)
                            "태블릿을 돌려도 항상 가로로 보입니다. 벽에 고정해 두고 쓰실 때 좋습니다.\n돌려서 세로로도 보시려면 이 항목을 꺼 주세요."
                        else
                            "태블릿을 돌리면 화면도 따라 돕니다. 태블릿 자체의 «화면 자동 회전»도 함께 켜져 있어야 합니다.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    ToggleRow("사람 감지 화면 보호", settings.personDetectionEnabled) { enabled ->
                        if (enabled && !cameraGranted) cameraPermission.launch(Manifest.permission.CAMERA)
                        viewModel.update { it.copy(personDetectionEnabled = enabled) }
                    }
                    StepperRow(
                        "사람이 없을 때 전환",
                        "${settings.personAbsenceMinutes}분",
                        { viewModel.update { it.copy(personAbsenceMinutes = (it.personAbsenceMinutes - 5).coerceAtLeast(1)) } },
                        { viewModel.update { it.copy(personAbsenceMinutes = (it.personAbsenceMinutes + 5).coerceAtMost(120)) } },
                    )
                    PermissionAction(
                        title = "전면 카메라 권한",
                        granted = cameraGranted,
                        description = "얼굴과 가까이 다가오는 움직임을 태블릿 안에서만 판별합니다. 영상과 얼굴 정보는 저장하거나 전송하지 않습니다.",
                    ) { cameraPermission.launch(Manifest.permission.CAMERA) }
                    Text(
                        if (settings.personDetectionEnabled && cameraGranted) "사람을 마지막으로 본 뒤 ${settings.personAbsenceMinutes}분이 지나면 검은 화면이 나타나고, 다시 감지하면 즉시 밝아집니다. 재생은 계속됩니다."
                        else "카메라 권한을 허용하면 사람 감지 화면 보호가 작동합니다. 권한이 없을 때는 사진을 계속 표시합니다.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text("슬라이드쇼에서는 상태 표시줄과 하단 태블릿 아이콘을 항상 숨겨 사진을 화면 전체에 표시합니다.", style = MaterialTheme.typography.bodySmall)
                    PermissionAction(
                        title = "원격 화면 시작 권한",
                        granted = overlayGranted,
                        description = "휴대폰·PC에서 수동 재생을 시작할 때 Android가 태블릿 화면 실행을 차단하지 않도록 합니다. 화면 위에 내용은 표시하지 않습니다.",
                    ) {
                        if (Build.VERSION.SDK_INT >= 23) runCatching {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                        }
                    }
                    PermissionAction(
                        title = "전체화면 알림",
                        granted = fullScreenGranted,
                        description = "‘원격 화면 시작 권한’이 막혔을 때 잠긴 화면 위로 슬라이드쇼를 띄우는 마지막 수단입니다. Android 14부터 따로 허용해야 합니다.",
                    ) {
                        if (Build.VERSION.SDK_INT >= 34) runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")),
                            )
                        }
                    }
                    PermissionAction(
                        title = "정확한 알람",
                        granted = exactAlarmGranted,
                        description = "사진과 음악을 설정한 시작·종료 시각에 최대한 정확하게 실행합니다.",
                    ) {
                        if (Build.VERSION.SDK_INT >= 31) runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) }
                    }
                    PermissionAction(
                        title = "배터리 최적화 제외",
                        granted = batteryExempt,
                        description = "화면이 꺼져 있어도 태블릿이 앱의 예약 실행을 과도하게 제한하지 않도록 합니다.",
                    ) {
                        val action = if (batteryExempt) Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS else Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                        val intent = if (batteryExempt) Intent(action) else Intent(action, Uri.parse("package:${context.packageName}"))
                        runCatching { context.startActivity(intent) }
                    }
                    Text("기기 정책상 앱을 강제 중지하면 자동 시작이 제한될 수 있습니다.", style = MaterialTheme.typography.bodySmall)
                }
                SettingsCard("태블릿을 재우지 않기", HelpText.SCHEDULE) {
                    ToggleRow("깊은 절전에 들어가지 않기", settings.preventDeepSleep) { value -> viewModel.update { it.copy(preventDeepSleep = value) } }
                    Text(
                        if (settings.preventDeepSleep) "운영 시간이 끝나도 태블릿이 깊이 잠들지 않습니다. 화면은 꺼지고 소리도 나지 않으며, 원격 연결만 대기합니다."
                        else "운영 시간이 끝나면 태블릿이 평소대로 절전에 들어갑니다.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "이 태블릿은 밤사이 스스로 꺼지는 일이 있었습니다. 잠들고 깨어나는 순간에 생기는 문제를 피하려는 설정입니다. " +
                            "화면이 꺼진 상태로만 두므로 전력 소모는 거의 늘지 않습니다.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                SettingsCard("배터리가 부족할 때", HelpText.BATTERY) {
                    ToggleRow("배터리 절약 대기", settings.batterySaverEnabled) { viewModel.update { s -> s.copy(batterySaverEnabled = it) } }
                    Text(
                        "충전기가 빠졌거나 정전이 나서 배터리가 바닥나기 전에, 재생을 멈추고 화면을 끈 채 충전을 기다립니다. 알림으로 충전을 부탁합니다.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (settings.batterySaverEnabled) {
                        StepperRow(
                            "이 잔량에서 멈춤",
                            "${settings.batteryStopPercent}%",
                            { viewModel.update { it.copy(batteryStopPercent = (it.batteryStopPercent - 5).coerceAtLeast(5)) } },
                            { viewModel.update { it.copy(batteryStopPercent = (it.batteryStopPercent + 5).coerceAtMost(90)) } },
                        )
                        StepperRow(
                            "이 잔량에서 다시 시작",
                            "${BatteryGuard.normalizeResume(settings.batteryStopPercent, settings.batteryResumePercent)}%",
                            { viewModel.update { it.copy(batteryResumePercent = (it.batteryResumePercent - 5).coerceAtLeast(10)) } },
                            { viewModel.update { it.copy(batteryResumePercent = (it.batteryResumePercent + 5).coerceAtMost(100)) } },
                        )
                        Text(
                            "다시 시작하는 값은 멈추는 값보다 높아야 합니다. 두 값이 붙어 있으면 그 언저리에서 켜졌다 꺼졌다를 반복하기 때문에, 낮게 지정해도 자동으로 올려 잡습니다.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            if (batteryStatus.resting) "지금 배터리 절약 대기 중입니다 · ${batteryStatus.message}"
                            else "지금은 정상 운영 중입니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (batteryStatus.resting) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                SettingsCard("휴식·종료 시 화면 끄기", HelpText.SCHEDULE) {
                    ToggleRow("화면도 함께 끄기", settings.screenOffOnBreak) { value -> viewModel.update { it.copy(screenOffOnBreak = value) } }
                    Text(
                        if (!settings.screenOffOnBreak) "휴식이 시작되거나 운영 시간이 끝나도 화면은 그대로 둡니다."
                        else if (screenLockGranted) "휴식이 시작되거나 운영 시간이 끝나면 화면이 곧바로 꺼집니다."
                        else "지금은 태블릿의 화면 꺼짐 시간이 지나야 꺼집니다. 곧바로 끄려면 아래 권한을 허용해 주세요.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    PermissionAction(
                        title = "화면 즉시 끄기 권한",
                        granted = screenLockGranted,
                        description = "화면을 끄는 것 외에 다른 일은 하지 않습니다. 초기화나 비밀번호 변경 권한은 요구하지 않습니다.",
                    ) {
                        if (screenLockGranted) {
                            ScreenOff.disable(context)
                            screenLockGranted = ScreenOff.available(context)
                        } else runCatching { context.startActivity(ScreenOff.enableIntent(context)) }
                    }
                }
                }
                2 -> {
                SettingsCard("음악 설정", HelpText.MUSIC) {
                    ToggleRow("음악 기능", settings.musicEnabled) { viewModel.update { s -> s.copy(musicEnabled = it) } }
                    ChoiceRow("재생 방식", settings.musicOrder, PlaybackOrder.entries) { value -> viewModel.update { it.copy(musicOrder = value) } }
                    ChoiceRow("재시작", settings.musicResumeMode, ResumeMode.entries) { value -> viewModel.update { it.copy(musicResumeMode = value) } }
                    ChoiceRow("반복", settings.musicRepeatMode, RepeatMode.entries) { value -> viewModel.update { it.copy(musicRepeatMode = value) } }
                    StepperRow(
                        "앱 음악 음량",
                        "${settings.musicVolumePercent}%",
                        { viewModel.update { it.copy(musicVolumePercent = (it.musicVolumePercent - 5).coerceAtLeast(0)) } },
                        { viewModel.update { it.copy(musicVolumePercent = (it.musicVolumePercent + 5).coerceAtMost(100)) } },
                    )
                    Text("태블릿 미디어 음량 안에서 적용되며, 재생 중에도 즉시 바뀝니다.", style = MaterialTheme.typography.bodySmall)
                    StepperRow(
                        "영상 소리 음량",
                        "${settings.videoVolumePercent}%",
                        { viewModel.update { it.copy(videoVolumePercent = (it.videoVolumePercent - 5).coerceAtLeast(0)) } },
                        { viewModel.update { it.copy(videoVolumePercent = (it.videoVolumePercent + 5).coerceAtMost(100)) } },
                    )
                    StepperRow(
                        "페이드 인 시간",
                        "${formatSeconds(settings.fadeInDurationMs)}초",
                        { viewModel.update { it.copy(fadeInDurationMs = (it.fadeInDurationMs - 500).coerceAtLeast(0)) } },
                        { viewModel.update { it.copy(fadeInDurationMs = (it.fadeInDurationMs + 500).coerceAtMost(10_000)) } },
                    )
                    StepperRow(
                        "페이드 아웃 시간",
                        "${formatSeconds(settings.fadeOutDurationMs)}초",
                        { viewModel.update { it.copy(fadeOutDurationMs = (it.fadeOutDurationMs - 500).coerceAtLeast(0)) } },
                        { viewModel.update { it.copy(fadeOutDurationMs = (it.fadeOutDurationMs + 500).coerceAtMost(10_000)) } },
                    )
                    ToggleRow("현재 재생곡 표시", settings.showNowPlaying) { viewModel.update { s -> s.copy(showNowPlaying = it) } }
                    Text("슬라이드쇼 아래쪽에 반투명 미니 라디오를 표시합니다. 제목이 길면 흘러가며 끝까지 보여 줍니다.", style = MaterialTheme.typography.bodySmall)
                }
                SettingsCard("시간대별 음악 크기", HelpText.VOLUME_SCHEDULE) {
                    VolumeScheduleEditor(settings.musicVolumeSchedule, settings.musicVolumePercent) { value ->
                        viewModel.update { it.copy(musicVolumeSchedule = value) }
                    }
                }
                }
                6 -> {
                SettingsCard("상태 진단", HelpText.DIAGNOSTICS) {
                    DiagnosticLine("앱 버전", runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "-")
                    DiagnosticLine("미디어", "사진·영상 ${photoCount}개 · 음악 ${musicCount}개")
                    DiagnosticLine("다음 예약", nextScheduleSummary(settings))
                    DiagnosticLine("최근 부팅 복구", BootDiagnostics.latest(context).takeLast(90))
                    DiagnosticLine("정확한 알람", if (exactAlarmGranted) "정상" else "설정 필요")
                    DiagnosticLine("원격 화면 시작", if (overlayGranted) "정상" else "설정 필요")
                    DiagnosticLine("배터리 제한", if (batteryExempt) "제외됨" else "제외 필요")
                    val free = StatFs(context.filesDir.absolutePath).availableBytes / (1024L * 1024 * 1024)
                    DiagnosticLine("남은 저장 공간", "약 ${free}GB")
                    DiagnosticLine("무선 연결", if (uploadState.running) uploadState.shortUrl else "서버 중지")
                    DiagnosticLine("최근 영상 오류", videoIssue?.let { "${it.fileName} · ${it.error}" } ?: "없음")
                    Text("문제가 생기면 이 화면에서 예약·권한·저장 공간과 서버 상태를 한 번에 확인할 수 있습니다.", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    OutlinedTextField(
                        value = settings.errorReportEmail,
                        onValueChange = { value -> viewModel.update { it.copy(errorReportEmail = value.take(160)) } },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("오류 보고 받을 이메일") },
                        placeholder = { Text("name@example.com") },
                        singleLine = true,
                    )
                    Text(if (hasErrorLogs) "저장된 오류 로그가 있습니다." else "현재 저장된 오류는 없습니다. 그래도 기기 상태 보고서를 보낼 수 있습니다.", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = {
                        scope.launch {
                            runCatching { ErrorLogStore.shareByEmail(context, settings.errorReportEmail) }
                                .onFailure { Toast.makeText(context, "이메일 앱을 열지 못했습니다.", Toast.LENGTH_LONG).show() }
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("오류 로그 이메일 보내기") }
                    if (hasErrorLogs) OutlinedButton(onClick = ErrorLogStore::clear, modifier = Modifier.fillMaxWidth()) { Text("저장된 오류 로그 지우기") }
                }
                SettingsCard("설정 백업·복구", HelpText.BACKUP) {
                    Text("운영 시간, 전환 효과, 음량, 화면 표시, 즐겨찾기와 숨김 목록을 하나의 파일로 보관합니다.", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { exportBackup.launch("serotonin-settings-${java.time.LocalDate.now()}.json") }, modifier = Modifier.fillMaxWidth()) { Text("설정 백업 파일 저장") }
                    OutlinedButton(onClick = { importBackup.launch(arrayOf("application/json", "text/plain")) }, modifier = Modifier.fillMaxWidth()) { Text("백업 파일에서 복원") }
                    Text("Android 보안상 사진·음악 폴더 권한은 새 기기에서 다시 선택해야 합니다.", style = MaterialTheme.typography.bodySmall)
                    backupMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
                }
                SettingsCard("휴지통", HelpText.TRASH) {
                    Text(
                        "슬라이드쇼에서 지운 사진·영상·음악이 여기에 담깁니다. ${settings.trashRetentionDays}일이 지나면 저절로 완전히 지워집니다.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    StepperRow(
                        "보관 기간",
                        "${settings.trashRetentionDays}일",
                        { viewModel.update { it.copy(trashRetentionDays = (it.trashRetentionDays - 5).coerceAtLeast(1)) } },
                        { viewModel.update { it.copy(trashRetentionDays = (it.trashRetentionDays + 5).coerceAtMost(365)) } },
                    )
                    HorizontalDivider()
                    if (trashItems.isEmpty()) {
                        Text("휴지통이 비어 있습니다.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(
                            "${trashItems.size}개 · 약 ${(trashItems.sumOf { it.size } / (1024L * 1024)).coerceAtLeast(1)}MB 차지",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        trashItems.forEach { item ->
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${if (item.type == MediaType.MUSIC) "음악" else if (item.isVideo) "영상" else "사진"} · ${item.deletedAtText} 삭제",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val result = withContext(Dispatchers.IO) { MediaTrash.restore(context, item.id) }
                                                trashItems = withContext(Dispatchers.IO) { MediaTrash.list(context) }
                                                WirelessPhotoUploadServer.notifyMediaChanged()
                                                Toast.makeText(
                                                    context,
                                                    result.fold({ "${item.name} 을(를) 되돌렸습니다. Serotonin Image Slider 폴더에 있습니다." }, { it.message ?: "되돌리지 못했습니다." }),
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) { Text("되돌리기") }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                withContext(Dispatchers.IO) { MediaTrash.deleteForever(context, item.id) }
                                                trashItems = withContext(Dispatchers.IO) { MediaTrash.list(context) }
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) { Text("완전 삭제") }
                                }
                            }
                            HorizontalDivider()
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { MediaTrash.emptyAll(context) }
                                    trashItems = emptyList()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("휴지통 비우기") }
                    }
                    Text(
                        "되돌린 파일은 원래 폴더가 아니라 DCIM(음악은 Music)의 Serotonin Image Slider 폴더로 돌아옵니다. 원래 폴더는 권한이 풀려 있을 수 있어 확실하지 않기 때문입니다.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                }
                4 -> {
                SettingsCard("사진·영상 운영 시간", HelpText.SCHEDULE) {
                    TimeRange("사진·영상 운영 시간", settings.photoStartTime, settings.photoEndTime,
                        onStart = { value -> viewModel.update { it.copy(photoStartTime = value) } },
                        onEnd = { value -> viewModel.update { it.copy(photoEndTime = value) } })
                    WeeklyBreakEditor("사진·영상 요일별 휴식", settings.photoBreakSchedule) { value -> viewModel.update { it.copy(photoBreakSchedule = value) } }
                }
                SettingsCard("음악 운영 시간", HelpText.SCHEDULE) {
                    val sameAsPhoto = settings.musicStartTime == settings.photoStartTime &&
                        settings.musicEndTime == settings.photoEndTime &&
                        settings.musicBreakSchedule == settings.photoBreakSchedule
                    OutlinedButton(
                        onClick = {
                            viewModel.update {
                                it.copy(
                                    musicStartTime = it.photoStartTime,
                                    musicEndTime = it.photoEndTime,
                                    musicBreakSchedule = it.photoBreakSchedule,
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !sameAsPhoto,
                    ) { Text(if (sameAsPhoto) "사진·영상과 같습니다" else "사진·영상 운영 시간과 똑같이 맞추기") }
                    Text(
                        if (sameAsPhoto) "음악이 사진·영상과 같은 시간표로 운영됩니다."
                        else "누르면 위 사진·영상의 시작·종료 시각과 요일별 휴식을 그대로 가져옵니다. 지금 음악에 설정된 값은 덮어씁니다.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TimeRange("음악 운영 시간", settings.musicStartTime, settings.musicEndTime,
                        onStart = { value -> viewModel.update { it.copy(musicStartTime = value) } },
                        onEnd = { value -> viewModel.update { it.copy(musicEndTime = value) } })
                    WeeklyBreakEditor("음악 요일별 휴식", settings.musicBreakSchedule) { value -> viewModel.update { it.copy(musicBreakSchedule = value) } }
                }
                SettingsCard("재부팅 후 자동 시작", HelpText.SCHEDULE) {
                    ToggleRow("부팅 후 자동 시작", settings.autoStartOnBoot) { viewModel.update { s -> s.copy(autoStartOnBoot = it) } }
                    Text(
                        if (settings.autoStartOnBoot) "태블릿이 재부팅되면 현재 운영 시간과 요일별 휴식을 확인한 뒤 10초 후 사진·영상과 음악을 각각 자동 복구합니다."
                        else "재부팅 후 예약은 유지하지만 슬라이드쇼와 음악을 자동으로 복구하지 않습니다.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    DiagnosticLine("다음 예약", nextScheduleSummary(settings))
                }
                }
              }
            }
        }
    }
}

@Composable
private fun DiagnosticLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

private fun nextScheduleSummary(settings: AppSettings): String {
    val now = LocalDateTime.now()
    val entries = buildList {
        if (settings.photoEnabled) { add("사진 시작" to settings.photoStartTime); add("사진 종료" to settings.photoEndTime) }
        if (settings.musicEnabled) { add("음악 시작" to settings.musicStartTime); add("음악 종료" to settings.musicEndTime) }
    }
    return entries.mapNotNull { (label, text) ->
        runCatching { LocalTime.parse(text) }.getOrNull()?.let { time ->
            var date = now.toLocalDate().atTime(time); if (!date.isAfter(now)) date = date.plusDays(1); Triple(label, date, text)
        }
    }.minByOrNull { it.second }?.let { "${it.first} ${it.second.format(DateTimeFormatter.ofPattern("M/d HH:mm"))}" } ?: "예약 없음"
}

@Composable
private fun PermissionAction(title: String, granted: Boolean, description: String, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text("$title · ${if (granted) "설정됨" else "설정 필요"}")
        }
        Text(description, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun VideoAudioChoiceRow(videoSoundEnabled: Boolean, onChange: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("영상 재생 소리", style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = videoSoundEnabled,
                onClick = { onChange(true) },
                label = { Text("영상 소리 · 음악 잠시 정지") },
            )
            FilterChip(
                selected = !videoSoundEnabled,
                onClick = { onChange(false) },
                label = { Text("영상 무음 · 배경음악 유지") },
            )
        }
    }
}

@Composable
private fun TransitionChoiceRow(value: String, onChange: (String) -> Unit) {
    val normalizedValue = if (value == "ZOOM") "ZOOM_IN" else value
    val selected = photoTransitionOptions.firstOrNull { it.key == normalizedValue } ?: photoTransitionOptions.first()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("사진 전환 효과", style = MaterialTheme.typography.titleMedium)
        TransitionPreview(normalizedValue)
        Text(selected.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // 칸을 균등하게 나눠 왼쪽으로 쏠리지 않게 한다. 마지막 줄은 빈 칸으로 채운다.
        val perRow = 3
        photoTransitionOptions.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { option ->
                    FilterChip(
                        selected = normalizedValue == option.key,
                        onClick = { onChange(option.key) },
                        label = { Text(option.label, maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Text("미리보기는 자동 반복됩니다. 아래에서 실제 전환 시간도 조절할 수 있습니다.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TransitionPreview(type: String) {
    var scene by remember(type) { mutableStateOf(0) }
    LaunchedEffect(type) {
        while (true) {
            delay(1_650)
            scene = 1 - scene
        }
    }
    Box(
        Modifier.fillMaxWidth().height(132.dp).clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .72f)),
    ) {
        AnimatedContent(
            targetState = scene,
            transitionSpec = { photoContentTransform(type, 850) },
            label = "transition-preview",
        ) { page ->
            val colors = if (page == 0) {
                listOf(Color(0xFF315C3B), Color(0xFF8EB89A), Color(0xFFE5C89C))
            } else {
                listOf(Color(0xFF705572), Color(0xFFD89992), Color(0xFFF4D7A4))
            }
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(colors))) {
                Box(
                    Modifier.size(if (page == 0) 78.dp else 64.dp).align(if (page == 0) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 18.dp).clip(CircleShape).background(Color.White.copy(alpha = .52f)),
                )
                Text(
                    if (page == 0) "SEROTONIN" else "SLIDESHOW",
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text("효과 미리보기", Modifier.align(Alignment.BottomEnd).padding(12.dp), color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.labelMedium)
            }
        }
        // 조각 연출은 AnimatedContent 로 표현되지 않으므로 미리보기에서도 따로 그린다.
        revealStyleOf(type)?.let { style ->
            val reveal = remember(type, scene) { Animatable(0f) }
            LaunchedEffect(type, scene) {
                reveal.snapTo(0f)
                reveal.animateTo(1f, tween(850, easing = LinearEasing))
            }
            PhotoRevealOverlay(style, reveal.value, scene)
        }
    }
}

@Composable
private fun SettingsCard(title: String, help: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.62f))
            .border(1.dp, Color.White.copy(alpha = 0.74f), MaterialTheme.shapes.extraLarge)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f, fill = false))
            if (help != null) HelpBadge(title, help)
        }
        HorizontalDivider()
        content()
    }
}

/** 가족 구성원 목록을 추가·삭제한다. 저장 형식은 FamilyAges 가 담당한다. */
@Composable
private fun FamilyMemberEditor(encoded: String, onChange: (String) -> Unit) {
    val members = remember(encoded) { FamilyAges.decode(encoded) }
    var showAdd by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var birth by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (members.isEmpty()) {
            Text("아직 등록한 가족이 없습니다. 아래 추가 버튼을 눌러 주세요.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("사진 위에는 아래 순서 그대로 표시됩니다. 화살표로 순서를 바꿀 수 있습니다.", style = MaterialTheme.typography.bodySmall)
            Text("‘생일 미리 알림’을 켜 두면 생일 ${FamilyAges.BIRTHDAY_NOTICE_DAYS}일 전부터 당일까지 사진 위에 안내가 나오고, 생일이 지나면 사라집니다.", style = MaterialTheme.typography.bodySmall)
            Text("‘생일 전에만 보이기’를 켜면 평소에는 나오지 않다가 생일 ${FamilyAges.BIRTHDAY_NOTICE_DAYS}일 전부터만 나옵니다. 이때는 촬영일 나이가 아니라 생일 날짜와 그 해 나이를 보여 주어 선물이나 잔치를 미리 준비하실 수 있습니다.", style = MaterialTheme.typography.bodySmall)
            members.forEachIndexed { index, member ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}", Modifier.width(28.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(member.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${member.birthDate.year}년 ${member.birthDate.monthValue}월 ${member.birthDate.dayOfMonth}일생" +
                                "${if (member.lunarBirthday) " (음력)" else ""} · 올해 ${FamilyAges.koreanAgeAt(member, java.time.LocalDate.now()) ?: 0}살",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = member.birthdayAlert,
                                onCheckedChange = { on ->
                                    onChange(FamilyAges.encode(members.toMutableList().also { it[index] = member.copy(birthdayAlert = on) }))
                                },
                            )
                            Text("생일 미리 알림", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.width(12.dp))
                            Checkbox(
                                checked = member.lunarBirthday,
                                onCheckedChange = { on ->
                                    onChange(FamilyAges.encode(members.toMutableList().also { it[index] = member.copy(lunarBirthday = on) }))
                                },
                            )
                            Text("음력 생일", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = member.beforeBirthdayOnly,
                                onCheckedChange = { on ->
                                    onChange(FamilyAges.encode(members.toMutableList().also { it[index] = member.copy(beforeBirthdayOnly = on) }))
                                },
                            )
                            Text("생일 전에만 보이기", style = MaterialTheme.typography.bodySmall)
                        }
                        if (member.beforeBirthdayOnly) {
                            Text(
                                "평소에는 사진 위에 나오지 않다가 생일 ${FamilyAges.BIRTHDAY_NOTICE_DAYS}일 전부터 생일 날짜와 그 해 나이가 나옵니다.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        // 음력이면 올해 양력으로 며칠인지 바로 알려 준다.
                        if (member.lunarBirthday) {
                            val thisYear = java.time.LocalDate.now().year
                            val solar = FamilyAges.birthdayInYear(member, thisYear)
                            Text(
                                when {
                                    !KoreanLunar.available -> "이 태블릿에서는 음력 변환을 지원하지 않습니다."
                                    solar != null -> "올해 양력으로는 ${solar.monthValue}월 ${solar.dayOfMonth}일입니다."
                                    else -> "올해는 해당하는 음력 날짜가 없습니다. (음력 30일이 없는 달)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    IconButton(
                        onClick = { onChange(FamilyAges.encode(members.moved(index, index - 1))) },
                        enabled = index > 0,
                    ) { Icon(Icons.Default.KeyboardArrowUp, "위로 옮기기") }
                    IconButton(
                        onClick = { onChange(FamilyAges.encode(members.moved(index, index + 1))) },
                        enabled = index < members.lastIndex,
                    ) { Icon(Icons.Default.KeyboardArrowDown, "아래로 옮기기") }
                    TextButton(onClick = { onChange(FamilyAges.encode(members - member)) }) { Text("삭제") }
                }
            }
        }
        OutlinedButton(
            onClick = { name = ""; birth = ""; error = null; showAdd = true },
            modifier = Modifier.fillMaxWidth(),
            enabled = members.size < FamilyAges.MAX_MEMBERS,
        ) { Text(if (members.size < FamilyAges.MAX_MEMBERS) "가족 추가" else "최대 ${FamilyAges.MAX_MEMBERS}명까지 등록됩니다") }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("가족 추가") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = FamilyAges.sanitizeName(it) },
                        label = { Text("이름") },
                        placeholder = { Text("예: 할머니, 손자") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = birth,
                        onValueChange = { birth = it.filter(Char::isDigit).take(8) },
                        label = { Text("생년월일 8자리") },
                        placeholder = { Text("예: 19450320") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsed = parseBirthDate(birth)
                    when {
                        name.isBlank() -> error = "이름을 입력해 주세요."
                        parsed == null -> error = "생년월일을 19450320처럼 8자리로 입력해 주세요."
                        else -> {
                            onChange(FamilyAges.encode(members + FamilyMember(name, parsed)))
                            showAdd = false
                        }
                    }
                }) { Text("추가") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("취소") } },
        )
    }
}

/** [from] 위치의 항목을 [to] 위치로 옮긴 새 목록. 범위를 벗어나면 그대로 둔다. */
private fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/** `19450320` 형태의 8자리 숫자를 날짜로 바꾼다. 잘못된 값이면 null 이다. */
private fun parseBirthDate(digits: String): java.time.LocalDate? {
    if (digits.length != 8) return null
    return runCatching {
        java.time.LocalDate.of(digits.substring(0, 4).toInt(), digits.substring(4, 6).toInt(), digits.substring(6, 8).toInt())
    }.getOrNull()?.takeIf { !it.isAfter(java.time.LocalDate.now()) }
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, onChange)
    }
}

@Composable
private fun TimeRange(label: String, start: String, end: String, onStart: (String) -> Unit, onEnd: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        WheelTimePicker("시작", start, onStart)
        WheelTimePicker("종료", end, onEnd)
        Text("숫자를 위아래로 굴려서 맞춥니다.", style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * 시간대별 음악 크기 편집기.
 *
 * 요일별 휴식 편집기와 같은 모양으로 만들었다. 낮에는 크게 밤에는 작게 두려는 것이라
 * 「저녁에 조용히」 같은 버튼 하나로 흔한 경우를 바로 넣을 수 있게 했다.
 */
@Composable
private fun VolumeScheduleEditor(value: String, fallbackPercent: Int, onChange: (String) -> Unit) {
    val entries = VolumeSchedule.parse(value)
    val active = VolumeSchedule.activeEntry(value, LocalTime.now())
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "시간대를 정해 두면 그 시간에는 음악 크기가 저절로 바뀝니다. 어디에도 걸리지 않는 시간에는 평소 음량(${fallbackPercent}%)을 씁니다.",
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            active?.let { "지금은 ${it.start}~${it.end} 구간이라 ${it.percent}% 로 나옵니다." } ?: "지금은 걸리는 구간이 없어 평소 음량 ${fallbackPercent}% 로 나옵니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        entries.forEachIndexed { index, entry ->
            HorizontalDivider()
            TimeRange(
                "${index + 1}번 구간",
                entry.start.toString(),
                entry.end.toString(),
                onStart = { text ->
                    onChange(VolumeSchedule.encode(entries.toMutableList().also { it[index] = entry.copy(start = LocalTime.parse(text)) }))
                },
                onEnd = { text ->
                    onChange(VolumeSchedule.encode(entries.toMutableList().also { it[index] = entry.copy(end = LocalTime.parse(text)) }))
                },
            )
            StepperRow(
                "이 시간의 음량",
                "${entry.percent}%",
                { onChange(VolumeSchedule.encode(entries.toMutableList().also { it[index] = entry.copy(percent = (entry.percent - 5).coerceAtLeast(0)) })) },
                { onChange(VolumeSchedule.encode(entries.toMutableList().also { it[index] = entry.copy(percent = (entry.percent + 5).coerceAtMost(100)) })) },
            )
            OutlinedButton(
                onClick = { onChange(VolumeSchedule.encode(entries.filterIndexed { i, _ -> i != index })) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("${index + 1}번 구간 지우기") }
        }
        if (entries.size < VolumeSchedule.MAX_ENTRIES) {
            HorizontalDivider()
            Button(
                onClick = {
                    onChange(VolumeSchedule.encode(entries + VolumeSchedule.Entry(LocalTime.of(22, 0), LocalTime.of(7, 0), 25)))
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("시간대 추가") }
        }
        if (entries.isNotEmpty()) {
            Text("구간이 겹치면 위에 있는 것이 이깁니다. 밤을 가로지르는 시간(22:00~07:00)도 됩니다.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun WeeklyBreakEditor(label: String, value: String, onChange: (String) -> Unit) {
    val breaks = WeeklyBreakSchedule.parse(value)
    val days = listOf(1 to "월", 2 to "화", 3 to "수", 4 to "목", 5 to "금", 6 to "토", 7 to "일")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Text("선택한 요일의 휴식 시간에는 예약 재생을 멈추고, 끝나면 자동으로 다시 시작합니다. 수동 재생 중에는 적용하지 않습니다.", style = MaterialTheme.typography.bodySmall)
        days.forEach { (day, name) ->
            val daily = breaks[day]
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${name}요일", Modifier.weight(1f))
                Checkbox(
                    checked = daily != null,
                    onCheckedChange = { enabled ->
                        val updated = breaks.toMutableMap()
                        if (enabled) updated[day] = DailyBreak(LocalTime.of(8, 0), LocalTime.of(16, 0)) else updated.remove(day)
                        onChange(WeeklyBreakSchedule.encode(updated))
                    },
                )
            }
            if (daily != null) TimeRange(
                "${name}요일 휴식",
                daily.start.toString(),
                daily.end.toString(),
                onStart = { text ->
                    val updated = breaks.toMutableMap(); updated[day] = daily.copy(start = LocalTime.parse(text)); onChange(WeeklyBreakSchedule.encode(updated))
                },
                onEnd = { text ->
                    val updated = breaks.toMutableMap(); updated[day] = daily.copy(end = LocalTime.parse(text)); onChange(WeeklyBreakSchedule.encode(updated))
                },
            )
        }
    }
}

@Composable
private fun <T : Enum<T>> ChoiceRow(label: String, value: T, choices: List<T>, onChange: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { choice ->
                FilterChip(selected = value == choice, onClick = { onChange(choice) }, label = { Text(enumLabel(choice)) })
            }
        }
    }
}

@Composable
private fun StepperRow(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        FilledTonalButton(onMinus) { Text("−") }
        Text(value, Modifier.padding(horizontal = 12.dp))
        FilledTonalButton(onPlus) { Text("+") }
    }
}

private fun adjustTime(time: String, deltaMinutes: Int): String {
    val parts = time.split(':')
    val current = (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (parts.getOrNull(1)?.toIntOrNull() ?: 0)
    val adjusted = (current + deltaMinutes).mod(24 * 60)
    return "%02d:%02d".format(adjusted / 60, adjusted % 60)
}

private fun parseTimeInput(text: String): String? {
    val trimmed = text.trim()
    val parts = when {
        ':' in trimmed -> trimmed.split(':', limit = 2).takeIf {
            it.size == 2 && it[0].length in 1..2 && it[1].length == 2
        } ?: return null
        trimmed.length == 4 && trimmed.all(Char::isDigit) -> listOf(trimmed.take(2), trimmed.takeLast(2))
        else -> return null
    }
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return "%02d:%02d".format(hour, minute)
}

private fun formatSeconds(milliseconds: Long): String = if (milliseconds % 1_000 == 0L) {
    (milliseconds / 1_000).toString()
} else {
    "%.1f".format(milliseconds / 1_000.0)
}

private fun enumLabel(value: Enum<*>) = when (value) {
    PlaybackOrder.SEQUENTIAL -> "순차"
    PlaybackOrder.SHUFFLE -> "무작위"
    ResumeMode.RESUME -> "이어서"
    ResumeMode.START_OVER -> "처음부터"
    RepeatMode.ALL -> "전체 반복"
    RepeatMode.ONE -> "한 곡 반복"
    RepeatMode.NONE -> "반복 안 함"
    PhotoDisplayMode.FIT_BLUR -> "전체·흐림 배경"
    PhotoDisplayMode.FIT_BLACK -> "전체·검은 배경"
    PhotoDisplayMode.FILL_CROP -> "화면 채우기"
    else -> value.name
}
