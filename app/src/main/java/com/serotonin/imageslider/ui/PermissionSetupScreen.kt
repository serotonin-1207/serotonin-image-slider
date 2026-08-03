package com.serotonin.imageslider.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.serotonin.imageslider.core.util.RequiredPermission
import com.serotonin.imageslider.core.util.RequiredPermissions

/**
 * 첫 실행 때 필요한 Android 권한을 하나씩 눌러 켜게 하는 화면.
 *
 * 권한은 사용자가 직접 눌러야만 켜지므로, 앱이 할 수 있는 최선은
 * **해당 설정 화면을 정확히 열어 주고 무엇을 누를지 알려 주는 것**이다.
 * 지인에게 배포했을 때 설정 메뉴를 헤매지 않도록 하는 것이 목적이다.
 *
 * 돌아오면 자동으로 다시 검사하므로(ON_RESUME) 따로 새로고침할 필요가 없다.
 */
@Composable
fun PermissionSetupScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var items by remember { mutableStateOf(RequiredPermissions.check(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) items = RequiredPermissions.check(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 카메라·위치를 안 켜도 무인 운영은 되므로 진행률은 필수 항목만 센다.
    val essential = items.filter { it.essential }
    val optional = items.filterNot { it.essential }
    val done = essential.count { it.granted }
    val allDone = done == essential.size

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("태블릿 사용 준비", style = MaterialTheme.typography.headlineMedium)
        Text(
            "사진이 정해진 시각에 저절로 켜지려면 태블릿의 허락이 필요합니다.\n" +
                "아래 버튼을 하나씩 누르고, 열리는 화면에서 켜 주세요. 한 번만 하면 됩니다.",
            style = MaterialTheme.typography.bodyLarge,
        )
        LinearProgressIndicator(
            progress = { if (essential.isEmpty()) 1f else done / essential.size.toFloat() },
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(MaterialTheme.shapes.small),
        )
        Text("$done / ${essential.size} 완료", style = MaterialTheme.typography.titleMedium)

        Text("꼭 필요한 설정", style = MaterialTheme.typography.titleLarge)
        essential.forEach { item -> PermissionSetupCard(item) { items = RequiredPermissions.check(context) } }

        if (optional.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("원하실 때만", style = MaterialTheme.typography.titleLarge)
            Text(
                "아래 두 가지는 없어도 사진은 정상적으로 나옵니다. 해당 기능을 쓰실 때만 허용하시면 됩니다.",
                style = MaterialTheme.typography.bodyMedium,
            )
            optional.forEach { item -> PermissionSetupCard(item) { items = RequiredPermissions.check(context) } }
        }

        if (allDone) {
            Text(
                "모두 준비되었습니다. 이제 설정한 시각에 사진이 저절로 켜집니다.",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Button(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
        ) { Text(if (allDone) "시작하기" else "나중에 하기", style = MaterialTheme.typography.titleMedium) }
        if (!allDone) {
            Text(
                "지금 건너뛰어도 앱은 쓸 수 있지만, 화면이 꺼져 있을 때 사진이 저절로 켜지지 않을 수 있습니다. " +
                    "나중에 홈 화면의 안내나 설정의 ‘시스템·권한’에서 다시 하실 수 있습니다.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun PermissionSetupCard(item: RequiredPermission, onChanged: () -> Unit) {
    val context = LocalContext.current
    // 카메라·위치는 설정 화면이 아니라 앱이 직접 물어본다.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onChanged() }
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = .62f))
            .border(1.dp, Color.White.copy(alpha = .74f), MaterialTheme.shapes.extraLarge)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                if (item.granted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (item.granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            Text(item.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f, fill = false))
        }
        Text(item.reason, style = MaterialTheme.typography.bodyMedium)
        if (item.granted) {
            Text("설정을 마쳤습니다.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        } else {
            Text(item.howTo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            Button(
                onClick = {
                    when {
                        item.runtimePermission != null -> ask.launch(item.runtimePermission)
                        item.settingsIntent != null -> runCatching { context.startActivity(item.settingsIntent) }
                    }
                },
                enabled = item.runtimePermission != null || item.settingsIntent != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
            ) { Text("지금 허용하기", style = MaterialTheme.typography.titleMedium) }
        }
    }
}
