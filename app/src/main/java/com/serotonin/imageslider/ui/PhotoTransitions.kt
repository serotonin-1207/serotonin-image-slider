package com.serotonin.imageslider.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset

internal data class PhotoTransitionOption(val key: String, val label: String, val description: String)

internal val photoTransitionOptions = listOf(
    PhotoTransitionOption("SLIDE_LEFT", "슬라이드", "새 사진이 옆에서 밀고 들어옵니다."),
    PhotoTransitionOption("ZOOM_IN", "시네마 줌인", "사진이 크게 다가오며 전환됩니다."),
    PhotoTransitionOption("DIAGONAL", "대각선 비행", "사진이 대각선으로 역동적으로 교차합니다."),
    PhotoTransitionOption("PANORAMA", "파노라마", "천천히 밀고 당기는 영화 같은 효과입니다."),
    PhotoTransitionOption("TUNNEL", "터널 워프", "먼 곳에서 터널을 통과하듯 빠르게 다가옵니다."),
    // 1.9.0 에서 밋밋한 효과 19종을 정리했다. 남긴 것은 실제로 눈에 띄는 것들이다.
    PhotoTransitionOption("GLOW_OUT", "빛으로 사라지기", "이전 사진이 밝게 번지며 사라집니다."),
    // 1.8.0 조각 연출. 사진 위 덮개가 조각으로 걷히며 그림이 드러난다.
    PhotoTransitionOption("MOSAIC_RANDOM", "모자이크 모임", "흩어진 조각들이 사라지며 사진이 드러납니다."),
    PhotoTransitionOption("MOSAIC_WAVE", "물결 모자이크", "왼쪽에서 오른쪽으로 조각이 훑고 지나갑니다."),
    PhotoTransitionOption("MOSAIC_CENTER", "가운데서 퍼짐", "가운데에서 바깥으로 조각이 퍼지며 열립니다."),
    PhotoTransitionOption("DOT_GATHER", "점점이 모임", "수많은 점이 작아지며 사진이 맺힙니다."),
    PhotoTransitionOption("BLIND_DOWN", "블라인드", "위에서 아래로 한 줄씩 걷힙니다."),
    PhotoTransitionOption("FESTIVAL_RANDOM", "화려한 랜덤", "모든 전환 효과가 사진마다 무작위로 바뀝니다."),
)

internal const val FESTIVAL_RANDOM = "FESTIVAL_RANDOM"

/**
 * 「화려한 랜덤」이 고르는 효과 전부.
 *
 * 목록에 보이는 것에서 랜덤 자신만 빼고, 목록에서 감춘 화려한 다섯 가지를 더한다.
 * 감춘 다섯은 여기서만 쓰이므로 [photoContentTransform] 의 분기를 지우면 안 된다.
 */
internal val randomizableTransitions: List<String> =
    photoTransitionOptions.map { it.key }.filterNot { it == FESTIVAL_RANDOM } +
        listOf("FIREWORK_ZOOM", "SKY_DIVE", "CROSS_FLIGHT", "WAVE_ZOOM", "POP_STAGE")

/**
 * 사진 한 장에 쓸 효과를 하나 고른다.
 *
 * **고른 값을 [photoContentTransform] 과 [revealStyleOf] 양쪽에 같이 넘겨야 한다.**
 * 조각 연출은 덮개를 따로 그리는데, 두 곳이 서로 다른 효과를 고르면
 * 덮개는 안 걷히고 화면만 바뀌는 이상한 결과가 된다.
 */
internal fun randomTransitionKey(): String = randomizableTransitions.random()

/** 조각 연출은 AnimatedContent 가 아니라 덮개로 그린다. 해당 여부를 알려 준다. */
internal fun revealStyleOf(type: String): RevealStyle? = revealStyles[type]

