package com.serotonin.imageslider.diagnostics

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.serotonin.imageslider.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.time.ZonedDateTime

object ErrorLogStore {
    private const val MAX_BYTES = 512 * 1024
    private var appContext: Context? = null
    private var previousHandler: Thread.UncaughtExceptionHandler? = null
    private val mutableHasLogs = MutableStateFlow(false)
    val hasLogs: StateFlow<Boolean> = mutableHasLogs.asStateFlow()

    fun initialize(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        mutableHasLogs.value = logFile().exists() && logFile().length() > 0
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            record("앱 충돌", "thread=${thread.name}", error)
            previousHandler?.uncaughtException(thread, error)
        }
    }

    @Synchronized
    fun record(category: String, message: String, error: Throwable? = null) {
        val context = appContext ?: return
        runCatching {
            val file = File(context.filesDir, "diagnostics/error.log")
            file.parentFile?.mkdirs()
            if (file.length() > MAX_BYTES) {
                val tail = file.readText().takeLast(MAX_BYTES / 2)
                file.writeText("--- 오래된 로그 일부 생략 ---\n$tail")
            }
            file.appendText(buildString {
                append("\n[").append(ZonedDateTime.now()).append("] ").append(category).append('\n')
                append(message).append('\n')
                if (error != null) append(error.stackTraceToString()).append('\n')
            })
            mutableHasLogs.value = true
        }
    }

    fun clear() {
        runCatching { logFile().delete() }
        mutableHasLogs.value = false
    }

    private fun logFile(): File = File(requireNotNull(appContext).filesDir, "diagnostics/error.log")

    private fun report(context: Context): String = buildString {
        appendLine("Serotonin Image Slider 오류 보고서")
        appendLine("생성: ${ZonedDateTime.now()}")
        appendLine("앱 버전: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("기기: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("Android: ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT}")
        appendLine("앱 패키지: ${context.packageName}")
        appendLine()
        appendLine("--- 오류 기록 ---")
        append(if (logFile().exists()) logFile().readText() else "저장된 오류가 없습니다. 상태 확인용 보고서입니다.")
        appendLine()
        appendLine("--- 부팅 복구 기록 ---")
        append(BootDiagnostics.report(context))
    }

    suspend fun shareByEmail(context: Context, recipient: String) {
        val file = withContext(Dispatchers.IO) {
            File(context.cacheDir, "shared_apk/Serotonin-error-report-${System.currentTimeMillis()}.txt").also {
                it.parentFile?.mkdirs(); it.writeText(report(context))
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            if (recipient.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(recipient.trim()))
            putExtra(Intent.EXTRA_SUBJECT, "Serotonin Image Slider 오류 보고서 ${BuildConfig.VERSION_NAME}")
            putExtra(Intent.EXTRA_TEXT, "첨부된 오류 보고서를 확인해 주세요. 사진·영상·음악 원본은 포함되지 않습니다.")
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("오류 보고서", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "오류 로그 이메일 보내기"))
    }
}
