package com.serotonin.imageslider.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 새로 설치했을 때의 기본값을 고정한다.
 *
 * 1.7.0 부터는 실제 사용 중인 태블릿 설정을 기본값으로 삼는다.
 * 새로 설치한 지인도 손대지 않고 바로 쓸 수 있게 하려는 것이다.
 * 기본값을 바꾸면 이 테스트도 함께 고쳐야 한다.
 */
class AppSettingsTest {
    @Test fun defaultsMatchSpecification() {
        val settings = AppSettings()
        assertTrue(settings.operationsEnabled)
        assertTrue(settings.photoEnabled)
        assertTrue(settings.musicEnabled)
        assertEquals("07:00", settings.photoStartTime)
        assertEquals("22:00", settings.photoEndTime)
        assertEquals("07:00", settings.musicStartTime)
        assertEquals("22:00", settings.musicEndTime)
        assertEquals(PlaybackOrder.SHUFFLE, settings.photoOrder)
        assertEquals(PlaybackOrder.SHUFFLE, settings.musicOrder)
        assertEquals(ResumeMode.RESUME, settings.photoResumeMode)
        assertEquals(ResumeMode.RESUME, settings.musicResumeMode)
        assertEquals(7, settings.photoIntervalSeconds)
        assertEquals("GLOW_OUT", settings.transitionType)
        assertEquals(1_400L, settings.transitionDurationMs)
        assertEquals(RepeatMode.ALL, settings.musicRepeatMode)
        assertEquals(71, settings.musicVolumePercent)
        assertEquals(65, settings.videoVolumePercent)
        assertTrue(settings.showNowPlaying)
        assertTrue(settings.showPhotoProgress)
        assertTrue(settings.immersiveMode)
        assertTrue(settings.showPhotoDate)
        assertTrue(settings.showLocation)
        assertEquals(120, settings.calendarScalePercent)
        assertEquals(150, settings.weatherScalePercent)
    }

    @Test fun `개인 정보는 기본값에 넣지 않는다`() {
        val settings = AppSettings()
        // 지인에게 배포하는 APK 에 우리 가족 생년월일이 들어가면 안 된다.
        assertEquals("", settings.familyMembers)
        assertFalse(settings.showFamilyAges)
        assertTrue(settings.hiddenMediaUris.isEmpty())
        // 요일별 휴식은 집집마다 다르므로 비워 둔다.
        assertEquals("", settings.photoBreakSchedule)
        assertEquals("", settings.musicBreakSchedule)
    }
}
