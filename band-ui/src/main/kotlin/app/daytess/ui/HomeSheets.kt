package app.daytess.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.daytess.api.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeSheet(title: String, dismiss: () -> Unit, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val maximumHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() * .85f }
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = {
        scope.launch {
            sheetState.hide()
            if (!sheetState.isVisible) dismiss()
        }
    }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = DaytessSpace.sheet, containerColor = MaterialTheme.colorScheme.background) {
        // Insets must stay independent of the sheet offset, otherwise its drag anchors can move.
        CompositionLocalProvider(LocalSheetContent provides true) {
        Column(Modifier.fillMaxWidth().heightIn(max = maximumHeight)
            .verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, bottom = 24.dp + navigationBottom),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                ActionIcon(R.drawable.band_close, l(R.string.daytess_close), close)
            }
            content(close)
        }
        }
    }
}

@Composable
internal fun HomeMetricSheet(state: BandScreenState, metric: Metric, dismiss: () -> Unit,
                             editGoals: () -> Unit, openHistory: (Metric, Boolean) -> Unit,
                             selectMetric: (Metric) -> Unit, read: (LocalDate) -> Unit) {
    var week by rememberSaveable(metric) { mutableStateOf(false) }
    var travelScope by rememberSaveable { mutableStateOf(TravelScope.ORDINARY) }
    val visibleDays = if (week) state.days.filter { travelScope.includes(it) } else state.days
    val colors = categoryColors(metric.category())
    val day = state.days.lastOrNull { it.date == state.through }
    val samples = remember(day, metric) { day?.let { historySamples(it, metric) }.orEmpty() }
    HomeSheet(metric.title, dismiss) {
        HomePeriod(week, metric.category()) { week = it }
        Text(if (week) state.through.minusDays(6).format(dateText) + " — " + state.through.format(dateText)
            else state.through.format(dateText), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (week) {
            if (state.days.any { it.travelId != null }) HistorySegments(TravelScope.entries, travelScope, TravelScope::title, colors) { travelScope = it }
            WeekChart(visibleDays, state.through, metric, colors) {
                week = false
                read(it)
            }
        } else {
            val value = day?.let { record ->
                when (metric) {
                    Metric.PULSE -> samples.lastOrNull()?.value?.toLong()
                    Metric.OXYGEN -> (samples.lastOrNull()?.value ?: record.averageOxygen?.takeIf { it in 1..100 })?.toLong()
                    Metric.STRESS -> (samples.lastOrNull()?.value ?: record.averageStress?.takeIf { it in 0..100 })?.toLong()
                    else -> metricValue(record, metric)
                }
            }
            if (value == null) {
                Text(if (state.loading) l(R.string.daytess_getting_data) else l(R.string.daytess_no_data_for_this_day),
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val zone = ZoneId.of(day.zoneId)
                val unit = when (metric) {
                    Metric.STEPS -> l(R.string.daytess_steps_per_day)
                    Metric.ENERGY -> l(R.string.daytess_active_kcal)
                    Metric.STANDING -> l(R.string.daytess_hours_with_movement)
                    Metric.SLEEP -> l(R.string.daytess_sleep_per_day)
                    Metric.PULSE -> l(R.string.daytess_bpm)
                    Metric.OXYGEN -> l(R.string.daytess_blood_oxygen)
                    Metric.STRESS -> l(R.string.daytess_out_of_100)
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    AnimatedContent(targetState = value, label = "Metric value") { measured ->
                        Text(when (metric) {
                            Metric.SLEEP -> duration(measured)
                            Metric.OXYGEN -> "${measured} %"
                            else -> number(measured)
                        },
                            style = MaterialTheme.typography.displaySmall)
                    }
                    Text(unit, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                samples.lastOrNull()?.let { last ->
                    Text(l(R.string.daytess_latest_reading_0333) + time(last.epochSeconds, zone),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HomeMetricInsight(state, metric)
                when (metric) {
                    Metric.STEPS -> {
                        if (day.intervals.isNotEmpty()) StepBars(day, barHeight = 88.dp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HomeFact(l(R.string.daytess_distance), day.distanceKm?.let(::kilometers) ?: "—", Modifier.weight(1f))
                            HomeFact(l(R.string.daytess_calories_0334), day.kcal?.let { l(R.string.daytess_text_1_kcal, it) } ?: "—", Modifier.weight(1f)) { selectMetric(Metric.ENERGY) }
                            HomeFact(l(R.string.daytess_move_hours_0335), day.standing?.let { l(R.string.daytess_text_1_h, it) } ?: "—", Modifier.weight(1f)) { selectMetric(Metric.STANDING) }
                        }
                        TextButton(onClick = editGoals, shape = CircleShape) { Text(l(R.string.daytess_edit_goals)) }
                    }
                    Metric.SLEEP -> day.nights.forEach { HomeNightDetails(it, zone) }
                    Metric.PULSE, Metric.OXYGEN, Metric.STRESS -> {
                        if (samples.isNotEmpty()) {
                            SamplePlot(samples, metric.category(), dotsOnly = metric == Metric.OXYGEN, bars = metric == Metric.STRESS,
                                interactive = true, height = 120.dp, zone = zone)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                HomeFact(l(R.string.daytess_minimum), samples.minOf { it.value }.toString(), Modifier.weight(1f))
                                HomeFact(l(R.string.daytess_maximum), samples.maxOf { it.value }.toString(), Modifier.weight(1f))
                            }
                        } else Text(l(R.string.daytess_daily_average_0298), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Metric.ENERGY, Metric.STANDING -> {
                        val goal = if (metric == Metric.ENERGY) state.goals.kcal else state.goals.standing
                        LinearProgressIndicator(progress = { (value.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                            color = colors.accent, trackColor = colors.surface, drawStopIndicator = {})
                        Text(l(R.string.daytess_daily_goal_1, goal), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = editGoals, shape = CircleShape) { Text(l(R.string.daytess_edit_goals)) }
                    }
                }
            }
        }
        if (metric == Metric.PULSE) PulseContext(visibleDays, state.through, if (week) HistoryPeriod.WEEK else HistoryPeriod.DAY)
        if (metric == Metric.SLEEP) SleepRhythm(visibleDays.filter { travelScope.includes(it) }, state.through, HistoryPeriod.WEEK)
        Button(onClick = { openHistory(metric, week) }, shape = CircleShape, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.surface, contentColor = colors.text)) {
            Text(l(R.string.daytess_open_statistics))
        }
    }
}

@Composable
private fun HomePeriod(week: Boolean, category: Category, select: (Boolean) -> Unit) {
    val colors = categoryColors(category)
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.surface).padding(5.dp).selectableGroup()) {
        listOf(false to l(R.string.daytess_day), true to l(R.string.daytess_week)).forEach { (value, label) ->
            val fill by animateColorAsState(if (week == value) colors.surface else Color.Transparent, tween(200), label = "Period selection")
            Box(Modifier.weight(1f).clip(CircleShape).background(fill)
                .selectable(selected = week == value, interactionSource = null, indication = null, role = Role.Tab) { select(value) }
                .heightIn(min = 44.dp).padding(horizontal = 10.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text(label, style = MaterialTheme.typography.labelMedium,
                    color = if (week == value) colors.text else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HomeFact(label: String, value: String, modifier: Modifier = Modifier, marker: Color? = null, open: (() -> Unit)? = null) {
    Column(modifier.clip(DaytessSpace.softControl).then(if (open == null) Modifier else Modifier.clickable(role = Role.Button, onClick = open))
        .heightIn(min = 56.dp).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(value, style = MaterialTheme.typography.titleSmall)
        if (marker != null) PhaseLabel(label, marker) else Text(label, style = MaterialTheme.typography.labelSmall,
            color = if (open == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun HomeNightSheet(night: Night, zone: ZoneId, dismiss: () -> Unit,
                            pulse: app.daytess.analytics.Distribution? = null, history: (() -> Unit)? = null) {
    HomeSheet(l(R.string.daytess_sleep), dismiss) {
        Text(duration(night.sleepMinutes), style = MaterialTheme.typography.displaySmall)
        HomeNightDetails(night, zone)
        if (night.stages.isNotEmpty()) {
            val awakenings = night.stages.zipWithNext().count { (before, after) -> !before.awake && after.awake }
            Text(l(R.string.daytess_awake_1, awakenings), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (pulse != null) {
            Text(l(R.string.daytess_sleeping_heart_rate_1_bpm, kotlin.math.round(pulse.median).toInt()), style = MaterialTheme.typography.titleMedium)
            Text(l(R.string.daytess_based_on_1_readings, pulse.count), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (history != null) Button(onClick = history, shape = CircleShape, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
            Text(l(R.string.daytess_open_statistics))
        }
    }
}

@Composable
private fun HomeNightDetails(night: Night, zone: ZoneId) {
    Text(time(night.startMillis / 1000, zone) + " — " + time(night.endMillis / 1000, zone),
        style = MaterialTheme.typography.labelLarge)
    HomeSleepRibbon(night)
    val phaseColors = sleepPhaseColors()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        HomeFact(l(R.string.daytess_deep), night.deepMinutes.takeIf { it > 0 }?.let(::duration) ?: "—", Modifier.weight(1f), marker = phaseColors.deep)
        HomeFact(l(R.string.daytess_light), night.lightMinutes.takeIf { it > 0 }?.let(::duration) ?: "—", Modifier.weight(1f), marker = phaseColors.light)
        HomeFact("REM", night.remMinutes.takeIf { it > 0 }?.let(::duration) ?: "—", Modifier.weight(1f), marker = phaseColors.rem)
    }
    if (night.awakeMinutes > 0) Text(l(R.string.daytess_awake) + duration(night.awakeMinutes),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun HomeDeviceSheet(state: BandScreenState, dismiss: () -> Unit, connect: () -> Unit, sync: () -> Unit,
                             pair: () -> Unit, openDevice: () -> Unit) {
    val status = state.status
    val colors = categoryColors(Category.DEVICE)
    val busy = status.connection == Connection.CONNECTING ||
        (status.connection == Connection.READY && (status.busy != null || state.awaitingSync))
    HomeSheet(l(R.string.daytess_my_band), dismiss) {
        Text(status.deviceName, style = MaterialTheme.typography.titleMedium, color = colors.text)
        status.battery?.let {
            Text("${it}%", style = MaterialTheme.typography.displaySmall)
            LinearProgressIndicator(progress = { (it / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = colors.accent,
                trackColor = colors.surface, drawStopIndicator = {})
        }
        Text(status.connection.label(), style = MaterialTheme.typography.bodyMedium)
        status.lastTransferMillis?.let {
            val stamp = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())
            Text(l(R.string.daytess_updated) + stamp.format(dateText) + ", " + time(it / 1000),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        state.error?.let { Text(l(R.string.daytess_could_not_sync_data), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        state.syncMessage?.takeIf { !busy }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Button(onClick = {
            when (status.connection) {
                Connection.UNPAIRED -> { dismiss(); pair() }
                Connection.OFFLINE -> connect()
                Connection.READY -> sync()
                Connection.CONNECTING -> Unit
            }
        }, enabled = !busy, shape = CircleShape, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
            Text(when {
                status.connection == Connection.CONNECTING -> l(R.string.daytess_connecting_your_band)
                busy -> l(R.string.daytess_syncing_data)
                status.connection == Connection.UNPAIRED -> l(R.string.daytess_add_a_band)
                status.connection == Connection.OFFLINE -> l(R.string.daytess_connect)
                else -> l(R.string.daytess_sync_data)
            })
        }
        TextButton(onClick = { dismiss(); openDevice() }, shape = CircleShape) { Text(l(R.string.daytess_band_controls)) }
    }
}

@Composable
internal fun GoalsEditor(goals: DailyGoals, dismiss: () -> Unit, save: (DailyGoals) -> Unit) {
    var steps by rememberSaveable { mutableStateOf(goals.steps.toString()) }
    var kcal by rememberSaveable { mutableStateOf(goals.kcal.toString()) }
    var standing by rememberSaveable { mutableStateOf(goals.standing.toString()) }
    val edited = DailyGoals(steps.toIntOrNull() ?: 0, kcal.toIntOrNull() ?: 0, standing.toIntOrNull() ?: 0)
    HomeSheet(l(R.string.daytess_daily_goals), dismiss) {
        GoalStepper(l(R.string.daytess_steps_0290), steps, l(R.string.daytess_steps), 500, 1..100000) { steps = it }
        GoalStepper(l(R.string.daytess_active_calories), kcal, l(R.string.daytess_kcal), 50, 1..10000) { kcal = it }
        GoalStepper(l(R.string.daytess_move_hours_0335), standing, l(R.string.daytess_hours_0349), 1, 1..24) { standing = it }
        Button(onClick = { save(edited) }, enabled = edited.valid, shape = CircleShape,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text(l(R.string.daytess_save)) }
    }
}

@Composable
private fun GoalStepper(label: String, value: String, unit: String, step: Int, range: IntRange, change: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val current = value.toIntOrNull()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalIconButton(onClick = { focus.clearFocus(); change(((current ?: range.first) - step).coerceIn(range).toString()) },
                enabled = current == null || current > range.first, modifier = Modifier.size(48.dp)) {
                Text("−", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { contentDescription = l(R.string.daytess_decrease_1, label) })
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                BasicTextField(value = value, onValueChange = { next ->
                    if (next.length <= range.last.toString().length && next.all(Char::isDigit)) change(next)
                }, singleLine = true, modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
                    textStyle = MaterialTheme.typography.headlineMedium.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
                Text(unit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalIconButton(onClick = { focus.clearFocus(); change(((current ?: range.first) + step).coerceIn(range).toString()) },
                enabled = current == null || current < range.last, modifier = Modifier.size(48.dp)) {
                Text("+", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { contentDescription = l(R.string.daytess_increase_1, label) })
            }
        }
        if (current == null || current !in range) Text(l(R.string.daytess_from) + range.first + l(R.string.daytess_to) + number(range.last.toLong()),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}
