package com.serotonin.imageslider.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.serotonin.imageslider.R
import com.serotonin.imageslider.service.MusicPlaybackService
import com.serotonin.imageslider.upload.WirelessPhotoUploadServer
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import android.widget.Toast
import com.serotonin.imageslider.share.shareInstalledApp
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import com.serotonin.imageslider.control.AppOperations
import com.serotonin.imageslider.control.PlaybackMode
import com.serotonin.imageslider.control.PlaybackModeActions
import com.serotonin.imageslider.control.PlaybackModeController
import com.serotonin.imageslider.control.PlaybackModeCopy
import com.serotonin.imageslider.core.util.ScheduleEvaluator
import com.serotonin.imageslider.core.util.WeeklyBreakSchedule
import java.time.LocalTime

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onPhotoFolders: () -> Unit,
    onMusicFolders: () -> Unit,
    onSettings: () -> Unit,
    onAbout: () -> Unit,
    onManual: () -> Unit,
    onSlideshow: () -> Unit,
    onPermissionSetup: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val uploadState by WirelessPhotoUploadServer.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // 설정 화면에서 권한을 켜고 돌아오면 바로 반영되도록 화면이 살아날 때마다 다시 본다.
    val homeLifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var missingPermissions by remember {
        mutableStateOf(com.serotonin.imageslider.core.util.RequiredPermissions.missing(context))
    }
    val batteryStatus by com.serotonin.imageslider.control.BatteryRest.status.collectAsStateWithLifecycle()
    DisposableEffect(homeLifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                missingPermissions = com.serotonin.imageslider.core.util.RequiredPermissions.missing(context)
            }
        }
        homeLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { homeLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val scope = rememberCoroutineScope()
    var showStopConfirm by remember { mutableStateOf(false) }
    val playbackMode by PlaybackModeController.mode.collectAsStateWithLifecycle()
    // 사용자가 누른 모드 전환. 안내를 확인해야 실제로 적용된다.
    var pendingMode by remember { mutableStateOf<PlaybackMode?>(null) }
    LaunchedEffect(Unit) { PlaybackModeController.sync(context) }
    var showShareOptions by remember { mutableStateOf(false) }
    var preparingShare by remember { mutableStateOf(false) }
    val uploadFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) WirelessPhotoUploadServer.selectFolder(context, uri)
    }
    AppPage(stringResource(R.string.app_name)) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            WatercolorBackground()
            Row(
                modifier = Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                StatusCard(Icons.Default.PhotoLibrary, "사진·영상", state.settings.operationsEnabled && state.settings.photoEnabled, state.settings.photoStartTime, state.settings.photoEndTime, state.photoFolderCount, state.photoCount, state.isLoading, state.countsAreStale, HelpText.PHOTO_STATUS)
                StatusCard(Icons.Default.LibraryMusic, "음악", state.settings.operationsEnabled && state.settings.musicEnabled, state.settings.musicStartTime, state.settings.musicEndTime, state.musicFolderCount, state.musicCount, state.isLoading, state.countsAreStale, HelpText.MUSIC_STATUS)
                if (state.inaccessibleCount > 0) {
                    AssistChip(onClick = {}, label = { Text("접근이 필요한 폴더 ${state.inaccessibleCount}개") })
                }
                WirelessUploadCard(
                    running = uploadState.running,
                    starting = uploadState.starting,
                    url = uploadState.url,
                    shortUrl = uploadState.shortUrl,
                    accessCode = uploadState.accessCode,
                    targetFolder = uploadState.targetFolder,
                    uploadedCount = uploadState.uploadedCount,
                    message = uploadState.message,
                    onChooseFolder = { uploadFolderLauncher.launch(null) },
                    onUseDcim = { WirelessPhotoUploadServer.useDefaultDcim(context) },
                    onToggle = {
                        if (uploadState.running || uploadState.starting) WirelessPhotoUploadServer.stop()
                        else if (state.settings.operationsEnabled) WirelessPhotoUploadServer.start(context)
                        else Toast.makeText(context, "먼저 모든 기능을 다시 시작해 주세요.", Toast.LENGTH_LONG).show()
                    },
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // 배터리가 바닥나 쉬는 중이면 알림만으로는 놓치기 쉽다. 홈에도 크게 띄운다.
                if (batteryStatus.resting) {
                    BatteryRestCard(batteryStatus.message)
                }
                // 권한이 빠지면 "가끔 안 켜진다"로만 나타나 원인을 못 찾는다. 홈에서 먼저 알린다.
                if (missingPermissions.isNotEmpty()) {
                    PermissionWarningCard(missingPermissions.map { it.title }, onPermissionSetup)
                }
                LargeActionButton(stringResource(R.string.photo_folders), onPhotoFolders, Modifier.fillMaxWidth(), prominent = false, icon = Icons.Default.PhotoLibrary)
                LargeActionButton(stringResource(R.string.music_folders), onMusicFolders, Modifier.fillMaxWidth(), prominent = false, icon = Icons.Default.LibraryMusic)
                LargeActionButton(stringResource(R.string.settings), onSettings, Modifier.fillMaxWidth(), prominent = false, icon = Icons.Default.Settings)
                LargeActionButton(stringResource(R.string.manual), onManual, Modifier.fillMaxWidth(), prominent = false, icon = Icons.AutoMirrored.Filled.MenuBook)
                LargeActionButton(stringResource(R.string.about), onAbout, Modifier.fillMaxWidth(), prominent = false, icon = Icons.Default.Info)
                LargeActionButton(if (preparingShare) "공유 파일 준비 중…" else "앱 공유 · 음악 포함 선택", { showShareOptions = true }, Modifier.fillMaxWidth(), enabled = !preparingShare, prominent = false, icon = Icons.Default.Share)
                LargeActionButton(
                    if (state.settings.operationsEnabled) "모든 기능 종료" else "모든 기능 다시 시작",
                    {
                        if (state.settings.operationsEnabled) showStopConfirm = true
                        else AppOperations.setEnabledAsync(context, true)
                    },
                    Modifier.fillMaxWidth(),
                    prominent = false,
                    icon = if (state.settings.operationsEnabled) Icons.Default.PowerSettingsNew else Icons.Default.RestartAlt,
                )
                LargeActionButton(
                    stringResource(R.string.start_slideshow),
                    {
                        val withinHours = !state.settings.photoEnabled ||
                            ScheduleEvaluator.isActive(LocalTime.now(), state.settings.photoStartTime, state.settings.photoEndTime) != false
                        val resting = WeeklyBreakSchedule.isOnBreak(java.time.ZonedDateTime.now(), state.settings.photoBreakSchedule)
                        if (withinHours && !resting) onSlideshow()
                        else Toast.makeText(
                            context,
                            if (resting) "현재는 설정한 요일별 휴식 시간입니다." else "현재는 슬라이드쇼 운영 시간이 아닙니다. (${state.settings.photoStartTime}~${state.settings.photoEndTime})",
                            Toast.LENGTH_LONG,
                        ).show()
                    },
                    Modifier.fillMaxWidth(),
                    enabled = state.settings.operationsEnabled && !state.isLoading && state.photoCount > 0,
                    icon = Icons.Default.Slideshow,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LargeActionButton("음악 시작", { MusicPlaybackService.send(context, MusicPlaybackService.ACTION_PLAY) }, Modifier.weight(1f), enabled = state.settings.operationsEnabled && state.musicCount > 0, prominent = false, icon = Icons.Default.PlayArrow)
                    LargeActionButton("음악 정지", { MusicPlaybackService.send(context, MusicPlaybackService.ACTION_STOP) }, Modifier.weight(1f), enabled = state.settings.operationsEnabled, prominent = false, icon = Icons.Default.PauseCircle)
                }
                PlaybackModeCard(
                    mode = playbackMode,
                    enabled = state.settings.operationsEnabled,
                    onRequest = { pendingMode = it },
                )
                if (state.photoCount == 0) Text("사진 폴더를 등록하고 새로고침하면 시작할 수 있습니다.", style = MaterialTheme.typography.bodyMedium)
            }
        }
            pendingMode?.let { target ->
                val (title, message) = when (target) {
                    PlaybackMode.FORCE_RUNNING -> PlaybackModeCopy.MANUAL_RUN_TITLE to PlaybackModeCopy.MANUAL_RUN_MESSAGE
                    PlaybackMode.FORCE_STOPPED -> PlaybackModeCopy.MANUAL_STOP_TITLE to PlaybackModeCopy.MANUAL_STOP_MESSAGE
                    PlaybackMode.RULES -> PlaybackModeCopy.AUTO_TITLE to PlaybackModeCopy.AUTO_MESSAGE
                }
                AlertDialog(
                    onDismissRequest = { pendingMode = null },
                    title = { Text(title) },
                    text = { Text(message, style = MaterialTheme.typography.bodyLarge) },
                    confirmButton = {
                        TextButton(onClick = {
                            when (target) {
                                PlaybackMode.FORCE_RUNNING -> PlaybackModeActions.forceRun(context)
                                PlaybackMode.FORCE_STOPPED -> PlaybackModeActions.forceStop(context)
                                PlaybackMode.RULES -> scope.launch { PlaybackModeActions.followSchedule(context) }
                            }
                            pendingMode = null
                        }) { Text("전환") }
                    },
                    dismissButton = { TextButton(onClick = { pendingMode = null }) { Text("취소") } },
                )
            }
            if (showStopConfirm) {
                AlertDialog(
                    onDismissRequest = { showStopConfirm = false },
                    title = { Text("모든 기능을 종료할까요?") },
                    text = { Text("슬라이드쇼, 음악, 예약 실행과 업로드가 중지됩니다. 휴대폰에서 다시 시작할 수 있도록 보안 원격 연결만 대기 상태로 유지됩니다.") },
                    confirmButton = {
                        Button(onClick = {
                            showStopConfirm = false
                            AppOperations.setEnabledAsync(context, false)
                        }) { Text("모두 종료") }
                    },
                    dismissButton = { TextButton(onClick = { showStopConfirm = false }) { Text("취소") } },
                )
            }
            if (showShareOptions) {
                AlertDialog(
                    onDismissRequest = { showShareOptions = false },
                    title = { Text("어떻게 공유할까요?") },
                    text = { Text("음악 포함 묶음은 APK와 현재 등록된 음악을 ZIP으로 만듭니다. 음악이 많으면 파일이 크고 이메일 첨부 한도를 넘을 수 있습니다.") },
                    confirmButton = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                showShareOptions = false; preparingShare = true
                                scope.launch { runCatching { shareInstalledApp(context) }.onFailure { Toast.makeText(context, "앱 공유 파일을 준비하지 못했습니다.", Toast.LENGTH_LONG).show() }; preparingShare = false }
                            }, modifier = Modifier.fillMaxWidth()) { Text("앱만 공유") }
                            Button(onClick = {
                                showShareOptions = false; preparingShare = true
                                scope.launch { runCatching { shareInstalledApp(context, viewModel.musicItems()) }.onFailure { Toast.makeText(context, "음악 포함 파일을 준비하지 못했습니다. 저장 공간을 확인해 주세요.", Toast.LENGTH_LONG).show() }; preparingShare = false }
                            }, modifier = Modifier.fillMaxWidth()) { Text("앱 + 음악 ZIP 공유") }
                            Button(onClick = {
                                showShareOptions = false; preparingShare = true
                                scope.launch { runCatching { shareInstalledApp(context, viewModel.musicItems(), emailOnly = true) }.onFailure { Toast.makeText(context, "이메일 첨부 파일을 준비하지 못했습니다.", Toast.LENGTH_LONG).show() }; preparingShare = false }
                            }, modifier = Modifier.fillMaxWidth()) { Text("이메일로 앱 + 음악 보내기") }
                        }
                    },
                    dismissButton = { TextButton(onClick = { showShareOptions = false }) { Text("취소") } },
                )
            }
        }
    }
}

