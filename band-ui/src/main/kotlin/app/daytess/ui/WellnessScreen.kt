package app.daytess.ui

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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.daytess.analytics.*
import app.daytess.api.*
import java.time.LocalDate
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SLEEP_SOURCE = "https://www.cdc.gov/sleep/about/index.html"
private const val MOVEMENT_SOURCE = "https://www.who.int/news-room/fact-sheets/detail/physical-activity"
private const val STRESS_SOURCE = "https://www.nhs.uk/mental-health/self-help/guides-tools-and-activities/breathing-exercises-for-stress/"
private const val PULSE_SOURCE = "https://www.heart.org/en/health-topics/high-blood-pressure/the-facts-about-high-blood-pressure/all-about-heart-rate-pulse"

private fun WellnessMetric.metric() = when (this) {
    WellnessMetric.SLEEP, WellnessMetric.BEDTIME -> Metric.SLEEP
    WellnessMetric.STEPS -> Metric.STEPS
    WellnessMetric.NIGHT_PULSE -> Metric.PULSE
    WellnessMetric.STRESS -> Metric.STRESS
}
private fun WellnessMetric.label() = when (this) {
    WellnessMetric.SLEEP -> l(R.string.daytess_sleep); WellnessMetric.BEDTIME -> l(R.string.daytess_sleep_timing)
    WellnessMetric.STEPS -> l(R.string.daytess_movement); WellnessMetric.NIGHT_PULSE -> l(R.string.daytess_night_heart_rate); WellnessMetric.STRESS -> l(R.string.daytess_stress)
}
private fun WellnessKind.heading() = when (this) {
    WellnessKind.SHORT_SLEEP -> l(R.string.daytess_try_an_earlier_bedtime)
    WellnessKind.IRREGULAR_SLEEP -> l(R.string.daytess_keep_a_regular_bedtime)
    WellnessKind.LESS_MOVEMENT -> l(R.string.daytess_try_short_walks)
    WellnessKind.RECOVERY -> l(R.string.daytess_make_time_to_rest)
    WellnessKind.NIGHT_PULSE -> l(R.string.daytess_pay_attention_to_how_you_feel)
    WellnessKind.STRESS -> l(R.string.daytess_take_a_break)
    WellnessKind.STEADY_SLEEP -> l(R.string.daytess_sleep_is_staying_steady)
    WellnessKind.STEADY_MOVEMENT -> l(R.string.daytess_activity_at_your_usual_level)
}
private fun WellnessKind.action() = when (this) {
    WellnessKind.SHORT_SLEEP -> l(R.string.daytess_try_finishing_your_evening_tasks_a_little_earlier_to_leave_more_t)
    WellnessKind.IRREGULAR_SLEEP -> l(R.string.daytess_try_waking_up_at_about_the_same_time_including_on_weekends)
    WellnessKind.LESS_MOVEMENT -> l(R.string.daytess_start_with_a_short_walk_at_a_convenient_time_build_up_gradually_d)
    WellnessKind.RECOVERY -> l(R.string.daytess_if_you_feel_tired_take_an_easier_day_and_leave_the_evening_free_t)
    WellnessKind.NIGHT_PULSE -> l(R.string.daytess_check_that_your_band_fits_comfortably_if_the_change_persists_or_y)
    WellnessKind.STRESS -> l(R.string.daytess_if_you_feel_tense_set_things_aside_for_a_few_minutes_and_breathe)
    WellnessKind.STEADY_SLEEP -> l(R.string.daytess_sleep_duration_has_barely_changed_try_to_keep_regular_bedtimes_an)
    WellnessKind.STEADY_MOVEMENT -> l(R.string.daytess_activity_is_around_your_usual_level_keep_enjoying_your_walks)
}
private fun WellnessKind.source(): Pair<String, String> = when (this) {
    WellnessKind.LESS_MOVEMENT, WellnessKind.STEADY_MOVEMENT -> l(R.string.daytess_who_movement) to MOVEMENT_SOURCE
    WellnessKind.STRESS -> l(R.string.daytess_nhs_calm_breathing) to STRESS_SOURCE
    WellnessKind.NIGHT_PULSE, WellnessKind.RECOVERY -> l(R.string.daytess_aha_heart_rate) to PULSE_SOURCE
    else -> l(R.string.daytess_cdc_sleep_habits) to SLEEP_SOURCE
}

