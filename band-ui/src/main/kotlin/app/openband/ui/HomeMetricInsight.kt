package app.openband.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.openband.analytics.*
import app.openband.api.*
import java.time.*
import kotlin.math.*

private data class MetricComparison(val value: Long, val profile: PersonalProfile, val title: String, val caption: String)

/** Match daily totals only with finished days; live samples use the same local-clock window. */
private fun metricComparison(state: BandScreenState, metric: Metric, now: Instant): MetricComparison? {
    val day = state.days.find { it.date == state.through } ?: return null
    val zone = ZoneId.of(day.zoneId)
    val history = ordinaryDays(state.days, day.date, 14)
    val reference = mutableMapOf<LocalDate, Double>()
    val current: Long
    val caption: String
    when (metric) {
        Metric.SLEEP -> {
            current = day.sleepMinutes?.takeIf { it > 0 } ?: return null
            history.forEach { record -> record.sleepMinutes?.takeIf { it > 0 }?.let { reference[record.date] = it.toDouble() } }
            caption = "По предыдущим ночам"
        }
        Metric.STEPS -> {
            val hour = now.atZone(zone).hour
            if (hour == 0 || day.date != now.atZone(zone).toLocalDate()) return null
            fun prefix(record: BandDay): Long? {
                val recordZone = ZoneId.of(record.zoneId)
                val hours = record.intervals.associateBy { it.epochSeconds }
                var cursor = record.date.atStartOfDay(recordZone)
                val end = record.date.atTime(hour, 0).atZone(recordZone)
                var sum = 0L
                while (cursor < end) {
                    val steps = hours[cursor.toEpochSecond()]?.steps?.takeIf { it >= 0 } ?: return null
                    sum += steps
                    cursor = cursor.plusHours(1)
                }
                return sum
            }
            current = prefix(day) ?: return null
            history.forEach { record -> prefix(record)?.let { reference[record.date] = it.toDouble() } }
            caption = "Шаги к %02d:00 в прошлые дни".format(hour)
        }
        Metric.PULSE, Metric.STRESS, Metric.OXYGEN -> {
            val samples = historySamples(day, metric).filter { it.epochSeconds <= now.epochSecond }
            val last = samples.lastOrNull() ?: return null
            val minimum = if (metric == Metric.OXYGEN) 1 else 3
            val recent = samples.filter { it.epochSeconds >= last.epochSeconds - 3600 }
            if (recent.size < minimum) return null
            if (minimum > 1 && recent.last().epochSeconds - recent.first().epochSeconds < 1200) return null
            current = if (metric == Metric.OXYGEN) last.value.toLong() else distribution(recent.map { it.value })!!.median.roundToLong()
            val until = Instant.ofEpochSecond(last.epochSeconds).atZone(zone).let { it.hour * 60 + it.minute }
            val from = maxOf(0, until - 60)
            history.forEach { record ->
                val localZone = ZoneId.of(record.zoneId)
                val matching = historySamples(record, metric).filter {
                    val clock = Instant.ofEpochSecond(it.epochSeconds).atZone(localZone)
                    clock.hour * 60 + clock.minute in from..until
                }
                if (matching.size >= minimum && (minimum == 1 || matching.last().epochSeconds - matching.first().epochSeconds >= 1200))
                    distribution(matching.map { it.value })?.median?.let { reference[record.date] = it }
            }
            caption = "Обычно в %02d:%02d–%02d:%02d".format(from / 60, from % 60, until / 60, until % 60)
        }
        else -> return null
    }
    val profile = personalProfile(reference, day.date, 90) ?: return null
    val threshold = when (metric) { Metric.SLEEP -> 30.0; Metric.STEPS -> 750.0; Metric.PULSE -> 4.0; Metric.STRESS -> 8.0; else -> 2.0 }
    val delta = current - profile.median
    val high = current > profile.high && delta >= threshold
    val low = current < profile.low && delta <= -threshold
    val title = when (metric) {
        Metric.SLEEP -> when { high -> "Сна больше обычного"; low -> "Сна меньше обычного"; else -> "Сон как обычно" }
        Metric.STEPS -> when { high -> "Шагов больше обычного"; low -> "Шагов меньше обычного"; else -> "В привычном темпе" }
        Metric.STRESS -> when { high -> "Стресс выше обычного"; low -> "Стресс ниже обычного"; else -> "Стресс как обычно" }
        Metric.PULSE -> when { high -> "Пульс выше обычного"; low -> "Пульс ниже обычного"; else -> "Пульс как обычно" }
        else -> when { high -> "Кислород выше обычного"; low -> "Кислород ниже обычного"; else -> "Кислород как обычно" }
    }
    return MetricComparison(current, profile, title, caption)
}

@Composable
internal fun HomeMetricInsight(state: BandScreenState, metric: Metric) {
    val now = sceneClock()
    val comparison = remember(state.days, state.through, metric, now) { metricComparison(state, metric, now) } ?: return
    val colors = categoryColors(metric.category())
    fun value(amount: Long) = when (metric) {
        Metric.SLEEP -> duration(amount)
        Metric.STEPS -> number(amount)
        Metric.OXYGEN -> "$amount %"
        Metric.PULSE -> "$amount уд/мин"
        else -> "$amount из 100"
    }
    val low = comparison.profile.low.roundToLong()
    val high = comparison.profile.high.roundToLong()
    val range = when (metric) {
        Metric.SLEEP -> value(low) + " — " + value(high)
        Metric.PULSE -> "$low–$high уд/мин"
        Metric.OXYGEN -> "$low–$high %"
        Metric.STRESS -> "$low–$high из 100"
        else -> number(low) + "–" + number(high)
    }
    HistoryCard(colors, spacing = 10.dp) {
        Text(comparison.title, style = MaterialTheme.typography.titleMedium, color = colors.text)
        IntervalPlot(comparison.profile.low, comparison.profile.high, comparison.value.toDouble(), comparison.title, colors.accent)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(when (metric) { Metric.SLEEP -> "Сегодня"; Metric.STEPS -> "К этому часу"; Metric.OXYGEN -> "Последний замер"; else -> "Типичный замер за час" },
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value(comparison.value), style = MaterialTheme.typography.titleMedium)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Обычный диапазон", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(range, style = MaterialTheme.typography.titleSmall)
            }
        }
        Text(comparison.caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
