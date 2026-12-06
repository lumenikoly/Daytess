package app.openband.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.openband.analytics.*
import app.openband.api.*
import java.time.LocalDate
import kotlin.math.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class PatternView(val association: Association, val points: List<Pair<Double, Double>>,
                               val title: String, val x: String, val y: String, val category: Category)

private fun patternViews(days: List<BandDay>, end: LocalDate): List<PatternView> {
    val finished = minOf(end, LocalDate.now().minusDays(1))
    val pulses = days.flatMap { it.pulse }
    val records = days.filter { it.travelId == null && it.date in finished.minusDays(89)..finished }.map { day ->
        val stress = historySamples(day, Metric.STRESS).takeIf { it.size >= 10 }?.let { distribution(it.map(Measurement::value))?.median }
            ?: day.averageStress?.takeIf { it in 0..100 }?.toDouble()
        val observed = day.intervals.isNotEmpty() || day.pulse.isNotEmpty() || day.activitySamples > 0
        PatternDay(day.date, day.sleepMinutes?.takeIf { it > 0 }?.toDouble(), day.steps?.takeIf { it >= 0 }?.toDouble(), stress,
            energy = null, workouts = if (observed) day.workouts.size.toDouble() else null,
            nightPulse = day.nights.maxByOrNull { it.sleepMinutes }?.let { nightPulse(it, pulses)?.takeIf { it.count >= 3 }?.median })
    }
    return associations(records).sortedByDescending { abs(it.rho) }.mapNotNull { result ->
        val up = result.rho > 0
        val wording = when (result.kind) {
            "sleep_steps" -> Triple(if (up) l(R.string.daytess_more_steps_tend_to_follow_longer_sleep) else l(R.string.daytess_fewer_steps_tend_to_follow_longer_sleep), l(R.string.daytess_sleep), l(R.string.daytess_steps_0290))
            "steps_sleep" -> Triple(if (up) l(R.string.daytess_sleep_tends_to_be_longer_after_active_days) else l(R.string.daytess_sleep_tends_to_be_shorter_after_active_days), l(R.string.daytess_steps_0290), l(R.string.daytess_sleep_the_following_night))
            "stress_sleep" -> Triple(if (up) l(R.string.daytess_sleep_tends_to_be_longer_after_high_stress_days) else l(R.string.daytess_sleep_tends_to_be_shorter_after_high_stress_days), l(R.string.daytess_stress), l(R.string.daytess_sleep_the_following_night))
            "workout_sleep" -> Triple(if (up) l(R.string.daytess_sleep_tends_to_be_longer_after_workouts) else l(R.string.daytess_sleep_tends_to_be_shorter_after_workouts), l(R.string.daytess_sessions), l(R.string.daytess_sleep_the_following_night))
            "workout_pulse" -> Triple(if (up) l(R.string.daytess_night_heart_rate_tends_to_be_higher_after_workouts) else l(R.string.daytess_night_heart_rate_tends_to_be_lower_after_workouts), l(R.string.daytess_sessions), l(R.string.daytess_heart_rate_the_following_night))
            "stress_steps" -> Triple(if (up) l(R.string.daytess_stress_tends_to_be_higher_on_days_with_more_steps) else l(R.string.daytess_stress_tends_to_be_lower_on_days_with_more_steps), l(R.string.daytess_stress), l(R.string.daytess_steps_0290))
            else -> return@mapNotNull null
        }
        PatternView(result, patternPairs(result.kind, records), wording.first, wording.second, wording.third,
            if (result.kind == "workout_pulse") Category.PULSE else Category.SLEEP)
    }.take(3)
}

