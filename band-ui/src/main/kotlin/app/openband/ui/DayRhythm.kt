package app.openband.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.openband.api.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class DayMoment { SLEEP, MOVEMENT, TRAINING }
private data class DaySpan(val start: Long, val end: Long, val kind: DayMoment)

/** Step records indicate movement within an hour, never its exact duration. */
private fun daySpans(day: BandDay, until: Long): List<DaySpan> {
    val zone = ZoneId.of(day.zoneId)
    val movement = hourlySteps(day.intervals.filter { it.epochSeconds * 1000 < until }, zone)
        .filter { it.steps > 0 }.map { hour ->
            val start = Instant.ofEpochSecond(hour.epochSeconds).atZone(zone)
            DaySpan(hour.epochSeconds * 1000, start.plusHours(1).toInstant().toEpochMilli(), DayMoment.MOVEMENT)
        }
    val sleep = day.timelineNights.flatMap { night ->
        if (night.stages.isEmpty()) listOf(DaySpan(night.startMillis, night.endMillis, DayMoment.SLEEP))
        else night.stages.filter { !it.awake }.map { DaySpan(it.startMillis, it.endMillis, DayMoment.SLEEP) }
    }
    val workouts = day.timelineWorkouts.map { DaySpan(it.startMillis, it.endMillis, DayMoment.TRAINING) }
    // Draw the hourly context first; timed sleep and workout records take precedence.
    return movement + sleep + workouts
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun HomeDayFlow(day: BandDay, now: Instant) {
    val zone = remember(day.zoneId) { ZoneId.of(day.zoneId) }
    val start = day.date.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = day.date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val until = now.toEpochMilli().coerceIn(start, end)
    val spans = remember(day, until) { daySpans(day, until).filter { it.start < until && it.end > start && it.end > it.start } }
    if (spans.isEmpty()) return
    val sleep = categoryColors(Category.SLEEP)
    val activity = categoryColors(Category.ACTIVITY)
    val training = categoryColors(Category.PULSE)
    val scheme = MaterialTheme.colorScheme
    val palette = mapOf(DayMoment.SLEEP to sleep.accent, DayMoment.MOVEMENT to activity.medium, DayMoment.TRAINING to training.accent)
    val elapsed = (end - start).toFloat()
    val ongoing = until < end
    Surface(shape = DaytessSpace.metric, color = scheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(l(R.string.daytess_daily_rhythm), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (ongoing) Text(l(R.string.daytess_now) + now.atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm")),
                    style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Canvas(Modifier.fillMaxWidth().height(28.dp).semantics {
                    contentDescription = l(R.string.daytess_daily_timeline_sleep_movement_and_workouts_movement_marks_hours_w)
                }) {
                    fun x(stamp: Long) = (stamp - start) / elapsed * size.width
                    val top = 7.dp.toPx()
                    val height = 14.dp.toPx()
                    val radius = CornerRadius(height / 2)
                    drawRoundRect(scheme.surfaceContainerHigh.copy(alpha = .4f), Offset(0f, top), Size(size.width, height), radius)
                    val untilX = x(until)
                    drawRoundRect(scheme.surfaceContainerHigh, Offset(0f, top), Size(untilX, height), radius)
                    // Resolve overlaps once so differently coloured spans meet cleanly.
                    val cuts = (listOf(start, until) + spans.flatMap { listOf(it.start.coerceIn(start, until), it.end.coerceIn(start, until)) })
                        .distinct().sorted()
                    val resolved = mutableListOf<DaySpan>()
                    cuts.zipWithNext().forEach { (from, to) ->
                        val middle = from + (to - from) / 2
                        val kind = spans.lastOrNull { middle >= it.start && middle < it.end }?.kind
                        if (kind != null) {
                            val previous = resolved.lastOrNull()
                            if (previous?.kind == kind && previous.end == from) resolved[resolved.lastIndex] = previous.copy(end = to)
                            else resolved += DaySpan(from, to, kind)
                        }
                    }
                    resolved.forEach { span ->
                        val left = x(span.start)
                        val right = x(span.end)
                        val color = palette.getValue(span.kind)
                        drawRoundRect(Brush.verticalGradient(listOf(lerp(color, Color.White, .12f), color), top, top + height),
                            Offset(left, top), Size(right - left, height), CornerRadius(minOf(3.dp.toPx(), (right - left) / 2)))
                    }
                    if (ongoing && until > start) {
                        drawLine(scheme.onSurfaceVariant.copy(alpha = .55f), Offset(untilX, 2.dp.toPx()),
                            Offset(untilX, size.height - 2.dp.toPx()), 1.dp.toPx())
                        drawCircle(scheme.surface, 4.dp.toPx(), Offset(untilX, size.height / 2))
                        drawCircle(scheme.onSurfaceVariant, 2.dp.toPx(), Offset(untilX, size.height / 2))
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth().height(22.dp)) {
                    listOf(0, 6, 12, 18, 24).forEach { hour ->
                        val stamp = if (hour == 24) end else day.date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
                        val fraction = (stamp - start) / elapsed
                        Text(hour.toString().padStart(2, '0'),
                            Modifier.offset(x = (maxWidth * fraction - 9.dp).coerceIn(0.dp, maxWidth - 18.dp)),
                            style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    }
                }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(DayMoment.SLEEP to l(R.string.daytess_sleep), DayMoment.MOVEMENT to l(R.string.daytess_movement), DayMoment.TRAINING to l(R.string.daytess_workout))
                    .filter { (kind, _) -> spans.any { it.kind == kind } }.forEach { (kind, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Canvas(Modifier.size(7.dp).clip(CircleShape)) { drawCircle(palette.getValue(kind)) }
                            Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                    }
            }
        }
    }
}
