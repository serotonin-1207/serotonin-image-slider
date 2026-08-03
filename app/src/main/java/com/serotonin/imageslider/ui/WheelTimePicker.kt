package com.serotonin.imageslider.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

/**
 * 위아래로 돌려 고르는 시간 선택기.
 *
 * 어르신이 쓰는 화면이라 숫자를 직접 입력하거나 분 단위 버튼을 여러 번 누르게 하지 않는다.
 * 시와 분을 각각 굴려서 맞추면 된다.
 *
 * [value] 는 `HH:mm` 형식이다.
 */
@Composable
fun WheelTimePicker(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hour = value.substringBefore(':').toIntOrNull()?.coerceIn(0, 23) ?: 0
    val minute = value.substringAfter(':', "").toIntOrNull()?.coerceIn(0, 59) ?: 0

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            WheelColumn(
                count = 24,
                selected = hour,
                onSelected = { onChange("%02d:%02d".format(it, minute)) },
                modifier = Modifier.width(84.dp),
            )
            Text(":", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            WheelColumn(
                count = 60,
                selected = minute,
                onSelected = { onChange("%02d:%02d".format(hour, it)) },
                modifier = Modifier.width(84.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "%02d시 %02d분".format(hour, minute),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private val ITEM_HEIGHT = 46.dp
private const val VISIBLE_ROWS = 3

/**
 * 끝없이 도는 휠을 만들려고 실제 항목을 이만큼 반복해서 늘어놓는다.
 * LazyColumn 은 화면에 보이는 서너 칸만 만들므로 개수가 커도 부담이 없다.
 */
private const val LOOP_COUNT = 1_000

/**
 * 지금 가운데 있는 칸에서 [target] 까지 가야 할 거리.
 *
 * 끝없이 도는 휠이라 앞뒤 어느 쪽으로도 갈 수 있다. 가까운 쪽을 고르며,
 * 뒤로 도는 편이 가까우면 음수가 된다. 예를 들어 59분에서 0분으로 갈 때는 +1 이다.
 */
internal fun wheelStep(currentIndex: Int, target: Int, count: Int): Int {
    val gap = Math.floorMod(target - Math.floorMod(currentIndex, count), count)
    return if (gap > count / 2) gap - count else gap
}

@Composable
private fun WheelColumn(
    count: Int,
    selected: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 23시나 59분에서 더 굴려도 목록 끝에 닿지 않으므로 0 으로 이어지고,
    // 끝에 닿아 설정 화면이 대신 스크롤되어 버리는 일도 없다.
    val virtualCount = count * LOOP_COUNT
    val middle = remember(count) { count * (LOOP_COUNT / 2) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = middle + selected)

    // LaunchedEffect(listState) 는 한 번 시작하면 다시 시작하지 않는다.
    // 그래서 바깥 값을 그대로 잡아 두면 처음 값에 머무른다.
    // 시를 바꾼 뒤 분을 돌리면 시가 원래 값으로 되돌아가던 것이 이 때문이었다.
    // 분 휠이 붙잡고 있던 첫 onSelected 가 옛 시각으로 문자열을 다시 만들어 냈다.
    val currentOnSelected by rememberUpdatedState(onSelected)
    val currentSelected by rememberUpdatedState(selected)

    // 밖에서 값이 바뀌면(백업 복원 등) 휠도 따라 움직인다. 가까운 쪽으로 돌린다.
    LaunchedEffect(selected) {
        if (listState.isScrollInProgress) return@LaunchedEffect
        val index = listState.firstVisibleItemIndex
        val step = wheelStep(index, selected, count)
        if (step != 0) listState.scrollToItem(index + step)
    }
    // 굴리기가 멈추면 가운데 값을 확정한다.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { (scrolling, index) ->
                val value = Math.floorMod(index, count)
                if (!scrolling && value != currentSelected) currentOnSelected(value)
            }
    }

    Box(
        modifier
            .height(ITEM_HEIGHT * VISIBLE_ROWS)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f)),
        contentAlignment = Alignment.Center,
    ) {
        // 가운데 선택 칸 표시
        Box(
            Modifier.fillMaxWidth().height(ITEM_HEIGHT)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = .16f)),
        )
        LazyColumn(
            state = listState,
            flingBehavior = rememberSnapFlingBehavior(listState),
            contentPadding = PaddingValues(vertical = ITEM_HEIGHT),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
        ) {
            items(virtualCount) { index ->
                val distance = abs(index - listState.firstVisibleItemIndex)
                Box(Modifier.height(ITEM_HEIGHT).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        "%02d".format(index % count),
                        fontSize = if (distance == 0) 26.sp else 20.sp,
                        fontWeight = if (distance == 0) FontWeight.Bold else FontWeight.Normal,
                        color = if (distance == 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (distance == 1) .70f else .40f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
