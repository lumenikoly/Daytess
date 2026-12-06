package app.openband.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.openband.api.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

@Composable
internal fun Today(state: BandScreenState, onMetric: (Metric) -> Unit, pair: () -> Unit,
                   editGoals: () -> Unit, openDevice: () -> Unit, read: (LocalDate) -> Unit,
                   connect: () -> Unit = {}, sync: () -> Unit = {},
                   openHistory: (Metric, Boolean, LocalDate) -> Unit = { selected, _, _ -> onMetric(selected) },
                   now: Instant = sceneClock(), journey: Journey? = null,
                   travelTile: @Composable () -> Unit = {}, travelBlocks: @Composable () -> Unit = {},
                   weeklyTile: @Composable () -> Unit = {}, yearlyTile: @Composable () -> Unit = {}) {
    var detail by rememberSaveable { mutableStateOf<Metric?>(null) }
    var device by rememberSaveable { mutableStateOf(false) }
    val unpaired = state.status.connection == Connection.UNPAIRED && state.status.source != DEMO_SOURCE

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (unpaired) {
            Box(Modifier.padding(DaytessSpace.page)) { SummarySurface {
                Icon(painterResource(R.drawable.band_watch), null, Modifier.size(32.dp), MaterialTheme.colorScheme.primary)
                Text(l(R.string.daytess_connect_your_band), style = MaterialTheme.typography.headlineMedium)
                Text(l(R.string.daytess_activity_sleep_and_heart_rate_in_one_place),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = pair, shape = CircleShape, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                    Text(l(R.string.daytess_add_a_band))
                }
            } }
        } else {
            if (journey == null) DayPortrait(state, { detail = it }, now) else TravelDayPortrait(journey)
            if (journey != null) Box(Modifier.padding(horizontal = DaytessSpace.page)) { travelTile() }
            yearlyTile()
            weeklyTile()
            HomeStatus(state, { device = true }) { read(state.through) }
            AnimatedContent(targetState = state.through, label = "Selected day", modifier = Modifier.padding(horizontal = DaytessSpace.page),
                transitionSpec = {
                    val direction = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { direction * it / 12 })
                        .togetherWith(fadeOut(tween(140)) + slideOutHorizontally(tween(220)) { -direction * it / 12 })
                }) { date ->
                val selected = state.days.lastOrNull { it.date == date }
                val hasData = selected?.let { record ->
                    record.steps != null || record.sleepMinutes != null || record.pulse.isNotEmpty() ||
                        record.oxygen.isNotEmpty() || record.averageOxygen != null ||
                        record.stress.isNotEmpty() || record.averageStress != null || record.workouts.isNotEmpty() ||
                        record.kcal != null || record.standing != null || record.distanceKm != null
                } == true
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when {
                        hasData -> {
                            ActivitySummary(selected, state.goals, { detail = Metric.STEPS }, editGoals)
                            HomeHealth(selected) { detail = it }
                            if (journey != null) travelBlocks()
                            HomeDayFlow(selected, now)
                        }
                        state.loading -> SummarySurface {
                            Text(l(R.string.daytess_loading_data), style = MaterialTheme.typography.headlineSmall)
                            LinearProgressIndicator(Modifier.fillMaxWidth(), trackColor = MaterialTheme.colorScheme.surface.copy(alpha = .4f))
                        }
                        else -> SummarySurface {
                            Text(l(R.string.daytess_no_records_yet), style = MaterialTheme.typography.headlineSmall)
                            Text(l(R.string.daytess_sync_data_from_your_band_0283),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = openDevice, shape = CircleShape) { Text(l(R.string.daytess_go_to_band)) }
                        }
                    }
                }
            }
        }
    }
    detail?.let { metric ->
        HomeMetricSheet(state, metric, { detail = null }, editGoals = {
            detail = null
            editGoals()
        }, openHistory = { target, weekly ->
            detail = null
            openHistory(target, weekly, state.through)
        }, selectMetric = { detail = it }, read = { date ->
            detail = null
            openHistory(metric, false, date)
        })
    }
    if (device) HomeDeviceSheet(state, { device = false }, connect, sync, pair, openDevice)
}

