package com.serotonin.imageslider.core.util

import android.icu.util.ChineseCalendar
import android.os.Build
import androidx.annotation.RequiresApi
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object KoreanHolidayCalendar {
    fun holidays(year: Int): Map<LocalDate, String> {
        val result = linkedMapOf<LocalDate, String>()
        fun add(date: LocalDate, name: String) { result[date] = result[date]?.let { "$it·$name" } ?: name }
        add(LocalDate.of(year, 1, 1), "신정")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val lunarNewYear = lunarDate(year, 1, 1)
            add(lunarNewYear.minusDays(1), "설날 연휴"); add(lunarNewYear, "설날"); add(lunarNewYear.plusDays(1), "설날 연휴")
        }
        add(LocalDate.of(year, 3, 1), "삼일절")
        if (year >= 2026) add(LocalDate.of(year, 5, 1), "노동절")
        add(LocalDate.of(year, 5, 5), "어린이날")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) add(lunarDate(year, 4, 8), "부처님오신날")
        add(LocalDate.of(year, 6, 6), "현충일")
        if (year >= 2026) add(LocalDate.of(year, 7, 17), "제헌절")
        add(LocalDate.of(year, 8, 15), "광복절")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val chuseok = lunarDate(year, 8, 15)
            add(chuseok.minusDays(1), "추석 연휴"); add(chuseok, "추석"); add(chuseok.plusDays(1), "추석 연휴")
        }
        add(LocalDate.of(year, 10, 3), "개천절")
        add(LocalDate.of(year, 10, 9), "한글날")
        add(LocalDate.of(year, 12, 25), "성탄절")

        val originals = result.toMap()
        originals.forEach { (date, name) ->
            val needsSubstitute = date.dayOfWeek == DayOfWeek.SUNDAY || (year >= 2026 && date.dayOfWeek == DayOfWeek.SATURDAY)
            if (needsSubstitute) {
                var substitute = date.plusDays(1)
                while (substitute.dayOfWeek in setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) || result.containsKey(substitute)) substitute = substitute.plusDays(1)
                add(substitute, "$name 대체공휴일")
            }
        }
        return result
    }

    @RequiresApi(Build.VERSION_CODES.N)
    private fun lunarDate(year: Int, month: Int, day: Int): LocalDate {
        val calendar = ChineseCalendar().apply {
            clear()
            set(ChineseCalendar.EXTENDED_YEAR, year + 2637)
            set(ChineseCalendar.MONTH, month - 1)
            set(ChineseCalendar.IS_LEAP_MONTH, 0)
            set(ChineseCalendar.DAY_OF_MONTH, day)
        }
        return Instant.ofEpochMilli(calendar.timeInMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    }
}
