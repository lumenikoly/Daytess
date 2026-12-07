package app.daytess.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import app.daytess.api.*
import java.time.ZoneId

@Composable
internal fun HistoryCard(colors: MetricColors, spacing: Dp = 14.dp, loading: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val start by animateColorAsState(lerp(colors.surface, MaterialTheme.colorScheme.surface, .12f), tween(240), label = "History card tint")
    val end = MaterialTheme.colorScheme.surface
    val endMix = if (LocalThemeControl.current.dark) .36f else .82f
    Surface(Modifier.fillMaxWidth(), shape = DaytessSpace.summary, color = Color.Transparent, shadowElevation = 1.dp) {
        Box {
            Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(start, lerp(start, end, endMix))))
                .padding(18.dp).then(if (LocalSheetContent.current) Modifier else Modifier.animateContentSize(tween(240))),
                verticalArrangement = Arrangement.spacedBy(spacing), content = content)
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp).align(Alignment.TopCenter),
                color = colors.accent, trackColor = colors.medium.copy(alpha = .15f))
        }
    }
}

@Composable
internal fun HistoryFact(label: String, value: String, modifier: Modifier = Modifier, action: (() -> Unit)? = null) {
    Column(modifier.clip(DaytessSpace.softControl)
        .then(if (action != null) Modifier.clickable(role = Role.Button, onClick = action) else Modifier)
        .padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(value, style = MaterialTheme.typography.titleSmall)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun HistoryDayFacts(day: BandDay, metric: Metric, select: (Metric) -> Unit) {
    when (metric) {
        Metric.STEPS -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HistoryFact(l(R.string.daytess_distance), day.distanceKm?.let(::kilometers) ?: "—", Modifier.weight(1f))
            HistoryFact(l(R.string.daytess_calories), day.kcal?.let { l(R.string.daytess_text_1_kcal, it) } ?: "—", Modifier.weight(1f)) { select(Metric.ENERGY) }
            HistoryFact(l(R.string.daytess_move_hours), day.standing?.let { l(R.string.daytess_text_1_h, it) } ?: "—", Modifier.weight(1f)) { select(Metric.STANDING) }
        }
        Metric.PULSE, Metric.OXYGEN, Metric.STRESS -> {
            val samples = historySamples(day, metric)
            if (samples.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HistoryFact(l(R.string.daytess_minimum), samples.minOf { it.value }.toString(), Modifier.weight(1f))
                HistoryFact(l(R.string.daytess_maximum), samples.maxOf { it.value }.toString(), Modifier.weight(1f))
                HistoryFact(l(R.string.daytess_readings), number(samples.size.toLong()), Modifier.weight(1f))
            }
        }
        else -> Unit
    }
}

@Composable
internal fun HistoryObservationCard(observation: HistoryObservation, colors: MetricColors) {
    Row(Modifier.fillMaxWidth().clip(DaytessSpace.metric)
        .background(lerp(colors.surface, MaterialTheme.colorScheme.background, .5f)).padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(R.drawable.band_bar_chart), null, Modifier.padding(top = 2.dp).size(18.dp), tint = colors.accent)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(observation.title, style = MaterialTheme.typography.titleSmall, color = colors.text)
            Text(observation.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun HistoryAction(title: String, subtitle: String?, icon: Int, colors: MetricColors, open: () -> Unit) {
    Surface(onClick = open, color = MaterialTheme.colorScheme.surface, shape = DaytessSpace.metric) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).background(colors.surface, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), null, Modifier.size(19.dp), tint = colors.text)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.size(17.dp), tint = colors.accent)
        }
    }
}

@Composable
internal fun HistoryNight(night: Night, zone: ZoneId, open: () -> Unit) {
    val colors = categoryColors(Category.SLEEP)
    Surface(onClick = open, shape = DaytessSpace.metric, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(time(night.startMillis / 1000, zone) + " — " + time(night.endMillis / 1000, zone), style = MaterialTheme.typography.titleSmall)
                    Text(duration(night.sleepMinutes) + l(R.string.daytess_of_sleep_0213), style = MaterialTheme.typography.bodySmall, color = colors.text)
                }
                Icon(painterResource(R.drawable.band_arrow_forward), l(R.string.daytess_sleep_details), Modifier.size(18.dp), tint = colors.accent)
            }
            SleepStages(night)
            if (listOf(night.deepMinutes, night.lightMinutes, night.remMinutes).any { it > 0 }) {
                Text(l(R.string.daytess_deep_1_rem_2, duration(night.deepMinutes), duration(night.remMinutes)),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun HistoryDetailsSheet(title: String, dismiss: () -> Unit, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    HomeSheet(title, dismiss, content)
}
