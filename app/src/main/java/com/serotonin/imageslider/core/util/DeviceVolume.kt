package com.serotonin.imageslider.core.util

import android.content.Context
import android.media.AudioManager

/**
 * 태블릿 자체의 미디어 소리 크기.
 *
 * 앱의 「음악」 막대는 **앱 안에서만** 소리를 줄이는 값이라, 100% 로 올려도
 * 태블릿 자체 볼륨이 낮으면 작게 들린다. 그래서 옆면 볼륨 버튼을 눌러야 했다.
 * 이 값을 슬라이드쇼에서 바로 조절할 수 있게 해 액자에서 손이 닿지 않아도 되게 한다.
 *
 * 음악과 영상 소리 모두 `STREAM_MUSIC` 으로 나가므로 이 하나로 둘 다 커진다.
 */
object DeviceVolume {

    private fun manager(context: Context) = context.getSystemService(AudioManager::class.java)

    /** 지금 크기를 0~100 으로. 태블릿 볼륨 버튼으로 바뀐 값도 그대로 읽힌다. */
    fun percent(context: Context): Int = runCatching {
        val audio = manager(context)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max <= 0) return@runCatching 0
        Math.round(audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max)
    }.getOrDefault(0)

    /**
     * 0~100 으로 맞춘다.
     *
     * 기기가 가진 단계 수가 적어(보통 15단계) 그 안에서 반올림된다.
     * `FLAG_SHOW_UI` 는 쓰지 않는다. 슬라이드쇼 위에 시스템 볼륨 창이 뜨면 사진을 가린다.
     */
    fun setPercent(context: Context, value: Int) {
        runCatching {
            val audio = manager(context)
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (max <= 0) return@runCatching
            val step = Math.round(value.coerceIn(0, 100) * max / 100f).coerceIn(0, max)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0)
        }
    }
}
