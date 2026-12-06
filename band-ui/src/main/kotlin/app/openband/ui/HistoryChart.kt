package app.openband.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
internal fun HistoryChart(points: List<HistoryPoint>, metric: Metric, period: HistoryPeriod,
                          selected: Int?, goal: Int?, gap: Float = 600f / 86400,
                          dayTicks: List<Pair<Float, String>> = listOf(0f to "00", .25f to "06", .5f to "12", .75f to "18", 1f to "24"),
                          select: (Int) -> Unit) {
    val colors = categoryColors(metric.category())
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = colors.text.copy(alpha = .9f))
    val tooltipStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    val bars = if (period == HistoryPeriod.DAY) metric == Metric.STEPS || metric == Metric.STRESS
        else metric.isCumulative() || metric == Metric.SLEEP
    val values = points.mapNotNull { it.value }
    val minimum = values.minOrNull() ?: 0L
    val maximum = values.maxOrNull() ?: 1L
    val low = if (bars) 0f else (minimum - if (metric == Metric.OXYGEN) 2 else 5).coerceAtLeast(0).toFloat()
    val high = when {
        metric == Metric.STRESS -> 100f
        metric == Metric.OXYGEN -> (maximum + 2).coerceAtMost(100).toFloat().coerceAtLeast(low + 1)
        bars -> maxOf(maximum.toFloat(), goal?.toFloat() ?: 0f, 1f) * 1.12f
        else -> (maximum + 5).toFloat().coerceAtLeast(low + 1)
    }
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val reveal by animateFloatAsState(if (appeared) 1f else 0f, tween(460), label = "History chart reveal")
    val density = androidx.compose.ui.platform.LocalDensity.current
    val bottomPadding = with(density) { maxOf(32.dp, measurer.measure("00", axisStyle).size.height.toDp() + 16.dp) }
    val leftPx = with(density) { 37.dp.toPx() }
    val rightPx = with(density) { 8.dp.toPx() }
    fun pick(x: Float, width: Int) {
        val fraction = ((x - leftPx) / (width - leftPx - rightPx)).coerceIn(0f, 1f)
        points.indices.minByOrNull { abs(points[it].x - fraction) }?.let(select)
    }
    val description = l(R.string.daytess_text_1_readings_recorded_2, metric.title, values.size) +
        selected?.let { points.getOrNull(it)?.let { p -> p.label + ": " + (p.value?.let { v -> historyNumber(v, metric) } ?: l(R.string.daytess_no_data)) } }.orEmpty()
    Box(Modifier.fillMaxWidth().height(184.dp)
        .pointerInput(points) {
            detectHorizontalDragGestures(onDragStart = { pick(it.x, size.width) }) { change, _ ->
                change.consume(); pick(change.position.x, size.width)
            }
        }) {
        Canvas(Modifier.matchParentSize().then(if (period == HistoryPeriod.DAY) Modifier.pointerInput(points) {
            detectTapGestures { pick(it.x, size.width) }
        } else Modifier).semantics {
            contentDescription = description
            customActions = listOf(
                CustomAccessibilityAction(l(R.string.daytess_next_value)) {
                    val next = ((selected ?: -1) + 1).coerceAtMost(points.lastIndex)
                    if (next >= 0) { select(next); true } else false
                },
                CustomAccessibilityAction(l(R.string.daytess_previous_value)) {
                    val previous = ((selected ?: points.size) - 1).coerceAtLeast(0)
                    if (points.isNotEmpty()) { select(previous); true } else false
                })
        }) {
            val left = 37.dp.toPx()
            val right = size.width - 8.dp.toPx()
            val top = 12.dp.toPx()
            val bottom = size.height - bottomPadding.toPx()
            val width = right - left
            val height = bottom - top
            val plot = Rect(left, top, right, bottom)
            val progress = if (selected == null) reveal else 1f
            fun x(p: HistoryPoint) = left + p.x * width
            fun y(v: Long) = bottom - ((v.toFloat() - low) / (high - low)).coerceIn(0f, 1f) * height
            fun axis(value: Float): String = when {
                metric == Metric.SLEEP -> if (value >= 60) String.format(appLocale, l(R.string.daytess_text_1fh), value / 60) else l(R.string.daytess_text_1_m, value.roundToLong())
                value >= 10_000 -> l(R.string.daytess_text_1_k, (value / 1000).roundToLong())
                value >= 1000 -> String.format(appLocale, l(R.string.daytess_text_1fk), value / 1000)
                else -> value.roundToLong().toString()
            }
            repeat(3) { row ->
                val value = low + (high - low) * row / 2
                val py = bottom - row * height / 2
                drawLine(colors.accent.copy(alpha = if (row == 0) .13f else .075f), Offset(left, py), Offset(right, py), .7f.dp.toPx())
                val label = measurer.measure(axis(value), axisStyle)
                drawText(label, topLeft = Offset(0f, py - label.size.height / 2))
            }
            if (goal != null) {
                val py = bottom - ((goal - low) / (high - low)).coerceIn(0f, 1f) * height
                drawLine(colors.accent.copy(alpha = .30f), Offset(left, py), Offset(right, py), .9f.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
            }
            val slot = width / points.size.coerceAtLeast(1)
            val barWidth = minOf(18.dp.toPx(), slot * if (period == HistoryPeriod.WEEK) .48f else .58f)
            val chosen = selected?.let { points.getOrNull(it) }
            chosen?.let { drawChartFocus(x(it), plot, if (bars) slot else 22.dp.toPx(), colors.accent) }
            if (bars) points.forEachIndexed { index, point ->
                val px = x(point)
                val value = point.value
                if (value == null) drawRoundRect(colors.text.copy(alpha = .16f), Offset(px - barWidth / 2, bottom - 2.dp.toPx()),
                    Size(barWidth, 2.dp.toPx()), CornerRadius(1.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(.7f.dp.toPx()))
                else {
                    val phase = if (selected == null) (progress * 1.18f - index.toFloat() / points.size.coerceAtLeast(1) * .18f).coerceIn(0f, 1f) else 1f
                    val barHeight = if (value == 0L) 3.dp.toPx() else maxOf(3.dp.toPx(), (bottom - y(value)) * phase)
                    drawSoftBar(Rect(px - barWidth / 2, bottom - barHeight, px + barWidth / 2, bottom), colors,
                        if (selected == null) .85f else if (selected == index) 1f else .30f)
                }
            } else clipRect(left = left - 8.dp.toPx(), top = top - 8.dp.toPx(), right = left + width * progress + 4.dp.toPx(), bottom = bottom + 8.dp.toPx()) {
                val groups = mutableListOf<MutableList<Offset>>()
                var previous: HistoryPoint? = null
                points.forEach { point ->
                    if (point.value == null) previous = null
                    else if (metric == Metric.OXYGEN) {
                        val position = Offset(x(point), y(point.value))
                        val radius = if (points.size < 12) 3.6f.dp.toPx() else 2.6f.dp.toPx()
                        drawCircle(scheme.surface.copy(alpha = .9f), radius + 1.3f.dp.toPx(), position)
                        drawCircle(colors.accent, radius, position)
                    } else {
                        val connected = previous?.let { prior -> if (period == HistoryPeriod.DAY) point.x - prior.x <= gap else point.x - prior.x <= 1.01f / period.days } ?: false
                        if (!connected) groups += mutableListOf<Offset>()
                        groups.last().add(Offset(x(point), y(point.value)))
                        previous = point
                    }
                }
                groups.forEach { drawSoftCurve(it, bottom, colors, nodes = period != HistoryPeriod.DAY && points.size <= 10) }
            }
            chosen?.value?.let { value ->
                val position = Offset(x(chosen), y(value))
                if (!bars) drawChartPearl(position, colors.accent, scheme.surface)
                drawChartTooltip(position, historyNumber(value, metric), plot, colors, scheme.surface, measurer, tooltipStyle)
            }
            val ticks = if (period == HistoryPeriod.DAY) dayTicks
                else points.mapIndexedNotNull { index, point ->
                    val show = period == HistoryPeriod.WEEK || index in listOf(0, 7, 14, 21, points.lastIndex)
                    if (!show) null else point.x to if (period == HistoryPeriod.WEEK)
                        point.date!!.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, appLocale)
                    else point.date!!.dayOfMonth.toString()
                }
            ticks.forEach { (fraction, value) ->
                if (chosen != null && kotlin.math.abs(fraction * width - chosen.x * width) < 24.dp.toPx()) return@forEach
                val label = measurer.measure(value, axisStyle)
                drawText(label, topLeft = Offset((left + fraction * width - label.size.width / 2).coerceIn(0f, size.width - label.size.width), bottom + 10.dp.toPx()))
            }
            chosen?.let {
                val caption = if (period == HistoryPeriod.DAY) it.label.take(5) else if (period == HistoryPeriod.WEEK)
                    it.date!!.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, appLocale) else it.date!!.dayOfMonth.toString()
                val label = measurer.measure(caption, axisStyle.copy(color = colors.surface, fontWeight = FontWeight.SemiBold))
                val pillWidth = label.size.width + 16.dp.toPx()
                val pillHeight = label.size.height + 8.dp.toPx()
                val pillLeft = (x(it) - pillWidth / 2).coerceIn(left, maxOf(left, right - pillWidth))
                drawRoundRect(colors.text, Offset(pillLeft, bottom + 5.dp.toPx()), Size(pillWidth, pillHeight), CornerRadius(pillHeight / 2))
                drawText(label, topLeft = Offset(pillLeft + 8.dp.toPx(), bottom + 9.dp.toPx()))
            }
        }
        if (period != HistoryPeriod.DAY) Row(Modifier.matchParentSize().padding(start = 37.dp, end = 8.dp, top = 4.dp)) {
            points.forEachIndexed { index, point ->
                Box(Modifier.weight(1f).fillMaxHeight().clickable(interactionSource = null, indication = null,
                    role = Role.Button, onClickLabel = l(R.string.daytess_choose_a_day)) { select(index) }
                    .clearAndSetSemantics {
                        contentDescription = point.label + " · " + (point.value?.let { formatMetric(it, metric) } ?: l(R.string.daytess_no_data))
                        onClick(l(R.string.daytess_choose_a_day)) { select(index); true }
                        this.selected = selected == index
                    })
            }
        }
    }
}