@Composable
internal fun WellnessEntry(open: () -> Unit, modifier: Modifier = Modifier) {
    Surface(onClick = open, modifier = modifier, shape = DaytessSpace.metric, color = Color.Transparent) {
        Column(Modifier.fillMaxWidth().background(insightGradient()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                WellnessBloom(Modifier.size(30.dp), 1f)
                Spacer(Modifier.weight(1f))
                Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.size(15.dp))
            }
            Text(l(R.string.daytess_recommendations), style = MaterialTheme.typography.titleSmall)
            Text(l(R.string.daytess_wellness_summary), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun WellnessScreen(state: BandScreenState, load: suspend (LocalDate) -> List<BandDay>, cache: HistoryWindowCache,
                            back: () -> Unit, openMetric: (Metric, LocalDate) -> Unit,
                            goals: () -> Unit, device: () -> Unit, setSetting: (BandSetting, Boolean) -> Unit,
                            tripId: String? = null) {
    BackHandler(onBack = back)
    var retry by remember { mutableIntStateOf(0) }
    var breathing by rememberSaveable { mutableStateOf(false) }
    val context = analysisContext(state, 77, load, cache, retry)
    val today = LocalDate.now()
    var report by remember(state.through, state.status.source, state.status.lastTransferMillis, tripId, retry) { mutableStateOf<WellnessReport?>(null) }
    LaunchedEffect(context.days, context.loading, context.failed, tripId) {
        if (!context.loading && !context.failed) report = withContext(Dispatchers.Default) { wellnessReport(context.days, state.through, today, tripId) }
    }
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val entrance by animateFloatAsState(if (appeared) 1f else 0f, tween(900, easing = FastOutSlowInEasing), label = "Wellness bloom")
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(painterResource(R.drawable.band_chevron_left), l(R.string.daytess_back_to_statistics), Modifier.size(22.dp)) }
                Text(l(R.string.daytess_recommendations), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                var about by remember { mutableStateOf(false) }
                IconButton(onClick = { about = true }) { WellnessInfoGlyph() }
                if (about) HomeSheet(l(R.string.daytess_how_tips_are_created), { about = false }) {
                    Text(l(R.string.daytess_what_changed_this_week), style = MaterialTheme.typography.titleLarge)
                    Text(l(R.string.daytess_we_compare_the_week_with_the_preceding_month_tips_need_at_least_4),
                        style = MaterialTheme.typography.bodyMedium)
                    Text(l(R.string.daytess_we_use_complete_records_travel_days_are_compared_separately), style = MaterialTheme.typography.bodyMedium)
                    Text(l(R.string.daytess_your_band_helps_you_notice_changes_but_cannot_assess_your_health),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(l(R.string.daytess_sleep_movement_nand_rest), style = MaterialTheme.typography.headlineLarge.copy(
                            fontFamily = dayGreetingFont, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-1).sp))
                        Text(l(R.string.daytess_weekly_observations), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    WellnessBloom(Modifier.size(120.dp), entrance)
                }
                if (tripId != null) Text(l(R.string.daytess_travelling), style = MaterialTheme.typography.labelMedium, color = categoryColors(Category.SLEEP).accent)
                when {
                    context.failed -> HistoryCard(categoryColors(Category.DEVICE)) {
                        Text(l(R.string.daytess_some_records_could_not_be_loaded), style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { retry++ }) { Text(l(R.string.daytess_retry)) }
                    }
                    context.loading || report == null -> {
                        Text(l(R.string.daytess_loading_this_week_s_data), style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color = categoryColors(Category.SLEEP).accent)
                    }
                    else -> report?.let { shown ->
                        AnimatedContent(shown, label = "Wellness cohort", transitionSpec = {
                            (fadeIn(tween(350, 80)) + slideInVertically(tween(450)) { it / 30 }).togetherWith(fadeOut(tween(120)))
                        }) { week ->
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text("${week.start.format(dateText)} — ${week.end.format(dateText)}", style = MaterialTheme.typography.labelLarge)
                                WellnessDataHints(week) { selected -> openMetric(selected, week.end) }
                                VitalityCard(context.days, week.end)
                                if (week.recommendations.isEmpty()) HistoryCard(categoryColors(Category.SLEEP)) {
                                    val needsData = week.series.none { it.ready }
                                    val needsHistory = needsData && week.series.any { it.observed.size >= 4 && it.referenceDays < 7 }
                                    Text(l(when {
                                        needsHistory -> R.string.daytess_wellness_more_history
                                        needsData -> R.string.daytess_not_enough_records_yet
                                        else -> R.string.daytess_no_new_tips
                                    }), style = MaterialTheme.typography.titleLarge)
                                    Text(l(when {
                                        needsHistory -> R.string.daytess_wellness_history_hint
                                        needsData -> R.string.daytess_recommendations_need_more_records_wear_your_band_during_the_day_a
                                        else -> R.string.daytess_no_new_recommendations_this_week
                                    }), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                week.recommendations.forEach { recommendation -> key(week.start, week.travelId, recommendation.kind) {
                                    WellnessAdvice(recommendation, breathe = { breathing = true }) { metric -> openMetric(metric, week.end) }
                                } }
                            }
                        }
                        Text(l(R.string.daytess_based_on_band_records_pay_attention_to_how_you_feel), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                WellnessTools(state, goals, device, setSetting) { breathing = true }
            }
        }
    }
    if (breathing) BreathingPractice { breathing = false }
}

/** Report only gaps that prevent analysis. A complete report needs no coverage decoration. */
@Composable
private fun WellnessDataHints(report: WellnessReport, openMetric: (Metric) -> Unit) {
    // The existing empty state explains a wholly unready report, without a second message block.
    if (report.series.none { it.ready }) return
    val sleepReady = report.series.any { it.metric == WellnessMetric.SLEEP && it.ready }
    val missing = report.series.filter { !it.ready && (it.metric != WellnessMetric.BEDTIME || sleepReady) }
    if (missing.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    Surface(shape = DaytessSpace.softControl, color = scheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            missing.forEach { series ->
                val message = if (series.observed.size >= 4 && series.referenceDays < 7)
                    l(R.string.daytess_wellness_comparison_history, series.metric.label())
                else l(when (series.metric) {
                    WellnessMetric.SLEEP -> R.string.daytess_wellness_sleep_gap
                    WellnessMetric.STEPS -> R.string.daytess_wellness_movement_gap
                    WellnessMetric.NIGHT_PULSE -> R.string.daytess_wellness_pulse_gap
                    WellnessMetric.STRESS -> R.string.daytess_wellness_stress_gap
                    WellnessMetric.BEDTIME -> R.string.daytess_wellness_bedtime_gap
                })
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button,
                    onClickLabel = l(R.string.daytess_open_1, series.metric.label())) { openMetric(series.metric.metric()) }
                    .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(painterResource(historyIcon(series.metric.metric())), null, Modifier.size(18.dp),
                        tint = categoryColors(series.metric.metric().category()).accent)
                    Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.size(15.dp), tint = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun WellnessAdvice(advice: WellnessRecommendation, breathe: () -> Unit, openMetric: (Metric) -> Unit) {
    val primary = advice.series.first()
    val colors = categoryColors(primary.metric.metric().category())
    var expanded by rememberSaveable { mutableStateOf(false) }
    val (sourceTitle, sourceUrl) = advice.kind.source()
    val uri = LocalUriHandler.current
    Surface(shape = DaytessSpace.summary, color = Color.Transparent) {
        Column(Modifier.fillMaxWidth().background(categoryGradient(primary.metric.metric().category()))
            .animateContentSize(tween(360, easing = FastOutSlowInEasing))) {
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (expanded) l(R.string.daytess_hide_observation) else l(R.string.daytess_why_this_tip)) { expanded = !expanded }
                .padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(historyIcon(primary.metric.metric())), null, Modifier.size(18.dp), tint = colors.text)
                    Text(when (advice.kind) {
                        WellnessKind.STEADY_SLEEP, WellnessKind.STEADY_MOVEMENT -> l(R.string.daytess_as_usual)
                        WellnessKind.RECOVERY -> if (advice.series.any { it.metric == WellnessMetric.SLEEP }) l(R.string.daytess_sleep_and_heart_rate) else l(R.string.daytess_heart_rate_and_activity)
                        else -> primary.metric.label()
                    }, Modifier.weight(1f).padding(start = 7.dp), style = MaterialTheme.typography.labelSmall, color = colors.text)
                    val rotation by animateFloatAsState(if (expanded) 90f else -90f, tween(250), label = "Advice disclosure")
                    Icon(painterResource(R.drawable.band_chevron_left), if (expanded) l(R.string.daytess_hide) else l(R.string.daytess_why_this_tip),
                        Modifier.size(17.dp).graphicsLayer { rotationZ = rotation }, tint = colors.text)
                }
                Text(advice.kind.heading(), style = MaterialTheme.typography.titleLarge.copy(fontSize = 23.sp, lineHeight = 28.sp, letterSpacing = (-.5).sp), color = colors.text)
                if (advice.kind !in listOf(WellnessKind.STEADY_SLEEP, WellnessKind.STEADY_MOVEMENT))
                    Text(advice.kind.action(), style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(wellnessEvidence(primary, advice.kind), style = MaterialTheme.typography.labelMedium, color = colors.text,
                        modifier = Modifier.weight(1f))
                    if (!expanded) Text(l(R.string.daytess_why), style = MaterialTheme.typography.labelSmall, color = colors.text)
                }
            }
            if (advice.kind == WellnessKind.STRESS) TextButton(onClick = breathe, modifier = Modifier.padding(start = 10.dp, end = 10.dp)) {
                Icon(painterResource(R.drawable.band_stress), null, Modifier.size(17.dp), tint = colors.text)
                Text(l(R.string.daytess_take_a_breath), Modifier.padding(start = 7.dp), color = colors.text)
            }
            AnimatedVisibility(expanded, enter = expandVertically(tween(320)) + fadeIn(tween(250)), exit = shrinkVertically(tween(240)) + fadeOut(tween(180))) {
                Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    advice.series.forEach { series ->
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            if (advice.series.size > 1) Text(series.metric.label(), style = MaterialTheme.typography.labelMedium, color = colors.text)
                            WellnessChart(series)
                        }
                    }
                    val explanation = when (advice.kind) {
                        WellnessKind.IRREGULAR_SLEEP -> l(R.string.daytess_bedtime_shifted_by_an_hour_or_more_several_times_this_week)
                        WellnessKind.RECOVERY -> l(R.string.daytess_night_heart_rate_has_been_above_usual_for_several_nights) + when {
                            advice.series.any { it.metric == WellnessMetric.SLEEP } && advice.series.any { it.metric == WellnessMetric.STEPS } -> l(R.string.daytess_less_sleep_and_more_steps)
                            advice.series.any { it.metric == WellnessMetric.SLEEP } -> l(R.string.daytess_sleep_has_also_been_shorter)
                            else -> l(R.string.daytess_step_counts_are_also_noticeably_higher)
                        }
                        WellnessKind.NIGHT_PULSE -> l(R.string.daytess_the_increase_appears_over_several_nights_your_band_cannot_identif)
                        WellnessKind.STRESS -> l(R.string.daytess_we_compare_daytime_readings_from_9_am_to_9_pm_the_band_s_estimate)
                        else -> null
                    }
                    if (explanation != null) Text(explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { openMetric(primary.metric.metric()) }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                            Text(l(R.string.daytess_open_1, when (primary.metric) { WellnessMetric.SLEEP, WellnessMetric.BEDTIME -> l(R.string.daytess_sleep_0570); WellnessMetric.STEPS -> l(R.string.daytess_movement_0569); WellnessMetric.NIGHT_PULSE -> l(R.string.daytess_heart_rate_0720); WellnessMetric.STRESS -> l(R.string.daytess_stress_0721) }), color = colors.text)
                            Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.padding(start = 6.dp).size(15.dp), tint = colors.text)
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { uri.openUri(sourceUrl) }) { WellnessInfoGlyph(l(R.string.daytess_text_1_open_source, sourceTitle)) }
                    }
                }
            }
        }
    }
}

