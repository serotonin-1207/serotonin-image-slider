package com.serotonin.imageslider.control

import android.content.Context
import android.content.Intent
import com.serotonin.imageslider.MainActivity
import com.serotonin.imageslider.SerotoninApplication
import com.serotonin.imageslider.scheduler.PlaybackScheduler
import com.serotonin.imageslider.service.MusicPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.serotonin.imageslider.service.RemoteControlService

object AppOperations {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableEnabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = mutableEnabled.asStateFlow()

    fun syncStatus(enabled: Boolean) {
        mutableEnabled.value = enabled
    }

    fun setEnabledAsync(context: Context, enabled: Boolean) {
        val app = context.applicationContext
        scope.launch { setEnabled(app, enabled) }
    }

    suspend fun setEnabled(context: Context, enabled: Boolean) {
        val app = context.applicationContext as SerotoninApplication
        val current = app.container.settingsRepository.settings.first()
        val updated = current.copy(operationsEnabled = enabled)
        app.container.settingsRepository.update(updated)
        mutableEnabled.value = enabled
        if (enabled) {
            PlaybackModeController.set(app, PlaybackMode.RULES)
            PlaybackScheduler(app).schedule(updated)
            AppStatusNotifier.show(app, updated)
        } else {
            PlaybackModeController.set(app, PlaybackMode.FORCE_STOPPED)
            PlaybackScheduler(app).cancelAll()
            app.stopService(Intent(app, MusicPlaybackService::class.java))
            // 「모든 기능 종료」는 앱까지 닫는다. 시간표에 따른 정지는 홈 화면으로만 돌아간다.
            app.sendBroadcast(
                Intent(MainActivity.ACTION_STOP_SLIDESHOW)
                    .setPackage(app.packageName)
                    .putExtra(MainActivity.EXTRA_CLOSE_APP, true),
            )
            AppStatusNotifier.cancel(app)
        }
        RemoteControlService.refreshNotification(app)
    }
}
