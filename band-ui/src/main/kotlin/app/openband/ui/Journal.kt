package app.openband.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.openband.api.*
import java.text.NumberFormat
import java.time.LocalDate
import kotlin.math.roundToLong

internal fun kilometers(km: Double): String =
    NumberFormat.getNumberInstance(russian).apply { maximumFractionDigits = 2 }.format(km) + " км"

internal fun metricValue(day: BandDay, metric: Metric): Long? = when (metric) {
    Metric.STEPS -> day.steps
    Metric.ENERGY -> day.kcal?.toLong()
    Metric.STANDING -> day.standing?.toLong()
    Metric.SLEEP -> day.sleepMinutes
    Metric.PULSE -> day.pulse.takeIf { it.isNotEmpty() }?.map { it.bpm }?.average()?.roundToLong()
    Metric.OXYGEN -> day.averageOxygen?.toLong() ?: day.oxygen.takeIf { it.isNotEmpty() }?.map { it.value }?.average()?.roundToLong()
    Metric.STRESS -> day.averageStress?.toLong() ?: day.stress.takeIf { it.isNotEmpty() }?.map { it.value }?.average()?.roundToLong()
}

internal fun formatMetric(value: Long, metric: Metric): String = when (metric) {
    Metric.STEPS -> number(value)
    Metric.ENERGY -> "$value ккал"
    Metric.STANDING -> "$value ч"
    Metric.SLEEP -> duration(value)
    Metric.PULSE -> "$value уд/мин в среднем"
    Metric.OXYGEN -> "$value % в среднем"
    Metric.STRESS -> "$value балл. в среднем"
}

@Composable
internal fun SleepBreakdown(night: Night) {
    Text("${time(night.startMillis / 1000)} — ${time(night.endMillis / 1000)}",
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(duration(night.sleepMinutes), style = MaterialTheme.typography.headlineMedium)
    SleepStages(night)
    if (night.stages.isNotEmpty()) {
        val awakenings = night.stages.zipWithNext().count { (previous, next) -> !previous.awake && next.awake }
        Text("Переходов от сна к бодрствованию по данным браслета: $awakenings")
    }
    val stages = listOf("Лёгкий" to night.lightMinutes, "Глубокий" to night.deepMinutes,
        "Быстрый (REM)" to night.remMinutes, "Бодрствование" to night.awakeMinutes)
    if (stages.any { it.second > 0 }) {
        stages.forEach { (name, minutes) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f))
                Text(duration(minutes), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
