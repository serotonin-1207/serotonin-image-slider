package com.serotonin.imageslider.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.serotonin.imageslider.BuildConfig
import com.serotonin.imageslider.domain.model.MediaRecord
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

suspend fun shareInstalledApp(context: Context, music: List<MediaRecord> = emptyList(), emailOnly: Boolean = false) {
    val sharedFile = withContext(Dispatchers.IO) {
        val shareDirectory = File(context.cacheDir, "shared_apk").apply { mkdirs() }
        shareDirectory.listFiles()?.filter { it.name.startsWith("Serotonin-Image-Slider-") || it.name.startsWith("Serotonin-App-and-Music-") }?.forEach { it.delete() }
        val apk = File(shareDirectory, "Serotonin-Image-Slider-${BuildConfig.VERSION_NAME}.apk").also { output ->
            File(context.applicationInfo.sourceDir).copyTo(output, overwrite = true)
        }
        if (music.isEmpty()) apk else File(shareDirectory, "Serotonin-App-and-Music-${BuildConfig.VERSION_NAME}.zip").also { zipFile ->
            ZipOutputStream(zipFile.outputStream().buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(apk.name)); apk.inputStream().use { it.copyTo(zip, 64 * 1024) }; zip.closeEntry()
                zip.putNextEntry(ZipEntry("설치 안내.txt")); zip.write("1. APK 파일을 눌러 앱을 설치합니다.\n2. music 폴더의 음악을 태블릿 Music/Serotonin Image Slider 폴더에 복사합니다.\n".toByteArray()); zip.closeEntry()
                val used = mutableSetOf<String>()
                music.forEachIndexed { index, item ->
                    val base = item.displayName.substringAfterLast('/').replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "music-${index + 1}" }
                    var name = base; var suffix = 2
                    while (!used.add(name.lowercase())) { name = "${base.substringBeforeLast('.', base)} ($suffix)" + base.substringAfterLast('.', "").let { if (it.isBlank()) "" else ".$it" }; suffix++ }
                    context.contentResolver.openInputStream(android.net.Uri.parse(item.uri))?.use { input ->
                        zip.putNextEntry(ZipEntry("music/$name")); input.copyTo(zip, 64 * 1024); zip.closeEntry()
                    }
                }
            }
        }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", sharedFile)
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = if (music.isEmpty()) "application/vnd.android.package-archive" else "application/zip"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, if (music.isEmpty()) "Serotonin Image Slider 앱" else "Serotonin Image Slider 앱과 음악")
        putExtra(Intent.EXTRA_TEXT, if (music.isEmpty()) "Android 기기에서 첨부 APK를 설치해 주세요." else "ZIP 압축을 풀고 안내 파일에 따라 앱과 음악을 설치해 주세요. 이메일 서비스의 첨부 용량 제한을 확인해 주세요.")
        if (emailOnly) putExtra(Intent.EXTRA_EMAIL, emptyArray<String>())
        clipData = ClipData.newRawUri(sharedFile.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, if (emailOnly) "이메일로 보내기" else "앱 공유"))
}
