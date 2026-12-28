package app.daytess.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import java.time.*
import java.time.temporal.ChronoUnit
import kotlin.math.*

/** A distinct, read-only recap; it can also be opened during an ongoing trip. */
@Composable
internal fun TravelRecapScreen(trip: Journey, error: String?, firstPageHeight: Dp,
                              back: () -> Unit, resume: () -> Unit, openDay: (LocalDate, Metric) -> Unit) {
    val motion = remember(trip.id, trip.ended != null) { Animatable(0f) }
    LaunchedEffect(motion) { motion.animateTo(1f, tween(1900, easing = LinearEasing)) }
    val analysis = remember(trip, LocalDate.now()) { analyzeTravel(trip) }
    val colors = categoryColors(Category.SLEEP)
    val activity = categoryColors(Category.ACTIVITY)
    val recorded = trip.days.filter { it.steps != null }
    val nights = trip.days.filter { it.sleep != null }
    val longest = nights.maxByOrNull { it.sleep!! }
    val count = ChronoUnit.DAYS.between(trip.startDate, trip.endDate) + 1
    val mean = recorded.takeIf { it.isNotEmpty() }?.map { it.steps!! }?.average()?.roundToLong()
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionIcon(R.drawable.band_chevron_left, l(R.string.daytess_go_back), back)
            Text(l(R.string.daytess_travel_recap), style = MaterialTheme.typography.titleLarge)
        }
        Box(Modifier.fillMaxWidth().height((firstPageHeight - 60.dp).coerceAtLeast(420.dp))
            .travelSharedBounds("travel-hero").clip(DaytessSpace.summary).background(insightGradient())) {
            Canvas(Modifier.matchParentSize()) {
                val p = motion.value.travelPhase(0f, .62f)
                val w = size.width; val h = size.height
                val center = Offset(w * .86f, h * .22f)
                drawCircle(colors.medium.copy(alpha = .14f), w * .23f, center)
                drawArc(colors.accent.copy(alpha = .35f), -90f, 360f * p, false,
                    center - Offset(w * .11f, w * .11f), Size(w * .22f, w * .22f), style = Stroke(1.3.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx()))))
                val needle = Path().apply { moveTo(center.x + w * .025f, center.y - w * .055f)
                    lineTo(center.x + w * .025f, center.y + w * .015f); lineTo(center.x - w * .025f, center.y + w * .055f)
                    lineTo(center.x - w * .025f, center.y - w * .015f); close() }
                drawPath(needle, colors.accent.copy(alpha = .55f * p))
                drawCircle(Color.White.copy(alpha = p), 2.dp.toPx(), center)
                val route = Path().apply { moveTo(-w * .04f, h * .96f)
                    cubicTo(w * .2f, h * .88f, w * .52f, h * 1.07f, w * 1.05f, h * .91f) }
                val measure = PathMeasure().apply { setPath(route, false) }
                val reveal = Path(); measure.getSegment(0f, measure.length * p, reveal)
                drawPath(reveal, colors.accent.copy(alpha = .17f), style = Stroke(20.dp.toPx(), cap = StrokeCap.Round))
                drawPath(reveal, Color.White.copy(alpha = .8f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 6.dp.toPx()))))
                val marker = measure.getPosition(measure.length * p)
                drawCircle(colors.accent, 4.dp.toPx(), marker)
                drawCircle(Color.White, 4.dp.toPx(), marker, style = Stroke(1.5.dp.toPx()))
            }
            Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(trip.name, Modifier.fillMaxWidth(.78f).travelReveal({ motion.value }, .02f, .3f), maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = colors.text)
                    Text(trip.startDate.format(dateText) + if (trip.startDate == trip.endDate) "" else " — ${trip.endDate.format(dateText)}",
                        style = MaterialTheme.typography.bodySmall, color = colors.text)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(analysis.steps?.let { number((it * motion.value.travelPhase(.12f, .8f)).roundToLong()) } ?: "—",
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 44.sp, letterSpacing = (-1.8).sp), color = colors.text)
                    Text(l(R.string.daytess_steps_on_this_trip_0534), style = MaterialTheme.typography.bodySmall, color = colors.text)
                }
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(Modifier.fillMaxWidth().travelReveal({ motion.value }, .22f, .62f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        RecapFact(l(R.string.daytess_distance_0535), analysis.km?.let { String.format(appLocale, l(R.string.daytess_text_1f_km), it) } ?: "—", Modifier.weight(1f), colors.text)
                        RecapFact(l(R.string.daytess_travelling_0536), "${count} " + when {
                            appLocale.language != "ru" -> if (count == 1L) l(R.string.daytess_day_0538) else l(R.string.daytess_days)
                            count % 100 in 11L..14L -> l(R.string.daytess_days)
                            count % 10 == 1L -> l(R.string.daytess_day_0538)
                            count % 10 in 2L..4L -> l(R.string.daytess_days_0539)
                            else -> l(R.string.daytess_days)
                        }, Modifier.weight(1f), colors.text)
                    }
                    HorizontalDivider(color = colors.accent.copy(alpha = .12f))
                    Row(Modifier.fillMaxWidth().travelReveal({ motion.value }, .3f, .7f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        RecapFact(l(R.string.daytess_average_sleep), analysis.sleep?.let { l(R.string.daytess_text_1_h_2_m, it / 60, it % 60) } ?: "—", Modifier.weight(1f), colors.text)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(analysis.active?.steps?.let(::number) ?: "—", style = MaterialTheme.typography.headlineSmall, color = colors.text)
                            Text(l(R.string.daytess_daily_record), style = MaterialTheme.typography.labelSmall, color = colors.text)
                            analysis.active?.date?.let { Text(it.format(dateText), style = MaterialTheme.typography.labelSmall, color = colors.text) }
                        }
                    }
                }
                val relative = analysis.relative
                Text(if (relative != null && abs(relative) >= .05)
                    l(R.string.daytess_text_1_2_steps_than_at_home, abs(relative * 100).roundToLong(), if (relative > 0) l(R.string.daytess_more_0543) else l(R.string.daytess_fewer))
                    else "Daytess", modifier = Modifier.travelReveal({ motion.value }, .48f, .9f),
                    style = MaterialTheme.typography.labelMedium, color = colors.text)
            }
        }
        val manual = trip.days.mapNotNull { it.manual }
        if (manual.isNotEmpty()) Text(l(R.string.daytess_manual_walk_recap,
            walkingSummary(manual.sumOf { it.steps }, manual.sumOf { it.km })),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (recorded.size >= 2) Column(Modifier.travelReveal({ motion.value }, .28f, .72f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(l(R.string.daytess_steps_by_day), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (mean != null) Text(l(R.string.daytess_text_1_day, number(mean)), style = MaterialTheme.typography.labelSmall, color = activity.accent)
            }
            RecapDays(trip, motion.value)
        }
        val peak = analysis.active
        if (peak != null) RecapMoment(if (count == 1L) l(R.string.daytess_first_day) else l(R.string.daytess_most_steps), number(peak.steps!!), peak.date.format(dateText),
            Category.ACTIVITY, R.drawable.band_activity_running, motion.value, .4f) { openDay(peak.date, Metric.STEPS) }
        if (analysis.relative != null && abs(analysis.relative) >= .05) {
            val percentage = abs(analysis.relative * 100).roundToLong()
            RecapMoment(if (analysis.relative > 0) l(R.string.daytess_more_movement_than_at_home) else l(R.string.daytess_less_movement_than_at_home),
                "${percentage}%", l(R.string.daytess_steps_per_day), Category.ACTIVITY, R.drawable.band_activity_running, motion.value, .44f) { openDay(trip.endDate, Metric.STEPS) }
        }
        if (analysis.sleep != null) {
            val change = analysis.sleepChange
            val caption = if (change == null || abs(change) < 15) l(R.string.daytess_average_per_night)
                else l(R.string.daytess_text_1_2_than_at_home, duration(abs(change)), if (change > 0) l(R.string.daytess_more_0543) else l(R.string.daytess_fewer))
            RecapMoment(l(R.string.daytess_sleep_on_this_trip), duration(analysis.sleep), caption,
                Category.SLEEP, R.drawable.band_nights_stay, motion.value, .48f) { openDay(trip.endDate, Metric.SLEEP) }
        }
        if (longest != null && nights.size >= 2) RecapMoment(l(R.string.daytess_longest_night), duration(longest.sleep!!), longest.date.format(dateText),
            Category.SLEEP, R.drawable.band_nights_stay, motion.value, .52f) { openDay(longest.date, Metric.SLEEP) }
        val series = longestActiveSeries(trip)
        if (series >= 2) RecapMoment(l(R.string.daytess_consecutive_active_days), series.toString(), l(R.string.daytess_longest_streak),
            Category.ACTIVITY, R.drawable.band_bar_chart, motion.value, .56f) { openDay(trip.endDate, Metric.STEPS) }
        if (analysis.pulseChange != null && abs(analysis.pulseChange) >= 1) RecapMoment(l(R.string.daytess_night_heart_rate),
            l(R.string.daytess_text_1_2_bpm_0559, if (analysis.pulseChange > 0) "+" else "−", abs(analysis.pulseChange).roundToLong()),
            if (analysis.pulseChange > 0) l(R.string.daytess_higher_than_at_home) else l(R.string.daytess_lower_than_at_home), Category.PULSE, R.drawable.band_heart, motion.value, .6f) { openDay(trip.endDate, Metric.PULSE) }
        analysis.coverage?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        if (trip.ended != null && trip.endDate == LocalDate.now()) TextButton(onClick = resume, shape = CircleShape,
            modifier = Modifier.fillMaxWidth()) { Text(l(R.string.daytess_resume_trip)) }
        FilledTonalButton(onClick = back, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Text(if (trip.ended == null) l(R.string.daytess_back_to_trip) else l(R.string.daytess_home))
        }
        Spacer(Modifier.height(12.dp))
    }
}

