package com.serotonin.imageslider.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

class VolumeScheduleTest {
    @Test
    fun `구간 안이면 그 크기를 쓴다`() {
        val text = "07:00-18:00=80"
        assertEquals(80, VolumeSchedule.volumeAt(text, LocalTime.of(12, 0), fallback = 30))
    }

    @Test
    fun `구간 밖이면 평소 값을 쓴다`() {
        val text = "07:00-18:00=80"
        assertEquals(30, VolumeSchedule.volumeAt(text, LocalTime.of(20, 0), fallback = 30))
    }

    @Test
    fun `시작 시각은 포함하고 끝 시각은 포함하지 않는다`() {
        val text = "07:00-18:00=80"
        assertEquals(80, VolumeSchedule.volumeAt(text, LocalTime.of(7, 0), fallback = 30))
        assertEquals(30, VolumeSchedule.volumeAt(text, LocalTime.of(18, 0), fallback = 30))
    }

    @Test
    fun `밤을 가로지르는 구간도 걸린다`() {
        val text = "22:00-07:00=20"
        assertEquals(20, VolumeSchedule.volumeAt(text, LocalTime.of(23, 30), fallback = 70))
        assertEquals(20, VolumeSchedule.volumeAt(text, LocalTime.of(2, 0), fallback = 70))
        assertEquals(70, VolumeSchedule.volumeAt(text, LocalTime.of(12, 0), fallback = 70))
    }

    @Test
    fun `겹치면 앞에 적은 것이 이긴다`() {
        val text = "09:00-12:00=90;08:00-18:00=40"
        assertEquals(90, VolumeSchedule.volumeAt(text, LocalTime.of(10, 0), fallback = 70))
        assertEquals(40, VolumeSchedule.volumeAt(text, LocalTime.of(15, 0), fallback = 70))
    }

    @Test
    fun `시작과 끝이 같으면 하루 종일이다`() {
        assertEquals(55, VolumeSchedule.volumeAt("00:00-00:00=55", LocalTime.of(3, 0), fallback = 70))
    }

    @Test
    fun `망가진 항목은 건너뛰고 나머지를 읽는다`() {
        val text = "이상한값;25:00-26:00=50;07:00-18:00=999;07:00-18:00=80"
        val entries = VolumeSchedule.parse(text)
        assertEquals(1, entries.size)
        assertEquals(80, entries.first().percent)
    }

    @Test
    fun `빈 값이면 평소 값을 그대로 쓴다`() {
        assertEquals(71, VolumeSchedule.volumeAt("", LocalTime.of(9, 0), fallback = 71))
    }

    @Test
    fun `저장하고 다시 읽어도 같다`() {
        val entries = listOf(
            VolumeSchedule.Entry(LocalTime.of(7, 0), LocalTime.of(18, 0), 80),
            VolumeSchedule.Entry(LocalTime.of(22, 0), LocalTime.of(7, 0), 20),
        )
        assertEquals(entries, VolumeSchedule.parse(VolumeSchedule.encode(entries)))
    }

    @Test
    fun `적용 중인 구간을 알려 준다`() {
        val text = "22:00-07:00=20"
        assertEquals(20, VolumeSchedule.activeEntry(text, LocalTime.of(23, 0))?.percent)
        assertNull(VolumeSchedule.activeEntry(text, LocalTime.of(12, 0)))
    }
}
