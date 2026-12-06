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
    NumberFormat.getNumberInstance(appLocale).apply { maximumFractionDigits = 2 }.format(km) + l(R.string.daytess_km)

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
    Metric.ENERGY -> l(R.string.daytess_text_1_kcal, value)
    Metric.STANDING -> l(R.string.daytess_text_1_h, value)
    Metric.SLEEP -> duration(value)
    Metric.PULSE -> l(R.string.daytess_text_1_bpm_on_average, value)
    Metric.OXYGEN -> l(R.string.daytess_text_1_on_average, value)
    Metric.STRESS -> l(R.string.daytess_text_1_points_on_average, value)
}

@Composable
internal fun SleepBreakdown(night: Night) {
    Text("${time(night.startMillis / 1000)} — ${time(night.endMillis / 1000)}",
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(duration(night.sleepMinutes), style = MaterialTheme.typography.headlineMedium)
    SleepStages(night)
    if (night.stages.isNotEmpty()) {
        val awakenings = night.stages.zipWithNext().count { (previous, next) -> !previous.awake && next.awake }
        Text(l(R.string.daytess_awakenings_1, awakenings))
    }
    val stages = listOf(l(R.string.daytess_light) to night.lightMinutes, l(R.string.daytess_deep) to night.deepMinutes,
        l(R.string.daytess_rem) to night.remMinutes, l(R.string.daytess_awake_0359) to night.awakeMinutes)
    if (stages.any { it.second > 0 }) {
        stages.forEach { (name, minutes) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f))
                Text(duration(minutes), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