/**
 * 필요한 Android 권한이 빠졌을 때 홈에 띄우는 경고.
 *
 * 권한이 없으면 "예약 시각에 안 켜진다"는 증상으로만 나타나 원인을 찾기 어렵다.
 * 공장 초기화나 새 기기에서 실제로 겪은 문제라 눈에 띄게 남겨 둔다.
 */
@Composable
private fun PermissionWarningCard(missingTitles: List<String>, onSetup: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
            .background(Color(0xFFB3261E).copy(alpha = .10f))
            .border(2.dp, Color(0xFFB3261E).copy(alpha = .55f), MaterialTheme.shapes.extraLarge)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFB3261E))
            Text("설정이 ${missingTitles.size}가지 남았습니다", style = MaterialTheme.typography.titleLarge, color = Color(0xFFB3261E))
        }
        Text(
            "${missingTitles.joinToString(", ")}\n\n" +
                "이 설정이 없으면 화면이 꺼져 있을 때 정해진 시각에 사진이 저절로 켜지지 않을 수 있습니다.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(onClick = onSetup, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
            Text("설정 마치기", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/**
 * 배터리가 부족해 쉬는 중임을 알린다.
 *
 * 알림만 띄우면 알림 그늘에 가려 못 보고 지나칠 수 있다. 액자를 지나다 화면을 켜 보는
 * 것만으로 「충전기를 꽂아야 한다」를 알 수 있어야 한다.
 */
@Composable
private fun BatteryRestCard(message: String) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
            .background(Color(0xFFB3261E).copy(alpha = .10f))
            .border(2.dp, Color(0xFFB3261E).copy(alpha = .55f), MaterialTheme.shapes.extraLarge)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFB3261E))
            Text("충전기를 꽂아 주세요", style = MaterialTheme.typography.titleLarge, color = Color(0xFFB3261E))
        }
        Text(message, style = MaterialTheme.typography.bodyMedium)
        Text(
            "배터리를 아끼려고 재생을 멈추고 기다리는 중입니다. 충전이 되면 시간표를 확인한 뒤 저절로 다시 시작합니다.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** 현재 재생 모드를 보여 주고 전환 버튼을 제공한다. 수동 모드가 조용히 유지되는 것을 막는다. */
@Composable
private fun PlaybackModeCard(mode: PlaybackMode, enabled: Boolean, onRequest: (PlaybackMode) -> Unit) {
    val (name, description, tint) = when (mode) {
        PlaybackMode.RULES -> Triple(PlaybackModeCopy.AUTO_NAME, PlaybackModeCopy.AUTO_DESCRIPTION, Color(0xFF2E7D32))
        PlaybackMode.FORCE_RUNNING -> Triple(PlaybackModeCopy.MANUAL_RUN_NAME, PlaybackModeCopy.MANUAL_RUN_DESCRIPTION, Color(0xFFB26A00))
        PlaybackMode.FORCE_STOPPED -> Triple(PlaybackModeCopy.MANUAL_STOP_NAME, PlaybackModeCopy.MANUAL_STOP_DESCRIPTION, Color(0xFFB3261E))
    }
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).watercolorGlassSurface().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("운영 방식", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
            HelpBadge("운영 방식", HelpText.PLAYBACK_MODE)
        }
        Text(name, style = MaterialTheme.typography.headlineSmall, color = tint)
        Text(description, style = MaterialTheme.typography.bodySmall)
        if (mode != PlaybackMode.RULES) {
            Text(
                "예약 시간표가 적용되지 않는 상태입니다. 아래에서 자동 운영으로 되돌릴 수 있습니다.",
                style = MaterialTheme.typography.bodySmall,
                color = tint,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ onRequest(PlaybackMode.FORCE_RUNNING) }, Modifier.weight(1f), enabled = enabled && mode != PlaybackMode.FORCE_RUNNING) { Text("수동 재생") }
            OutlinedButton({ onRequest(PlaybackMode.FORCE_STOPPED) }, Modifier.weight(1f), enabled = mode != PlaybackMode.FORCE_STOPPED) { Text("수동 정지") }
        }
        Button({ onRequest(PlaybackMode.RULES) }, Modifier.fillMaxWidth(), enabled = mode != PlaybackMode.RULES) { Text("자동 운영으로 전환") }
    }
}