internal fun photoContentTransform(type: String, durationMillis: Int): ContentTransform {
    val duration = durationMillis.coerceAtLeast(100)
    // 「화려한 랜덤」은 호출한 쪽이 [randomTransitionKey] 로 미리 골라서 넘겨준다.
    // 여기서 매번 새로 고르면 화면을 다시 그릴 때마다 효과가 바뀌고,
    // 조각 연출은 덮개와 서로 다른 효과를 골라 어긋난다. 넘어오면 안 되지만 대비만 해 둔다.
    val resolvedType = if (type == FESTIVAL_RANDOM) randomTransitionKey() else type
    val smooth = tween<Float>(duration, easing = FastOutSlowInEasing)
    val offset = tween<IntOffset>(duration, easing = FastOutSlowInEasing)
    val vividEasing = CubicBezierEasing(.16f, .82f, .24f, 1f)
    val vivid = tween<Float>(duration, easing = vividEasing)
    val vividOffset = tween<IntOffset>(duration, easing = vividEasing)
    // 조각 연출은 새 사진을 그대로 띄우고 덮개만 걷어낸다. 여기서는 겹침만 아주 짧게 준다.
    if (revealStyles.containsKey(resolvedType)) {
        return fadeIn(tween(1)) togetherWith fadeOut(tween(duration / 2))
    }
    return when (resolvedType) {
        "SLIDE_LEFT" -> (slideInHorizontally(offset) { it } + fadeIn(smooth)) togetherWith
            (slideOutHorizontally(offset) { -it } + fadeOut(smooth))
        "ZOOM_IN", "ZOOM" -> (scaleIn(smooth, initialScale = .64f) + fadeIn(smooth)) togetherWith
            (scaleOut(smooth, targetScale = 1.18f) + fadeOut(smooth))
        "DIAGONAL" -> (slideIn(offset) { IntOffset(it.width, it.height) } + scaleIn(smooth, initialScale = .72f) + fadeIn(smooth)) togetherWith
            (slideOut(offset) { IntOffset(-it.width, -it.height) } + scaleOut(smooth, targetScale = .72f) + fadeOut(smooth))
        "PANORAMA" -> (slideInHorizontally(offset) { it / 3 } + scaleIn(smooth, initialScale = .92f) + fadeIn(smooth)) togetherWith
            (slideOutHorizontally(offset) { -it / 3 } + scaleOut(smooth, targetScale = 1.08f) + fadeOut(smooth))
        "FIREWORK_ZOOM" -> (scaleIn(vivid, initialScale = .10f) + fadeIn(tween((duration * .32f).toInt()))) togetherWith
            (scaleOut(vivid, targetScale = 1.85f) + fadeOut(tween((duration * .48f).toInt())))
        "SKY_DIVE" -> (slideInVertically(vividOffset) { -it } + scaleIn(vivid, initialScale = .48f) + fadeIn(vivid)) togetherWith
            (slideOutVertically(vividOffset) { it / 2 } + scaleOut(vivid, targetScale = 1.34f) + fadeOut(vivid))
        "CROSS_FLIGHT" -> (slideIn(vividOffset) { IntOffset(it.width, -it.height) } + scaleIn(vivid, initialScale = .52f) + fadeIn(vivid)) togetherWith
            (slideOut(vividOffset) { IntOffset(-it.width, it.height) } + scaleOut(vivid, targetScale = .58f) + fadeOut(vivid))
        "TUNNEL" -> (scaleIn(vivid, initialScale = 2.20f) + fadeIn(tween((duration * .38f).toInt()))) togetherWith
            (scaleOut(vivid, targetScale = .18f) + fadeOut(tween((duration * .42f).toInt())))
        "WAVE_ZOOM" -> (slideIn(vividOffset) { IntOffset(it.width, it.height / 3) } + scaleIn(vivid, initialScale = .35f) + fadeIn(vivid)) togetherWith
            (slideOut(vividOffset) { IntOffset(-it.width / 2, -it.height / 4) } + scaleOut(vivid, targetScale = 1.58f) + fadeOut(vivid))
        "POP_STAGE" -> (scaleIn(vivid, initialScale = .04f) + slideInVertically(vividOffset) { it / 3 } + fadeIn(tween((duration * .28f).toInt()))) togetherWith
            (scaleOut(vivid, targetScale = .04f) + slideOutVertically(vividOffset) { -it / 3 } + fadeOut(tween((duration * .42f).toInt())))
        "GLOW_OUT" -> (fadeIn(tween((duration * .8f).toInt())) + scaleIn(smooth, initialScale = .96f)) togetherWith
            (scaleOut(vivid, targetScale = 1.55f) + fadeOut(tween((duration * .9f).toInt())))
        else -> fadeIn(smooth) togetherWith fadeOut(smooth)
    }
}
