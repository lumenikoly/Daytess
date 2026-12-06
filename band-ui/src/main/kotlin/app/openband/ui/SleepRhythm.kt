package app.openband.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.openband.analytics.sleepTiming
import app.openband.api.*
import java.time.*
import kotlin.math.*

private fun clockMinutes(value: Int): String {
    val minutes = Math.floorMod(value, 1440)
    return "%02d:%02d".format(minutes / 60, minutes % 60)
}

@Composable
internal fun SleepRhythm(days: List<BandDay>, date: LocalDate, period: HistoryPeriod) {
    val zone = remember(days) { ZoneId.of(days.lastOrNull()?.zoneId ?: ZoneId.systemDefault().id) }
    val count = if (period == HistoryPeriod.DAY) 7 else period.days
    val first = date.minusDays(count - 1L)
    val nights = remember(days, first, date, zone) { days.flatMap { it.nights }.distinctBy { it.startMillis }
        .filter { it.sleepMinutes > 0 && it.endMillis > it.startMillis && Instant.ofEpochMilli(it.endMillis).atZone(zone).toLocalDate() in first..date }
        .groupBy { Instant.ofEpochMilli(it.endMillis).atZone(zone).toLocalDate() }
        .mapValues { (_, group) -> group.maxBy { it.sleepMinutes } }.toSortedMap() }
    if (nights.size < 3) return
    val timing = remember(nights, zone) { sleepTiming(nights.values.toList(), zone) }
    val colors = categoryColors(Category.SLEEP)
    val shown = nights.entries.toList().takeLast(if (period == HistoryPeriod.MONTH) 14 else 7)
    fun localMinutes(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).let { it.hour * 60 + it.minute }
    val anchor = ((timing?.bedtime?.middle ?: localMinutes(shown.first().value.startMillis)) / 60) * 60
    fun offset(minutes: Int) = Math.floorMod(minutes - anchor + 720, 1440) - 720
    val rows = shown.map { (wakeDate, night) ->
        val start = offset(localMinutes(night.startMillis))
        var end = offset(localMinutes(night.endMillis))
        if (end <= start) end += 1440
        Triple(wakeDate, start, end)
    }
    val low = floor((rows.minOf { it.second } - 30) / 120.0).toInt() * 120
    val high = ceil((rows.maxOf { it.third } + 30) / 120.0).toInt() * 120
    val span = (high - low).coerceAtLeast(120)
    val weekday = sleepTiming(nights.filterKeys { it.dayOfWeek.value < 6 }.values.toList(), zone)
    val weekend = sleepTiming(nights.filterKeys { it.dayOfWeek.value >= 6 }.values.toList(), zone)
    val wakeShift = if (weekday != null && weekend != null) Math.floorMod(weekend.waking.middle - weekday.waking.middle + 720, 1440) - 720 else null
    val words = when {
        wakeShift != null && abs(wakeShift) >= 30 -> l(R.string.daytess_weekend_wake_up_time_is_1_by_2, if (wakeShift > 0) l(R.string.daytess_later) else l(R.string.daytess_earlier), duration(abs(wakeShift).toLong()))
        timing != null && timing.waking.deviationMinutes <= 30 -> l(R.string.daytess_you_wake_up_at_about_the_same_time)
        else -> null
    }
    var appeared by remember(first, date) { mutableStateOf(false) }
    LaunchedEffect(first, date) { appeared = true }
    val reveal by animateFloatAsState(if (appeared) 1f else 0f, tween(450), label = "Sleep timing rows")
    HistoryCard(colors) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(l(R.string.daytess_when_you_sleep), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(if (nights.size > shown.size) l(R.string.daytess_last_1_nights, shown.size) else l(R.string.daytess_text_1_nights, nights.size),
                style = MaterialTheme.typography.labelSmall, color = colors.text)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.width(38.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                rows.forEach { (day, _, _) ->
                    Box(Modifier.height(24.dp), contentAlignment = Alignment.CenterStart) {
                        Text(if (period == HistoryPeriod.MONTH) day.dayOfMonth.toString() else day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, appLocale),
                            style = MaterialTheme.typography.labelSmall, color = colors.text)
                    }
                }
            }
            Canvas(Modifier.weight(1f).height((rows.size * 24).dp).semantics {
                contentDescription = rows.joinToString("; ") { (day, start, end) ->
                    day.format(dateText) + ": " + clockMinutes(anchor + start) + " — " + clockMinutes(anchor + end)
                }
            }) {
                fun x(value: Int) = (value - low).toFloat() / span * size.width
                for (i in 0..3) {
                    val at = size.width * i / 3
                    drawLine(colors.accent.copy(alpha = .09f), Offset(at, 0f), Offset(at, size.height), .7f.dp.toPx())
                }
                timing?.let { usual ->
                    val startX = x(offset(usual.bedtime.middle))
                    var end = offset(usual.waking.middle)
                    if (end <= offset(usual.bedtime.middle)) end += 1440
                    drawRoundRect(colors.medium.copy(alpha = .12f), Offset(startX, 0f),
                        Size((x(end) - startX).coerceAtLeast(1f), size.height), CornerRadius(8.dp.toPx()))
                }
                rows.forEachIndexed { index, (_, from, to) ->
                    val y = (index * 24 + 6).dp.toPx()
                    val left = x(from)
                    val width = (x(to) - left).coerceAtLeast(1f) * reveal
                    drawRoundRect(Brush.horizontalGradient(listOf(colors.medium, colors.accent.copy(alpha = .85f))),
                        Offset(left, y), Size(width, 12.dp.toPx()), CornerRadius(6.dp.toPx()))
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(50.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                (0..3).forEach { index -> Text(clockMinutes(anchor + low + span * index / 3),
                    style = MaterialTheme.typography.labelSmall, color = colors.text) }
            }
        }
        timing?.let { usual ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                HistoryFact(l(R.string.daytess_usual_bedtime), clockMinutes(usual.bedtime.middle), Modifier.weight(1f))
                HistoryFact(l(R.string.daytess_usual_wake_up_time), clockMinutes(usual.waking.middle), Modifier.weight(1f))
            }
        }
        words?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.text) }
    }
}

