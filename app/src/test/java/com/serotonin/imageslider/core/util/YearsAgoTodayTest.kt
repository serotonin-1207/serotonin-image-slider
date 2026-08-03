package com.serotonin.imageslider.core.util

import com.serotonin.imageslider.domain.model.MediaRecord
import com.serotonin.imageslider.domain.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class YearsAgoTodayTest {

    private fun photo(name: String) = MediaRecord(
        id = name.hashCode().toLong(),
        folderId = 0,
        mediaType = MediaType.PHOTO,
        uri = "content://$name",
        displayName = name,
        mimeType = "image/jpeg",
        size = 1,
        modifiedAt = 0,
    )

    private val 오늘 = LocalDate.of(2026, 8, 3)

    @Test
    fun `같은 월일이면 몇 해 전인지 알려 준다`() {
        assertEquals(3, YearsAgoToday.yearsAgo(LocalDate.of(2023, 8, 3), 오늘))
        assertEquals(12, YearsAgoToday.yearsAgo(LocalDate.of(2014, 8, 3), 오늘))
    }

    @Test
    fun `월이나 일이 다르면 해당하지 않는다`() {
        assertNull(YearsAgoToday.yearsAgo(LocalDate.of(2023, 8, 4), 오늘))
        assertNull(YearsAgoToday.yearsAgo(LocalDate.of(2023, 7, 3), 오늘))
    }

    @Test
    fun `올해 찍은 사진은 몇 년 전이 아니다`() {
        assertNull(YearsAgoToday.yearsAgo(오늘, 오늘))
    }

    @Test
    fun `2월 29일 사진은 평년에 해당하지 않는다`() {
        // 억지로 2월 28일에 맞추면 그날 찍은 다른 사진과 섞여 오히려 헷갈린다.
        assertNull(YearsAgoToday.yearsAgo(LocalDate.of(2024, 2, 29), LocalDate.of(2026, 2, 28)))
        assertEquals(4, YearsAgoToday.yearsAgo(LocalDate.of(2024, 2, 29), LocalDate.of(2028, 2, 29)))
    }

    @Test
    fun `문구를 만든다`() {
        assertEquals("3년 전 오늘", YearsAgoToday.label(3))
    }

    @Test
    fun `일정 간격마다 오늘 사진을 끼워 넣는다`() {
        val base = (1..10).map { photo("사진$it") }
        val 오늘사진 = listOf(photo("추억"))

        val woven = YearsAgoToday.weave(base, 오늘사진, interval = 5)

        assertEquals(12, woven.size)
        assertEquals("추억", woven[5].displayName)
        assertEquals("추억", woven[11].displayName)
    }

    @Test
    fun `오늘 사진이 여러 장이면 돌아가며 나온다`() {
        val base = (1..6).map { photo("사진$it") }
        val 오늘사진 = listOf(photo("추억A"), photo("추억B"))

        val woven = YearsAgoToday.weave(base, 오늘사진, interval = 3)

        assertEquals("추억A", woven[3].displayName)
        assertEquals("추억B", woven[7].displayName)
    }

    @Test
    fun `끼울 사진이 없으면 목록이 그대로다`() {
        val base = (1..5).map { photo("사진$it") }
        assertEquals(base, YearsAgoToday.weave(base, emptyList()))
        assertEquals(base, YearsAgoToday.weave(base, listOf(photo("추억")), interval = 0))
    }

    @Test
    fun `원래 사진은 하나도 빠지지 않는다`() {
        val base = (1..25).map { photo("사진$it") }
        val woven = YearsAgoToday.weave(base, listOf(photo("추억")), interval = 7)
        assertTrue(base.all { original -> woven.any { it.uri == original.uri } })
    }
}
