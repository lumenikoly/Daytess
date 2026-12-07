package app.daytess.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.daytess.analytics.*
import app.daytess.api.*
import java.time.*
import kotlin.math.*

internal data class MetricComparison(val value: Long, val profile: PersonalProfile, val title: String, val caption: String)

/** Match daily totals only with finished days; live samples use the same local-clock window. */
internal fun metricComparison(state: BandScreenState, metric: Metric, now: Instant): MetricComparison? {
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
            caption = l(R.string.daytess_based_on_previous_nights)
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
            caption = l(R.string.daytess_steps_by_02d_00_on_previous_days).format(hour)
        }
        Metric.PULSE, Metric.STRESS, Metric.OXYGEN -> {
            val clock = now.atZone(zone)
            if (day.date != clock.toLocalDate()) return null
            // Anchor the window to the clock, not the last sync/reading. A disconnected
            // band must not keep describing this hour using an earlier hour's samples.
            fun window(record: BandDay): List<Measurement> {
                val recordZone = ZoneId.of(record.zoneId)
                val until = if (record.date == day.date) now.epochSecond
                    else record.date.atTime(clock.toLocalTime()).atZone(recordZone).toEpochSecond()
                val from = maxOf(record.date.atStartOfDay(recordZone).toEpochSecond(), until - 3600)
                // A repeated/skipped clock hour has no equivalent window on ordinary
                // days. Wait until a full comparable hour is available after the change.
                if (recordZone.rules.getOffset(Instant.ofEpochSecond(from)) !=
                    recordZone.rules.getOffset(Instant.ofEpochSecond(until))) return emptyList()
                return historySamples(record, metric).filter { it.epochSeconds in from..until }
            }
            val recent = window(day)
            val last = recent.lastOrNull() ?: return null
            val minimum = if (metric == Metric.OXYGEN) 1 else 3
            if (recent.size < minimum) return null
            if (minimum > 1 && recent.last().epochSeconds - recent.first().epochSeconds < 1200) return null
            current = if (metric == Metric.OXYGEN) last.value.toLong() else distribution(recent.map { it.value })!!.median.roundToLong()
            val until = clock.hour * 60 + clock.minute
            val start = Instant.ofEpochSecond(maxOf(day.date.atStartOfDay(zone).toEpochSecond(), now.epochSecond - 3600)).atZone(zone)
            val from = start.hour * 60 + start.minute
            history.forEach { record ->
                val matching = window(record)
                if (matching.size >= minimum && (minimum == 1 || matching.last().epochSeconds - matching.first().epochSeconds >= 1200))
                    distribution(matching.map { it.value })?.median?.let { reference[record.date] = it }
            }
            caption = l(R.string.daytess_usually_at_02d_02d_02d_02d).format(from / 60, from % 60, until / 60, until % 60)
        }
        else -> return null
    }
    val profile = personalProfile(reference, day.date, 90) ?: return null
    val threshold = when (metric) { Metric.SLEEP -> 30.0; Metric.STEPS -> 750.0; Metric.PULSE -> 4.0; Metric.STRESS -> 8.0; else -> 2.0 }
    val delta = current - profile.median
    val high = current > profile.high && delta >= threshold
    val low = current < profile.low && delta <= -threshold
    val title = when (metric) {
        Metric.SLEEP -> when { high -> l(R.string.daytess_more_sleep_than_usual); low -> l(R.string.daytess_less_sleep_than_usual_0305); else -> l(R.string.daytess_sleep_as_usual) }
        Metric.STEPS -> when { high -> l(R.string.daytess_more_steps_than_usual); low -> l(R.string.daytess_fewer_steps_than_usual); else -> l(R.string.daytess_at_your_usual_pace) }
        Metric.STRESS -> when { high -> l(R.string.daytess_stress_above_usual); low -> l(R.string.daytess_stress_below_usual); else -> l(R.string.daytess_stress_as_usual) }
        Metric.PULSE -> when { high -> l(R.string.daytess_heart_rate_above_usual); low -> l(R.string.daytess_heart_rate_below_usual); else -> l(R.string.daytess_heart_rate_as_usual) }
        else -> when { high -> l(R.string.daytess_oxygen_above_usual); low -> l(R.string.daytess_oxygen_below_usual); else -> l(R.string.daytess_oxygen_as_usual) }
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
        Metric.OXYGEN -> "${amount} %"
        Metric.PULSE -> l(R.string.daytess_text_1_bpm, amount)
        else -> l(R.string.daytess_text_1_out_of_100, amount)
    }
    val low = comparison.profile.low.roundToLong()
    val high = comparison.profile.high.roundToLong()
    val range = when (metric) {
        Metric.SLEEP -> value(low) + " — " + value(high)
        Metric.PULSE -> l(R.string.daytess_text_1_2_bpm, low, high)
        Metric.OXYGEN -> "${low}–${high} %"
        Metric.STRESS -> l(R.string.daytess_text_1_2_out_of_100, low, high)
        else -> number(low) + "–" + number(high)
    }
    HistoryCard(colors, spacing = 10.dp) {
        Text(comparison.title, style = MaterialTheme.typography.titleMedium, color = colors.text)
        IntervalPlot(comparison.profile.low, comparison.profile.high, comparison.value.toDouble(), comparison.title, colors.accent)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(when (metric) { Metric.SLEEP -> l(R.string.daytess_today_0120); Metric.STEPS -> l(R.string.daytess_by_this_time); Metric.OXYGEN -> l(R.string.daytess_latest_reading); else -> l(R.string.daytess_typical_reading_this_hour) },
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value(comparison.value), style = MaterialTheme.typography.titleMedium)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(comparison.caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(range, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
