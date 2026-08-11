package com.serotonin.imageslider.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.serotonin.imageslider.domain.model.MediaType
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 삭제한 사진·음악을 담아 두는 휴지통.
 *
 * 슬라이드쇼를 보다가 마음에 안 드는 사진을 바로 지울 수 있게 해 달라는 요청에서 나왔다.
 * 다만 **어르신이 쓰는 물건이라 잘못 눌러 사라지는 일이 있어서는 안 된다.**
 * 그래서 지우기 전에 앱 폴더로 옮겨 두고, 원할 때 되돌릴 수 있게 했다.
 *
 * ### 왜 파일을 복사하는가
 *
 * Android 에는 앱이 쓸 수 있는 공용 휴지통이 없다. `MediaStore` 의 휴지통은 API 30 이상에서
 * 사용자 확인 창을 띄워야 하고, SAF 로 등록한 폴더의 파일에는 아예 쓸 수 없다.
 * 사진은 두 경로 모두에서 오므로 **양쪽 다 되는 방법은 직접 옮겨 두는 것뿐이다.**
 *
 * 그래서 순서가 이렇다. 원본을 앱 폴더로 복사하고 → 복사가 확실히 끝났을 때만 원본을 지운다.
 * **복사에 실패하면 원본을 건드리지 않는다.** 반쯤 지워지는 상황을 만들지 않으려는 것이다.
 *
 * ### 되돌릴 때
 *
 * 원래 폴더가 아니라 `DCIM/Serotonin Image Slider`(음악은 `Music/…`)로 되돌린다.
 * 원래 폴더는 SAF 권한이 그 사이 풀렸을 수 있어 확실하지 않은데, 이 폴더는 앱이 늘 쓸 수 있고
 * `MediaRepository` 가 이미 읽고 있어 되돌리는 즉시 재생목록에 다시 나타난다.
 * 화면에도 이 사실을 밝혀 둔다.
 *
 * ### 용량
 *
 * 사진이 수 GB 라 휴지통이 계속 쌓이면 저장 공간을 먹는다. [purgeExpired] 가
 * 보관 기간이 지난 것을 지운다. 앱이 시작될 때와 새로 버릴 때마다 부른다.
 */
