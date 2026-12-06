package app.openband.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.openband.analytics.*
import app.openband.api.*
import java.time.LocalDate
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ProfilePanel(state: BandScreenState, metric: Metric, initiallyExpanded: Boolean = false,
                          showToggle: Boolean = true, load: suspend (LocalDate) -> List<BandDay>) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    var window by rememberSaveable { mutableIntStateOf(7) }
    var retry by remember { mutableIntStateOf(0) }
    if (showToggle) TextButton(onClick = { expanded = !expanded }) {
        Text(stringResource(if (expanded) R.string.analytics_profile_close else R.string.analytics_profile_open))
    }
    if (!expanded) return
    val colors = categoryColors(metric.category())
    HistorySegments(ProfileParameters.windows, window, { l(R.string.daytess_text_1_d, it) }, colors) { window = it }
    val date = state.through
    key(date, window, metric, state.days, retry, state.status.source, state.status.lastTransferMillis) {
        var loading by remember { mutableStateOf(true) }
        var failed by remember { mutableStateOf(false) }
        var count by remember { mutableIntStateOf(0) }
        var profile by remember { mutableStateOf<PersonalProfile?>(null) }
        var history by remember { mutableStateOf<Map<LocalDate, Double>>(emptyMap()) }
        LaunchedEffect(Unit) {
            try {
                val values = mutableMapOf<LocalDate, Double>()
                for (offset in 1..window step 7) {
                    val week = load(date.minusDays(offset.toLong()))
                    for (day in week) {
                        if (day.travelId == null && day.date >= date.minusDays(window.toLong()) && day.date < date) {
                            historyValue(day, metric)?.let { values[day.date] = it.toDouble() }
                        }
                    }
                }
                count = values.size
                history = values.toMap()
                profile = withContext(Dispatchers.Default) { personalProfile(values, date, window) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
            } finally {
                loading = false
            }
        }
        val result = profile
        when {
            loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            failed -> TextButton(onClick = { retry++ }) { Text(stringResource(R.string.analytics_history_retry)) }
            result == null -> Text(stringResource(R.string.analytics_daily_coverage, count, window) + " " + stringResource(R.string.analytics_minimum_days, ProfileParameters.minimumDays))
            else -> {
                fun value(v: Double) = formatMetric(v.roundToLong(), metric)
                val current = state.days.find { it.date == date }?.let { historyValue(it, metric) }
                Text(stringResource(R.string.analytics_profile_range, value(result.low), value(result.high)),
                    style = MaterialTheme.typography.titleMedium)
                val comparable = current?.takeIf { date < LocalDate.now() || metric !in listOf(Metric.STEPS, Metric.ENERGY, Metric.STANDING) }
                val point = comparable?.toDouble() ?: result.median
                val label = if (comparable == null) l(R.string.daytess_median) else date.format(dateText)
                IntervalPlot(result.low, result.high, point, "${label} · ${value(point)}", color = colors.accent)
                Text("●  ${label} · ${value(point)}", style = MaterialTheme.typography.labelLarge)
                Text(l(R.string.daytess_changes_over_time), style = MaterialTheme.typography.titleSmall)
                ReferenceRibbon(history, result, colors)
                WeekBalance(result, metric)
                Text(stringResource(R.string.analytics_daily_coverage, count, window),
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
