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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.openband.analytics.*
import app.openband.api.*
import java.time.LocalDate
import kotlin.math.*

private fun Metric.shortUnit() = when (this) {
    Metric.STEPS -> l(R.string.daytess_steps); Metric.ENERGY -> l(R.string.daytess_kcal); Metric.STANDING -> l(R.string.daytess_h)
    Metric.PULSE -> l(R.string.daytess_bpm); Metric.OXYGEN -> "%"; Metric.STRESS -> l(R.string.daytess_out_of_100); Metric.SLEEP -> ""
}

internal fun trendWords(values: Map<LocalDate, Double>, metric: Metric, date: LocalDate): String? {
    val finished = values.filterKeys { it < minOf(date.plusDays(1), LocalDate.now()) }
    if (finished.size < 10 || finished.keys.maxOrNull()!!.toEpochDay() - finished.keys.minOrNull()!!.toEpochDay() < 14) return null
    val profile = personalProfile(finished, date.plusDays(1), 30) ?: return null
    val shift = profile.changePerDay * (finished.keys.maxOrNull()!!.toEpochDay() - finished.keys.minOrNull()!!.toEpochDay())
    val threshold = when (metric) { Metric.STEPS -> 1000.0; Metric.SLEEP -> 30.0; Metric.PULSE -> 4.0; Metric.STRESS -> 8.0; Metric.OXYGEN -> 2.0; Metric.ENERGY -> 50.0; Metric.STANDING -> 2.0 }
    if (abs(shift) < maxOf(threshold, abs(profile.median) * .1)) return null
    val up = shift > 0
    return when (metric) {
        Metric.STEPS, Metric.ENERGY, Metric.STANDING -> if (up) l(R.string.daytess_activity_is_gradually_increasing) else l(R.string.daytess_activity_is_gradually_decreasing)
        Metric.SLEEP -> if (up) l(R.string.daytess_more_time_for_sleep) else l(R.string.daytess_less_time_for_sleep)
        else -> if (up) l(R.string.daytess_average_values_are_increasing) else l(R.string.daytess_average_values_are_decreasing)
    }
}

