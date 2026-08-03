package com.serotonin.imageslider.data.scanner

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.serotonin.imageslider.domain.model.FolderStatus
import com.serotonin.imageslider.domain.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class ScannedMedia(val uri: String, val name: String, val mimeType: String?, val size: Long, val modifiedAt: Long)
data class ScanResult(val status: FolderStatus, val items: List<ScannedMedia>) {
    val itemCount get() = items.size
}

class FolderScanner(private val context: Context) {
    private data class CacheEntry(val savedAt: Long, val result: ScanResult)
    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun scan(uri: Uri, type: MediaType, recursive: Boolean): ScanResult {
        val key = "${uri}|${type.name}|$recursive"
        cache[key]?.takeIf { System.currentTimeMillis() - it.savedAt < CACHE_DURATION_MS }?.let { return it.result }
        // 홈 화면과 슬라이드쇼가 동시에 같은 폴더를 요구하면 예전에는 같은 스캔이 두 번 돌았다.
        // 폴더마다 잠금을 두어 먼저 시작한 스캔이 끝나기를 기다렸다가 그 결과를 함께 쓴다.
        val lock = locks.getOrPut(key) { Mutex() }
        return lock.withLock {
            cache[key]?.takeIf { System.currentTimeMillis() - it.savedAt < CACHE_DURATION_MS }?.let { return@withLock it.result }
            val startedAt = System.currentTimeMillis()
            scanFresh(uri, type, recursive).also {
                cache[key] = CacheEntry(System.currentTimeMillis(), it)
                android.util.Log.i("SerotoninScan", "scan ${type.name} items=${it.itemCount} took=${System.currentTimeMillis() - startedAt}ms")
            }
        }
    }

    fun invalidateAll() = cache.clear()

    private suspend fun scanFresh(uri: Uri, type: MediaType, recursive: Boolean): ScanResult = withContext(Dispatchers.IO) {
        try {
            val root = DocumentFile.fromTreeUri(context, uri)
                ?: return@withContext ScanResult(FolderStatus.NOT_FOUND, emptyList())
            if (!root.exists()) return@withContext ScanResult(FolderStatus.NOT_FOUND, emptyList())
            if (!root.canRead()) return@withContext ScanResult(FolderStatus.PERMISSION_REQUIRED, emptyList())
            ScanResult(FolderStatus.AVAILABLE, findSupported(uri, type, recursive))
        } catch (_: SecurityException) {
            ScanResult(FolderStatus.PERMISSION_REQUIRED, emptyList())
        } catch (_: Exception) {
            ScanResult(FolderStatus.READ_ERROR, emptyList())
        }
    }

    /**
     * 폴더 하나를 커서 한 번으로 읽는다.
     *
     * 예전에는 `DocumentFile.listFiles()` 로 순회하면서 이름·크기·형식·수정시각을
     * 각각 꺼내 썼는데, DocumentFile 은 속성 하나를 읽을 때마다 ContentResolver 질의를
     * 새로 보낸다. 사진 600장이면 질의가 수천 번이 되어 첫 화면이 오래 걸렸다.
     * 필요한 열을 한 번에 받아오면 폴더당 질의 한 번으로 끝난다.
     */
    private fun findSupported(treeUri: Uri, type: MediaType, recursive: Boolean): List<ScannedMedia> {
        val result = mutableListOf<ScannedMedia>()
        val pending = ArrayDeque<String>()
        pending.add(
            runCatching { DocumentsContract.getDocumentId(treeUri) }.getOrNull()
                ?: DocumentsContract.getTreeDocumentId(treeUri),
        )
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        while (pending.isNotEmpty()) {
            val parentId = pending.removeFirst()
            val childrenUri = runCatching {
                DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
            }.getOrNull() ?: continue
            runCatching {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val documentId = cursor.getString(0) ?: continue
                        val name = cursor.getString(1)
                        val mime = cursor.getString(2)
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (recursive) pending.add(documentId)
                            continue
                        }
                        val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
                        val resolved = if (type == MediaType.PHOTO) contentAwareMime(childUri, mime, name) else mime
                        if (supports(resolved, name, type)) {
                            result += ScannedMedia(
                                uri = childUri.toString(),
                                name = name ?: "미디어",
                                mimeType = resolved,
                                size = if (cursor.isNull(3)) 0L else cursor.getLong(3),
                                modifiedAt = if (cursor.isNull(4)) 0L else cursor.getLong(4),
                            )
                        }
                    }
                }
            }
        }
        return result
    }

    /**
     * 확장자와 선언된 형식이 어긋날 때만 파일 앞부분을 읽어 실제 형식을 확인한다.
     * 일반적인 사진은 여기서 곧바로 돌아가므로 파일을 열지 않는다.
     */
    private fun contentAwareMime(uri: Uri, declared: String?, fileName: String?): String? {
        val extension = fileName?.substringAfterLast('.', "")?.lowercase()
        if (declared?.startsWith("image/") == true && extension !in VIDEO_EXTENSIONS) return declared
        if (declared?.startsWith("video/") != true && extension !in VIDEO_EXTENSIONS) return declared
        val header = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input -> ByteArray(16).also { input.read(it) } }
        }.getOrNull() ?: return declared
        return when {
            header.size >= 3 && header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte() -> "image/jpeg"
            header.size >= 8 && header.copyOfRange(1, 4).contentEquals("PNG".toByteArray()) -> "image/png"
            header.size >= 12 && String(header, 0, 4) == "RIFF" && String(header, 8, 4) == "WEBP" -> "image/webp"
            header.size >= 6 && String(header, 0, 3) == "GIF" -> "image/gif"
            else -> declared
        }
    }

    private fun supports(mime: String?, name: String?, type: MediaType): Boolean {
        if (type == MediaType.PHOTO && (mime?.startsWith("image/") == true || mime?.startsWith("video/") == true)) return true
        if (type == MediaType.MUSIC && mime?.startsWith("audio/") == true) return true
        val ext = name?.substringAfterLast('.', "")?.lowercase() ?: return false
        return ext in if (type == MediaType.PHOTO) PHOTO_EXTENSIONS + VIDEO_EXTENSIONS else MUSIC_EXTENSIONS
    }

    companion object {
        private const val CACHE_DURATION_MS = 5 * 60 * 1_000L
        private val PHOTO_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif")
        private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "m4v", "3gp")
        private val MUSIC_EXTENSIONS = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg")
    }
}
