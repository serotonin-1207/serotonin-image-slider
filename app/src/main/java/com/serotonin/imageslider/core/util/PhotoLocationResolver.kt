package com.serotonin.imageslider.core.util

import android.content.Context
import android.location.Geocoder
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object PhotoLocationResolver {
    /** [capturedDate]는 가족 나이 계산처럼 날짜 자체가 필요한 곳에서 쓴다. */
    data class PhotoMetadata(
        val capturedAt: String?,
        val location: String?,
        val capturedDate: java.time.LocalDate? = null,
    )
    private val cache = ConcurrentHashMap<String, PhotoMetadata>()

    suspend fun resolve(context: Context, uriText: String, mimeType: String? = null): PhotoMetadata = withContext(Dispatchers.IO) {
        val cacheKey = "$uriText|${mimeType.orEmpty()}"
        cache[cacheKey]?.let { return@withContext it }
        if (mimeType?.startsWith("video/") == true) {
            return@withContext resolveVideo(context, uriText).also { cache[cacheKey] = it }
        }
        val exif = runCatching {
            context.contentResolver.openInputStream(Uri.parse(uriText))?.use { ExifInterface(it) }
        }.getOrNull() ?: return@withContext PhotoMetadata(null, null).also { cache[cacheKey] = it }
        val rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
            ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
        val captured = rawDate?.let { value ->
            runCatching { LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")) }.getOrNull()
        }
        val capturedAt = captured?.format(DateTimeFormatter.ofPattern("yyyy년 M월 d일 HH:mm 촬영"))
        val coordinates = exif.latLong
        val location = coordinates?.let { point -> runCatching {
            @Suppress("DEPRECATION")
            Geocoder(context, Locale.KOREAN).getFromLocation(point[0], point[1], 1)?.firstOrNull()?.let { address ->
                listOfNotNull(address.adminArea, address.locality ?: address.subLocality).distinct().joinToString(" ")
            }
        }.getOrNull().orEmpty().ifBlank { "%.4f, %.4f".format(point[0], point[1]) } }
        PhotoMetadata(capturedAt, location, captured?.toLocalDate()).also { cache[cacheKey] = it }
    }

    private fun resolveVideo(context: Context, uriText: String): PhotoMetadata {
        val uri = Uri.parse(uriText)
        val mediaStoreMillis = runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.Video.VideoColumns.DATE_TAKEN), null, null, null)?.use { cursor ->
                val column = cursor.getColumnIndex(MediaStore.Video.VideoColumns.DATE_TAKEN)
                if (column >= 0 && cursor.moveToFirst()) cursor.getLong(column).takeIf { it > 0L } else null
            }
        }.getOrNull()
        val mediaDate = mediaStoreMillis?.let { millis ->
            java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
        }
        val embeddedDate = runCatching {
            MediaMetadataRetriever().run {
                try {
                    setDataSource(context, uri)
                    extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)?.let(::parseVideoDate)
                } finally {
                    release()
                }
            }
        }.getOrNull()
        val captured = mediaDate ?: embeddedDate
        val capturedAt = captured?.format(DateTimeFormatter.ofPattern("yyyy년 M월 d일 HH:mm 촬영"))
        return PhotoMetadata(capturedAt, null, captured?.toLocalDate())
    }

    private fun parseVideoDate(value: String): LocalDateTime? {
        val match = Regex("(\\d{4})[-:]?(\\d{2})[-:]?(\\d{2})[T ](\\d{2}):?(\\d{2}):?(\\d{2})").find(value) ?: return null
        return runCatching {
            val parts = match.groupValues
            val parsed = LocalDateTime.of(parts[1].toInt(), parts[2].toInt(), parts[3].toInt(), parts[4].toInt(), parts[5].toInt(), parts[6].toInt())
            if (value.trim().endsWith("Z", ignoreCase = true)) {
                parsed.atZone(java.time.ZoneOffset.UTC).withZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime()
            } else parsed
        }.getOrNull()
    }
}