private fun longestActiveSeries(trip: Journey): Int {
    val baseline = trip.baseline.steps?.takeIf { it > 0 } ?: return 0
    var best = 0; var current = 0; var previous: LocalDate? = null
    trip.days.sortedBy { it.date }.filter { it.date < LocalDate.now() }.forEach { day ->
        current = if ((day.steps ?: 0).toDouble() > baseline * 1.2) {
            if (previous == day.date.minusDays(1)) current + 1 else 1
        } else 0
        previous = day.date; best = maxOf(best, current)
    }
    return best
}

@Composable
private fun RecapFact(label: String, value: String, modifier: Modifier, color: Color) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
private fun RecapMoment(title: String, value: String, caption: String, category: Category, icon: Int,
                        progress: Float, start: Float, open: () -> Unit) {
    val colors = categoryColors(category)
    Surface(onClick = open, shape = DaytessSpace.metric, color = colors.surface,
        modifier = Modifier.fillMaxWidth().travelReveal({ progress }, start, (start + .32f).coerceAtMost(1f))) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(painterResource(icon), null, Modifier.size(24.dp), colors.accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = colors.text)
                Text(value, style = MaterialTheme.typography.headlineMedium, color = colors.text)
                Text(caption, style = MaterialTheme.typography.bodySmall, color = colors.text)
            }
            Icon(painterResource(R.drawable.band_arrow_forward), l(R.string.daytess_details), Modifier.size(17.dp), colors.accent)
        }
    }
}