@Composable
internal fun PatternInsights(state: BandScreenState, load: suspend (LocalDate) -> List<BandDay>,
                             cache: HistoryWindowCache, dismiss: () -> Unit) {
    var retry by remember { mutableIntStateOf(0) }
    val context = analysisContext(state, 91, load, cache, retry)
    var views by remember(state.through, state.status.source, state.status.lastTransferMillis) { mutableStateOf<List<PatternView>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(context.days, context.loading, retry) {
        if (context.loading) return@LaunchedEffect
        failed = false
        try { views = withContext(Dispatchers.Default) { patternViews(context.days, state.through) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
    }
    HomeSheet(l(R.string.daytess_patterns), dismiss) {
        when {
            context.loading || (views == null && !failed) -> {
                PatternMotif()
                Text(l(R.string.daytess_comparing_records), style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            context.failed || failed -> {
                Text(l(R.string.daytess_could_not_load_history_0405), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { retry++ }) { Text(l(R.string.daytess_try_again_0406)) }
            }
            views.isNullOrEmpty() -> {
                PatternMotif()
                Text(l(R.string.daytess_no_patterns_yet), style = MaterialTheme.typography.headlineSmall)
                Text(l(R.string.daytess_keep_wearing_your_band_to_build_up_data_for_comparison), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> {
                views.orEmpty().forEach { view ->
                    val colors = categoryColors(view.category)
                    HistoryCard(colors) {
                        Text(view.title, style = MaterialTheme.typography.titleMedium)
                        PatternDots(view, colors)
                        Text(l(R.string.daytess_text_1_days_in_history, view.association.count), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(l(R.string.daytess_a_connection_does_not_mean_one_causes_the_other), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PatternMotif() {
    val sleep = categoryColors(Category.SLEEP)
    val activity = categoryColors(Category.ACTIVITY)
    Canvas(Modifier.fillMaxWidth().height(100.dp)) {
        val a = Offset(size.width * .32f, center.y)
        val b = Offset(size.width * .68f, center.y)
        drawLine(sleep.medium.copy(alpha = .7f), a, b, 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 7.dp.toPx())))
        listOf(a to sleep, b to activity).forEach { (point, colors) ->
            drawCircle(Brush.radialGradient(listOf(colors.medium.copy(alpha = .4f), Color.Transparent), point, 45.dp.toPx()), 45.dp.toPx(), point)
            drawCircle(Brush.radialGradient(listOf(colors.surface, colors.medium), point - Offset(5.dp.toPx(), 7.dp.toPx()), 37.dp.toPx()), 22.dp.toPx(), point)
        }
    }
}

@Composable
private fun PatternDots(view: PatternView, colors: MetricColors) {
    val sorted = view.points.sortedBy { it.first }
    val lowX = sorted.minOf { it.first }
    val highX = sorted.maxOf { it.first }
    val lowY = sorted.minOf { it.second }
    val highY = sorted.maxOf { it.second }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(view.y + " ↑", style = MaterialTheme.typography.labelSmall, color = colors.text)
        Canvas(Modifier.fillMaxWidth().height(116.dp).semantics {
            contentDescription = l(R.string.daytess_paired_observations_1_2_points_3, view.x, view.y, sorted.size)
        }) {
            val margin = 8.dp.toPx()
            val bottom = size.height - margin
            drawLine(colors.medium.copy(alpha = .25f), Offset(margin, bottom), Offset(size.width - margin, bottom), 1.dp.toPx())
            drawLine(colors.medium.copy(alpha = .25f), Offset(margin, margin), Offset(margin, bottom), 1.dp.toPx())
            sorted.forEach { (x, y) ->
                val point = Offset(margin + ((x - lowX) / maxOf(1.0, highX - lowX)).toFloat() * (size.width - margin * 2),
                    bottom - ((y - lowY) / maxOf(1.0, highY - lowY)).toFloat() * (size.height - margin * 2))
                drawCircle(colors.accent.copy(alpha = .12f), 6.dp.toPx(), point)
                drawCircle(colors.accent.copy(alpha = .65f), 3.dp.toPx(), point)
            }
        }
        Text(view.x + " →", Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall, color = colors.text)
    }
}
