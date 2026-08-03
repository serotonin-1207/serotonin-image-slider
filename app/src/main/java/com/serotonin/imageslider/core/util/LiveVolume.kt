package com.serotonin.imageslider.core.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 손가락으로 음량을 조절하는 동안만 쓰는 임시 값.
 *
 * 설정(DataStore)에 쓰면 디스크 기록이 뒤따르고 설정 흐름이 다시 돌기 때문에
 * 드래그마다 저장하면 손이 걸린다. 드래그 중에는 여기에만 값을 넣어
 * 소리를 즉시 반영하고, 손을 뗄 때 한 번만 설정에 저장한다.
 *
 * null 이면 조절 중이 아니라는 뜻이고, 이때는 설정 값을 쓴다.
 */
object LiveVolume {
    private val mutableMusic = MutableStateFlow<Int?>(null)
    private val mutableVideo = MutableStateFlow<Int?>(null)

    val music: StateFlow<Int?> = mutableMusic.asStateFlow()
    val video: StateFlow<Int?> = mutableVideo.asStateFlow()

    fun setMusic(percent: Int?) { mutableMusic.value = percent?.coerceIn(0, 100) }
    fun setVideo(percent: Int?) { mutableVideo.value = percent?.coerceIn(0, 100) }
}
