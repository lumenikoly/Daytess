package app.daytess.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.rememberTextMeasurer
import app.daytess.api.*
import java.time.ZoneId
import kotlin.math.abs

/** Charts plot recorded samples only. Lines stop at gaps longer than ten minutes. */
@Composable
internal fun SamplePlot(samples: List<Measurement>, category: Category, modifier: Modifier = Modifier,
                        dotsOnly: Boolean = false, bars: Boolean = false, interactive: Boolean = false,
                        height: Dp = 64.dp, zone: ZoneId = ZoneId.systemDefault()) {
    val colors = categoryColors(category)
    val surface = MaterialTheme.colorScheme.surface
    val measurer = rememberTextMeasurer()
    val tooltipStyle = MaterialTheme.typography.labelMedium
    val sorted = samples.sortedBy { it.epochSeconds }
    if (sorted.isEmpty()) return
    val minimum = sorted.minOf { it.value }
    val maximum = sorted.maxOf { it.value }
    val low = if (bars) 0 else minimum
    val high = maxOf(low + 1, maximum)
    val start = sorted.first().epochSeconds
    val span = maxOf(1, sorted.last().epochSeconds - start)
    var selected by remember(samples) { mutableStateOf<Measurement?>(null) }
    val touch = if (interactive) Modifier.pointerInput(sorted) {
        detectTapGestures { point ->
            val epoch = start + (point.x.toDouble() / size.width).coerceIn(0.0, 1.0) * span
            selected = sorted.minByOrNull { abs(it.epochSeconds - epoch) }
        }
    }.pointerInput(sorted) {
        fun pick(x: Float) {
            val epoch = start + (x.toDouble() / size.width).coerceIn(0.0, 1.0) * span
            selected = sorted.minByOrNull { abs(it.epochSeconds - epoch) }
        }
        detectHorizontalDragGestures(onDragStart = { pick(it.x) }) { change, _ -> change.consume(); pick(change.position.x) }
    } else Modifier
    Canvas(modifier.fillMaxWidth().height(height).padding(vertical = 6.dp).then(touch)
        .semantics {
            contentDescription = l(R.string.daytess_readings_1_range_2_3, sorted.size, minimum, maximum)
            if (interactive) customActions = listOf(
                CustomAccessibilityAction(l(R.string.daytess_next_value)) {
                    selected = sorted[(sorted.indexOf(selected) + 1).coerceAtMost(sorted.lastIndex)]
                    true
                },
                CustomAccessibilityAction(l(R.string.daytess_previous_value)) {
                    val index = selected?.let { sorted.indexOf(it) } ?: sorted.size
                    selected = sorted[(index - 1).coerceAtLeast(0)]
                    true
                },
            )
        }) {
        val bottom = size.height - 2.dp.toPx()
        drawLine(colors.accent.copy(alpha = .10f), Offset(0f, bottom), Offset(size.width, bottom), .7f.dp.toPx())
        if (height >= 100.dp) drawLine(colors.accent.copy(alpha = .06f), Offset(0f, size.height * .45f), Offset(size.width, size.height * .45f), .7f.dp.toPx())
        selected?.let {
            val x = if (sorted.size == 1) size.width / 2 else (it.epochSeconds - start).toFloat() / span * size.width
            drawChartFocus(x, Rect(0f, 0f, size.width, bottom), 24.dp.toPx(), colors.accent)
        }
        val groups = mutableListOf<MutableList<Offset>>()
        var selectedPosition: Offset? = null
        sorted.forEachIndexed { index, item ->
            val x = if (sorted.size == 1) size.width / 2 else (item.epochSeconds - start).toFloat() / span * size.width
            val y = if (!bars && minimum == maximum) size.height / 2 else
                bottom - (item.value - low).toFloat() / (high - low) * (bottom - 4.dp.toPx())
            val point = Offset(x.coerceIn(3.dp.toPx(), maxOf(3.dp.toPx(), size.width - 3.dp.toPx())), y)
            if (bars) {
                val width = (size.width / sorted.size * .58f).coerceIn(.7f.dp.toPx(), 5.dp.toPx())
                drawSoftBar(Rect(point.x - width / 2, minOf(point.y, bottom - 2.dp.toPx()), point.x + width / 2, bottom), colors,
                    if (selected == null || selected == item) 1f else .38f)
            }
            else if (dotsOnly) {
                drawCircle(surface.copy(alpha = .9f), 4.7f.dp.toPx(), point)
                drawCircle(colors.accent, 3.dp.toPx(), point)
            }
            else {
                if (index == 0 || item.epochSeconds - sorted[index - 1].epochSeconds > 600) groups += mutableListOf<Offset>()
                groups.last().add(point)
            }
            if (selected == item) selectedPosition = point
        }
        groups.forEach { drawSoftCurve(it, bottom, colors, nodes = sorted.size <= 8) }
        selectedPosition?.let { point ->
            drawChartPearl(point, colors.accent, surface)
            selected?.let { drawChartTooltip(point, "${time(it.epochSeconds, zone)} · ${it.value}", Rect(0f, 0f, size.width, bottom), colors,
                surface, measurer, tooltipStyle) }
        }
    }
    if (interactive) selected?.let {
        Text("${time(it.epochSeconds, zone)} · ${it.value}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun StepBars(day: BandDay, modifier: Modifier = Modifier, barHeight: Dp = 64.dp) {
    val colors = categoryColors(Category.ACTIVITY)
    val hours = remember(day) { historyStepPoints(day) }
    val peak = maxOf(1L, hours.maxOfOrNull { it.value ?: 0L } ?: 0L)
    Canvas(modifier.fillMaxWidth().height(barHeight).semantics {
        contentDescription = l(R.string.daytess_hourly_steps_hours_recorded_1, hours.count { it.value != null })
    }) {
        hours.forEach { hour ->
            val value = hour.value
            val height = if (value == null) 2.dp.toPx() else maxOf(2.dp.toPx(), value.toFloat() / peak * size.height)
            val halfWidth = checkNotNull(hour.widthFraction) * size.width * .26f
            val left = hour.x * size.width - halfWidth
            val right = hour.x * size.width + halfWidth
            if (value == null) drawRoundRect(colors.text.copy(alpha = .16f), Offset(left, size.height - height), Size(right - left, height),
                androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(.6f.dp.toPx()))
            else drawSoftBar(Rect(left, size.height - height, right, size.height), colors, .9f)
        }
    }
    Box(Modifier.fillMaxWidth()) {
        historyDayTicks(day.date, ZoneId.of(day.zoneId)).forEach { (fraction, label) ->
            Text(label, Modifier.align(BiasAlignment(fraction * 2 - 1, 0f)),
                style = MaterialTheme.typography.labelSmall, color = colors.text)
        }
    }
}

@Composable
internal fun SleepStages(night: Night) {
    val colors = sleepPhaseColors()
    val stages = listOf(night.deepMinutes to colors.deep, night.lightMinutes to colors.light,
        night.remMinutes to colors.rem, night.awakeMinutes to colors.awake)
    if (stages.none { it.first > 0 }) return
    Row(Modifier.fillMaxWidth().height(12.dp).semantics { contentDescription = l(R.string.daytess_sleep_stage_durations_details_in_sleep_statistics) },
        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        stages.filter { it.first > 0 }.forEach { (minutes, color) ->
            Spacer(Modifier.weight(minutes.toFloat()).fillMaxHeight().background(Brush.linearGradient(listOf(color, lerp(color, MaterialTheme.colorScheme.surface, .22f))), RoundedCornerShape(6.dp)))
        }
    }
}

@Composable
internal fun DayTimeline(day: BandDay) {
    val sleep = categoryColors(Category.SLEEP)
    val activity = categoryColors(Category.ACTIVITY)
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val zone = ZoneId.of(day.zoneId)
    val start = day.date.atStartOfDay(zone).toInstant().toEpochMilli()
    val span = (day.date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - start).toFloat()
    Canvas(Modifier.fillMaxWidth().height(48.dp)) {
        fun segment(from: Long, until: Long, y: Float, color: androidx.compose.ui.graphics.Color) {
            val left = ((from - start) / span).coerceIn(0f, 1f) * size.width
            val right = ((until - start) / span).coerceIn(0f, 1f) * size.width
            if (right > left) drawRoundRect(color, Offset(left, y), Size(right - left, 12.dp.toPx()),
                androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
        }
        segment(start, (start + span).toLong(), 4.dp.toPx(), track)
        segment(start, (start + span).toLong(), 30.dp.toPx(), track)
        day.timelineNights.forEach { segment(it.startMillis, it.endMillis, 4.dp.toPx(), sleep.accent) }
        day.timelineWorkouts.forEach { segment(it.startMillis, it.endMillis, 30.dp.toPx(), activity.accent) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("00:00", "12:00", "24:00").forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