@Composable
internal fun PersonalInsight(days: List<BandDay>, date: LocalDate, metric: Metric, open: () -> Unit) {
    val history = remember(days, date, metric) { days.filter { it.travelId == null && it.date < date && it.date >= date.minusDays(30) }
        .mapNotNull { day -> historyValue(day, metric)?.let { day.date to it.toDouble() } }.toMap() }
    val profile = remember(history, date) { personalProfile(history, date, 30) } ?: return
    val colors = categoryColors(metric.category())
    val comparable = days.find { it.date == date }?.let { historyValue(it, metric) }
        ?.takeIf { date < LocalDate.now() }
    val title = trendWords(history, metric, date) ?: l(R.string.daytess_your_usual_values)
    Surface(onClick = open, shape = DaytessSpace.metric, color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Icon(painterResource(R.drawable.band_arrow_forward), l(R.string.daytess_your_usual_range), Modifier.size(17.dp), colors.accent)
            }
            ReferenceRibbon(if (comparable == null) history else history + (date to comparable.toDouble()), profile, colors)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(historyNumber(profile.low.roundToLong(), metric) + " — " + historyNumber(profile.high.roundToLong(), metric),
                    Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = colors.text)
                Text(metric.shortUnit(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val note = comparable?.let {
                when { it < profile.low -> l(R.string.daytess_below_your_usual_range)
                    it > profile.high -> l(R.string.daytess_above_your_usual_range)
                    else -> l(R.string.daytess_within_your_usual_range) }
            } ?: l(R.string.daytess_based_on_your_records_over_the_last_30_days)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun ReferenceRibbon(values: Map<LocalDate, Double>, profile: PersonalProfile, colors: MetricColors) {
    val surface = MaterialTheme.colorScheme.surface
    Canvas(Modifier.fillMaxWidth().height(62.dp).semantics {
        contentDescription = l(R.string.daytess_daily_values_and_usual_range_days_recorded_1, values.size)
    }) {
        val ordered = values.toSortedMap().entries.toList()
        if (ordered.isEmpty()) return@Canvas
        val low = minOf(profile.low, values.values.min()).toFloat()
        val high = maxOf(profile.high, values.values.max()).toFloat()
        val range = maxOf(1f, high - low)
        val margin = 7.dp.toPx()
        fun y(value: Double) = size.height - margin - (value.toFloat() - low) / range * (size.height - margin * 2)
        drawRoundRect(colors.medium.copy(alpha = .14f), Offset(0f, y(profile.high)),
            Size(size.width, maxOf(3.dp.toPx(), y(profile.low) - y(profile.high))), CornerRadius(5.dp.toPx()))
        val start = ordered.first().key.toEpochDay()
        val span = maxOf(1, ordered.last().key.toEpochDay() - start)
        val groups = mutableListOf<MutableList<Offset>>()
        ordered.forEachIndexed { index, entry ->
            if (index == 0 || ordered[index - 1].key != entry.key.minusDays(1)) groups += mutableListOf<Offset>()
            groups.last() += Offset(margin + (entry.key.toEpochDay() - start).toFloat() / span * (size.width - margin * 2), y(entry.value))
        }
        groups.forEach { drawSoftCurve(it, size.height, colors, nodes = ordered.size <= 10) }
        groups.lastOrNull()?.lastOrNull()?.let { drawChartPearl(it, colors.accent, surface) }
    }
}

@Composable
internal fun WeekBalance(profile: PersonalProfile, metric: Metric) {
    val weekday = profile.weekdayMedian ?: return
    val weekend = profile.weekendMedian ?: return
    val colors = categoryColors(metric.category())
    val maximum = maxOf(1.0, weekday, weekend)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(l(R.string.daytess_weekdays_and_weekends), style = MaterialTheme.typography.titleMedium)
        listOf(l(R.string.daytess_weekdays_0425) to weekday, l(R.string.daytess_weekends_0426) to weekend).forEach { (name, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Text(historyNumber(value.roundToLong(), metric) + " " + metric.shortUnit(), style = MaterialTheme.typography.labelMedium)
            }
            LinearProgressIndicator(progress = { (value / maximum).toFloat() }, Modifier.fillMaxWidth().height(7.dp),
                color = if (name == l(R.string.daytess_weekdays_0425)) colors.accent else colors.medium, trackColor = colors.surface, drawStopIndicator = {})
        }
    }
}

@Composable
internal fun PulseContext(days: List<BandDay>, date: LocalDate, period: HistoryPeriod) {
    val from = date.minusDays(period.days - 1L)
    val records = days.filter { it.date in from..date }.sortedBy { it.date }
    val pulseBuckets = remember(days) { days.flatMap { it.pulse }.groupBy { it.epochSeconds / 86400 } }
    val rest = records.mapNotNull { day -> day.restingBpm?.takeIf { it in 1..249 }?.let { day.date to it } }
    val sleep = remember(records, pulseBuckets) { records.mapNotNull { day ->
        day.nights.maxByOrNull { it.sleepMinutes }?.let { night ->
            val bins = night.startMillis / 86400000..night.endMillis / 86400000
            val pulses = pulseBuckets.filterKeys { it in bins }.values.flatten()
            nightPulse(night, pulses)?.takeIf { it.count >= 3 }?.let { day.date to it.median.roundToInt() }
        }
    } }
    if (rest.isEmpty() && sleep.isEmpty()) return
    val colors = categoryColors(Category.PULSE)
    HistoryCard(colors) {
        Text(l(R.string.daytess_at_rest_and_asleep), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            listOf(l(R.string.daytess_at_rest) to rest, l(R.string.daytess_asleep) to sleep).forEach { (label, samples) ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = colors.text)
                    Text(distribution(samples.map { it.second })?.median?.roundToInt()?.toString() ?: "—", style = MaterialTheme.typography.headlineMedium)
                    Text(if (period == HistoryPeriod.DAY) l(R.string.daytess_bpm) else l(R.string.daytess_bpm_typical_for_this_period), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (samples.size > 1) SamplePlot(samples.map { Measurement(it.first.toEpochDay() * 86400, it.second) }, Category.PULSE, height = 32.dp, dotsOnly = true)
                }
            }
        }
    }
}
