package com.serotonin.imageslider.core.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresenceTimeoutTest {
    @Test fun protectsOnlyAfterConfiguredAbsence() {
        val start = 1_000_000L
        assertFalse(PresenceTimeout.shouldProtect(start, start + 29 * 60_000L + 59_999L, 30))
        assertTrue(PresenceTimeout.shouldProtect(start, start + 30 * 60_000L, 30))
    }

    @Test fun detectionResetsTheDeadline() {
        val now = 9_000_000L
        assertFalse(PresenceTimeout.shouldProtect(now - 5_000L, now, 30))
    }
}
