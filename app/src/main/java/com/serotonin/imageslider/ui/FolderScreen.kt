package com.serotonin.imageslider.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.serotonin.imageslider.R
import com.serotonin.imageslider.domain.model.*
import java.text.DateFormat
import java.util.Date

@Composable
fun FolderScreen(type: MediaType, viewModel: FolderViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var regrantId by remember { mutableStateOf<Long?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { selected -> regrantId?.let { viewModel.regrant(it, selected) } ?: viewModel.add(selected) }
        regrantId = null
    }
    val title = if (type == MediaType.PHOTO) stringResource(R.string.photo_folders) else stringResource(R.string.music_folders)

    AppPage(title, onBack, actions = {
        FilledTonalButton(onClick = { regrantId = null; launcher.launch(null) }, modifier = Modifier.padding(end = 16.dp).heightIn(min = 52.dp)) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.add_folder))
        }
    }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (state.folders.isEmpty()) {
                Text(stringResource(R.string.no_folders), Modifier.align(Alignment.Center), style = MaterialTheme.typography.titleLarge)
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(state.folders, key = { it.id }) { folder ->
                        FolderCard(
                            folder,
                            onEnabled = { viewModel.setEnabled(folder, it) },
                            onRecursive = { viewModel.setRecursive(folder, it) },
                            onRefresh = { viewModel.refresh(folder.id) },
                            onDelete = { viewModel.delete(folder.id) },
                            onRegrant = { regrantId = folder.id; launcher.launch(null) },
                        )
                    }
                }
            }
            state.message?.let { message ->
                Snackbar(Modifier.align(Alignment.BottomCenter).padding(16.dp), action = { TextButton(onClick = viewModel::clearMessage) { Text("확인") } }) { Text(message) }
            }
        }
    }
}

@Composable
private fun FolderCard(folder: StorageFolder, onEnabled: (Boolean) -> Unit, onRecursive: (Boolean) -> Unit, onRefresh: () -> Unit, onDelete: () -> Unit, onRegrant: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(folder.displayName, style = MaterialTheme.typography.titleLarge)
                    Text("${storageLabel(folder.storageType)} · ${statusLabel(folder.status)} · 파일 ${folder.itemCount}개")
                    folder.lastScannedAt?.let { Text("마지막 확인 ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it))}", style = MaterialTheme.typography.bodySmall) }
                    Text(folder.treeUri, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.enabled)); Switch(folder.enabled, onEnabled) }
                    Row(verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.include_subfolders)); Switch(folder.includeSubfolders, onRecursive) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onRefresh, modifier = Modifier.heightIn(min = 52.dp)) { Text(stringResource(R.string.refresh)) }
                if (folder.status != FolderStatus.AVAILABLE) OutlinedButton(onClick = onRegrant, modifier = Modifier.heightIn(min = 52.dp)) { Text(stringResource(R.string.grant_again)) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 52.dp)) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

private fun statusLabel(status: FolderStatus) = when (status) {
    FolderStatus.AVAILABLE -> "정상"
    FolderStatus.DISCONNECTED -> "저장장치 연결 안 됨"
    FolderStatus.PERMISSION_REQUIRED -> "접근 권한 필요"
    FolderStatus.NOT_FOUND -> "폴더 이동 또는 삭제"
    FolderStatus.READ_ERROR -> "읽기 오류"
}

private fun storageLabel(type: StorageType) = when (type) {
    StorageType.INTERNAL -> "내부 저장소"
    StorageType.SD_CARD -> "microSD"
    StorageType.USB -> "USB"
    StorageType.OTHER -> "기타 저장소"
}
