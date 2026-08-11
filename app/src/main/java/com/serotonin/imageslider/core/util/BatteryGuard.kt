package com.serotonin.imageslider.core.util

/**
 * 배터리가 바닥나기 전에 스스로 멈추고 충전을 기다리는 판정.
 *
 * 액자는 늘 충전기를 꽂아 두고 쓰는 물건이라, 배터리로 도는 상황은 곧
 * **누군가 코드를 뽑았거나 정전이 났다는 뜻**이다. 그대로 두면 완전 방전으로 꺼지고
 * 다음 날 아침에 검은 화면만 남는다. 그러기 전에 재생을 멈추고 화면을 끈 채
 * 충전을 기다리는 편이 낫다.
 *
 * **되돌아올 때 문턱을 높여 둔 것이 핵심이다.** 멈추는 값과 다시 켜는 값이 같으면
 * 그 언저리에서 켜졌다 꺼졌다를 반복한다. 15% 에서 쉬고 40% 에서 돌아오게 하면
 * 한 번 쉬기 시작한 뒤에는 충분히 채워질 때까지 조용히 기다린다.
 */
object BatteryGuard {
    const val DEFAULT_STOP_PERCENT = 15
    const val DEFAULT_RESUME_PERCENT = 40

    /** 되돌아오는 값은 멈추는 값보다 반드시 높아야 한다. 안 그러면 껐다 켜기를 반복한다. */
    fun normalizeResume(stopPercent: Int, resumePercent: Int): Int =
        resumePercent.coerceIn(stopPercent + 5, 100)

    /**
     * 지금 쉬어야 하는지.
     *
     * @param resting 지금 이미 쉬는 중인지. 이 값 때문에 문턱이 두 개로 갈린다.
     * @param level 배터리 잔량 0~100. 읽지 못했으면 음수를 넘긴다.
     * @param charging 충전기가 꽂혀 있는지.
     */
    fun shouldRest(
        resting: Boolean,
        level: Int,
        charging: Boolean,
        stopPercent: Int = DEFAULT_STOP_PERCENT,
        resumePercent: Int = DEFAULT_RESUME_PERCENT,
    ): Boolean {
        // 잔량을 못 읽었으면 아무 판단도 하지 않는다. 멀쩡히 도는 것을 세울 이유가 없다.
        if (level < 0) return resting
        val stop = stopPercent.coerceIn(5, 90)
        val resume = normalizeResume(stop, resumePercent)
        return if (resting) level < resume else !charging && level <= stop
    }

    /** 화면에 띄울 안내. 충전 중인지에 따라 할 말이 다르다. */
    fun message(level: Int, charging: Boolean, resumePercent: Int): String = if (charging) {
        "배터리가 부족해 잠시 쉬는 중입니다 · 현재 ${level}% · ${resumePercent}% 가 되면 다시 시작합니다"
    } else {
        "배터리가 부족합니다 · 현재 ${level}% · 충전기를 꽂아 주세요"
    }
}
