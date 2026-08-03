package com.serotonin.imageslider.data.repository

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.serotonin.imageslider.data.database.AppDao
import com.serotonin.imageslider.domain.model.MediaRecord
import com.serotonin.imageslider.domain.model.MediaType
import com.serotonin.imageslider.domain.repository.MediaRepository
import com.serotonin.imageslider.domain.repository.SettingsRepository
import com.serotonin.imageslider.data.scanner.FolderScanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.Dispatchers
import com.serotonin.imageslider.upload.WirelessPhotoUploadServer

class MediaRepositoryImpl(private val context: Context, private val dao: AppDao, private val scanner: FolderScanner, private val settingsRepository: SettingsRepository) : MediaRepository {
    @Volatile private var lastMediaRevision = Int.MIN_VALUE

    /**
     * 목록을 만드는 데 실제로 쓰는 설정만 추린 것.
     *
     * 예전에는 설정 전체를 구독해서, 음량을 조금 움직이기만 해도 사진 수백 장을
     * 다시 훑고 재생목록을 다시 짰다. 드래그가 버벅인 원인이었다.
     */
    private data class MediaSettings(


        val hidden: Set<String>,


    )

    private val mediaSettings: Flow<MediaSettings> = settingsRepository.settings
        .map { MediaSettings(it.hiddenMediaUris) }
        .distinctUntilChanged()

    override fun observe(type: MediaType): Flow<List<MediaRecord>> = combine(dao.observeFolders(type), WirelessPhotoUploadServer.mediaRevision, mediaSettings) { folders, revision, settings ->
        synchronized(this) {
            if (lastMediaRevision != revision) {
                scanner.invalidateAll()
                lastMediaRevision = revision
            }
        }
        val registered = folders.filter { it.enabled }.flatMap { folder ->
            scanner.scan(android.net.Uri.parse(folder.treeUri), type, folder.includeSubfolders).items.map { item ->
                MediaRecord(item.uri.hashCode().toLong(), folder.id, type, item.uri, item.name, item.mimeType, item.size, item.modifiedAt, hidden = item.uri in settings.hidden)
            }
        }
        // The same physical MediaStore file can also be reached through a registered
        // SAF folder, producing two different content URIs. Collapse those aliases so
        // an uploaded item is only shown once in the slideshow and web library.
        val all = (registered + uploadedMedia(type)).distinctBy { record ->
            "${record.displayName.lowercase()}|${record.size}|${record.modifiedAt / 1_000L}"
        }
            .map { it.copy(hidden = it.uri in settings.hidden) }
            .filterNot { it.hidden }
        all
    }.flowOn(Dispatchers.IO)
    override suspend fun items(type: MediaType): List<MediaRecord> = observe(type).first()

    override suspend fun hide(uri: String) {
        val settings = settingsRepository.settings.first()
        settingsRepository.update(settings.copy(hiddenMediaUris = settings.hiddenMediaUris + uri, activePreset = "사용자 설정"))
    }

    override suspend fun restoreHidden() {
        val settings = settingsRepository.settings.first()
        settingsRepository.update(settings.copy(hiddenMediaUris = emptySet()))
    }

    private fun uploadedMedia(type: MediaType): List<MediaRecord> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        return if (type == MediaType.PHOTO) {
            queryUploaded(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, type, Environment.DIRECTORY_DCIM) +
                queryUploaded(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, type, Environment.DIRECTORY_DCIM)
        } else {
            queryUploaded(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, type, Environment.DIRECTORY_MUSIC)
        }
    }

    private fun queryUploaded(collection: android.net.Uri, type: MediaType, baseFolder: String): List<MediaRecord> {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        return context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            arrayOf("$baseFolder/Serotonin Image Slider/%"),
            "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val sizeIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val modifiedIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            buildList {
                while (cursor.moveToNext()) {
                    val uri = ContentUris.withAppendedId(collection, cursor.getLong(idIndex)).toString()
                    add(MediaRecord(-uri.hashCode().toLong(), -1, type, uri, cursor.getString(nameIndex), cursor.getString(mimeIndex), cursor.getLong(sizeIndex), cursor.getLong(modifiedIndex) * 1_000))
                }
            }
        }.orEmpty()
    }
}
