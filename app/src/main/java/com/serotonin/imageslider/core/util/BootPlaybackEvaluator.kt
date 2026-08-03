package com.serotonin.imageslider.core.util

import com.serotonin.imageslider.domain.model.AppSettings
import java.time.ZonedDateTime

data class BootPlaybackState(
    val photoActive: Boolean,
    val musicActive: Boolean,
)

/** Calculates the schedule state that must be restored after Android restarts. */
object BootPlaybackEvaluator {
    fun evaluate(now: ZonedDateTime, settings: AppSettings): BootPlaybackState = BootPlaybackState(
        photoActive = settings.operationsEnabled && settings.photoEnabled && ScheduleEvaluator.isActive(
            now,
            settings.photoStartTime,
            settings.photoEndTime,
            settings.photoBreakSchedule,
        ),
        musicActive = settings.operationsEnabled && settings.musicEnabled && ScheduleEvaluator.isActive(
            now,
            settings.musicStartTime,
            settings.musicEndTime,
            settings.musicBreakSchedule,
        ),
    )
}
