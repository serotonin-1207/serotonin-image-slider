package com.serotonin.imageslider.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.serotonin.imageslider.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPage(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background.copy(alpha = .90f)),
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack, modifier = Modifier.size(64.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = actions,
            )
        },
        content = content,
    )
}

/**
 * 항목 제목 옆에 붙는 물음표 도움말 버튼.
 * 누르면 짧은 설명 카드가 뜬다. 자세한 내용은 매뉴얼 화면에서 본다.
 */
@Composable
fun HelpBadge(title: String, description: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier.size(40.dp)) {
        Icon(
            Icons.AutoMirrored.Filled.HelpOutline,
            contentDescription = "$title 설명 보기",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            icon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(title) },
            text = { Text(description, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { TextButton(onClick = { open = false }) { Text("확인") } },
        )
    }
}

@Composable
fun LargeActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    prominent: Boolean = true,
    icon: ImageVector? = null,
) {
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
    val ink = if (prominent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
    val opacity = if (enabled) 1f else .42f
    Box(modifier.heightIn(min = 64.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val radius = CornerRadius(size.height * .42f)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    if (prominent) listOf(ink.copy(alpha = .88f * opacity), ink.copy(alpha = .68f * opacity))
                    else listOf(Color(0xFFE3DDF2).copy(alpha = .72f * opacity), Color(0xFFDDEBF0).copy(alpha = .62f * opacity), Color(0xFFF0DFE8).copy(alpha = .66f * opacity)),
                ),
                cornerRadius = radius,
            )
            drawCircle(
                color = Color(0xFFF3BFD7).copy(alpha = .15f * opacity),
                radius = size.height * .95f,
                center = Offset(size.width * .94f, size.height * .05f),
            )
            drawCircle(
                color = Color(0xFFAEDCED).copy(alpha = .13f * opacity),
                radius = size.height * .88f,
                center = Offset(size.width * .08f, size.height * .96f),
            )
        }
        if (prominent) Button(
            onClick = onClick,
            modifier = Modifier.fillMaxSize(),
            enabled = enabled,
            shape = MaterialTheme.shapes.extraLarge,
            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent),
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
            content = content,
        ) else FilledTonalButton(
            onClick = onClick,
            modifier = Modifier.fillMaxSize(),
            enabled = enabled,
            shape = MaterialTheme.shapes.extraLarge,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent),
            elevation = ButtonDefaults.filledTonalButtonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
            content = content,
        )
    }
}