/** Coverage is descriptive; it never converts missing observations into inactivity. */
@Composable
internal fun RecordCoverage(days: List<BandDay>, date: LocalDate, metric: Metric, period: HistoryPeriod) {
    if (period != HistoryPeriod.DAY || metric !in listOf(Metric.PULSE, Metric.OXYGEN, Metric.STRESS)) return
    val day = days.find { it.date == date } ?: return
    val zone = ZoneId.of(day.zoneId)
    val midnight = date.atStartOfDay(zone)
    val end = date.plusDays(1).atStartOfDay(zone)
    val cutoff = minOf(Instant.now(), end.toInstant())
    val hours = generateSequence(midnight) { it.plusHours(1) }.takeWhile { it < end }.map { it.toEpochSecond() }.toList()
    val samples = historySamples(day, metric).filter { it.epochSeconds <= cutoff.epochSecond }
    val elapsedHours = hours.count { it <= cutoff.epochSecond }
    if (samples.isEmpty()) return
    val observed = samples.map { Instant.ofEpochSecond(it.epochSeconds).atZone(zone).truncatedTo(java.time.temporal.ChronoUnit.HOURS).toEpochSecond() }.toSet()
    if (observed.size >= elapsedHours) return
    val colors = categoryColors(metric.category())
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(l(R.string.daytess_readings_by_hour), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(l(R.string.daytess_with_gaps), style = MaterialTheme.typography.labelSmall, color = colors.text)
        }
        Canvas(Modifier.fillMaxWidth().height(5.dp).semantics {
            contentDescription = l(R.string.daytess_readings_in_1_of_2_elapsed_hours_blank_areas_have_no_readings, observed.size, elapsedHours)
        }) {
            val slot = size.width / hours.size
            hours.forEachIndexed { index, hour ->
                val color = when { hour in observed -> colors.accent.copy(alpha = .6f)
                    hour <= cutoff.epochSecond -> colors.medium.copy(alpha = .25f); else -> colors.surface }
                drawRoundRect(color, Offset(index * slot + 1.dp.toPx(), 0f), Size(maxOf(1f, slot - 2.dp.toPx()), size.height), CornerRadius(2.dp.toPx()))
            }
        }
    }
}
