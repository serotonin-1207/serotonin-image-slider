package com.serotonin.imageslider.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FamilyAgesTest {

    private val 할머니 = FamilyMember("할머니", LocalDate.of(1945, 3, 20))
    private val 손자 = FamilyMember("손자", LocalDate.of(2014, 8, 25))

    @Test
    fun `세는 나이는 태어난 해에 한 살이다`() {
        assertEquals(1, FamilyAges.koreanAgeAt(손자, LocalDate.of(2014, 12, 31)))
    }

    @Test
    fun `해가 바뀌면 생일과 무관하게 한 살이 늘어난다`() {
        // 생일 전인 1월에도 이미 두 살이다.
        assertEquals(2, FamilyAges.koreanAgeAt(손자, LocalDate.of(2015, 1, 1)))
        assertEquals(2, FamilyAges.koreanAgeAt(손자, LocalDate.of(2015, 12, 31)))
    }

    @Test
    fun `촬영일이 태어나기 전이면 나이를 계산하지 않는다`() {
        assertNull(FamilyAges.koreanAgeAt(손자, LocalDate.of(2010, 5, 1)))
    }

    @Test
    fun `생일 당일도 태어나기 전이 아니다`() {
        assertEquals(1, FamilyAges.koreanAgeAt(손자, 손자.birthDate))
    }

    @Test
    fun `인코딩한 뒤 디코딩하면 원래 목록과 같다`() {
        val members = listOf(할머니, 손자)
        assertEquals(members, FamilyAges.decode(FamilyAges.encode(members)))
    }

    @Test
    fun `빈 문자열은 빈 목록이 된다`() {
        assertTrue(FamilyAges.decode("").isEmpty())
    }

    @Test
    fun `깨진 항목은 건너뛰고 정상 항목만 읽는다`() {
        val decoded = FamilyAges.decode("할머니|1945-03-20;망가진항목;이름없음|;|2000-01-01;손자|2014-08-25")
        assertEquals(listOf(할머니, 손자), decoded)
    }

    @Test
    fun `이름에서 구분자를 제거한다`() {
        assertEquals("가족이름", FamilyAges.sanitizeName(" 가족;이름| "))
    }

    @Test
    fun `이름 길이를 제한한다`() {
        assertEquals(FamilyAges.MAX_NAME_LENGTH, FamilyAges.sanitizeName("가".repeat(50)).length)
    }

    @Test
    fun `저장 인원 수를 제한한다`() {
        val many = (1..30).map { FamilyMember("가족$it", LocalDate.of(2000, 1, 1)) }
        assertEquals(FamilyAges.MAX_MEMBERS, FamilyAges.decode(FamilyAges.encode(many)).size)
    }

    @Test
    fun `촬영일 기준 나이 목록을 만든다`() {
        val 설명 = FamilyAges.describeAges(listOf(할머니, 손자), LocalDate.of(2020, 6, 1))
        assertEquals(listOf("할머니 76살", "손자 7살"), 설명)
    }

    @Test
    fun `두 살 미만은 출생일을 포함한 일수로 표시한다`() {
        val 아기 = FamilyMember("아기", LocalDate.of(2024, 1, 1))

        assertEquals(listOf("아기 1일"), FamilyAges.describeAges(listOf(아기), 아기.birthDate))
        assertEquals(listOf("아기 102일"), FamilyAges.describeAges(listOf(아기), LocalDate.of(2024, 4, 11)))
    }

    @Test
    fun `두 번째 생일부터는 기존 세는나이로 표시한다`() {
        val 아기 = FamilyMember("아기", LocalDate.of(2024, 1, 1))

        assertEquals(listOf("아기 3살"), FamilyAges.describeAges(listOf(아기), LocalDate.of(2026, 1, 1)))
    }

    @Test
    fun `아직 태어나지 않은 사람은 나이 목록에서 빠진다`() {
        val 설명 = FamilyAges.describeAges(listOf(할머니, 손자), LocalDate.of(2000, 6, 1))
        assertEquals(listOf("할머니 56살"), 설명)
    }

    @Test
    fun `같은 월일이면 생일로 인식한다`() {
        assertEquals(listOf("손자"), FamilyAges.birthdayNames(listOf(할머니, 손자), LocalDate.of(2026, 8, 25)))
    }

    @Test
    fun `생일 알림은 30일 전부터 당일까지만 나온다`() {
        val 아빠 = FamilyMember("아빠", LocalDate.of(1980, 5, 10), birthdayAlert = true)

        assertNull(FamilyAges.daysUntilBirthday(아빠, LocalDate.of(2026, 4, 9)))   // 31일 전 - 아직
        assertEquals(30, FamilyAges.daysUntilBirthday(아빠, LocalDate.of(2026, 4, 10)))
        assertEquals(1, FamilyAges.daysUntilBirthday(아빠, LocalDate.of(2026, 5, 9)))
        assertEquals(0, FamilyAges.daysUntilBirthday(아빠, LocalDate.of(2026, 5, 10)))  // 당일
        assertNull(FamilyAges.daysUntilBirthday(아빠, LocalDate.of(2026, 5, 11)))  // 지나면 사라짐
    }

    @Test
    fun `알림을 켜지 않은 사람은 예고가 나오지 않는다`() {
        val 아빠 = FamilyMember("아빠", LocalDate.of(1980, 5, 10), birthdayAlert = false)
        assertNull(FamilyAges.daysUntilBirthday(아빠, LocalDate.of(2026, 5, 9)))
    }

    @Test
    fun `연말에 생일이면 다음 해 생일까지 계산한다`() {
        val 아기 = FamilyMember("아기", LocalDate.of(2020, 1, 2), birthdayAlert = true)
        assertEquals(3, FamilyAges.daysUntilBirthday(아기, LocalDate.of(2025, 12, 30)))
    }

    @Test
    fun `생일 예고 문구를 만든다`() {
        val 아빠 = FamilyMember("아빠", LocalDate.of(1980, 5, 10), birthdayAlert = true)
        val 엄마 = FamilyMember("엄마", LocalDate.of(1982, 9, 1), birthdayAlert = true)

        assertEquals(listOf("🎈 D-2  아빠의 생일"), FamilyAges.birthdayNotices(listOf(아빠, 엄마), LocalDate.of(2026, 5, 8)))
        assertEquals(listOf("🎂 D-DAY  오늘은 아빠의 생일입니다"), FamilyAges.birthdayNotices(listOf(아빠, 엄마), LocalDate.of(2026, 5, 10)))
    }

    @Test
    fun `생일 알림 설정이 저장하고 읽어도 유지된다`() {
        val members = listOf(
            FamilyMember("아빠", LocalDate.of(1980, 5, 10), birthdayAlert = true),
            FamilyMember("엄마", LocalDate.of(1982, 9, 1), birthdayAlert = false),
        )
        assertEquals(members, FamilyAges.decode(FamilyAges.encode(members)))
    }

    @Test
    fun `예전에 저장한 두 칸짜리 항목은 알림이 꺼진 상태로 읽힌다`() {
        val decoded = FamilyAges.decode("아빠|1980-05-10")
        assertEquals(listOf(FamilyMember("아빠", LocalDate.of(1980, 5, 10), birthdayAlert = false)), decoded)
    }

    @Test
    fun `음력 설정이 저장하고 읽어도 유지된다`() {
        val members = listOf(
            FamilyMember("할아버지", LocalDate.of(1940, 3, 15), birthdayAlert = true, lunarBirthday = true),
            FamilyMember("손녀", LocalDate.of(2015, 7, 7), birthdayAlert = false, lunarBirthday = true),
            FamilyMember("아빠", LocalDate.of(1980, 5, 10), birthdayAlert = true, lunarBirthday = false),
        )
        assertEquals(members, FamilyAges.decode(FamilyAges.encode(members)))
    }

    @Test
    fun `양력 생일은 그 해 같은 월일이 된다`() {
        val 아빠 = FamilyMember("아빠", LocalDate.of(1980, 5, 10))
        assertEquals(LocalDate.of(2026, 5, 10), FamilyAges.birthdayInYear(아빠, 2026))
    }

    @Test
    fun `2월 29일 생일은 평년에 2월 28일로 본다`() {
        val 윤이 = FamilyMember("윤이", LocalDate.of(2000, 2, 29))
        assertEquals(LocalDate.of(2028, 2, 29), FamilyAges.birthdayInYear(윤이, 2028))
        // java.time 은 윤일을 그 해 마지막 날인 2월 28일로 맞춘다. 평년에도 하루는 챙긴다.
        assertEquals(LocalDate.of(2026, 2, 28), FamilyAges.birthdayInYear(윤이, 2026))
    }

    @Test
    fun `생일이 아닌 날에는 아무도 없다`() {
        assertTrue(FamilyAges.birthdayNames(listOf(할머니, 손자), LocalDate.of(2026, 8, 26)).isEmpty())
    }

    // ── 「생일 전에만 보이기」 ──────────────────────────────────

    private val 이모 = FamilyMember("이모", LocalDate.of(1980, 5, 10), beforeBirthdayOnly = true)

    @Test
    fun `생일 전에만 보이기 설정이 저장하고 읽어도 유지된다`() {
        val members = listOf(
            FamilyMember("이모", LocalDate.of(1980, 5, 10), beforeBirthdayOnly = true),
            FamilyMember("삼촌", LocalDate.of(1975, 2, 3), birthdayAlert = true, lunarBirthday = true, beforeBirthdayOnly = true),
            FamilyMember("손자", LocalDate.of(2014, 8, 25)),
        )
        assertEquals(members, FamilyAges.decode(FamilyAges.encode(members)))
    }

    @Test
    fun `예전에 저장한 L 한 글자는 음력으로만 읽힌다`() {
        val decoded = FamilyAges.decode("할아버지|1940-03-15|1|L")
        assertEquals(
            listOf(FamilyMember("할아버지", LocalDate.of(1940, 3, 15), birthdayAlert = true, lunarBirthday = true, beforeBirthdayOnly = false)),
            decoded,
        )
    }

    @Test
    fun `생일 전에만 보이기를 켜면 촬영일 나이 목록에서 빠진다`() {
        val 설명 = FamilyAges.describeAges(listOf(할머니, 이모, 손자), LocalDate.of(2020, 6, 1))
        assertEquals(listOf("할머니 76살", "손자 7살"), 설명)
    }

    @Test
    fun `생일 전에만 보이기는 30일 전부터 나오고 지나면 사라진다`() {
        assertTrue(FamilyAges.birthdayCountdowns(listOf(이모), LocalDate.of(2026, 4, 9)).isEmpty())   // 31일 전
        assertEquals(1, FamilyAges.birthdayCountdowns(listOf(이모), LocalDate.of(2026, 4, 10)).size)  // 30일 전
        assertEquals(1, FamilyAges.birthdayCountdowns(listOf(이모), LocalDate.of(2026, 5, 10)).size)  // 당일
        assertTrue(FamilyAges.birthdayCountdowns(listOf(이모), LocalDate.of(2026, 5, 11)).isEmpty())  // 지난 뒤
    }

    @Test
    fun `생일 전에만 보이기 문구는 생일 날짜와 그 해 나이를 보여 준다`() {
        assertEquals(
            listOf("🎁 D-20  이모 생일 5월 10일 · 올해 47살"),
            FamilyAges.birthdayCountdowns(listOf(이모), LocalDate.of(2026, 4, 20)),
        )
        assertEquals(
            listOf("🎂 D-DAY  오늘은 이모의 생일입니다 · 올해 47살"),
            FamilyAges.birthdayCountdowns(listOf(이모), LocalDate.of(2026, 5, 10)),
        )
    }

    @Test
    fun `연말에 다음 해 생일이 잡히면 올해가 아님을 연도로 밝힌다`() {
        val 아기 = FamilyMember("아기", LocalDate.of(2020, 1, 2), beforeBirthdayOnly = true)
        assertEquals(
            listOf("🎁 D-3  아기 생일 1월 2일 · 2026년 7살"),
            FamilyAges.birthdayCountdowns(listOf(아기), LocalDate.of(2025, 12, 30)),
        )
    }

    @Test
    fun `생일 전에만 보이기를 켠 사람은 예고와 축하 문구에서 빠진다`() {
        // 두 옵션을 함께 켜도 문구가 겹치지 않아야 한다.
        val 겹침 = FamilyMember("이모", LocalDate.of(1980, 5, 10), birthdayAlert = true, beforeBirthdayOnly = true)

        assertTrue(FamilyAges.birthdayNotices(listOf(겹침), LocalDate.of(2026, 5, 8)).isEmpty())
        assertTrue(FamilyAges.birthdayNames(listOf(겹침), LocalDate.of(2026, 5, 10)).isEmpty())
        assertEquals(1, FamilyAges.birthdayCountdowns(listOf(겹침), LocalDate.of(2026, 5, 10)).size)
    }
}
