package com.serotonin.imageslider.core.util

import java.time.LocalTime
import java.time.ZonedDateTime

object ScheduleEvaluator {
    fun isActive(now: LocalTime, start: LocalTime, end: LocalTime): Boolean = when {
        start == end -> true
        start < end -> now >= start && now < end
        else -> now >= start || now < end
    }

    fun isActive(now: LocalTime, start: String, end: String): Boolean? {
        val parsedStart = runCatching { LocalTime.parse(start) }.getOrNull() ?: return null
        val parsedEnd = runCatching { LocalTime.parse(end) }.getOrNull() ?: return null
        return isActive(now, parsedStart, parsedEnd)
    }

    fun isActive(now: ZonedDateTime, start: String, end: String, breakSchedule: String): Boolean =
        isActive(now.toLocalTime(), start, end) != false && !WeeklyBreakSchedule.isOnBreak(now, breakSchedule)
}
