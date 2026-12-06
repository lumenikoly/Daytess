package app.openband.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
internal fun AlarmTimeWheels(hour: Int, minute: Int, enabled: Boolean, changeHour: (Int) -> Unit, changeMinute: (Int) -> Unit) {
    val colors = categoryColors(Category.SLEEP)
    val cell = 44.dp * maxOf(1f, LocalDensity.current.fontScale)
    Box(Modifier.fillMaxWidth().height(cell * 3).clip(DaytessSpace.metric)) {
        Box(Modifier.align(Alignment.Center).width(212.dp).height(cell).clip(DaytessSpace.softControl).background(colors.surface))
        Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeWheel(24, hour, l(R.string.daytess_hours), cell, enabled, changeHour)
            Text(":", style = MaterialTheme.typography.headlineMedium, color = colors.text)
            TimeWheel(60, minute, l(R.string.daytess_minutes), cell, enabled, changeMinute)
        }
    }
}

@Composable
private fun TimeWheel(count: Int, value: Int, label: String, cell: Dp, enabled: Boolean, change: (Int) -> Unit) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = value)
    val onChange by rememberUpdatedState(change)
    val scope = rememberCoroutineScope()
    val colors = categoryColors(Category.SLEEP)
    LaunchedEffect(list) {
        snapshotFlow {
            val info = list.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index
        }.collect { index -> if (index != null) onChange(index) }
    }
    LazyColumn(state = list, userScrollEnabled = enabled, flingBehavior = rememberSnapFlingBehavior(list),
        contentPadding = PaddingValues(vertical = cell), horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(88.dp).height(cell * 3).semantics {
            contentDescription = label
            stateDescription = "%02d".format(value)
            if (enabled) customActions = listOf(
                CustomAccessibilityAction(l(R.string.daytess_increase)) { scope.launch { list.animateScrollToItem((value + 1).coerceAtMost(count - 1)) }; true },
                CustomAccessibilityAction(l(R.string.daytess_decrease)) { scope.launch { list.animateScrollToItem((value - 1).coerceAtLeast(0)) }; true })
        }) {
        items(count, key = { it }) { number ->
            Box(Modifier.fillMaxWidth().height(cell).clickable(enabled = enabled) {
                scope.launch { list.animateScrollToItem(number) }
            }, contentAlignment = Alignment.Center) {
                Text("%02d".format(number), style = MaterialTheme.typography.headlineMedium.copy(fontSize = if (number == value) 30.sp else 21.sp,
                    fontWeight = if (number == value) FontWeight.SemiBold else FontWeight.Normal),
                    color = colors.text.copy(alpha = if (number == value) 1f else .3f))
            }
        }
    }
}
