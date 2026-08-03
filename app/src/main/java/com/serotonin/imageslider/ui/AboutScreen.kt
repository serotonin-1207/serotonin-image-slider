package com.serotonin.imageslider.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.serotonin.imageslider.BuildConfig
import com.serotonin.imageslider.R

@Composable
fun AboutScreen(onBack: () -> Unit) {
    var showLicenses by remember { mutableStateOf(false) }
    AppPage(stringResource(R.string.about), onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(32.dp),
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
}
