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
            "sleep_steps" -> Triple(if (up) "Больше сна чаще совпадает с большим числом шагов" else "После более долгого сна шагов чаще меньше", "Сон", "Шаги")
            "steps_sleep" -> Triple(if (up) "После подвижных дней сон чаще дольше" else "После подвижных дней сон чаще короче", "Шаги", "Сон следующей ночи")
            "stress_sleep" -> Triple(if (up) "При высоких замерах стресса следующая ночь чаще длиннее" else "При высоких замерах стресса следующая ночь чаще короче", "Стресс", "Сон следующей ночи")
            "workout_sleep" -> Triple(if (up) "После дней с занятиями сон чаще дольше" else "После дней с занятиями сон чаще короче", "Занятия", "Сон следующей ночи")
            "workout_pulse" -> Triple(if (up) "После дней с занятиями ночной пульс чаще выше" else "После дней с занятиями ночной пульс чаще ниже", "Занятия", "Пульс следующей ночью")
            "stress_steps" -> Triple(if (up) "Больше шагов чаще совпадает с более высокими замерами стресса" else "Больше шагов чаще совпадает с меньшим стрессом", "Стресс", "Шаги")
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
    HomeSheet("Что повторяется", dismiss) {
        when {
            context.loading || (views == null && !failed) -> {
                PatternMotif()
                Text("Смотрим на твои дни вместе", style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            context.failed || failed -> {
                Text("Не удалось собрать историю", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { retry++ }) { Text("Попробовать ещё раз") }
            }
            views.isNullOrEmpty() -> {
                PatternMotif()
                Text("Пока без явных связей", style = MaterialTheme.typography.headlineSmall)
                Text("По мере накопления записей здесь появятся наблюдения.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> {
                views.orEmpty().forEach { view ->
                    val colors = categoryColors(view.category)
                    HistoryCard(colors) {
                        Text(view.title, style = MaterialTheme.typography.titleMedium)
                        PatternDots(view, colors)
                        Text("${view.association.count} дней в истории", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text("Связь в записях не объясняет её причину.", style = MaterialTheme.typography.bodySmall,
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
            contentDescription = "Совместные наблюдения: ${view.x}, ${view.y}. Точек: ${sorted.size}"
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
