package com.serotonin.imageslider.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import com.serotonin.imageslider.MainActivity
import com.serotonin.imageslider.SerotoninApplication
import com.serotonin.imageslider.control.PlaybackMode
import com.serotonin.imageslider.control.PlaybackModeController
import com.serotonin.imageslider.control.SlideshowLauncher
import com.serotonin.imageslider.core.util.BootPlaybackEvaluator
import com.serotonin.imageslider.diagnostics.BootDiagnostics
import com.serotonin.imageslider.service.MusicPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

class BootRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RECOVER) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val wakeLock = context.getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Serotonin:BootRecovery")
            wakeLock.acquire(30_000)
            try {
                val app = context.applicationContext as SerotoninApplication
                val settings = app.container.settingsRepository.settings.first()
                val trigger = intent.getStringExtra(EXTRA_TRIGGER).orEmpty().ifBlank { "unknown" }
                if (!settings.operationsEnabled || !settings.autoStartOnBoot) {
                    BootDiagnostics.record(context, "복구 생략", "trigger=$trigger operations=${settings.operationsEnabled} autoStart=${settings.autoStartOnBoot}")
                    return@launch
                }

                val scheduled = BootPlaybackEvaluator.evaluate(ZonedDateTime.now(), settings)
                val state = when (PlaybackModeController.current(context)) {
                    PlaybackMode.RULES -> scheduled
                    PlaybackMode.FORCE_RUNNING -> scheduled.copy(
                        photoActive = settings.photoEnabled,
                        musicActive = settings.musicEnabled,
                    )
                    PlaybackMode.FORCE_STOPPED -> scheduled.copy(photoActive = false, musicActive = false)
                }

                if (state.photoActive) SlideshowLauncher.launch(context)
                else context.sendBroadcast(Intent(MainActivity.ACTION_STOP_SLIDESHOW).setPackage(context.packageName))
                MusicPlaybackService.send(
                    context,
                    if (state.musicActive) MusicPlaybackService.ACTION_PLAY else MusicPlaybackService.ACTION_STOP,
                )
                BootDiagnostics.record(
                    context,
                    "부팅 복구 실행",
                    "trigger=$trigger mode=${PlaybackModeController.current(context)} photo=${state.photoActive} music=${state.musicActive}",
                )
            } catch (error: Throwable) {
                BootDiagnostics.record(context, "부팅 복구 실패", "${error.javaClass.simpleName}: ${error.message}")
            } finally {
                if (wakeLock.isHeld) wakeLock.release()
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_RECOVER = "com.serotonin.imageslider.BOOT_RECOVER"
        private const val EXTRA_TRIGGER = "trigger"
        private const val REQUEST_CODE = 7_001

        fun schedule(context: Context, trigger: String, delayMs: Long = 10_000L) {
            val app = context.applicationContext
            val intent = Intent(app, BootRecoveryReceiver::class.java)
                .setAction(ACTION_RECOVER)
                .putExtra(EXTRA_TRIGGER, trigger)
            val pending = PendingIntent.getBroadcast(
                app,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val alarms = app.getSystemService(AlarmManager::class.java)
            val at = SystemClock.elapsedRealtime() + delayMs
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms()) {
                alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pending)
            } else {
                alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pending)
            }
            BootDiagnostics.record(app, "복구 예약", "trigger=$trigger delayMs=$delayMs")
        }
    }
}