@Composable
private fun RecapDays(trip: Journey, progress: Float) {
    val colors = categoryColors(Category.ACTIVITY)
    val start = maxOf(trip.startDate, trip.endDate.minusDays(29))
    val length = (ChronoUnit.DAYS.between(start, trip.endDate) + 1).toInt()
    val days = (0 until length).map { trip.days.find { day -> day.date == start.plusDays(it.toLong()) } }
    val maximum = days.mapNotNull { it?.steps }.maxOrNull()?.coerceAtLeast(1) ?: 1L
    Surface(shape = DaytessSpace.metric, color = colors.surface.copy(alpha = .6f)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Canvas(Modifier.fillMaxWidth().height(88.dp)) {
                val slots = maxOf(5, days.size); val gap = minOf(8.dp.toPx(), size.width / (slots * 3))
                val width = (size.width - gap * (slots - 1)) / slots
                days.forEachIndexed { index, day ->
                    val value = day?.steps
                    val x = index * (width + gap)
                    val reveal = progress.travelPhase(.3f + .2f * index / slots, .7f + .2f * index / slots)
                    if (value != null) {
                        val height = maxOf(2.dp.toPx(), size.height * value / maximum * reveal)
                        drawRoundRect(if (value == maximum) colors.accent else colors.medium, Offset(x, size.height - height),
                            Size(width, height), CornerRadius(minOf(width / 2, 6.dp.toPx())))
                    } else drawCircle(colors.medium.copy(alpha = .4f), 1.5.dp.toPx(), Offset(x + width / 2, size.height - 2.dp.toPx()))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(start.format(dateText), style = MaterialTheme.typography.labelSmall, color = colors.text)
                if (start != trip.endDate) Text(trip.endDate.format(dateText), style = MaterialTheme.typography.labelSmall, color = colors.text)
            }
        }
    }
}
