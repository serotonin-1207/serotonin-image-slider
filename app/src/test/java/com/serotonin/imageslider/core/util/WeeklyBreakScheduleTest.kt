package com.serotonin.imageslider.core.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class WeeklyBreakScheduleTest {
    private val zone = ZoneId.of("Asia/Seoul")

    @Test fun weekdayBreakOnlyAppliesToSelectedDay() {
        val schedule = "1=08:00-16:00;3=09:00-12:00"
        assertTrue(WeeklyBreakSchedule.isOnBreak(ZonedDateTime.of(2026, 8, 3, 10, 0, 0, 0, zone), schedule))
        assertFalse(WeeklyBreakSchedule.isOnBreak(ZonedDateTime.of(2026, 8, 4, 10, 0, 0, 0, zone), schedule))
    }

    @Test fun overnightBreakContinuesIntoNextDay() {
        val schedule = "1=22:00-06:00"
        assertTrue(WeeklyBreakSchedule.isOnBreak(ZonedDateTime.of(2026, 8, 3, 23, 0, 0, 0, zone), schedule))
        assertTrue(WeeklyBreakSchedule.isOnBreak(ZonedDateTime.of(2026, 8, 4, 5, 0, 0, 0, zone), schedule))
        assertFalse(WeeklyBreakSchedule.isOnBreak(ZonedDateTime.of(2026, 8, 4, 7, 0, 0, 0, zone), schedule))
    }
}
