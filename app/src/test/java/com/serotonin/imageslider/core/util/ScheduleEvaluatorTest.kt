package com.serotonin.imageslider.core.util

import java.time.LocalTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleEvaluatorTest {
    @Test fun daytimeScheduleIncludesStartAndExcludesEnd() {
        assertTrue(ScheduleEvaluator.isActive(LocalTime.of(6, 0), LocalTime.of(6, 0), LocalTime.of(21, 0)))
        assertTrue(ScheduleEvaluator.isActive(LocalTime.of(12, 0), LocalTime.of(6, 0), LocalTime.of(21, 0)))
        assertFalse(ScheduleEvaluator.isActive(LocalTime.of(21, 0), LocalTime.of(6, 0), LocalTime.of(21, 0)))
    }

    @Test fun overnightScheduleCrossesMidnight() {
        assertTrue(ScheduleEvaluator.isActive(LocalTime.of(23, 0), LocalTime.of(20, 0), LocalTime.of(1, 0)))
        assertTrue(ScheduleEvaluator.isActive(LocalTime.of(0, 30), LocalTime.of(20, 0), LocalTime.of(1, 0)))
        assertFalse(ScheduleEvaluator.isActive(LocalTime.of(12, 0), LocalTime.of(20, 0), LocalTime.of(1, 0)))
    }

    @Test fun equalTimesRepresentAllDay() {
        assertTrue(ScheduleEvaluator.isActive(LocalTime.NOON, LocalTime.NOON, LocalTime.NOON))
    }

    @Test fun stringScheduleUsesSameEndExclusiveRule() {
        assertTrue(ScheduleEvaluator.isActive(LocalTime.of(20, 59), "06:00", "21:00") == true)
        assertFalse(ScheduleEvaluator.isActive(LocalTime.of(21, 0), "06:00", "21:00") == true)
    }

    @Test fun invalidStringScheduleDoesNotAccidentallyBlockPlayback() {
        assertTrue(ScheduleEvaluator.isActive(LocalTime.NOON, "invalid", "21:00") == null)
    }
}
