package app.openband.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openband.analytics.*
import app.openband.api.*
import java.time.*
import java.time.format.TextStyle
import kotlin.math.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun WeeklyEntry(open: () -> Unit, modifier: Modifier = Modifier) {
    val colors = categoryColors(Category.ACTIVITY)
    Surface(onClick = open, modifier = modifier, shape = DaytessSpace.metric, color = Color.Transparent) {
        Column(Modifier.fillMaxWidth().background(categoryGradient(Category.ACTIVITY)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                WeeklyGlyph(Modifier.size(30.dp))
                Spacer(Modifier.weight(1f))
                Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.size(15.dp), tint = colors.text)
            }
            Text(l(R.string.daytess_weekly_recap), style = MaterialTheme.typography.titleSmall, color = colors.text)
            Text(l(R.string.daytess_what_changed_this_week), style = MaterialTheme.typography.bodySmall, color = colors.text)
        }
    }
}

@Composable
internal fun WeeklyBanner(end: LocalDate, modifier: Modifier = Modifier, open: () -> Unit) {
    Surface(onClick = open, modifier = modifier.fillMaxWidth(), shape = DaytessSpace.metric, color = Color.Transparent) {
        Row(Modifier.fillMaxWidth().background(insightGradient()).padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WeeklyGlyph(Modifier.size(42.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(l(R.string.daytess_weekly_recap), style = MaterialTheme.typography.titleMedium)
                Text("${end.minusDays(6).format(dateText)} — ${end.format(dateText)}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.size(19.dp))
        }
    }
}

@Composable
private fun WeeklyGlyph(modifier: Modifier) {
    val colors = categoryColors(Category.ACTIVITY)
    Canvas(modifier) {
        val width = size.width / 7
        listOf(.35f, .58f, .45f, .85f, .62f, 1f, .72f).forEachIndexed { index, height ->
            val h = height * size.height * .8f
            drawRoundRect(Brush.verticalGradient(listOf(colors.medium, colors.accent)),
                Offset(index * width + width * .15f, size.height - h), Size(width * .65f, h), CornerRadius(width * .3f))
        }
    }
}

@Composable
internal fun WeeklyRecapScreen(state: BandScreenState, end: LocalDate, now: Instant, journey: Journey?,
                               load: suspend (LocalDate) -> List<BandDay>, cache: HistoryWindowCache,
                               back: () -> Unit, changeWeek: (LocalDate) -> Unit, openMetric: (Metric, LocalDate) -> Unit) {
    BackHandler(onBack = back)
    var retry by remember { mutableIntStateOf(0) }
    val localNow = now.atZone(ZoneId.systemDefault())
    val maxEnd = latestRecapEnd(localNow)
    val tripId = journey?.takeIf { it.startDate <= end && it.endDate >= end.minusDays(6) }?.id
    val seedKey = Triple(end, state.status.source, state.status.lastTransferMillis)
    var weekState by remember(seedKey) { mutableStateOf(state.copy(through = end, days = emptyList(), loading = true, error = null)) }
    var seedFailed by remember(seedKey) { mutableStateOf(false) }
    LaunchedEffect(seedKey, retry) {
        weekState = weekState.copy(loading = true)
        seedFailed = false
        try {
            val days = load(end)
            weekState = state.copy(through = end, days = days, loading = false, error = null)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { seedFailed = true; weekState = weekState.copy(loading = false) }
    }
    val context = analysisContext(weekState, 77, load, cache, retry)
    var recap by remember(seedKey, tripId, retry) { mutableStateOf<WeeklyRecap?>(null) }
    var analysisFailed by remember(seedKey, tripId, retry) { mutableStateOf(false) }
    LaunchedEffect(context.days, context.loading, context.failed, seedFailed, tripId) {
        if (context.loading || context.failed || seedFailed) return@LaunchedEffect
        try { recap = withContext(Dispatchers.Default) { weeklyRecap(context.days, end, localNow, state.goals.steps, tripId) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { analysisFailed = true }
    }
    var about by remember { mutableStateOf(false) }
    var breathing by rememberSaveable { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(painterResource(R.drawable.band_chevron_left), l(R.string.daytess_back), Modifier.size(22.dp)) }
                Text(l(R.string.daytess_weekly_recap), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { about = true }) { WellnessInfoGlyph(l(R.string.daytess_about_weekly_recaps)) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { changeWeek(end.minusWeeks(1)) }) {
                    Icon(painterResource(R.drawable.band_chevron_left), l(R.string.daytess_previous_week), Modifier.size(19.dp))
                }
                Text("${end.minusDays(6).format(dateText)} — ${end.format(dateText)}", Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = { changeWeek(end.plusWeeks(1)) }, enabled = end < maxEnd) {
                    Icon(painterResource(R.drawable.band_chevron_left), l(R.string.daytess_next_week), Modifier.size(19.dp).graphicsLayer { rotationZ = 180f })
                }
            }
            when {
                seedFailed || context.failed || analysisFailed -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(l(R.string.daytess_could_not_load_the_recap), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { retry++ }) { Text(l(R.string.daytess_retry)) }
                }
                context.loading || recap == null -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(l(R.string.daytess_preparing_your_weekly_recap), style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = categoryColors(Category.SLEEP).accent)
                }
                else -> recap?.let { shown -> key(end, tripId) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (tripId != null) Text(l(R.string.daytess_trip_1, journey.name), style = MaterialTheme.typography.labelMedium,
                            color = categoryColors(Category.SLEEP).accent)
                        else if (context.days.any { it.date in end.minusDays(6)..end && it.travelId != null }) Text(l(R.string.daytess_ordinary_days_0489),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        WeekHero(shown) { openMetric(Metric.STEPS, end) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            WeekMetricCard(shown.measure(WeeklyMetric.DISTANCE), Modifier.weight(1f)) { openMetric(Metric.STEPS, end) }
                            WeekMetricCard(shown.measure(WeeklyMetric.SLEEP), Modifier.weight(1f)) { openMetric(Metric.SLEEP, end) }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            WeekMetricCard(shown.measure(WeeklyMetric.WORKOUTS), Modifier.weight(1f),
                                detail = shown.workoutSeconds.takeIf { it > 0 }?.let(::trainingDuration))
                            WeekGoals(shown, Modifier.weight(1f))
                        }
                        if (shown.recordedDays == 0) HistoryCard(categoryColors(Category.DEVICE)) {
                            Text(l(R.string.daytess_no_records_for_this_week), style = MaterialTheme.typography.titleLarge)
                            Text(l(R.string.daytess_choose_another_week_or_sync_data_from_your_band), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        else {
                            val peak = shown.measure(WeeklyMetric.STEPS).points.filter { it.value != null }.maxByOrNull { it.value!! }
                            if (peak != null) HistoryCard(categoryColors(Category.ACTIVITY), spacing = 7.dp) {
                                Text(l(R.string.daytess_most_active_day), style = MaterialTheme.typography.labelMedium, color = categoryColors(Category.ACTIVITY).text)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(peak.date.dayOfWeek.getDisplayName(TextStyle.FULL, appLocale).replaceFirstChar { it.uppercase() },
                                        Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                    Text(l(R.string.daytess_text_1_steps, number(peak.value!!.roundToLong())), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (shown.recommendations.recommendations.isNotEmpty()) {
                                Text(l(R.string.daytess_tips_for_the_week), style = MaterialTheme.typography.titleLarge)
                                shown.recommendations.recommendations.take(2).forEach { advice ->
                                    WellnessAdvice(advice, breathe = { breathing = true }) { openMetric(it, end) }
                                }
                            }
                        }
                    }
                } }
            }
        }
    }
    if (breathing) BreathingPractice { breathing = false }
    if (about) HomeSheet(l(R.string.daytess_your_week), { about = false }) {
        Text(l(R.string.daytess_monday_to_sunday), style = MaterialTheme.typography.titleLarge)
        Text(l(R.string.daytess_we_only_compare_metrics_with_complete_records_for_both_weeks), style = MaterialTheme.typography.bodyMedium)
        Text(l(R.string.daytess_sleep_is_the_daily_average_step_goals_use_your_current_target_tri),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun weekMotivation(week: WeeklyRecap): String {
    val stepChange = week.measure(WeeklyMetric.STEPS).comparison?.percent
    val sleepChange = week.measure(WeeklyMetric.SLEEP).comparison?.difference
    return when {
        week.recordedDays == 0 -> l(R.string.daytess_your_week_in_numbers)
        sleepChange != null && sleepChange <= -30 -> l(R.string.daytess_less_sleep_nthan_the_week_before)
        sleepChange != null && sleepChange >= 20 -> l(R.string.daytess_more_sleep_nthan_the_week_before)
        stepChange != null && stepChange <= -15 -> l(R.string.daytess_fewer_steps_nthan_the_week_before)
        week.goalDays >= 4 -> l(R.string.daytess_goal_reached_non_most_days)
        stepChange != null && stepChange >= 10 -> l(R.string.daytess_more_steps_nthan_the_week_before)
        else -> l(R.string.daytess_a_look_back_at_the_week)
    }
}

private fun weekDifference(measure: WeeklyMeasure): String? {
    val change = measure.comparison ?: return null
    val delta = change.difference
    val sign = if (delta > 0) "+" else if (delta < 0) "−" else ""
    val belowPrecision = when (measure.metric) {
        WeeklyMetric.SLEEP, WeeklyMetric.WORKOUTS -> abs(delta).roundToLong() == 0L
        WeeklyMetric.STEPS -> change.percent?.let { abs(it).roundToLong() == 0L } ?: (abs(delta).roundToLong() == 0L)
        WeeklyMetric.DISTANCE -> change.percent?.let { abs(it).roundToLong() == 0L } ?: ((abs(delta) * 10).roundToLong() == 0L)
    }
    if (belowPrecision) return null
    return when (measure.metric) {
        WeeklyMetric.SLEEP -> l(R.string.daytess_text_1_2_min, sign, abs(delta).roundToLong())
        WeeklyMetric.WORKOUTS -> "${sign}${abs(delta).roundToLong()}"
        WeeklyMetric.DISTANCE -> change.percent?.let { "${sign}${abs(it).roundToLong()}%" }
            ?: l(R.string.daytess_text_1_2_km, sign, String.format(appLocale, "%.1f", abs(delta)))
        else -> change.percent?.let { "${sign}${abs(it).roundToLong()}%" } ?: "${sign}${number(abs(delta).roundToLong())}"
    }
}

@Composable
private fun WeekHero(week: WeeklyRecap, open: () -> Unit) {
    val steps = week.measure(WeeklyMetric.STEPS)
    val colors = categoryColors(Category.ACTIVITY)
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val progress by animateFloatAsState(if (appeared) 1f else 0f, tween(1000, easing = FastOutSlowInEasing), label = "Week reveal")
    Box(Modifier.fillMaxWidth().clip(DaytessSpace.summary).clickable(role = Role.Button, onClickLabel = l(R.string.daytess_weekly_movement_statistics), onClick = open)) {
    HistoryCard(colors, spacing = 8.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(l(R.string.daytess_total_steps), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = colors.text)
            Text(l(R.string.daytess_text_1_7_days, steps.count), style = MaterialTheme.typography.labelSmall, color = colors.text)
            Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.padding(start = 10.dp).size(16.dp), tint = colors.text)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(steps.value?.let { number((it * progress).roundToLong()) } ?: "—", Modifier.weight(1f), style = MaterialTheme.typography.displaySmall.copy(
                fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-1.4).sp), color = colors.text)
            val comparison = weekDifference(steps)?.let { l(R.string.daytess_text_1_nvs_last_week, it) }
                ?: steps.comparison?.let { l(R.string.daytess_about_the_same_nas_last_week) }
            comparison?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = colors.text, textAlign = TextAlign.End) }
        }
        WeekBars(steps, progress)
        Text(weekMotivation(week), style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 24.sp), color = colors.text)
    }
    }
}

@Composable
private fun WeekBars(steps: WeeklyMeasure, reveal: Float) {
    val colors = categoryColors(Category.ACTIVITY)
    val previous = categoryColors(Category.SLEEP)
    val largest = steps.points.flatMap { listOfNotNull(it.value, it.previous) }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    Canvas(Modifier.fillMaxWidth().height(56.dp).semantics {
        contentDescription = steps.points.joinToString { l(R.string.daytess_text_1_2_steps_last_week_3, it.date.format(dateText), it.value?.let { n -> number(n.roundToLong()) } ?: l(R.string.daytess_no_record), it.previous?.let { n -> number(n.roundToLong()) } ?: l(R.string.daytess_no_record)) }
    }) {
        val width = size.width / 7
        val bottom = size.height - 4.dp.toPx()
        steps.points.forEachIndexed { index, point ->
            val x = index * width
            fun bar(value: Double?, left: Float, w: Float, palette: MetricColors, alpha: Float) {
                if (value == null) drawCircle(palette.medium.copy(alpha = .4f), 1.6f.dp.toPx(), Offset(left + w / 2, bottom))
                else {
                    val h = max(3.dp.toPx(), (value / largest).toFloat() * (bottom - 4.dp.toPx()) * reveal)
                    drawRoundRect(Brush.verticalGradient(listOf(palette.accent.copy(alpha = alpha), palette.medium.copy(alpha = alpha))),
                        Offset(left, bottom - h), Size(w, h), CornerRadius(5.dp.toPx()))
                }
            }
            bar(point.previous, x + width * .1f, width * .2f, previous, .55f)
            bar(point.value, x + width * .36f, width * .48f, colors, 1f)
        }
    }
    Row(Modifier.fillMaxWidth()) {
        listOf(l(R.string.daytess_mon), l(R.string.daytess_tue), l(R.string.daytess_wed), l(R.string.daytess_thu), l(R.string.daytess_fri), l(R.string.daytess_sat), l(R.string.daytess_sun)).forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall, color = colors.text) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(l(R.string.daytess_this_week) to colors, l(R.string.daytess_last_week) to previous).forEach { (text, palette) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Canvas(Modifier.size(6.dp)) { drawCircle(palette.accent) }
                Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun WeekMetricCard(measure: WeeklyMeasure, modifier: Modifier, detail: String? = null, open: (() -> Unit)? = null) {
    val category = when (measure.metric) { WeeklyMetric.SLEEP -> Category.SLEEP; WeeklyMetric.DISTANCE -> Category.OXYGEN; else -> Category.ACTIVITY }
    val colors = categoryColors(category)
    val icon = if (measure.metric == WeeklyMetric.SLEEP) R.drawable.band_nights_stay else R.drawable.band_activity_running
    val title = when (measure.metric) { WeeklyMetric.SLEEP -> l(R.string.daytess_daily_sleep); WeeklyMetric.DISTANCE -> l(R.string.daytess_distance); else -> l(R.string.daytess_workouts) }
    val value = measure.value?.let { when (measure.metric) {
        WeeklyMetric.DISTANCE -> String.format(appLocale, "%.1f", it) + l(R.string.daytess_km)
        WeeklyMetric.SLEEP -> duration(it.roundToLong())
        else -> number(it.roundToLong())
    } } ?: "—"
    Column(modifier.clip(DaytessSpace.metric).background(categoryGradient(category))
        .then(if (open == null) Modifier else Modifier.clickable(role = Role.Button, onClick = open)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, Modifier.size(16.dp), tint = colors.text)
            Spacer(Modifier.weight(1f))
            if (open != null) Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.size(13.dp), tint = colors.text)
        }
        Text(title, style = MaterialTheme.typography.labelSmall, color = colors.text)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, letterSpacing = (-.8).sp), color = colors.text)
            if (measure.metric == WeeklyMetric.WORKOUTS && detail != null) Text(detail, style = MaterialTheme.typography.labelSmall, color = colors.text)
        }
        Text(if (measure.comparison?.difference == 0.0) l(R.string.daytess_same_as_last_week)
            else weekDifference(measure)?.let { l(R.string.daytess_text_1_vs_last_week, it) }
                ?: if (measure.comparison != null) l(R.string.daytess_about_the_same) else l(R.string.daytess_text_1_7_days_recorded, measure.count),
            style = MaterialTheme.typography.labelSmall, color = colors.text)
    }
}

@Composable
private fun WeekGoals(week: WeeklyRecap, modifier: Modifier) {
    val colors = categoryColors(Category.STRESS)
    val points = week.measure(WeeklyMetric.STEPS).points
    Column(modifier.clip(DaytessSpace.metric).background(categoryGradient(Category.STRESS)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(R.drawable.band_bar_chart), null, Modifier.size(16.dp), tint = colors.text)
        Text(l(R.string.daytess_step_goal), style = MaterialTheme.typography.labelSmall, color = colors.text)
        Text(if (points.none { it.value != null }) "—" else l(R.string.daytess_text_1_of_2, week.goalDays, points.count { it.value != null }),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, letterSpacing = (-.8).sp), color = colors.text)
        Text(l(R.string.daytess_days), style = MaterialTheme.typography.labelSmall, color = colors.text)
    }
}
