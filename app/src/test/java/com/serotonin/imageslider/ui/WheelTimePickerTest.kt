package com.serotonin.imageslider.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 끝없이 도는 시간 휠의 이동 거리 계산.
 *
 * 실제 굴리는 동작은 기기에서 확인해야 하지만, 어느 쪽으로 몇 칸 도는지는 여기서 검사한다.
 */
class WheelTimePickerTest {

    private val 분 = 60
    private val 시 = 24

    @Test
    fun `같은 값이면 움직이지 않는다`() {
        assertEquals(0, wheelStep(currentIndex = 30_000, target = 0, count = 분))
        assertEquals(0, wheelStep(currentIndex = 30_007, target = 7, count = 분))
    }

    @Test
    fun `59분에서 0분으로는 한 칸만 앞으로 간다`() {
        // 뒤로 59칸 돌아가지 않는다. 한 바퀴 넘어가는 것이 자연스럽다.
        assertEquals(1, wheelStep(currentIndex = 30_059, target = 0, count = 분))
    }

    @Test
    fun `0분에서 59분으로는 한 칸만 뒤로 간다`() {
        assertEquals(-1, wheelStep(currentIndex = 30_000, target = 59, count = 분))
    }

    @Test
    fun `가까운 쪽을 고른다`() {
        assertEquals(10, wheelStep(currentIndex = 30_000, target = 10, count = 분))
        assertEquals(-10, wheelStep(currentIndex = 30_000, target = 50, count = 분))
    }

    @Test
    fun `23시에서 0시로도 한 칸만 넘어간다`() {
        assertEquals(1, wheelStep(currentIndex = 12_023, target = 0, count = 시))
        assertEquals(-1, wheelStep(currentIndex = 12_000, target = 23, count = 시))
    }

    @Test
    fun `반 바퀴 거리는 앞으로 간다`() {
        // 60의 절반인 30칸은 어느 쪽이든 같은 거리라서 앞으로 가는 쪽으로 정해 둔다.
        assertEquals(30, wheelStep(currentIndex = 30_000, target = 30, count = 분))
        assertEquals(12, wheelStep(currentIndex = 12_000, target = 12, count = 시))
    }

    @Test
    fun `이동한 뒤에는 목표 값이 가운데 온다`() {
        // 실제 사용처와 같은 방식으로 확인한다.
        for (start in 0 until 분) {
            for (target in 0 until 분) {
                val index = 30_000 + start
                val moved = index + wheelStep(index, target, 분)
                assertEquals(target, Math.floorMod(moved, 분))
            }
        }
    }
}