@Composable
private fun BoxScope.WatercolorBackground() {
    Image(
        painter = painterResource(R.drawable.home_watercolor_v2),
        contentDescription = null,
        modifier = Modifier.matchParentSize(),
        contentScale = ContentScale.Crop,
        alpha = .88f,
    )
    Box(Modifier.matchParentSize().background(Color.White.copy(alpha = .12f)))
}

@Composable
private fun WirelessUploadCard(
    running: Boolean,
    starting: Boolean,
    url: String,
    shortUrl: String,
    accessCode: String,
    targetFolder: String,
    uploadedCount: Int,
    message: String,
    onChooseFolder: () -> Unit,
    onUseDcim: () -> Unit,
    onToggle: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).watercolorGlassSurface()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.CloudUpload, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                Text("Wi-Fi 사진·영상·음악 업로드", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f, fill = false))
                HelpBadge("Wi-Fi 업로드", HelpText.UPLOAD)
            }
            Text("휴대폰·노트북을 태블릿과 같은 Wi-Fi에 연결한 뒤 브라우저로 접속합니다.", style = MaterialTheme.typography.bodySmall)
            if (running) {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    QrCodeImage(url)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("사진·영상 저장 폴더", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(targetFolder, style = MaterialTheme.typography.titleMedium)
                        Text("PC 접속 주소", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SelectionContainer { Text(shortUrl, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
                        Text("접속 코드  $accessCode", style = MaterialTheme.typography.titleLarge)
                        Text("완료 ${uploadedCount}개", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Text(message, style = MaterialTheme.typography.bodySmall)
            if (running) Text("접속되지 않으면 휴대폰의 모바일 데이터·VPN을 잠시 끄고, 게스트 Wi-Fi가 아닌 태블릿과 동일한 Wi-Fi인지 확인한 뒤 현재 QR을 다시 스캔하세요. Wi-Fi 주소가 바뀌면 QR도 자동 갱신됩니다.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onUseDcim, modifier = Modifier.weight(1f), enabled = !running) { Text("기본 DCIM") }
                OutlinedButton(onClick = onChooseFolder, modifier = Modifier.weight(1f), enabled = !running) { Text("다른 폴더") }
                Button(onClick = onToggle, modifier = Modifier.weight(1f)) { Text(if (running || starting) "서버 중지" else "서버 시작") }
            }
    }
}

@Composable
private fun QrCodeImage(text: String) {
    val bitmap = remember(text) {
        val matrix = MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, 280, 280, mapOf(EncodeHintType.MARGIN to 1))
        Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).apply {
            for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
                setPixel(x, y, if (matrix[x, y]) android.graphics.Color.rgb(76, 70, 120) else android.graphics.Color.WHITE)
            }
        }
    }
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = "휴대폰 접속 QR 코드",
        modifier = Modifier.size(142.dp).clip(MaterialTheme.shapes.large).background(Color.White).padding(8.dp),
    )
}

