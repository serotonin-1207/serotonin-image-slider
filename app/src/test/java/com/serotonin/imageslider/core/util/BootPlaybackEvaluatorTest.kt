package com.serotonin.imageslider.core.util

import com.serotonin.imageslider.domain.model.AppSettings
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BootPlaybackEvaluatorTest {
    private val zone = ZoneId.of("Asia/Seoul")

    @Test fun restoresBothMediaInsideOperatingHours() {
        val state = BootPlaybackEvaluator.evaluate(
            ZonedDateTime.of(2026, 8, 3, 7, 30, 0, 0, zone),
            AppSettings(),
        )
        assertTrue(state.photoActive)
        assertTrue(state.musicActive)
    }

    @Test fun weekdayBreakPreventsOnlyConfiguredMedia() {
        val state = BootPlaybackEvaluator.evaluate(
            ZonedDateTime.of(2026, 8, 3, 9, 15, 0, 0, zone),
            AppSettings(photoBreakSchedule = "1=08:05-16:25"),
        )
        assertFalse(state.photoActive)
        assertTrue(state.musicActive)
    }

    @Test fun doesNotRestoreOutsideOperatingHours() {
        val state = BootPlaybackEvaluator.evaluate(
            ZonedDateTime.of(2026, 8, 3, 22, 1, 0, 0, zone),
            AppSettings(),
        )
        assertFalse(state.photoActive)
        assertFalse(state.musicActive)
    }
}
