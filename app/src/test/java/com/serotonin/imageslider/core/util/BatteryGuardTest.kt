package com.serotonin.imageslider.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryGuardTest {
    @Test
    fun `충전 중이 아니고 잔량이 바닥이면 쉰다`() {
        assertTrue(BatteryGuard.shouldRest(resting = false, level = 15, charging = false))
        assertTrue(BatteryGuard.shouldRest(resting = false, level = 8, charging = false))
    }

    @Test
    fun `충전 중이면 잔량이 낮아도 멈추지 않는다`() {
        assertFalse(BatteryGuard.shouldRest(resting = false, level = 10, charging = true))
    }

    @Test
    fun `잔량이 넉넉하면 그냥 돈다`() {
        assertFalse(BatteryGuard.shouldRest(resting = false, level = 60, charging = false))
    }

    @Test
    fun `한 번 쉬면 되돌아오는 값까지 채워야 다시 시작한다`() {
        // 멈춘 값 근처에서 켜졌다 꺼졌다 하지 않게 하려는 것이 핵심이다.
        assertTrue(BatteryGuard.shouldRest(resting = true, level = 20, charging = true))
        assertTrue(BatteryGuard.shouldRest(resting = true, level = 39, charging = true))
        assertFalse(BatteryGuard.shouldRest(resting = true, level = 40, charging = true))
    }

    @Test
    fun `잔량을 읽지 못하면 상태를 바꾸지 않는다`() {
        assertFalse(BatteryGuard.shouldRest(resting = false, level = -1, charging = false))
        assertTrue(BatteryGuard.shouldRest(resting = true, level = -1, charging = true))
    }

    @Test
    fun `되돌아오는 값이 멈추는 값보다 낮으면 끌어올린다`() {
        assertEquals(25, BatteryGuard.normalizeResume(stopPercent = 20, resumePercent = 10))
        assertEquals(60, BatteryGuard.normalizeResume(stopPercent = 20, resumePercent = 60))
    }

    @Test
    fun `되돌아오는 값을 낮게 지정해도 반복 켜짐이 생기지 않는다`() {
        // 사용자가 멈춤 30 · 복귀 30 처럼 붙여 놓아도 안전해야 한다.
        val stop = 30
        val resume = 30
        assertTrue(BatteryGuard.shouldRest(resting = false, level = 30, charging = false, stopPercent = stop, resumePercent = resume))
        assertTrue(BatteryGuard.shouldRest(resting = true, level = 30, charging = true, stopPercent = stop, resumePercent = resume))
        assertFalse(BatteryGuard.shouldRest(resting = true, level = 35, charging = true, stopPercent = stop, resumePercent = resume))
    }

    @Test
    fun `안내 문구가 충전 여부에 따라 달라진다`() {
        assertTrue(BatteryGuard.message(12, charging = false, resumePercent = 40).contains("충전기를 꽂아"))
        assertTrue(BatteryGuard.message(22, charging = true, resumePercent = 40).contains("40%"))
    }
}
