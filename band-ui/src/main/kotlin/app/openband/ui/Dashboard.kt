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
        return DailyInsight("У каждого дня\nсвой ритм.", "Синхронизируйте браслет — здесь появится сводка ваших показателей.")
    }
    val earlier = days.filter { it.travelId == null && it.date < day.date }.mapNotNull { it.sleepMinutes }
    val sleep = day.sleepMinutes
    if (sleep != null && earlier.size >= 3) {
        val delta = sleep - earlier.average().toLong()
        if (abs(delta) >= 20) return DailyInsight(if (delta > 0) "Больше времени\nна восстановление." else "У сна свой ритм.",
            "Сон ${if (delta > 0) "дольше" else "короче"} на ${duration(abs(delta))}, чем в среднем за ${earlier.size} предыдущих ночей. Сегодня — ${duration(sleep)}.", Metric.SLEEP)
    }
    val steps = day.steps
    return DailyInsight("В своём ритме.", when {
        steps != null && sleep != null -> "${number(steps)} шагов и ${duration(sleep)} сна."
        steps != null -> "${number(steps)} шагов ${if (day.date == LocalDate.now()) "за сегодня" else "за день"}."
        sleep != null -> "${duration(sleep)} сна. Посмотрите, как прошла ночь, и следите за своим ритмом."
        else -> "Первые измерения уже здесь. Больше наблюдений появится по мере накопления истории."
    }, if (day.steps == null && sleep != null) Metric.SLEEP else Metric.STEPS)
}

@Composable
internal fun DateSelector(date: LocalDate, week: Boolean, read: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val shift = if (week) 7L else 1L
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (week) "${date.minusDays(6).format(dateText)} — ${date.format(dateText)}"
                else "${date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, russian).replaceFirstChar { it.uppercase() }}, ${date.format(dateText)}",
                style = MaterialTheme.typography.labelLarge)
            if (date != today) LinkAction("Вернуться к сегодня") { read(today) }
        }
        IconButton(onClick = { read(date.minusDays(shift)) }) {
            Icon(painterResource(R.drawable.band_chevron_left), if (week) "Предыдущая неделя" else "Предыдущий день")
        }
        IconButton(onClick = { read(minOf(today, date.plusDays(shift))) }, enabled = date < today) {
            Icon(painterResource(R.drawable.band_arrow_forward), if (week) "Следующая неделя" else "Следующий день")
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
