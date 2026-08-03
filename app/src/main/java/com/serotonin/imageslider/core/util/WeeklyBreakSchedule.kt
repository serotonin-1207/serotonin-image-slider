package com.serotonin.imageslider.core.util

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime

data class DailyBreak(val start: LocalTime, val end: LocalTime)

object WeeklyBreakSchedule {
    fun parse(text: String): Map<Int, DailyBreak> = text.split(';').mapNotNull { entry ->
        val (dayText, rangeText) = entry.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        val (startText, endText) = rangeText.split('-', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        val day = dayText.toIntOrNull()?.takeIf { it in 1..7 } ?: return@mapNotNull null
        val start = runCatching { LocalTime.parse(startText) }.getOrNull() ?: return@mapNotNull null
        val end = runCatching { LocalTime.parse(endText) }.getOrNull() ?: return@mapNotNull null
        day to DailyBreak(start, end)
    }.toMap()

    fun encode(values: Map<Int, DailyBreak>): String = values.toSortedMap().entries.joinToString(";") { (day, value) ->
        "$day=${value.start}-${value.end}"
    }

    fun isOnBreak(now: ZonedDateTime, text: String): Boolean {
        val values = parse(text)
        val today = now.dayOfWeek.value
        val time = now.toLocalTime()
        values[today]?.let { value ->
            if (value.start == value.end) return true
            if (value.start < value.end && time >= value.start && time < value.end) return true
            if (value.start > value.end && time >= value.start) return true
        }
        val previous = if (today == DayOfWeek.MONDAY.value) 7 else today - 1
        return values[previous]?.let { it.start > it.end && time < it.end } == true
    }

    fun nextBoundary(now: ZonedDateTime, text: String): ZonedDateTime? {
        val values = parse(text)
        return buildList {
            for (offset in 0..7) {
                val date = now.toLocalDate().plusDays(offset.toLong())
                values[date.dayOfWeek.value]?.let { value ->
                    add(date.atTime(value.start).atZone(now.zone))
                    val endDate = if (value.start > value.end) date.plusDays(1) else date
                    add(endDate.atTime(value.end).atZone(now.zone))
                }
            }
        }.filter { it.isAfter(now) }.minOrNull()
    }
}
