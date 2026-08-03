package com.serotonin.imageslider.backup

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.serotonin.imageslider.domain.model.AppSettings
import kotlinx.coroutines.*

object AutomaticSettingsBackup {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pending: Job? = null

    fun schedule(context: Context, settings: AppSettings) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        pending?.cancel()
        pending = scope.launch {
            delay(2_000)
            val resolver = context.applicationContext.contentResolver
            val collection = MediaStore.Files.getContentUri("external")
            val path = "${Environment.DIRECTORY_DOCUMENTS}/Serotonin Image Slider/"
            val name = "serotonin-settings-latest.json"
            val existing = resolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?",
                arrayOf(path, name), null,
            )?.use { cursor -> if (cursor.moveToFirst()) android.content.ContentUris.withAppendedId(collection, cursor.getLong(0)) else null }
            val uri = existing ?: resolver.insert(collection, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                put(MediaStore.MediaColumns.RELATIVE_PATH, path)
            })
            if (uri != null) runCatching { resolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { it.write(SettingsBackupCodec.encode(settings)) } }
        }
    }
}
