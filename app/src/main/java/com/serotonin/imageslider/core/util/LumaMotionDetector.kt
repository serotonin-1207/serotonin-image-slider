package com.serotonin.imageslider.core.util

import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * 전면 카메라의 저해상도 밝기 표본만 비교하는 보조 감지기다.
 * 원본 프레임이나 얼굴 정보는 보관하지 않는다.
 */
class LumaMotionDetector(
    private val columns: Int = 24,
    private val rows: Int = 18,
) {
    private var previous: IntArray? = null
    private var moderateChanges = 0

    fun observe(
        buffer: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int,
    ): Boolean {
        if (width <= 0 || height <= 0 || rowStride <= 0 || pixelStride <= 0) return false
        val current = IntArray(columns * rows)
        var index = 0
        for (row in 0 until rows) {
            val y = ((row + .5f) * height / rows).toInt().coerceIn(0, height - 1)
            for (column in 0 until columns) {
                val x = ((column + .5f) * width / columns).toInt().coerceIn(0, width - 1)
                val offset = y * rowStride + x * pixelStride
                current[index++] = if (offset < buffer.limit()) buffer.get(offset).toInt() and 0xff else 0
            }
        }
        return observe(current)
    }

    internal fun observe(current: IntArray): Boolean {
        val old = previous
        previous = current.copyOf()
        if (old == null || old.size != current.size) return false

        val changed = current.indices.count { abs(current[it] - old[it]) >= 18 }
        val ratio = changed.toFloat() / current.size.coerceAtLeast(1)
        if (ratio >= .15f) {
            moderateChanges = 0
            return true
        }
        moderateChanges = if (ratio >= .06f) moderateChanges + 1 else 0
        if (moderateChanges >= 2) {
            moderateChanges = 0
            return true
        }
        return false
    }
}
