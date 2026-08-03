package com.serotonin.imageslider.backup

import com.serotonin.imageslider.domain.model.AppSettings
import com.serotonin.imageslider.domain.model.PhotoDisplayMode
import com.serotonin.imageslider.domain.model.PlaybackOrder
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.reflect.full.memberProperties

/**
 * 설정 백업은 롬을 다시 올린 뒤 되돌리는 유일한 수단이다.
 * 항목이 하나라도 빠지면 복원할 때 조용히 사라지므로 반드시 검사한다.
 */
class SettingsBackupCodecTest {

    /** 백업에 담지 않아도 되는 항목. 뺀 이유를 함께 적는다. */
    private val intentionallyExcluded = setOf(
        // 기기마다 다시 판단해야 하는 운영 상태. 복원 대상이 아니다.
        "operationsEnabled",
    )

    @Test
    fun `모든 설정 항목이 백업에 담긴다`() {
        val encoded = SettingsBackupCodec.encode(AppSettings())
        val missing = AppSettings::class.memberProperties
            .map { it.name }
            .filterNot { it in intentionallyExcluded }
            .filterNot { encoded.contains("\"$it\"") }
        assertEquals("백업에서 빠진 설정 항목", emptyList<String>(), missing)
    }

    @Test
    fun `저장했다가 되돌리면 값이 그대로다`() {
        val original = AppSettings(
            photoStartTime = "07:30",
            photoEndTime = "21:40",
            photoIntervalSeconds = 9,
            transitionType = "MOSAIC_RANDOM",
            musicVolumePercent = 55,
            videoVolumePercent = 40,
            photoDisplayMode = PhotoDisplayMode.FILL_CROP,
            photoOrder = PlaybackOrder.SEQUENTIAL,
            weatherCity = "부산",
            weatherScalePercent = 260,
            photoBreakSchedule = "1=08:00-16:00",
            showFamilyAges = true,
            familyMembers = "할머니|1945-03-20|1|L;손자|2014-08-25|0",
            showBirthdayGreeting = false,
            hiddenMediaUris = setOf("content://a", "content://b"),
        )
        val restored = SettingsBackupCodec.decode(SettingsBackupCodec.encode(original), AppSettings())
        assertEquals(original, restored.copy(operationsEnabled = original.operationsEnabled))
    }

    @Test
    fun `가족 정보가 백업과 복원에서 유지된다`() {
        val original = AppSettings(
            showFamilyAges = true,
            familyMembers = "아빠|1980-05-10|1;엄마|1982-09-01|0|L",
            showBirthdayGreeting = true,
        )
        val restored = SettingsBackupCodec.decode(SettingsBackupCodec.encode(original), AppSettings())
        assertEquals(original.familyMembers, restored.familyMembers)
        assertEquals(original.showFamilyAges, restored.showFamilyAges)
        assertEquals(original.showBirthdayGreeting, restored.showBirthdayGreeting)
    }

    @Test
    fun `날씨 크기를 300까지 복원한다`() {
        val original = AppSettings(weatherScalePercent = 300)
        val restored = SettingsBackupCodec.decode(SettingsBackupCodec.encode(original), AppSettings())
        assertEquals(300, restored.weatherScalePercent)
    }
}
