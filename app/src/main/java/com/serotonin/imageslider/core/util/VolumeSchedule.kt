package com.serotonin.imageslider.core.util

import java.time.LocalTime

/**
 * 시간대별 음악 크기.
 *
 * 낮에는 크게, 저녁에는 작게 두고 싶다는 요청에서 나왔다. 구간에 걸리면 그 크기를,
 * 어디에도 안 걸리면 평소 값(`musicVolumePercent`)을 쓴다.
 *
 * 저장 형식은 `HH:mm-HH:mm=NN` 을 `;` 로 이은 것이다. 요일별 휴식(`WeeklyBreakSchedule`)과
 * 같은 모양이라 익숙하게 읽힌다.
 *
 * ```
 * 07:00-18:00=80;22:00-07:00=25
 * ```
 *
 * **밤을 가로지르는 구간을 지원한다.** `22:00-07:00` 처럼 시작이 끝보다 늦으면
 * 자정을 넘어가는 것으로 본다. 액자는 밤에 조용해야 하므로 이 형태가 오히려 흔하다.
 *
 * 구간이 겹치면 **앞에 적은 것이 이긴다.** 목록 순서가 곧 우선순위라 예측하기 쉽다.
 */
object VolumeSchedule {
    data class Entry(val start: LocalTime, val end: LocalTime, val percent: Int)

    const val MAX_ENTRIES = 8

    fun parse(text: String): List<Entry> = text.split(';').mapNotNull { entry ->
        val (rangeText, percentText) = entry.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        val (startText, endText) = rangeText.split('-', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        val start = runCatching { LocalTime.parse(startText.trim()) }.getOrNull() ?: return@mapNotNull null
        val end = runCatching { LocalTime.parse(endText.trim()) }.getOrNull() ?: return@mapNotNull null
        val percent = percentText.trim().toIntOrNull()?.takeIf { it in 0..100 } ?: return@mapNotNull null
        Entry(start, end, percent)
    }.take(MAX_ENTRIES)

    fun encode(entries: List<Entry>): String =
        entries.take(MAX_ENTRIES).joinToString(";") { "${it.start}-${it.end}=${it.percent}" }

    /** 지금 이 시각에 쓸 음량. 걸리는 구간이 없으면 [fallback] 을 그대로 돌려준다. */
    fun volumeAt(text: String, time: LocalTime, fallback: Int): Int =
        parse(text).firstOrNull { contains(it, time) }?.percent ?: fallback

    /** 화면에 「지금 적용 중」임을 알려 주기 위한 것. */
    fun activeEntry(text: String, time: LocalTime): Entry? = parse(text).firstOrNull { contains(it, time) }

    private fun contains(entry: Entry, time: LocalTime): Boolean = when {
        // 시작과 끝이 같으면 하루 종일로 본다. 요일별 휴식과 같은 규칙이다.
        entry.start == entry.end -> true
        entry.start < entry.end -> time >= entry.start && time < entry.end
        // 밤을 가로지른다. 시작 이후이거나 끝 이전이면 안에 있다.
        else -> time >= entry.start || time < entry.end
    }
}
