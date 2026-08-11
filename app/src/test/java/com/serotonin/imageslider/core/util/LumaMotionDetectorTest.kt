package com.serotonin.imageslider.core.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LumaMotionDetectorTest {
    @Test fun ignoresAnUnchangedScene() {
        val detector = LumaMotionDetector(columns = 10, rows = 10)
        assertFalse(detector.observe(IntArray(100) { 80 }))
        assertFalse(detector.observe(IntArray(100) { 80 }))
    }

    @Test fun detectsOneLargeMovement() {
        val detector = LumaMotionDetector(columns = 10, rows = 10)
        assertFalse(detector.observe(IntArray(100) { 60 }))
        assertTrue(detector.observe(IntArray(100) { if (it < 20) 120 else 60 }))
    }

    @Test fun requiresTwoModerateChanges() {
        val detector = LumaMotionDetector(columns = 10, rows = 10)
        assertFalse(detector.observe(IntArray(100) { 60 }))
        assertFalse(detector.observe(IntArray(100) { if (it < 8) 90 else 60 }))
        assertTrue(detector.observe(IntArray(100) { if (it in 8..15) 90 else 60 }))
    }
}
