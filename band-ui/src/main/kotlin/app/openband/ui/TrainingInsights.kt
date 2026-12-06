package app.openband.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.openband.analytics.*
import app.openband.api.*
import kotlin.math.*

@Composable
internal fun RecoveryCard(recovery: PulseRecovery) {
    val colors = categoryColors(Category.PULSE)
    val surface = MaterialTheme.colorScheme.surface
    val change = recovery.difference
    if (recovery.finish == null && recovery.after == null) {
        Surface(shape = DaytessSpace.softControl, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
            Text(l(R.string.daytess_no_heart_rate_readings_just_after_the_workout), Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodySmall, color = colors.text)
        }
        return
    }
    HistoryCard(colors) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(l(R.string.daytess_after_the_finish), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (change != null) Text((if (change > 0) "−" else if (change < 0) "+" else "") + abs(change) + l(R.string.daytess_bpm_0465),
                style = MaterialTheme.typography.titleMedium, color = colors.text)
        }
        Canvas(Modifier.fillMaxWidth().height(64.dp).semantics {
            contentDescription = if (change == null) l(R.string.daytess_not_enough_readings_at_the_finish_or_a_minute_later)
                else l(R.string.daytess_heart_rate_at_the_finish_1_one_minute_later_2_bpm, recovery.finish!!.bpm, recovery.after!!.bpm)
        }) {
            val a = recovery.finish?.bpm
            val b = recovery.after?.bpm
            val high = maxOf(a ?: 0, b ?: 0)
            val low = minOf(a ?: high, b ?: high)
            fun y(value: Int?) = if (value == null || high == low) center.y else
                size.height - 12.dp.toPx() - (value - low).toFloat() / (high - low) * (size.height - 24.dp.toPx())
            val start = Offset(14.dp.toPx(), y(a))
            val end = Offset(size.width - 14.dp.toPx(), y(b))
            drawLine(colors.accent.copy(alpha = .3f), start, end, 2.dp.toPx(), StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx())))
            if (a != null) drawChartPearl(start, colors.accent, surface)
            else drawCircle(colors.medium, 5.dp.toPx(), start, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f.dp.toPx()))
            if (b != null) drawChartPearl(end, colors.accent, surface)
            else drawCircle(colors.medium, 5.dp.toPx(), end, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            HistoryFact(l(R.string.daytess_at_the_finish), recovery.finish?.let { l(R.string.daytess_text_1_bpm, it.bpm) } ?: "—", Modifier.weight(1f))
            HistoryFact(l(R.string.daytess_after_1_min), recovery.after?.let { l(R.string.daytess_text_1_bpm, it.bpm) } ?: "—", Modifier.weight(1f))
        }
        if (change == null) Text(l(R.string.daytess_not_enough_readings_at_the_end_of_the_workout_or_just_after_it), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SportBalance(workouts: List<Workout>) {
    val volumes = remember(workouts) { sportVolumes(workouts) }
    if (volumes.size < 2) return
    val total = volumes.sumOf { it.seconds }.coerceAtLeast(1)
    val palettes = listOf(Category.ACTIVITY, Category.SLEEP, Category.OXYGEN, Category.STRESS).map { categoryColors(it) }
    val items = if (volumes.size <= 4) volumes else volumes.take(3) + SportVolume(l(R.string.daytess_other), volumes.drop(3).sumOf { it.sessions },
        volumes.drop(3).sumOf { it.seconds }, null, 0)
    HistoryCard(categoryColors(Category.ACTIVITY)) {
        Text(l(R.string.daytess_time_by_sport), style = MaterialTheme.typography.titleMedium)
        Canvas(Modifier.fillMaxWidth().height(20.dp).semantics {
            contentDescription = items.joinToString("; ") { it.sport + ": " + trainingDuration(it.seconds) }
        }) {
            var left = 0f
            items.forEachIndexed { index, item ->
                val width = item.seconds.toFloat() / total * size.width
                val gap = minOf(3.dp.toPx(), width * .1f)
                val colors = palettes[index]
                drawRoundRect(Brush.horizontalGradient(listOf(colors.medium, colors.accent)), Offset(left + gap / 2, 0f),
                    Size(maxOf(1f, width - gap), size.height), CornerRadius(minOf(size.height / 2, width / 2)))
                left += width
            }
        }
        items.forEachIndexed { index, item ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Canvas(Modifier.size(7.dp)) { drawCircle(palettes[index].accent) }
                Text(item.sport, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(trainingDuration(item.seconds), style = MaterialTheme.typography.labelMedium, color = palettes[index].text)
            }
        }
    }
}
