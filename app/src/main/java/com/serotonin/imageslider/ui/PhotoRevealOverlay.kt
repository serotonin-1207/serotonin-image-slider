package com.serotonin.imageslider.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * 사진 위를 덮은 조각들이 하나씩 사라지면서 사진이 드러나는 연출.
 *
 * 사진을 여러 번 그리지 않고 **덮개만 지우는** 방식이라 비용이 작다.
 * 사진은 평소대로 한 번만 그려지고, 그 위에 검은 조각을 얹었다가 시간차로 지운다.
 * 그래서 4천만 화소 사진에서도 끊기지 않는다.
 *
 * [progress] 는 0(완전히 가려짐)에서 1(전부 드러남)로 간다.
 */
internal enum class RevealStyle { MOSAIC_RANDOM, MOSAIC_WAVE, MOSAIC_CENTER, DOT_GATHER, BLIND_DOWN }

internal val revealStyles: Map<String, RevealStyle> = mapOf(
    "MOSAIC_RANDOM" to RevealStyle.MOSAIC_RANDOM,
    "MOSAIC_WAVE" to RevealStyle.MOSAIC_WAVE,
    "MOSAIC_CENTER" to RevealStyle.MOSAIC_CENTER,
    "DOT_GATHER" to RevealStyle.DOT_GATHER,
    "BLIND_DOWN" to RevealStyle.BLIND_DOWN,
)

private const val COLUMNS = 14
private const val ROWS = 9

@Composable
internal fun PhotoRevealOverlay(style: RevealStyle, progress: Float, seed: Int) {
    if (progress >= 1f) return
    Canvas(Modifier.fillMaxSize()) {
        val tileWidth = size.width / COLUMNS
        val tileHeight = size.height / ROWS
        val centerX = COLUMNS / 2f
        val centerY = ROWS / 2f
        val maxDistance = hypot(centerX, centerY)

        for (column in 0 until COLUMNS) {
            for (row in 0 until ROWS) {
                // 조각마다 사라지기 시작하는 시점을 다르게 준다. 0이면 처음부터, 1이면 마지막에 사라진다.
                val order = when (style) {
                    // 규칙 없이 흩어져 사라진다. seed 로 사진마다 순서가 달라진다.
                    RevealStyle.MOSAIC_RANDOM, RevealStyle.DOT_GATHER -> {
                        val scrambled = (column * 73856093) xor (row * 19349663) xor (seed * 83492791)
                        (abs(scrambled) % 1000) / 1000f
                    }
                    // 왼쪽에서 오른쪽으로 훑고 지나간다.
                    RevealStyle.MOSAIC_WAVE -> (column + row * 0.35f) / (COLUMNS + ROWS * 0.35f)
                    // 가운데에서 바깥으로 퍼진다.
                    RevealStyle.MOSAIC_CENTER ->
                        hypot(column + .5f - centerX, row + .5f - centerY) / maxDistance
                    // 위에서 아래로 한 줄씩 걷힌다.
                    RevealStyle.BLIND_DOWN -> row.toFloat() / ROWS
                }
                // 각 조각은 전체 시간의 45% 동안 사라진다. 시작 시점이 달라 겹치면서 자연스럽다.
                val span = .45f
                val start = order * (1f - span)
                val local = ((progress - start) / span).coerceIn(0f, 1f)
                if (local >= 1f) continue

                val alpha = 1f - local
                val left = column * tileWidth
                val top = row * tileHeight
                if (style == RevealStyle.DOT_GATHER) {
                    // 사각형 대신 점이 점점 작아지며 사라진다.
                    val radius = min(tileWidth, tileHeight) * .78f * alpha
                    drawCircle(
                        color = Color.Black,
                        radius = max(radius, 0f),
                        center = Offset(left + tileWidth / 2f, top + tileHeight / 2f),
                    )
                } else {
                    // 조각이 조금씩 줄어들며 옅어져 딱딱한 격자로 보이지 않게 한다.
                    val shrink = local * .5f
                    drawRect(
                        color = Color.Black.copy(alpha = alpha),
                        topLeft = Offset(left + tileWidth * shrink / 2f, top + tileHeight * shrink / 2f),
                        size = androidx.compose.ui.geometry.Size(
                            tileWidth * (1f - shrink),
                            tileHeight * (1f - shrink),
                        ),
                    )
                }
            }
        }
    }
}
