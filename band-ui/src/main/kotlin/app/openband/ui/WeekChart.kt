package app.openband.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.openband.api.BandDay
import java.time.LocalDate
import java.time.format.TextStyle

@Composable
internal fun WeekChart(days: List<BandDay>, end: LocalDate, metric: Metric, colors: MetricColors, open: (LocalDate) -> Unit) {
    val byDate = days.associateBy { it.date }
    val week = (6 downTo 0).map { offset ->
        val date = end.minusDays(offset.toLong())
        date to byDate[date]?.let { metricValue(it, metric) }
    }
    val peak = week.mapNotNull { it.second }.maxOrNull()
    if (peak == null) {
        Text(l(R.string.daytess_no_data_for_this_week))
        return
    }
    val maximum = peak.coerceAtLeast(1)
    val best = week.first { it.second == peak }.first
    Text(formatMetric(peak, metric), style = MaterialTheme.typography.headlineMedium)
    Text(l(R.string.daytess_weekly_maximum_1, best.format(dateText)), style = MaterialTheme.typography.bodySmall)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        week.forEach { (date, value) ->
            val label = "${date.format(dateText)} · ${value?.let { formatMetric(it, metric) } ?: l(R.string.daytess_no_data)}"
            Column(Modifier.weight(1f).clickable(enabled = value != null, role = Role.Button,
                onClickLabel = l(R.string.daytess_open_day)) { open(date) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(92.dp).fillMaxWidth().padding(horizontal = 4.dp)
                    .clearAndSetSemantics { contentDescription = label }, contentAlignment = Alignment.BottomCenter) {
                    if (value == null) Text("—", color = colors.medium)
                    else Canvas(Modifier.width(16.dp).height((3 + 86 * value.toFloat() / maximum).dp)) {
                        drawSoftBar(Rect(0f, 0f, size.width, size.height), colors, if (value == peak) 1f else .65f)
                    }
                }
                Text(date.dayOfWeek.getDisplayName(TextStyle.SHORT, appLocale), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
