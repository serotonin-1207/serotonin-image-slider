package com.serotonin.imageslider.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.serotonin.imageslider.domain.model.AppSettings
import com.serotonin.imageslider.receiver.ScheduleReceiver
import com.serotonin.imageslider.core.util.WeeklyBreakSchedule
import java.time.*

class PlaybackScheduler(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun schedule(settings: AppSettings) {
        if (!settings.operationsEnabled) return cancelAll()
        scheduleAction(PHOTO_START, settings)
        scheduleAction(PHOTO_STOP, settings)
        scheduleAction(MUSIC_START, settings)
        scheduleAction(MUSIC_STOP, settings)
        scheduleAction(PHOTO_BREAK_BOUNDARY, settings)
        scheduleAction(MUSIC_BREAK_BOUNDARY, settings)
    }

    fun scheduleAction(action: String, settings: AppSettings) {
        if (action == PHOTO_BREAK_BOUNDARY || action == MUSIC_BREAK_BOUNDARY) {
            val enabled = if (action == PHOTO_BREAK_BOUNDARY) settings.photoEnabled else settings.musicEnabled
            val schedule = if (action == PHOTO_BREAK_BOUNDARY) settings.photoBreakSchedule else settings.musicBreakSchedule
            val next = WeeklyBreakSchedule.nextBoundary(ZonedDateTime.now(), schedule)
            if (settings.operationsEnabled && enabled && next != null) scheduleAt(action, next) else cancel(action)
            return
        }
        val time = when (action) {
            PHOTO_START -> settings.photoStartTime.takeIf { settings.photoEnabled }
            PHOTO_STOP -> settings.photoEndTime.takeIf { settings.photoEnabled }
            MUSIC_START -> settings.musicStartTime.takeIf { settings.musicEnabled }
            MUSIC_STOP -> settings.musicEndTime.takeIf { settings.musicEnabled }
            else -> null
        }
        if (settings.operationsEnabled && time != null) scheduleBoundary(action, time) else cancel(action)
    }

    fun cancelAll() {
        listOf(PHOTO_START, PHOTO_STOP, MUSIC_START, MUSIC_STOP, PHOTO_BREAK_BOUNDARY, MUSIC_BREAK_BOUNDARY).forEach(::cancel)
    }

    private fun cancel(action: String) {
        val intent = Intent(context, ScheduleReceiver::class.java).setAction(action)
        val pending = PendingIntent.getBroadcast(context, action.hashCode(), intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if (pending != null) alarms.cancel(pending)
    }

    private fun scheduleBoundary(action: String, timeText: String) {
        val time = runCatching { LocalTime.parse(timeText) }.getOrDefault(LocalTime.of(6, 0))
        val now = ZonedDateTime.now()
        var next = now.toLocalDate().atTime(time).atZone(now.zone)
        if (!next.isAfter(now)) next = next.plusDays(1)
        scheduleAt(action, next)
    }

    private fun scheduleAt(action: String, next: ZonedDateTime) {
        val intent = Intent(context, ScheduleReceiver::class.java).setAction(action)
        val pending = PendingIntent.getBroadcast(context, action.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pending)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pending)
    }

    companion object {
        const val PHOTO_START = "com.serotonin.imageslider.PHOTO_START"
        const val PHOTO_STOP = "com.serotonin.imageslider.PHOTO_STOP"
        const val MUSIC_START = "com.serotonin.imageslider.MUSIC_START"
        const val MUSIC_STOP = "com.serotonin.imageslider.MUSIC_STOP"
        const val PHOTO_BREAK_BOUNDARY = "com.serotonin.imageslider.PHOTO_BREAK_BOUNDARY"
        const val MUSIC_BREAK_BOUNDARY = "com.serotonin.imageslider.MUSIC_BREAK_BOUNDARY"
    }
}