@Composable
private fun StatusCard(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, start: String, end: String, folderCount: Int, itemCount: Int, loading: Boolean, stale: Boolean = false, help: String? = null) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).watercolorGlassSurface()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                Text("$label 기능: ${if (enabled) "켜짐" else "꺼짐"}", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f, fill = false))
                if (help != null) HelpBadge("$label 상태", help)
            }
            Text("기본 운영 시간  $start ~ $end")
            if (loading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("미디어 확인 중…")
                }
            } else {
                Text("등록 폴더 ${folderCount}개 · 파일 ${itemCount}개")
                // 저장해 둔 지난번 개수를 먼저 보여 주는 중이라는 뜻이다.
                if (stale) Text(
                    "최신 목록을 확인하는 중입니다",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
    }
}

private fun Modifier.watercolorGlassSurface(): Modifier = drawWithCache {
    val radius = CornerRadius(30.dp.toPx())
    onDrawBehind {
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(Color.White.copy(alpha = .76f), Color(0xFFF6F1FA).copy(alpha = .67f), Color(0xFFF0F8F4).copy(alpha = .72f))),
            cornerRadius = radius,
        )
        drawCircle(Color(0xFFF0BCD2).copy(alpha = .11f), radius = size.minDimension * .72f, center = Offset(size.width * .92f, size.height * .18f))
        drawCircle(Color(0xFFAED9ED).copy(alpha = .10f), radius = size.minDimension * .64f, center = Offset(size.width * .12f, size.height * .92f))
    }
}
