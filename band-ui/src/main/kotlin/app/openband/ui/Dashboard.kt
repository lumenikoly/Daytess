package app.openband.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.openband.api.*
import java.time.LocalDate
import kotlin.math.abs

internal data class DailyInsight(val title: String, val body: String, val metric: Metric = Metric.STEPS)

internal fun dailyInsight(day: BandDay?, days: List<BandDay>): DailyInsight {
    if (day == null || listOf(day.steps, day.sleepMinutes, metricValue(day, Metric.PULSE),
            metricValue(day, Metric.OXYGEN), metricValue(day, Metric.STRESS), day.kcal?.toLong()).all { it == null }) {
        return DailyInsight(l(R.string.daytess_no_nrecords_yet), l(R.string.daytess_sync_data_from_your_band))
    }
    val earlier = days.filter { it.travelId == null && it.date < day.date }.mapNotNull { it.sleepMinutes }
    val sleep = day.sleepMinutes
    if (sleep != null && earlier.size >= 3) {
        val delta = sleep - earlier.average().toLong()
        if (abs(delta) >= 20) return DailyInsight(if (delta > 0) l(R.string.daytess_more_sleep_nthan_usual) else l(R.string.daytess_less_sleep_than_usual),
            l(R.string.daytess_sleep_was_1_by_2_compared_with_the_previous_3_nights_today_4, if (delta > 0) l(R.string.daytess_longer) else l(R.string.daytess_shorter), duration(abs(delta)), earlier.size, duration(sleep)), Metric.SLEEP)
    }
    val steps = day.steps
    return DailyInsight(l(R.string.daytess_your_day), when {
        steps != null && sleep != null -> l(R.string.daytess_text_1_steps_and_2_of_sleep, number(steps), duration(sleep))
        steps != null -> l(R.string.daytess_text_1_steps_2, number(steps), if (day.date == LocalDate.now()) l(R.string.daytess_today) else l(R.string.daytess_that_day))
        sleep != null -> l(R.string.daytess_text_1_of_sleep, duration(sleep))
        else -> l(R.string.daytess_your_first_readings_are_here)
    }, if (day.steps == null && sleep != null) Metric.SLEEP else Metric.STEPS)
}

@Composable
internal fun DateSelector(date: LocalDate, week: Boolean, read: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val shift = if (week) 7L else 1L
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (week) "${date.minusDays(6).format(dateText)} — ${date.format(dateText)}"
                else "${date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, appLocale).replaceFirstChar { it.uppercase() }}, ${date.format(dateText)}",
                style = MaterialTheme.typography.labelLarge)
            if (date != today) LinkAction(l(R.string.daytess_today_0120)) { read(today) }
        }
        IconButton(onClick = { read(date.minusDays(shift)) }) {
            Icon(painterResource(R.drawable.band_chevron_left), if (week) l(R.string.daytess_previous_week) else l(R.string.daytess_previous_day))
        }
        IconButton(onClick = { read(minOf(today, date.plusDays(shift))) }, enabled = date < today) {
            Icon(painterResource(R.drawable.band_arrow_forward), if (week) l(R.string.daytess_next_week) else l(R.string.daytess_next_day))
        }
    }
}

@Composable
internal fun LinkAction(label: String, modifier: Modifier = Modifier, arrow: Boolean = false, onClick: () -> Unit) {
    Row(modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (arrow) Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun SectionTitle(title: String) {
    Text(title, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleLarge)
}
