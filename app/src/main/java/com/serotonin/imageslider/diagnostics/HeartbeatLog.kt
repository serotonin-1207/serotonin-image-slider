package com.serotonin.imageslider.diagnostics

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 5분마다 살아 있음을 파일에 적는다.
 *
 * 이 태블릿은 밤사이 커널 패닉으로 꺼지는데 **몇 시에 죽는지를 모른다.**
 * 아침에 발견할 뿐이라 원인을 좁힐 수가 없었다. 기록이 끊긴 마지막 시각이
 * 곧 사망 시각이므로, 그것만 알아도 그 시각에 도는 다른 작업을 찾아볼 수 있다.
 *
 * 온도도 같이 적는다. 죽기 전에 온도가 오르면 발열이 원인이라는 뜻이고,
 * 평온하다가 갑자기 끊기면 발열은 아니다.
 *
 * ```
 * adb shell cat /sdcard/Android/data/com.serotonin.imageslider/files/diagnostics/heartbeat.log
 * ```
 *
 * 개인 정보는 남기지 않는다. 파일이 무한히 커지지 않도록 오래된 줄은 버린다.
 */
object HeartbeatLog {
    private const val MAX_LINES = 4_000
    private val stamp = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")

    fun record(context: Context) {
        runCatching {
            val app = context.applicationContext
            val battery = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val temperature = (battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1) / 10.0
            val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
            val power = app.getSystemService(PowerManager::class.java)
            val thermal = if (Build.VERSION.SDK_INT >= 29) power.currentThermalStatus else -1
            val screen = if (power.isInteractive) "켜짐" else "꺼짐"

            val line = "[%s] 배터리 %d%% %.1f°C %s · 열등급 %d · 화면 %s".format(
                LocalDateTime.now().format(stamp), level, temperature,
                if (plugged) "충전중" else "배터리", thermal, screen,
            )
            val directory = File(app.getExternalFilesDir(null), "diagnostics")
            directory.mkdirs()
            val file = File(directory, "heartbeat.log")
            file.appendText(line + "\n")
            val lines = file.readLines()
            if (lines.size > MAX_LINES) file.writeText(lines.takeLast(MAX_LINES / 2).joinToString("\n", postfix = "\n"))
        }
    }
}