private fun wellnessEvidence(series: WellnessSeries, kind: WellnessKind): String {
    val diff = series.difference ?: return l(R.string.daytess_text_1_days_recorded, series.observed.size)
    val amount = abs(diff).roundToLong()
    return when {
        kind == WellnessKind.IRREGULAR_SLEEP -> l(R.string.daytess_sleep_timing_varies_noticeably)
        kind in listOf(WellnessKind.STEADY_SLEEP, WellnessKind.STEADY_MOVEMENT) -> l(R.string.daytess_about_the_same_as_usual)
        series.metric == WellnessMetric.SLEEP -> l(R.string.daytess_text_1_2_min_of_sleep_on_average, if (diff < 0) "−" else "+", amount)
        series.metric == WellnessMetric.STEPS -> l(R.string.daytess_text_1_less_movement, (abs(diff) / (series.typical ?: 1.0).coerceAtLeast(1.0) * 100).roundToLong())
        series.metric == WellnessMetric.NIGHT_PULSE -> l(R.string.daytess_text_1_bpm_at_night, amount)
        else -> l(R.string.daytess_readings_above_usual)
    }
}

@Composable
private fun WellnessChart(series: WellnessSeries) {
    val colors = categoryColors(series.metric.metric().category())
    val typical = series.typical
    val average = series.observed.takeIf { it.isNotEmpty() }?.average()
    fun format(value: Double): String = when (series.metric) {
        WellnessMetric.SLEEP -> duration(value.roundToLong())
        WellnessMetric.BEDTIME -> { val minutes = (value.roundToInt() + 720) % 1440; "%02d:%02d".format(minutes / 60, minutes % 60) }
        WellnessMetric.STEPS -> number(value.roundToLong())
        else -> value.roundToLong().toString()
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(l(R.string.daytess_average_1_0729, average?.let(::format) ?: "—"), style = MaterialTheme.typography.labelMedium, color = colors.text)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Canvas(Modifier.size(16.dp, 8.dp)) {
                drawLine(colors.text.copy(alpha = .6f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2),
                    strokeWidth = 1.3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))
            }
            Text(l(R.string.daytess_usually_1, typical?.let(::format) ?: "—"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    var drawn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { drawn = true }
    val reveal by animateFloatAsState(if (drawn) 1f else 0f, tween(650, easing = FastOutSlowInEasing), label = "Evidence chart")
    val all = series.points.flatMap { listOfNotNull(it.value, it.usual) }
    Canvas(Modifier.fillMaxWidth().height(78.dp).semantics {
        contentDescription = series.metric.label() + ". " + series.points.joinToString { "${it.date.format(dateText)}: ${it.value?.let(::format) ?: l(R.string.daytess_no_record)}" }
    }) {
        if (all.isEmpty()) return@Canvas
        // Quantities start at zero: a small sleep/pulse change must not look like a dramatic collapse.
        val min = if (series.metric != WellnessMetric.BEDTIME) 0.0 else all.min() - 30.0
        val max = all.max() + max(5.0, (all.max() - min) * .15)
        val width = size.width / 7
        val bottom = size.height - 4.dp.toPx()
        fun y(value: Double) = bottom - ((value - min) / (max - min).coerceAtLeast(1.0)).toFloat() * (bottom - 4.dp.toPx())
        val usual = Path()
        series.points.forEachIndexed { index, point ->
            val x = (index + .5f) * width
            point.usual?.let { if (index == 0) usual.moveTo(x, y(it)) else usual.lineTo(x, y(it)) }
            val value = point.value
            if (value == null) drawCircle(colors.medium.copy(alpha = .35f), 2.dp.toPx(), Offset(x, bottom))
            else {
                val h = maxOf(4.dp.toPx(), (bottom - y(value)) * reveal)
                drawRoundRect(Brush.verticalGradient(listOf(colors.accent.copy(alpha = .9f), colors.medium.copy(alpha = .65f))),
                    Offset(x - width * .28f, bottom - h), Size(width * .56f, h), CornerRadius(7.dp.toPx()))
            }
        }
        drawPath(usual, colors.text.copy(alpha = .6f), style = Stroke(1.3f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))))
    }
    Row(Modifier.fillMaxWidth()) {
        series.points.forEach { Text(it.date.dayOfMonth.toString(), Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Four soft petals: sleep, movement, pulse and calm, rather than a fabricated health score. */
@Composable
private fun WellnessBloom(modifier: Modifier, progress: Float) {
    val palettes = listOf(Category.SLEEP, Category.ACTIVITY, Category.PULSE, Category.STRESS).map { categoryColors(it) }
    Canvas(modifier) {
        val radius = size.minDimension * .23f
        drawCircle(Brush.radialGradient(listOf(palettes.first().medium.copy(alpha = .25f), Color.Transparent)), size.minDimension * .5f)
        palettes.forEachIndexed { i, colors ->
            val angle = (i * 90 - 135 + (1 - progress) * 75) * PI / 180
            val point = center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * radius * .94f * progress
            drawCircle(Brush.radialGradient(listOf(lerp(colors.surface, Color.White, .2f), colors.medium.copy(alpha = .85f)),
                point - Offset(radius * .3f, radius * .4f), radius * 2), radius * (.6f + .4f * progress), point)
        }
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .8f), palettes[0].surface), center - Offset(radius * .2f, radius * .3f), radius), radius * .46f)
        val spark = center + Offset(radius * 1.7f, -radius * 1.6f)
        drawLine(palettes[0].accent, spark - Offset(radius * .16f, 0f), spark + Offset(radius * .16f, 0f), 1.4f.dp.toPx(), StrokeCap.Round)
        drawLine(palettes[0].accent, spark - Offset(0f, radius * .16f), spark + Offset(0f, radius * .16f), 1.4f.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
internal fun WellnessInfoGlyph(description: String = l(R.string.daytess_how_tips_are_created)) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(19.dp).semantics { contentDescription = description }) {
        drawCircle(color, size.minDimension * .42f, style = Stroke(1.3f.dp.toPx()))
        drawCircle(color, 1.dp.toPx(), Offset(center.x, size.height * .3f))
        drawLine(color, Offset(center.x, size.height * .48f), Offset(center.x, size.height * .7f), 1.4f.dp.toPx(), StrokeCap.Round)
    }
}
