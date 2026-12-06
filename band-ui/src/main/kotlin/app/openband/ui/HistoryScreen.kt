package app.openband.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openband.api.*
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

@Composable
internal fun HistoryScreen(state: BandScreenState, metric: Metric, period: HistoryPeriod,
                           selectMetric: (Metric) -> Unit, selectPeriod: (HistoryPeriod) -> Unit,
                           read: (LocalDate) -> Unit, loadHistory: suspend (LocalDate) -> List<BandDay>, windows: HistoryWindowCache,
                           recommendations: () -> Unit, weekly: () -> Unit, tripId: String? = null) {
    var choosingDate by rememberSaveable { mutableStateOf(false) }
    var profileOpen by rememberSaveable { mutableStateOf(false) }
    var nightStart by rememberSaveable(state.through) { mutableStateOf<Long?>(null) }
    var selected by rememberSaveable(metric, period, state.through) { mutableStateOf<Int?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var movementMenu by remember { mutableStateOf(false) }
    var patternsOpen by rememberSaveable { mutableStateOf(false) }
    val travelScope = if (tripId != null) TravelScope.TRAVEL else TravelScope.ORDINARY
    val rawWindow = historyWindow(state, period, retry, loadHistory, cache = windows)
    val rawContext = analysisContext(state, 31, loadHistory, windows)
    val window = rawWindow.copy(days = rawWindow.days.filter { period == HistoryPeriod.DAY || it.travelId == tripId })
    val context = rawContext.copy(days = rawContext.days.filter { period == HistoryPeriod.DAY || it.travelId == tripId })
    val end = state.through
    val colors = categoryColors(metric.category())
    val day = window.days.lastOrNull { it.date == end }
    val start = end.minusDays(period.days - 1L)
    val records = window.days.filter { it.date in start..end }
    val measured = records.mapNotNull { historyValue(it, metric) }
    val points = remember(window.days, metric, period, end, travelScope) {
        if (period == HistoryPeriod.DAY) day?.let { historyDayPoints(it, metric) }.orEmpty()
        else (0 until period.days).map { index ->
            val date = start.plusDays(index.toLong())
            HistoryPoint((index + .5f) / period.days, window.days.find { it.date == date }?.let { historyValue(it, metric) },
                date.format(dateText), date)
        }
    }
    val selectedPoint = selected?.let { points.getOrNull(it) }
    val total = if (measured.isEmpty()) null else if (period == HistoryPeriod.DAY || metric.isCumulative()) measured.sum()
        else measured.average().roundToLong()
    val value = if (selectedPoint != null) selectedPoint.value else total
    val goal = when (metric) { Metric.STEPS -> state.goals.steps; Metric.ENERGY -> state.goals.kcal; Metric.STANDING -> state.goals.standing; else -> null }
    val observation = remember(window.days, metric, period, end, goal) {
        historyObservation(window.days, end, period, metric, goal)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(l(R.string.daytess_statistics), Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge.copy(
                fontFamily = dayGreetingFont, fontStyle = FontStyle.Normal, fontWeight = FontWeight.SemiBold,
                fontSize = 32.sp, letterSpacing = (-.8).sp))
            if (end != LocalDate.now()) TextButton(onClick = { read(LocalDate.now()) }, shape = CircleShape) { Text(l(R.string.daytess_today_0120)) }
            Surface(onClick = { choosingDate = true }, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Box(Modifier.size(44.dp).semantics { contentDescription = l(R.string.daytess_choose_a_date) }, contentAlignment = Alignment.Center) {
                    CalendarGlyph()
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WellnessEntry(recommendations, Modifier.weight(1f))
            WeeklyEntry(weekly, Modifier.weight(1f))
        }
        HistoryMetrics(metric, selectMetric)
        HistorySegments(HistoryPeriod.entries, period, HistoryPeriod::title, colors, selectPeriod)
        HistoryDates(end, period, { choosingDate = true }, read)
        if (period != HistoryPeriod.DAY && tripId != null) Text(l(R.string.daytess_travelling),
            style = MaterialTheme.typography.labelSmall, color = colors.accent)
        if (period == HistoryPeriod.DAY && day?.travelId != null) Text(l(R.string.daytess_travel_day),
            style = MaterialTheme.typography.labelSmall, color = colors.accent)
        if (state.error != null || window.failed) Row(Modifier.fillMaxWidth().clip(DaytessSpace.softControl)
            .background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(l(R.string.daytess_some_records_could_not_be_loaded), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { if (state.error != null) read(end) else retry++ }) { Text(l(R.string.daytess_retry)) }
        }
        HistoryCard(colors, loading = window.loading) {
            Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(historyIcon(metric)), null, Modifier.size(19.dp), tint = colors.text)
                Box(Modifier.weight(1f)) {
                    Row(Modifier.clip(CircleShape).then(if (metric.category() == Category.ACTIVITY)
                        Modifier.clickable(role = Role.Button, onClickLabel = l(R.string.daytess_choose_an_activity_metric)) { movementMenu = true } else Modifier)
                        .padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(metric.title, style = MaterialTheme.typography.titleSmall, color = colors.text)
                        if (metric.category() == Category.ACTIVITY) Icon(painterResource(R.drawable.band_chevron_left), null,
                            Modifier.padding(start = 5.dp).size(12.dp).graphicsLayer { rotationZ = -90f }, tint = colors.text)
                    }
                    DropdownMenu(expanded = movementMenu && metric.category() == Category.ACTIVITY, onDismissRequest = { movementMenu = false },
                        shape = DaytessSpace.metric, containerColor = MaterialTheme.colorScheme.surface) {
                        listOf(Metric.STEPS, Metric.ENERGY, Metric.STANDING).forEach { movement ->
                            DropdownMenuItem(text = { Text(movement.title, color = if (movement == metric) colors.text else MaterialTheme.colorScheme.onSurface) },
                                onClick = { movementMenu = false; selectMetric(movement) })
                        }
                    }
                }
                if (selectedPoint?.date != null) Box(Modifier.height(32.dp).clip(CircleShape).clickable(role = Role.Button) {
                    selectPeriod(HistoryPeriod.DAY); read(selectedPoint.date)
                }.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Text(l(R.string.daytess_open_day), style = MaterialTheme.typography.labelSmall, color = colors.text)
                }
                if (selected != null) Box(Modifier.height(32.dp).widthIn(min = 32.dp).clip(CircleShape).clickable(role = Role.Button) { selected = null }
                    .semantics { contentDescription = l(R.string.daytess_clear_selection) }
                    .padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.band_close), null, Modifier.size(16.dp), colors.text)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(selectedPoint?.label ?: when {
                    period != HistoryPeriod.DAY && metric.isCumulative() && rawWindow.days.any { it.travelId != null } && travelScope != TravelScope.ALL ->
                        if (travelScope == TravelScope.ORDINARY) l(R.string.daytess_ordinary_days) else l(R.string.daytess_trips_in_this_period)
                    period != HistoryPeriod.DAY && metric.isCumulative() -> l(R.string.daytess_total_over_1_days, period.days)
                    period != HistoryPeriod.DAY -> l(R.string.daytess_daily_averages)
                    metric in listOf(Metric.PULSE, Metric.OXYGEN, Metric.STRESS) -> l(R.string.daytess_daily_average)
                    else -> l(R.string.daytess_daily_total_0230)
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    AnimatedContent(value, label = "History value", transitionSpec = { fadeIn(tween(160)).togetherWith(fadeOut(tween(100))) },
                        modifier = Modifier.weight(1f, fill = false)) { shown ->
                        Text(shown?.let { historyNumber(it, metric) } ?: "—", style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = if (metric == Metric.SLEEP) 32.sp else 42.sp, lineHeight = 48.sp, letterSpacing = (-1.6).sp))
                    }
                    Text(historyUnit(metric), Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            when {
                period == HistoryPeriod.DAY && metric == Metric.SLEEP && !day?.nights.isNullOrEmpty() -> {
                    val night = day.nights.maxBy { it.sleepMinutes }
                    Text(if (night.stages.isNotEmpty()) l(R.string.daytess_sleep_and_awakenings) else l(R.string.daytess_sleep_stages), style = MaterialTheme.typography.labelSmall, color = colors.text)
                    HomeSleepRibbon(night)
                    if (night.stages.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(time(night.startMillis / 1000), style = MaterialTheme.typography.labelSmall)
                        Text(time(night.endMillis / 1000), style = MaterialTheme.typography.labelSmall)
                    }
                    SleepPhaseLegend(night)
                }
                period != HistoryPeriod.DAY || points.any { it.value != null } -> {
                    key(metric, period, end) {
                        val zone = day?.let { ZoneId.of(it.zoneId) } ?: ZoneId.systemDefault()
                        val seconds = end.plusDays(1).atStartOfDay(zone).toEpochSecond() - end.atStartOfDay(zone).toEpochSecond()
                        val dayTicks = (0..4).map { tick ->
                            val stamp = if (tick == 4) end.plusDays(1).atStartOfDay(zone).toEpochSecond() else end.atTime(tick * 6, 0).atZone(zone).toEpochSecond()
                            ((stamp - end.atStartOfDay(zone).toEpochSecond()).toFloat() / seconds) to "%02d".format(tick * 6)
                        }
                        HistoryChart(points, metric, period, selected, if (period == HistoryPeriod.DAY) null else goal,
                            gap = 600f / seconds, dayTicks = dayTicks) { selected = it }
                    }
                    if (period != HistoryPeriod.DAY && goal != null) Text(l(R.string.daytess_dashed_line_1_2_per_day, number(goal.toLong()), historyUnit(metric)),
                        style = MaterialTheme.typography.labelSmall, color = colors.text)
                    Text(if (measured.isEmpty() && !window.loading) l(R.string.daytess_no_records_for_this_period)
                        else if (selected == null) (if (period == HistoryPeriod.DAY) l(R.string.daytess_touch_the_chart_to_view_the_time) else l(R.string.daytess_choose_a_day_on_the_chart))
                        else if (selectedPoint?.value == null && period != HistoryPeriod.DAY && rawWindow.days.any { it.date == selectedPoint?.date && it.travelId != tripId })
                            if (tripId == null) l(R.string.daytess_travel_day) else l(R.string.daytess_outside_this_trip)
                        else if (selectedPoint?.value == null) l(R.string.daytess_text_1_no_record, if (period == HistoryPeriod.DAY) l(R.string.daytess_this_hour) else l(R.string.daytess_this_day)) else l(R.string.daytess_slide_along_the_chart_to_compare),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                value == null && !window.loading -> Text(l(R.string.daytess_no_data_for_this_day), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                metric == Metric.STEPS -> Text(l(R.string.daytess_no_hourly_records_yet), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (measured.isNotEmpty()) {
                if (period != HistoryPeriod.DAY) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HistoryFact(l(R.string.daytess_average), historyNumber(measured.average().roundToLong(), metric), Modifier.weight(1f))
                        HistoryFact(l(R.string.daytess_days_recorded), l(R.string.daytess_text_1_of_2, measured.size, period.days), Modifier.weight(1f))
                    }
                } else HistoryDayFacts(day!!, metric, selectMetric)
                if (period == HistoryPeriod.DAY && goal != null && total != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(progress = { (total.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape), color = colors.accent,
                            trackColor = colors.medium.copy(alpha = .2f), drawStopIndicator = {})
                        Text(l(R.string.daytess_daily_goal_1_2, number(goal.toLong()), historyUnit(metric)), style = MaterialTheme.typography.labelSmall, color = colors.text)
                    }
                }
            }
        }
        RecordCoverage(window.days, end, metric, period)
        if (metric == Metric.SLEEP) SleepRhythm(context.days, end, period)
        if (metric == Metric.PULSE) PulseContext(context.days, end, period)
        PersonalInsight(context.days, end, metric) { profileOpen = true }
        if (!window.loading && observation?.comparison == true) HistoryObservationCard(observation, colors)
        if (period == HistoryPeriod.DAY && metric == Metric.SLEEP) day?.nights?.sortedBy { it.startMillis }?.forEach { night ->
            HistoryNight(night) { nightStart = night.startMillis }
        }
        if (!context.loading && context.days.count { it.date < end && historyValue(it, metric) != null } < 5)
            HistoryAction(l(R.string.daytess_your_usual_range), l(R.string.daytess_not_enough_data_to_compare_yet), R.drawable.band_bar_chart, colors) { profileOpen = true }
        HistoryAction(l(R.string.daytess_patterns), l(R.string.daytess_connections_between_sleep_and_activity), R.drawable.band_bar_chart, colors) { patternsOpen = true }
    }
    if (choosingDate) HomeDatePicker(end, { choosingDate = false }) { choosingDate = false; read(it) }
    if (profileOpen) HistoryDetailsSheet(l(R.string.daytess_your_usual_range), { profileOpen = false }) {
        ProfilePanel(state, metric, initiallyExpanded = true, showToggle = false, load = loadHistory)
    }
    if (patternsOpen) PatternInsights(state, loadHistory, windows) { patternsOpen = false }
    nightStart?.let { stamp -> day?.nights?.find { it.startMillis == stamp }?.let { night ->
        val pulse = remember(night, window.days) { app.openband.analytics.nightPulse(night, window.days.flatMap { it.pulse }) }
        HomeNightSheet(night, { nightStart = null }, pulse = pulse)
    } }
}

@Composable
private fun HistoryMetrics(metric: Metric, select: (Metric) -> Unit) {
    val main = listOf(Metric.STEPS, Metric.SLEEP, Metric.PULSE, Metric.STRESS, Metric.OXYGEN)
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        main.forEach { item ->
            val active = item.category() == metric.category()
            val colors = categoryColors(item.category())
            val fill by animateColorAsState(if (active) colors.surface else MaterialTheme.colorScheme.surface, tween(200), label = "Metric tab")
            val scale by animateFloatAsState(if (active) 1.04f else 1f, tween(200), label = "Metric emphasis")
            Column(Modifier.weight(1f).clip(DaytessSpace.softControl)
                .selectable(active, interactionSource = null, indication = null, role = Role.Tab) { select(item) }
                .heightIn(min = 64.dp).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(38.dp).graphicsLayer { scaleX = scale; scaleY = scale }.background(fill, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(historyIcon(item)), null, Modifier.size(20.dp), tint = if (active) colors.text else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(if (item == Metric.STEPS) l(R.string.daytess_movement) else if (item == Metric.OXYGEN) l(R.string.daytess_oxygen) else item.title,
                    style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                    color = if (active) colors.text else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun <T> HistorySegments(values: List<T>, selected: T, title: (T) -> String, colors: MetricColors, select: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .padding(4.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        values.forEach { item ->
            val active = item == selected
            val fill by animateColorAsState(if (active) MaterialTheme.colorScheme.surface else Color.Transparent, tween(200), label = "History segment")
            Box(Modifier.weight(1f).clip(CircleShape).background(fill).selectable(active, interactionSource = null, indication = null,
                role = Role.Tab) { select(item) }.heightIn(min = 38.dp).padding(horizontal = 4.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
                Text(title(item), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                    color = if (active) colors.text else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun HistoryDates(date: LocalDate, period: HistoryPeriod, choose: () -> Unit, read: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { read(date.minusDays(period.days.toLong())) }) {
            Icon(painterResource(R.drawable.band_chevron_left), if (period == HistoryPeriod.DAY) l(R.string.daytess_previous_day) else l(R.string.daytess_previous_period), Modifier.size(21.dp))
        }
        TextButton(onClick = choose, shape = CircleShape, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) {
            val start = date.minusDays(period.days - 1L)
            val label = if (period == HistoryPeriod.DAY) date.format(dateText)
                else (if (start.month == date.month && start.year == date.year) start.dayOfMonth.toString() else start.format(dateText)) + " — " + date.format(dateText)
            Text(label + if (date.year != today.year) " ${date.year}" else "", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        }
        IconButton(onClick = { read(minOf(today, date.plusDays(period.days.toLong()))) }, enabled = date < today) {
            Icon(painterResource(R.drawable.band_arrow_forward), if (period == HistoryPeriod.DAY) l(R.string.daytess_next_day) else l(R.string.daytess_next_period), Modifier.size(21.dp))
        }
    }
}

internal fun historyIcon(metric: Metric) = when (metric) {
    Metric.STEPS, Metric.ENERGY, Metric.STANDING -> R.drawable.band_activity_running
    Metric.SLEEP -> R.drawable.band_nights_stay; Metric.PULSE -> R.drawable.band_heart
    Metric.OXYGEN -> R.drawable.band_spo2; Metric.STRESS -> R.drawable.band_stress
}

@Composable
internal fun CalendarGlyph() {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(20.dp)) {
        drawRoundRect(color, Offset(size.width * .1f, size.height * .18f), Size(size.width * .8f, size.height * .72f),
            CornerRadius(3.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.4f.dp.toPx()))
        drawLine(color, Offset(size.width * .12f, size.height * .4f), Offset(size.width * .88f, size.height * .4f), 1.4f.dp.toPx())
        listOf(.32f, .68f).forEach { x -> drawLine(color, Offset(size.width * x, 0f), Offset(size.width * x, size.height * .28f), 1.5f.dp.toPx(), StrokeCap.Round) }
        drawCircle(color, 1.5f.dp.toPx(), Offset(size.width * .35f, size.height * .62f))
    }
}
