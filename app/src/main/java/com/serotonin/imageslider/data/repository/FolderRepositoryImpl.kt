package com.serotonin.imageslider.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.serotonin.imageslider.data.database.*
import com.serotonin.imageslider.data.scanner.FolderScanner
import com.serotonin.imageslider.domain.model.*
import com.serotonin.imageslider.domain.repository.FolderRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FolderRepositoryImpl(
    private val context: Context,
    private val dao: AppDao,
    private val scanner: FolderScanner,
) : FolderRepository {
    override fun folders(type: MediaType): Flow<List<StorageFolder>> =
        dao.observeFolders(type).map { rows -> rows.map(StorageFolderEntity::toDomain) }

    override fun allFolders(): Flow<List<StorageFolder>> =
        dao.observeFolders().map { rows -> rows.map(StorageFolderEntity::toDomain) }

    override suspend fun addFolder(type: MediaType, uri: Uri): Result<Long> = runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val now = System.currentTimeMillis()
        val name = DocumentFile.fromTreeUri(context, uri)?.name ?: "선택한 폴더"
        val folder = StorageFolder(
            type = type,
            displayName = name,
            treeUri = uri.toString(),
            storageType = detectStorageType(uri),
            createdAt = now,
            updatedAt = now,
        )
        val id = dao.save(folder.toEntity())
        refresh(id)
        id
    }

    override suspend fun update(folder: StorageFolder) {
        val old = dao.folder(folder.id)?.includeSubfolders
        dao.save(folder.copy(updatedAt = System.currentTimeMillis()).toEntity())
        if (old != folder.includeSubfolders) refresh(folder.id)
    }

    override suspend fun regrant(id: Long, uri: Uri): Result<Unit> = runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val current = dao.folder(id)?.toDomain() ?: error("등록된 폴더를 찾을 수 없습니다.")
        val name = DocumentFile.fromTreeUri(context, uri)?.name ?: current.displayName
        dao.save(current.copy(displayName = name, treeUri = uri.toString(), storageType = detectStorageType(uri), status = FolderStatus.AVAILABLE, updatedAt = System.currentTimeMillis()).toEntity())
        refresh(id)
    }

    override suspend fun refresh(id: Long) {
        val current = dao.folder(id)?.toDomain() ?: return
        val result = scanner.scan(Uri.parse(current.treeUri), current.type, current.includeSubfolders)
        if (result.status == FolderStatus.AVAILABLE) {
            val media = result.items.map { item -> MediaItemEntity(folderId = current.id, mediaType = current.type, uri = item.uri, displayName = item.name, mimeType = item.mimeType, size = item.size, modifiedAt = item.modifiedAt) }
            dao.deleteMedia(current.id)
            if (media.isNotEmpty()) dao.insertMedia(media)
        }
        dao.save(current.copy(status = result.status, itemCount = result.itemCount, lastScannedAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()).toEntity())
    }

    override suspend fun delete(id: Long) {
        dao.folder(id)?.let { dao.delete(it) }
    }

    override suspend fun verifyPersistedPermissions() {
        val granted = context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }.map { it.uri.toString() }.toSet()
        dao.foldersOnce().forEach { entity ->
            val folder = entity.toDomain()
            if (folder.treeUri !in granted) {
                dao.save(folder.copy(status = FolderStatus.PERMISSION_REQUIRED, updatedAt = System.currentTimeMillis()).toEntity())
            } else {
                refresh(folder.id)
            }
        }
    }

    private fun detectStorageType(uri: Uri): StorageType {
        val documentId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrDefault("")
        val volume = documentId.substringBefore(':')
        if (volume.equals("primary", ignoreCase = true)) return StorageType.INTERNAL
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return StorageType.OTHER
        val manager = context.getSystemService(StorageManager::class.java)
        val storageVolume = manager.storageVolumes.firstOrNull { it.uuid.equals(volume, ignoreCase = true) }
        return when {
            storageVolume == null -> StorageType.OTHER
            storageVolume.isRemovable && storageVolume.getDescription(context).contains("USB", ignoreCase = true) -> StorageType.USB
            storageVolume.isRemovable -> StorageType.SD_CARD
            else -> StorageType.INTERNAL
        }
    }
}
