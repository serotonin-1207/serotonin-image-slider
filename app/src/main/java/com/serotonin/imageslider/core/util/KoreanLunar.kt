package com.serotonin.imageslider.core.util

import android.annotation.SuppressLint
import java.time.LocalDate

/**
 * 음력 생일을 양력 날짜로 바꾼다.
 *
 * Android 에 들어 있는 ICU 음력(`android.icu.util.ChineseCalendar`)을 쓴다.
 * 별도 표를 직접 들고 있지 않으므로 연도 범위 제한이 없다.
 *
 * 주의: ICU 음력은 중국 표준시를 기준으로 삭(그믐)을 계산한다.
 * 한국천문연구원 음력과는 아주 드물게 하루가 어긋날 수 있다.
 * 제사처럼 날짜가 엄격한 용도라면 이 점을 감안해야 한다.
 *
 * API 24 미만이거나 ICU 를 쓸 수 없으면 [available] 이 false 이고
 * 모든 변환이 null 을 돌려준다. 이 경우 화면에서는 음력 안내를 숨긴다.
 */
object KoreanLunar {

    val available: Boolean by lazy {
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N &&
            runCatching { Class.forName("android.icu.util.ChineseCalendar") }.isSuccess
    }

    /** 양력 [date] 의 음력 월·일. 윤달이면 [LunarDate.leapMonth] 가 true 다. */
    @SuppressLint("NewApi")
    fun toLunar(date: LocalDate): LunarDate? {
        if (!available) return null
        return runCatching {
            val calendar = android.icu.util.ChineseCalendar()
            calendar.timeZone = android.icu.util.TimeZone.getTimeZone("Asia/Seoul")
            calendar.clear()
            calendar.set(date.year, date.monthValue - 1, date.dayOfMonth)
            // ChineseCalendar 는 그레고리력 값을 넣으면 안 되므로 시각으로 다시 세팅한다.
            val gregorian = android.icu.util.GregorianCalendar(
                android.icu.util.TimeZone.getTimeZone("Asia/Seoul"),
            ).apply {
                clear()
                set(date.year, date.monthValue - 1, date.dayOfMonth, 12, 0, 0)
            }
            calendar.timeInMillis = gregorian.timeInMillis
            LunarDate(
                month = calendar.get(android.icu.util.ChineseCalendar.MONTH) + 1,
                day = calendar.get(android.icu.util.ChineseCalendar.DAY_OF_MONTH),
                leapMonth = calendar.get(android.icu.util.ChineseCalendar.IS_LEAP_MONTH) == 1,
            )
        }.getOrNull()
    }

    /**
     * 음력 [lunarMonth]월 [lunarDay]일이 [solarYear]년에는 양력 며칠인지.
     *
     * 그 해 날짜를 하루씩 훑어 음력이 일치하는 날을 찾는다. 365번 계산이라 비용은 작고,
     * 윤달·평달 규칙을 직접 다루지 않아 틀릴 여지가 적다.
     * 윤달이 아닌 평달을 먼저 고른다. 음력 12월 말일처럼 다음 해 초로 넘어가는 경우도 훑는다.
     */
    fun solarDateOf(lunarMonth: Int, lunarDay: Int, solarYear: Int): LocalDate? {
        if (!available) return null
        var leapMatch: LocalDate? = null
        var date = LocalDate.of(solarYear, 1, 1)
        val end = LocalDate.of(solarYear, 12, 31)
        while (!date.isAfter(end)) {
            val lunar = toLunar(date)
            if (lunar != null && lunar.month == lunarMonth && lunar.day == lunarDay) {
                if (!lunar.leapMonth) return date
                if (leapMatch == null) leapMatch = date
            }
            date = date.plusDays(1)
        }
        // 평달이 없으면 윤달 날짜라도 쓴다. 음력 30일이 없는 달이면 아예 없을 수 있다.
        return leapMatch
    }

    /**
     * 알려진 명절 날짜로 변환이 맞는지 확인해 로그에 남긴다.
     * 음력은 단위 테스트로 확인할 수 없어(ICU 는 기기에만 있다) 실기기에서 이 로그로 검증한다.
     */
    fun selfCheck() {
        if (!available) {
            android.util.Log.w("SerotoninLunar", "ICU 음력을 쓸 수 없는 기기")
            return
        }
        // 음력 1월 1일(설날), 음력 8월 15일(추석)의 알려진 양력 날짜와 비교한다.
        val expectations = listOf(
            Triple(1, 1, 2024) to LocalDate.of(2024, 2, 10),
            Triple(1, 1, 2025) to LocalDate.of(2025, 1, 29),
            Triple(1, 1, 2026) to LocalDate.of(2026, 2, 17),
            Triple(8, 15, 2025) to LocalDate.of(2025, 10, 6),
            Triple(8, 15, 2026) to LocalDate.of(2026, 9, 25),
        )
        expectations.forEach { (input, expected) ->
            val (month, day, year) = input
            val actual = solarDateOf(month, day, year)
            val mark = if (actual == expected) "OK " else "*** 불일치 ***"
            android.util.Log.i("SerotoninLunar", "$mark 음력 ${month}/${day} ${year}년 -> 계산 $actual / 실제 $expected")
        }
    }

    data class LunarDate(val month: Int, val day: Int, val leapMonth: Boolean) {
        override fun toString(): String = "음력 ${if (leapMonth) "윤" else ""}${month}월 ${day}일"
    }
}
