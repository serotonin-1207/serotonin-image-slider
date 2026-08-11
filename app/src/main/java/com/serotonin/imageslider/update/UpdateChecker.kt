package com.serotonin.imageslider.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.serotonin.imageslider.BuildConfig
import com.serotonin.imageslider.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val version: String,
    val title: String,
    val notes: String,
    val releasePageUrl: String,
    val downloadPageUrl: String,
)

sealed interface UpdateCheckResult {
    data class Available(val release: ReleaseInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}

/** GitHub의 latest 엔드포인트는 초안과 사전 릴리스를 제외한 최신 안정 버전을 돌려준다. */
object UpdateChecker {
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/serotonin-1207/serotonin-image-slider/releases/latest"

    suspend fun check(currentVersion: String = BuildConfig.VERSION_NAME): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val connection = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7_000
                    readTimeout = 7_000
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    setRequestProperty("User-Agent", "Serotonin-Image-Slider/$currentVersion")
                }
                try {
                    if (connection.responseCode !in 200..299) {
                        error("서버 응답 ${connection.responseCode}")
                    }
                    val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                    val remoteVersion = json.getString("tag_name").removePrefix("v")
                    val notes = json.optString("body").trim()
                    val releasePage = json.getString("html_url")
                    val release = ReleaseInfo(
                        version = remoteVersion,
                        title = json.optString("name").ifBlank { "Serotonin Image Slider v$remoteVersion" },
                        notes = notes.ifBlank { "새 버전의 변경 사항은 다운로드 페이지에서 확인하세요." },
                        releasePageUrl = releasePage,
                        downloadPageUrl = findGoogleDriveUrl(notes) ?: releasePage,
                    )
                    if (SemanticVersion(remoteVersion) > SemanticVersion(currentVersion)) {
                        UpdateCheckResult.Available(release)
                    } else {
                        UpdateCheckResult.UpToDate(currentVersion)
                    }
                } finally {
                    connection.disconnect()
                }
            }.getOrElse {
                UpdateCheckResult.Failed("업데이트 정보를 확인하지 못했습니다. 인터넷 연결을 확인하고 다시 시도해 주세요.")
            }
        }

    private fun findGoogleDriveUrl(text: String): String? =
        Regex("https://drive\\.google\\.com/[^\\s)]+")
            .find(text)
            ?.value
            ?.trimEnd('.', ',', ';')
}

/** 숫자 버전과 SemVer 사전 릴리스 표기를 비교한다. */
data class SemanticVersion(private val value: String) : Comparable<SemanticVersion> {
    private val core = value.removePrefix("v").substringBefore('+').substringBefore('-')
        .split('.').map { it.toIntOrNull() ?: 0 }
    private val preRelease = value.removePrefix("v").substringBefore('+')
        .substringAfter('-', missingDelimiterValue = "")

    override fun compareTo(other: SemanticVersion): Int {
        repeat(maxOf(core.size, other.core.size, 3)) { index ->
            val difference = (core.getOrNull(index) ?: 0).compareTo(other.core.getOrNull(index) ?: 0)
            if (difference != 0) return difference
        }
        if (preRelease.isEmpty() && other.preRelease.isNotEmpty()) return 1
        if (preRelease.isNotEmpty() && other.preRelease.isEmpty()) return -1
        return comparePreRelease(preRelease, other.preRelease)
    }

    private fun comparePreRelease(left: String, right: String): Int {
        val leftParts = left.split('.')
        val rightParts = right.split('.')
        repeat(maxOf(leftParts.size, rightParts.size)) { index ->
            val a = leftParts.getOrNull(index) ?: return -1
            val b = rightParts.getOrNull(index) ?: return 1
            val aNumber = a.toIntOrNull()
            val bNumber = b.toIntOrNull()
            val difference = when {
                aNumber != null && bNumber != null -> aNumber.compareTo(bNumber)
                aNumber != null -> -1
                bNumber != null -> 1
                else -> a.compareTo(b)
            }
            if (difference != 0) return difference
        }
        return 0
    }
}

object UpdateNotifier {
    private const val CHANNEL_ID = "app_updates"
    private const val NOTIFICATION_ID = 1510
    private const val PREFS = "update_notifications"
    private const val LAST_NOTIFIED_VERSION = "last_notified_version"

    fun notifyIfNew(context: Context, release: ReleaseInfo) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (preferences.getString(LAST_NOTIFIED_VERSION, null) == release.version) return

        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "앱 업데이트", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "새 Serotonin Image Slider 버전이 나왔을 때 알려줍니다."
                },
            )
        }

        val openDownload = PendingIntent.getActivity(
            context,
            release.version.hashCode(),
            Intent(Intent.ACTION_VIEW, Uri.parse(release.downloadPageUrl)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val noteSummary = release.notes.lineSequence()
            .map { it.trim().removePrefix("#").removePrefix("-").trim() }
            .filter { it.isNotBlank() && !it.startsWith("http") }
            .take(6)
            .joinToString("\n• ", prefix = "• ")
            .take(1_200)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("새 버전 ${release.version}이 나왔습니다")
            .setContentText("변경 사항을 확인하고 업데이트할 수 있습니다.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(noteSummary))
            .setContentIntent(openDownload)
            .addAction(0, "다운로드 페이지", openDownload)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        preferences.edit().putString(LAST_NOTIFIED_VERSION, release.version).apply()
    }
}
