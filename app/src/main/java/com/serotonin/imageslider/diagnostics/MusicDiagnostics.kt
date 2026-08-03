package com.serotonin.imageslider.diagnostics

import android.content.Context
import java.io.File
import java.time.ZonedDateTime

/**
 * 음악이 예약 시각에 시작되지 않는 문제를 추적하기 위한 기록.
 *
 * **이 태블릿(ZUI 릴리스 빌드)은 앱의 `Log.i` 를 logcat 으로 내보내지 않는다.**
 * 확실히 실행된 코드의 로그조차 한 줄도 안 나온다. 그래서 파일로 남긴다.
 *
 * 저장 위치를 `getExternalFilesDir` 로 잡은 이유는 릴리스 빌드에서 `run-as` 가 막혀
 * 앱 내부 저장소를 ADB 로 읽을 수 없기 때문이다. 아래 경로는 그냥 읽힌다.
 *
 * ```
 * adb shell cat /sdcard/Android/data/com.serotonin.imageslider/files/diagnostics/music.log
 * ```
 *
 * 사진·영상·음악 원본은 건드리지 않으며 개인 정보도 남기지 않는다.
 */
object MusicDiagnostics {
    private const val MAX_LINES = 400

    fun record(context: Context, message: String) {
        runCatching {
            val directory = File(context.applicationContext.getExternalFilesDir(null), "diagnostics")
            directory.mkdirs()
            val file = File(directory, "music.log")
            val stamp = ZonedDateTime.now().toLocalTime().withNano(0)
            file.appendText("[$stamp] $message\n")
            // 무한히 커지지 않게 가끔 앞부분을 버린다.
            val lines = file.readLines()
            if (lines.size > MAX_LINES) file.writeText(lines.takeLast(MAX_LINES / 2).joinToString("\n", postfix = "\n"))
        }
    }
}
