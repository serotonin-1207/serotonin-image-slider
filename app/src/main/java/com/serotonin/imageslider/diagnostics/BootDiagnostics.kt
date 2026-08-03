package com.serotonin.imageslider.diagnostics

import android.content.Context
import java.io.File
import java.time.ZonedDateTime

object BootDiagnostics {
    private const val MAX_BYTES = 96 * 1024

    @Synchronized
    fun record(context: Context, event: String, detail: String) {
        runCatching {
            val file = logFile(context)
            file.parentFile?.mkdirs()
            if (file.length() > MAX_BYTES) {
                file.writeText(file.readText().takeLast(MAX_BYTES / 2))
            }
            file.appendText("[${ZonedDateTime.now()}] $event | $detail\n")
        }
    }

    fun latest(context: Context): String = runCatching {
        logFile(context).takeIf(File::exists)?.readLines()?.lastOrNull().orEmpty()
    }.getOrDefault("").ifBlank { "아직 기록 없음" }

    fun report(context: Context): String = runCatching {
        logFile(context).takeIf(File::exists)?.readText().orEmpty()
    }.getOrDefault("").ifBlank { "부팅 복구 기록이 없습니다." }

    private fun logFile(context: Context) = File(context.filesDir, "diagnostics/boot.log")
}
