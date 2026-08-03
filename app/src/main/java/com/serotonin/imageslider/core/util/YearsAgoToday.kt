package com.serotonin.imageslider.core.util

import com.serotonin.imageslider.domain.model.MediaRecord
import java.time.LocalDate

/**
 * 「몇 년 전 오늘」.
 *
 * 오늘과 **월·일이 같은** 날에 찍은 사진을 알아보고, 촬영 날짜 옆에 `3년 전 오늘` 을 붙인다.
 * 같은 사진이 재생목록에 더 자주 끼어들게 하는 것도 여기서 담당한다.
 */
object YearsAgoToday {

    /** 재생목록에 몇 장마다 한 번씩 「오늘」 사진을 끼워 넣을지. */
    const val WEAVE_INTERVAL = 10

    /**
     * [captured] 가 [today] 와 같은 월·일이면 몇 해 전인지 돌려준다.
     *
     * 올해 찍은 사진(0년 전)과 월·일이 다른 사진은 null 이다.
     * 2월 29일에 찍은 사진은 평년에는 해당하지 않는다. 억지로 2월 28일에 맞추면
     * 그날 찍은 다른 사진과 섞여 오히려 헷갈리기 때문이다.
     */
    fun yearsAgo(captured: LocalDate, today: LocalDate): Int? {
        if (captured.monthValue != today.monthValue || captured.dayOfMonth != today.dayOfMonth) return null
        val years = today.year - captured.year
        return if (years >= 1) years else null
    }

    /** 사진 위에 붙일 문구. */
    fun label(years: Int): String = "${years}년 전 오늘"

    /**
     * [anniversary] 사진을 [base] 사이사이에 끼워 넣어 더 자주 나오게 한다.
     *
     * 원래 자리는 그대로 두고 **추가로** 끼우는 것이라 같은 사진이 여러 번 나온다.
     * 그것이 이 기능의 목적이다. 끼울 사진이 없으면 원래 목록을 그대로 돌려준다.
     */
    fun weave(base: List<MediaRecord>, anniversary: List<MediaRecord>, interval: Int = WEAVE_INTERVAL): List<MediaRecord> {
        if (anniversary.isEmpty() || interval <= 0 || base.isEmpty()) return base
        val result = ArrayList<MediaRecord>(base.size + base.size / interval + 1)
        var next = 0
        base.forEachIndexed { index, item ->
            result.add(item)
            if ((index + 1) % interval == 0) {
                result.add(anniversary[next % anniversary.size])
                next++
            }
        }
        return result
    }
}
