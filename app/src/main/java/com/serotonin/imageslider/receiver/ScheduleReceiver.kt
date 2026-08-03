package com.serotonin.imageslider.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.serotonin.imageslider.MainActivity
import com.serotonin.imageslider.SerotoninApplication
import com.serotonin.imageslider.scheduler.PlaybackScheduler
import com.serotonin.imageslider.service.MusicPlaybackService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import android.os.PowerManager
import com.serotonin.imageslider.control.PlaybackMode
import com.serotonin.imageslider.control.PlaybackModeController
import com.serotonin.imageslider.control.SlideshowLauncher
import com.serotonin.imageslider.core.util.ScheduleEvaluator
import com.serotonin.imageslider.core.util.ScreenOff
import com.serotonin.imageslider.diagnostics.MusicDiagnostics
import java.time.ZonedDateTime

class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val settings = (context.applicationContext as SerotoninApplication).container.settingsRepository.settings.first()
                if (settings.operationsEnabled) {
                    val followsRules = PlaybackModeController.current(context) == PlaybackMode.RULES
                    when (intent.action) {
                        PlaybackScheduler.PHOTO_START, PlaybackScheduler.PHOTO_STOP, PlaybackScheduler.PHOTO_BREAK_BOUNDARY -> if (followsRules) {
                            val active = settings.photoEnabled && ScheduleEvaluator.isActive(ZonedDateTime.now(), settings.photoStartTime, settings.photoEndTime, settings.photoBreakSchedule)
                            if (active) {
                            val wakeLock = context.getSystemService(PowerManager::class.java)
                                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Serotonin:ScheduledStart")
                            wakeLock.acquire(15_000)
                            try {
                                SlideshowLauncher.launch(context)
                            } finally {
                                if (wakeLock.isHeld) wakeLock.release()
                            }
                            } else {
                                context.sendBroadcast(Intent(MainActivity.ACTION_STOP_SLIDESHOW).setPackage(context.packageName))
                                // 가족이 없는 시간에 태블릿만 켜져 있으면 의미가 없다.
                                // 슬라이드쇼가 먼저 빠져나가도록 잠깐 기다린 뒤 화면을 끈다.
                                if (settings.screenOffOnBreak) {
                                    delay(700)
                                    ScreenOff.lockNow(context)
                                }
                            }
                        }
                        PlaybackScheduler.MUSIC_START, PlaybackScheduler.MUSIC_STOP, PlaybackScheduler.MUSIC_BREAK_BOUNDARY -> if (followsRules) {
                            val active = settings.musicEnabled && ScheduleEvaluator.isActive(ZonedDateTime.now(), settings.musicStartTime, settings.musicEndTime, settings.musicBreakSchedule)
                            MusicDiagnostics.record(
                                context,
                                "예약 ${intent.action?.substringAfterLast('.')} · 시간표 ${settings.musicStartTime}~${settings.musicEndTime} " +
                                    "휴식'${settings.musicBreakSchedule}' → ${if (active) "재생" else "정지"}",
                            )
                            MusicPlaybackService.send(context, if (active) MusicPlaybackService.ACTION_PLAY else MusicPlaybackService.ACTION_STOP)
                        }
                    }
                    PlaybackScheduler(context).scheduleAction(intent.action.orEmpty(), settings)
                }
            } finally { pending.finish() }
        }
    }
}
