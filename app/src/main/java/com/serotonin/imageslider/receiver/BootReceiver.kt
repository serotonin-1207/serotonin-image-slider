package com.serotonin.imageslider.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.serotonin.imageslider.SerotoninApplication
import com.serotonin.imageslider.scheduler.PlaybackScheduler
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import com.serotonin.imageslider.control.AppStatusNotifier
import androidx.core.content.ContextCompat
import com.serotonin.imageslider.diagnostics.BootDiagnostics
import com.serotonin.imageslider.service.RemoteControlService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val settings = (context.applicationContext as SerotoninApplication).container.settingsRepository.settings.first()
                BootDiagnostics.record(context, "부팅 이벤트 수신", "action=${intent.action} operations=${settings.operationsEnabled} autoStart=${settings.autoStartOnBoot}")
                startRemoteControl(context)
                if (settings.operationsEnabled) {
                    PlaybackScheduler(context).schedule(settings)
                    AppStatusNotifier.show(context, settings)
                    if (settings.autoStartOnBoot) {
                        BootRecoveryReceiver.schedule(context, intent.action.orEmpty(), RECOVERY_DELAY_MS)
                    }
                } else if (!settings.operationsEnabled) {
                    PlaybackScheduler(context).cancelAll()
                    AppStatusNotifier.cancel(context)
                }
            } catch (error: Throwable) {
                BootDiagnostics.record(context, "부팅 처리 실패", "${error.javaClass.simpleName}: ${error.message}")
            } finally { pending.finish() }
        }
    }

    private fun startRemoteControl(context: Context) {
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, RemoteControlService::class.java).setAction(RemoteControlService.ACTION_START),
            )
        }.onFailure { error ->
            BootDiagnostics.record(context, "원격 서버 복구 실패", "${error.javaClass.simpleName}: ${error.message}")
        }
    }

    companion object {
        private const val RECOVERY_DELAY_MS = 10_000L
    }
}
