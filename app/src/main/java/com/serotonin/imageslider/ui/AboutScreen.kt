package com.serotonin.imageslider.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.serotonin.imageslider.BuildConfig
import com.serotonin.imageslider.R
import com.serotonin.imageslider.update.ReleaseInfo
import com.serotonin.imageslider.update.UpdateChecker
import com.serotonin.imageslider.update.UpdateCheckResult
import kotlinx.coroutines.launch

@Composable
fun AboutScreen(onBack: () -> Unit) {
    var showLicenses by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    AppPage(stringResource(R.string.about), onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
            Text("제작자: 이은호", style = MaterialTheme.typography.titleLarge)
            Text("문의: serotonin.1207@gmail.com")
            Text("버전 ${BuildConfig.VERSION_NAME}")
            ElevatedCard(Modifier.widthIn(max = 720.dp)) {
                Text("사진·영상·음악은 기기 내부에서 처리합니다. 무선 업로드와 리모컨은 사용자가 서버를 켠 동안 같은 Wi-Fi 안에서만 동작하며 외부 서버로 전송하지 않습니다.", Modifier.padding(24.dp))
            }
            LargeActionButton(
                if (checkingUpdate) "확인하는 중…" else "업데이트 확인",
                {
                    checkingUpdate = true
                    scope.launch {
                        updateResult = UpdateChecker.check()
                        checkingUpdate = false
                    }
                },
                Modifier.widthIn(min = 320.dp),
                enabled = !checkingUpdate,
                prominent = false,
            )
            LargeActionButton(stringResource(R.string.open_source_licenses), { showLicenses = true }, Modifier.widthIn(min = 320.dp))
        }
    }
    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text(stringResource(R.string.open_source_licenses)) },
            text = { Text("AndroidX, Jetpack Compose, Material 3, Kotlin Coroutines, Room, DataStore, DocumentFile\n\n각 구성 요소는 Apache License 2.0에 따라 사용됩니다.") },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text("확인") } },
        )
    }
    updateResult?.let { result ->
        val available = (result as? UpdateCheckResult.Available)?.release
        AlertDialog(
            onDismissRequest = { updateResult = null },
            title = {
                Text(
                    when (result) {
                        is UpdateCheckResult.Available -> "새 버전 ${result.release.version}"
                        is UpdateCheckResult.UpToDate -> "최신 버전입니다"
                        is UpdateCheckResult.Failed -> "확인하지 못했습니다"
                    },
                )
            },
            text = {
                Text(
                    when (result) {
                        is UpdateCheckResult.Available -> result.release.notes.take(2_000)
                        is UpdateCheckResult.UpToDate -> "현재 ${result.currentVersion} 버전을 사용하고 있습니다."
                        is UpdateCheckResult.Failed -> result.message
                    },
                )
            },
            confirmButton = {
                if (available != null) {
                    TextButton(onClick = {
                        openDownloadPage(context, available)
                        updateResult = null
                    }) { Text("다운로드 페이지") }
                } else {
                    TextButton(onClick = { updateResult = null }) { Text("확인") }
                }
            },
            dismissButton = if (available != null) {
                { TextButton(onClick = { updateResult = null }) { Text("나중에") } }
            } else null,
        )
    }
}

private fun openDownloadPage(context: android.content.Context, release: ReleaseInfo) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.downloadPageUrl)))
}