@Composable
private fun HomeStatus(state: BandScreenState, device: () -> Unit, retry: () -> Unit) {
    if (state.status.source == DEMO_SOURCE && state.error == null) return
    val stamp = state.status.lastTransferMillis
    val stale = stamp != null && System.currentTimeMillis() - stamp > 24 * 60 * 60 * 1000L
    val message = when {
        state.error != null -> l(R.string.daytess_could_not_sync_data)
        state.status.busy != null || state.awaitingSync -> l(R.string.daytess_syncing_data)
        state.status.connection == Connection.CONNECTING -> l(R.string.daytess_connecting_your_band)
        state.status.connection == Connection.OFFLINE || stale -> stamp?.let {
            val date = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
            l(R.string.daytess_data_as_of) + (if (date != LocalDate.now()) date.format(dateText) + ", " else "") + time(it / 1000)
        } ?: l(R.string.daytess_band_disconnected)
        else -> null
    } ?: return
    Row(Modifier.fillMaxWidth().padding(horizontal = DaytessSpace.page).heightIn(min = 48.dp).clip(DaytessSpace.softControl)
        .clickable(role = Role.Button, onClick = if (state.error != null) retry else device)
        .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(R.drawable.band_sync), null, Modifier.size(14.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (state.error != null) Text(l(R.string.daytess_retry), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun SummarySurface(content: @Composable ColumnScope.() -> Unit) {
    val colors = insightGradientColors()
    val surface = MaterialTheme.colorScheme.surface
    Box(Modifier.fillMaxWidth().shadow(3.dp, DaytessSpace.summary).clip(DaytessSpace.summary)) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(surface)
            val centers = listOf(Offset(0f, 0f), Offset(size.width, 0f), Offset(size.width, size.height), Offset(0f, size.height))
            centers.forEachIndexed { index, center ->
                drawRect(Brush.radialGradient(listOf(colors[index].copy(alpha = .85f), Color.Transparent),
                    center = center, radius = maxOf(size.width, size.height) * .95f))
            }
        }
        Column(Modifier.fillMaxWidth().padding(22.dp).then(if (LocalSheetContent.current) Modifier else Modifier.animateContentSize(tween(220))),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun ActivitySummary(day: BandDay?, goals: DailyGoals, open: () -> Unit, edit: () -> Unit) {
    val colors = categoryColors(Category.ACTIVITY)
    val steps = day?.steps
    val animatedSteps by animateFloatAsState(steps?.toFloat() ?: 0f, tween(240), label = "Daily steps")
    val progress by animateFloatAsState(((steps ?: 0L).toFloat() / goals.steps.coerceAtLeast(1)).coerceIn(0f, 1f),
        tween(240), label = "Daily goal progress")
    Column(Modifier.fillMaxWidth().clip(DaytessSpace.metric).background(categoryGradient(Category.ACTIVITY)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MetricLabel(l(R.string.daytess_steps_0290), R.drawable.band_activity_running, Category.ACTIVITY)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = edit) {
                Canvas(Modifier.size(20.dp).semantics { contentDescription = l(R.string.daytess_edit_goals) }) {
                    val stroke = 1.7.dp.toPx()
                    listOf(.25f to .65f, .5f to .3f, .75f to .6f).forEach { (y, x) ->
                        drawLine(colors.text, Offset(0f, size.height * y), Offset(size.width, size.height * y), stroke)
                        drawCircle(colors.surface, 3.dp.toPx(), Offset(size.width * x, size.height * y))
                        drawCircle(colors.text, 3.dp.toPx(), Offset(size.width * x, size.height * y),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth()
            .clickable(interactionSource = null, indication = null, role = Role.Button,
                onClickLabel = l(R.string.daytess_step_statistics), onClick = open)
            .semantics { contentDescription = l(R.string.daytess_step_statistics) },
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (steps == null) "—" else number(animatedSteps.roundToLong()),
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = DaytessSpace.summaryValue),
                    modifier = Modifier.weight(1f, fill = false))
                Text(l(R.string.daytess_steps), Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!day?.intervals.isNullOrEmpty()) StepBars(day.intervals, barHeight = 48.dp)
        }
        Text(l(R.string.daytess_goal) + number(goals.steps.toLong()), style = MaterialTheme.typography.labelSmall, color = colors.text)
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
            color = colors.accent, trackColor = colors.accent.copy(alpha = .12f), drawStopIndicator = {})
    }
}

@Composable
private fun MetricSurface(category: Category, modifier: Modifier = Modifier, open: () -> Unit,
                          content: @Composable ColumnScope.() -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) .985f else 1f, tween(120), label = "Metric card press")
    Column(modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        .clip(DaytessSpace.metric).background(categoryGradient(category))
        .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = open)
        .padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun MetricLabel(title: String, icon: Int, category: Category) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(painterResource(icon), null, Modifier.size(17.dp), categoryColors(category).text)
        Text(title, style = MaterialTheme.typography.labelMedium, color = categoryColors(category).text)
    }
}

@Composable
private fun HomeHealth(day: BandDay?, open: (Metric) -> Unit) {
    val night = day?.nights?.maxByOrNull { it.endMillis }
    MetricSurface(Category.SLEEP, Modifier.fillMaxWidth(), { open(Metric.SLEEP) }) {
        MetricLabel(l(R.string.daytess_sleep), R.drawable.band_nights_stay, Category.SLEEP)
        val wide = LocalConfiguration.current.screenWidthDp >= 360 && LocalDensity.current.fontScale <= 1.2f
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(day?.sleepMinutes?.let(::duration) ?: "—",
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = DaytessSpace.metricValue))
                Text(night?.let { time(it.startMillis / 1000) + " — " + time(it.endMillis / 1000) } ?: l(R.string.daytess_no_readings),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (wide && night != null) Box(Modifier.weight(.85f)) { HomeSleepRibbon(night) }
        }
        if (!wide && night != null) HomeSleepRibbon(night)
    }
    val pulse = day?.pulse?.maxByOrNull { it.epochSeconds }
    val stress = day?.stress?.maxByOrNull { it.epochSeconds }
    val narrow = LocalConfiguration.current.screenWidthDp < 360 || LocalDensity.current.fontScale > 1.2f
    val pulseCard: @Composable (Modifier) -> Unit = { modifier ->
        MetricSurface(Category.PULSE, modifier, { open(Metric.PULSE) }) {
            MetricLabel(l(R.string.daytess_heart_rate), R.drawable.band_heart, Category.PULSE)
            Text(pulse?.let { it.bpm.toString() } ?: "—", style = MaterialTheme.typography.headlineMedium)
            Text(pulse?.let { l(R.string.daytess_bpm_0295) + time(it.epochSeconds) } ?: l(R.string.daytess_no_readings),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (pulse != null) SamplePlot(day.pulse.sortedBy { it.epochSeconds }.takeLast(40).map { Measurement(it.epochSeconds, it.bpm) }, Category.PULSE, height = 32.dp)
        }
    }
    val stressCard: @Composable (Modifier) -> Unit = { modifier ->
        MetricSurface(Category.STRESS, modifier, { open(Metric.STRESS) }) {
            MetricLabel(l(R.string.daytess_stress), R.drawable.band_stress, Category.STRESS)
            Text((stress?.value ?: day?.averageStress)?.toString() ?: "—", style = MaterialTheme.typography.headlineMedium)
            Text(stress?.let { l(R.string.daytess_out_of_100_0297) + time(it.epochSeconds) } ?: if (day?.averageStress != null) l(R.string.daytess_daily_average_0298) else l(R.string.daytess_no_readings),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!day?.stress.isNullOrEmpty()) SamplePlot(day.stress.sortedBy { it.epochSeconds }.takeLast(20), Category.STRESS, bars = true, height = 32.dp)
        }
    }
    if (narrow) {
        pulseCard(Modifier.fillMaxWidth())
        stressCard(Modifier.fillMaxWidth())
    } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        pulseCard(Modifier.weight(1f).fillMaxHeight())
        stressCard(Modifier.weight(1f).fillMaxHeight())
    }
    val oxygen = day?.oxygen?.maxByOrNull { it.epochSeconds }
    Surface(onClick = { open(Metric.OXYGEN) }, shape = DaytessSpace.softControl,
        color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.band_spo2), null, Modifier.size(19.dp), categoryColors(Category.OXYGEN).accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(l(R.string.daytess_blood_oxygen), style = MaterialTheme.typography.labelMedium)
                Text(oxygen?.let { time(it.epochSeconds) } ?: if (day?.averageOxygen != null) l(R.string.daytess_daily_average_0298) else l(R.string.daytess_no_readings),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text((oxygen?.value ?: day?.averageOxygen)?.let { "${it} %" } ?: "—", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
internal fun HomeSleepRibbon(night: Night) {
    if (night.stages.isEmpty()) {
        SleepStages(night)
        return
    }
    val colors = sleepPhaseColors()
    Canvas(Modifier.fillMaxWidth().height(38.dp).semantics { contentDescription = l(R.string.daytess_sleep_stages_and_awakenings_during_the_night) }) {
        val span = (night.endMillis - night.startMillis).coerceAtLeast(1)
        night.stages.forEach { stage ->
            val left = ((stage.startMillis - night.startMillis).toFloat() / span).coerceIn(0f, 1f) * size.width
            val right = ((stage.endMillis - night.startMillis).toFloat() / span).coerceIn(0f, 1f) * size.width
            val phase = stage.phase ?: if (stage.awake) SleepPhase.AWAKE else null
            val height = size.height * when (phase) { SleepPhase.DEEP -> .95f; SleepPhase.LIGHT -> .6f; SleepPhase.REM -> .78f; SleepPhase.AWAKE -> .28f; null -> .65f }
            if (right > left) drawRoundRect(colors.color(phase),
                Offset(left, size.height - height), Size((right - left).coerceAtLeast(1f), height), CornerRadius(3.dp.toPx()))
        }
    }
}