object MediaTrash {
    const val DEFAULT_RETENTION_DAYS = 30
    private const val DIRECTORY = "trash"
    private const val INDEX = "index.txt"
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())

    data class Item(
        val id: String,
        val name: String,
        val mimeType: String,
        val type: MediaType,
        val deletedAt: Long,
        val size: Long,
    ) {
        val deletedAtText: String get() = stamp.format(Instant.ofEpochMilli(deletedAt))
        val isVideo: Boolean get() = mimeType.startsWith("video/")
    }

    /** 휴지통에 담긴 파일. 미리보기에 쓸 수 있도록 실제 경로를 돌려준다. */
    fun file(context: Context, id: String): File = File(directory(context), id)

    fun list(context: Context): List<Item> = readIndex(context).sortedByDescending { it.deletedAt }

    fun totalBytes(context: Context): Long = list(context).sumOf { it.size }

    /**
     * 원본을 휴지통으로 옮긴다.
     *
     * 복사 → 확인 → 삭제 순서다. 어느 단계든 실패하면 원본은 그대로 남는다.
     * 지운 뒤 재생목록을 다시 읽게 하는 것은 부르는 쪽 몫이다.
     */
    fun moveToTrash(context: Context, uri: String, name: String, mimeType: String?, type: MediaType): Result<Item> = runCatching {
        val source = Uri.parse(uri)
        val id = "%d_%s".format(System.currentTimeMillis(), sanitize(name))
        val target = File(directory(context), id)
        val copied = context.contentResolver.openInputStream(source)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("파일을 읽지 못했습니다.")
        if (copied <= 0L && target.length() <= 0L) {
            target.delete()
            throw IllegalStateException("파일 내용을 복사하지 못했습니다.")
        }
        if (!deleteOriginal(context, source)) {
            // 원본을 못 지웠으면 복사본만 남아 같은 사진이 두 장이 된다. 되돌려 놓는다.
            target.delete()
            throw IllegalStateException("이 파일을 지울 권한이 없습니다. 태블릿에서 해당 폴더 권한을 다시 허용해 주세요.")
        }
        val item = Item(id, name, mimeType.orEmpty().ifBlank { guessMime(name, type) }, type, System.currentTimeMillis(), target.length())
        appendIndex(context, item)
        item
    }

    /** 휴지통에서 되돌린다. `DCIM/Serotonin Image Slider`(음악은 `Music/…`)로 돌아간다. */
    fun restore(context: Context, id: String): Result<Unit> = runCatching {
        val item = readIndex(context).firstOrNull { it.id == id } ?: throw IllegalStateException("휴지통에 없는 항목입니다.")
        val source = file(context, id)
        if (!source.exists()) {
            removeFromIndex(context, id)
            throw IllegalStateException("파일이 이미 사라졌습니다.")
        }
        val collection = when {
            item.type == MediaType.MUSIC -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            item.isVideo -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val base = if (item.type == MediaType.MUSIC) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_DCIM
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, item.name)
            put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$base/Serotonin Image Slider")
            }
        }
        val target = context.contentResolver.insert(collection, values)
            ?: throw IllegalStateException("되돌릴 위치를 만들지 못했습니다.")
        context.contentResolver.openOutputStream(target)?.use { output ->
            source.inputStream().use { input -> input.copyTo(output) }
        } ?: run {
            runCatching { context.contentResolver.delete(target, null, null) }
            throw IllegalStateException("파일을 되돌려 쓰지 못했습니다.")
        }
        source.delete()
        removeFromIndex(context, id)
    }

    /** 휴지통에서도 완전히 지운다. 이건 정말 되돌릴 수 없다. */
    fun deleteForever(context: Context, id: String) {
        file(context, id).delete()
        removeFromIndex(context, id)
    }

    fun emptyAll(context: Context) {
        directory(context).listFiles()?.forEach { if (it.name != INDEX) it.delete() }
        indexFile(context).writeText("")
    }

    /** 보관 기간이 지난 것을 지운다. 돌려주는 값은 지운 개수다. */
    fun purgeExpired(context: Context, retentionDays: Int = DEFAULT_RETENTION_DAYS): Int {
        val limit = System.currentTimeMillis() - retentionDays.coerceIn(1, 365) * 24L * 60 * 60 * 1000
        val items = readIndex(context)
        val expired = items.filter { it.deletedAt < limit }
        if (expired.isEmpty()) return 0
        expired.forEach { file(context, it.id).delete() }
        writeIndex(context, items - expired.toSet())
        return expired.size
    }

    private fun deleteOriginal(context: Context, uri: Uri): Boolean {
        if (uri.scheme == "file") return uri.path?.let { runCatching { File(it).delete() }.getOrDefault(false) } ?: false
        if (DocumentsContract.isDocumentUri(context, uri)) {
            if (runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)) return true
            if (runCatching { DocumentFile.fromSingleUri(context, uri)?.delete() == true }.getOrDefault(false)) return true
        }
        return runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
    }

    private fun directory(context: Context): File =
        File(context.getExternalFilesDir(null), DIRECTORY).apply { mkdirs() }

    private fun indexFile(context: Context): File = File(directory(context), INDEX)

    // 한 줄에 하나씩 `id|이름|형식|종류|시각|크기`. 이름에 든 `|` 는 바꿔 둔다.
    private fun readIndex(context: Context): List<Item> {
        val file = indexFile(context)
        if (!file.exists()) return emptyList()
        return runCatching {
            file.readLines().mapNotNull { line ->
                val parts = line.split('|')
                if (parts.size < 6) return@mapNotNull null
                Item(
                    id = parts[0],
                    name = parts[1],
                    mimeType = parts[2],
                    type = if (parts[3] == MediaType.MUSIC.name) MediaType.MUSIC else MediaType.PHOTO,
                    deletedAt = parts[4].toLongOrNull() ?: return@mapNotNull null,
                    size = parts[5].toLongOrNull() ?: 0L,
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun appendIndex(context: Context, item: Item) {
        indexFile(context).appendText(encode(item) + "\n")
    }

    private fun removeFromIndex(context: Context, id: String) {
        writeIndex(context, readIndex(context).filterNot { it.id == id })
    }

    private fun writeIndex(context: Context, items: List<Item>) {
        indexFile(context).writeText(items.joinToString("") { encode(it) + "\n" })
    }

    private fun encode(item: Item) = listOf(
        item.id,
        item.name.replace('|', '_').replace('\n', ' '),
        item.mimeType.replace('|', '_'),
        item.type.name,
        item.deletedAt.toString(),
        item.size.toString(),
    ).joinToString("|")

    private fun sanitize(name: String) = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(60).ifBlank { "media" }

    private fun guessMime(name: String, type: MediaType): String {
        val extension = name.substringAfterLast('.', "").lowercase()
        return when {
            type == MediaType.MUSIC -> when (extension) {
                "m4a", "aac" -> "audio/mp4"
                "wav" -> "audio/wav"
                "flac" -> "audio/flac"
                "ogg" -> "audio/ogg"
                else -> "audio/mpeg"
            }
            extension in setOf("mp4", "m4v") -> "video/mp4"
            extension == "mkv" -> "video/x-matroska"
            extension == "3gp" -> "video/3gpp"
            extension == "png" -> "image/png"
            extension == "webp" -> "image/webp"
            extension == "gif" -> "image/gif"
            else -> "image/jpeg"
        }
    }
}
