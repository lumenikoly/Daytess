package app.daytess.ui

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.*

@Composable
internal fun TravelScreen(trip: Journey, now: Instant, loading: Boolean, error: String?,
                          stepLengthCm: Int, saveWalk: (LocalDate, ManualWalk?) -> Unit,
                          back: () -> Unit, finish: (Offset) -> Boolean, finishCovered: Boolean,
                          recap: () -> Unit, retry: () -> Unit, openDay: (LocalDate, Metric) -> Unit) {
    val analysis = remember(trip, now.atZone(ZoneId.systemDefault()).toLocalDate()) { analyzeTravel(trip) }
    val colors = categoryColors(Category.SLEEP)
    val days = (ChronoUnit.DAYS.between(trip.startDate, trip.endDate) + 1).coerceAtLeast(1)
    var walkDate by rememberSaveable(trip.id) { mutableStateOf<Long?>(null) }
    var confirmFinish by rememberSaveable(trip.id) { mutableStateOf(false) }
    LaunchedEffect(finishCovered) { if (finishCovered) confirmFinish = false }
    var diaryExpanded by rememberSaveable(trip.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionIcon(R.drawable.band_chevron_left, l(R.string.daytess_home), back)
            Column(Modifier.weight(1f)) {
                Text(l(R.string.daytess_day_1, days),
                    style = MaterialTheme.typography.labelMedium, color = colors.accent)
                Text(trip.name, style = MaterialTheme.typography.titleLarge, maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            IconButton(onClick = { confirmFinish = true }, modifier = Modifier.size(44.dp)
                .background(colors.surface, CircleShape).semantics { contentDescription = l(R.string.daytess_end_trip) }) {
                Canvas(Modifier.size(21.dp)) {
                    val w = size.width; val h = size.height
                    drawLine(colors.accent, Offset(w * .2f, h * .15f), Offset(w * .2f, h * .9f), 1.8.dp.toPx(), StrokeCap.Round)
                    val flag = Path().apply { moveTo(w * .2f, h * .2f)
                        cubicTo(w * .45f, h * .06f, w * .6f, h * .38f, w * .87f, h * .2f)
                        lineTo(w * .87f, h * .6f); cubicTo(w * .6f, h * .78f, w * .45f, h * .46f, w * .2f, h * .6f); close() }
                    drawPath(flag, colors.accent.copy(alpha = .16f))
                    drawPath(flag, colors.accent, style = Stroke(1.7.dp.toPx(), join = StrokeJoin.Round))
                }
            }
        }
        TravelHero(trip, analysis)
        val todayWalk = trip.days.find { it.date == trip.endDate }?.manual
        FilledTonalButton(onClick = { walkDate = trip.endDate.toEpochDay() },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            if (todayWalk == null) {
                Icon(painterResource(R.drawable.band_add), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(l(if (todayWalk == null) R.string.daytess_add_walk else R.string.daytess_edit_walk))
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape), color = colors.accent)
        if (error != null) Surface(shape = DaytessSpace.softControl, color = MaterialTheme.colorScheme.errorContainer) {
            Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(error, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = retry) { Text(l(R.string.daytess_retry)) }
            }
        }
        analysis.coverage?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        val hasObservation = analysis.relative != null || analysis.sleepChange != null || analysis.pulseChange != null || analysis.streak >= 3
        if (hasObservation) Surface(shape = DaytessSpace.metric, color = colors.surface) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(l(R.string.daytess_daily_observation), style = MaterialTheme.typography.labelMedium, color = colors.accent)
                Text(analysis.observation,
                    style = MaterialTheme.typography.titleLarge, color = colors.text)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    analysis.relative?.let { SmallTravelFact(l(R.string.daytess_movement_0569), "${signed((it * 100).roundToLong())}%", Modifier.weight(1f)) }
                    analysis.sleepChange?.let { SmallTravelFact(l(R.string.daytess_sleep_0570), l(R.string.daytess_text_1_min, signed(it)), Modifier.weight(1f)) }
                    analysis.pulseChange?.let { SmallTravelFact(l(R.string.daytess_night_heart_rate_0571), "${signed(it.roundToLong())}", Modifier.weight(1f)) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TravelMetricCard(l(R.string.daytess_today_0120), R.drawable.band_activity_running, Category.ACTIVITY,
                trip.days.find { it.date == trip.endDate }?.steps?.let(::number),
                l(R.string.daytess_steps),
                trip.days.takeLast(7).map { it.steps?.toFloat() }, Modifier.weight(1f).fillMaxHeight()) {
                openDay(trip.endDate, Metric.STEPS)
            }
            TravelMetricCard(l(R.string.daytess_sleep), R.drawable.band_nights_stay, Category.SLEEP, analysis.sleep?.let { l(R.string.daytess_text_1_h_2_m, it / 60, it % 60) },
                l(R.string.daytess_average_1, nightCount(trip.days.count { it.sleep != null })),
                trip.days.takeLast(7).map { it.sleep?.toFloat() }, Modifier.weight(1f).fillMaxHeight()) { openDay(trip.endDate, Metric.SLEEP) }
        }
        if (analysis.last3 != null || analysis.last7 != null || analysis.streak >= 2) Surface(shape = DaytessSpace.metric,
            color = categoryColors(Category.ACTIVITY).surface.copy(alpha = .55f)) {
            Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                analysis.last3?.let { SmallTravelFact(l(R.string.daytess_text_3_days_steps), number(it), Modifier.weight(1f)) }
                analysis.last7?.let { SmallTravelFact(l(R.string.daytess_text_7_days_steps), number(it), Modifier.weight(1f)) }
                if (analysis.streak >= 2) SmallTravelFact(l(R.string.daytess_active_days_in_a_row), l(R.string.daytess_text_1_d_0576, analysis.streak), Modifier.weight(1f))
            }
        }
        TravelClocks(trip, now)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(l(R.string.daytess_travel_journal), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (trip.days.size > 7) TextButton(onClick = { diaryExpanded = !diaryExpanded }) { Text(if (diaryExpanded) l(R.string.daytess_collapse) else l(R.string.daytess_all_days)) }
        }
        val diary = trip.days.sortedByDescending { it.date }.let { if (diaryExpanded) it else it.take(7) }
        if (diary.isEmpty() && !loading) Text(l(R.string.daytess_records_will_appear_after_syncing_your_band), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        diary.forEach { day ->
            Surface(onClick = { openDay(day.date, Metric.STEPS) }, shape = DaytessSpace.softControl, color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("${ChronoUnit.DAYS.between(trip.startDate, day.date) + 1}", Modifier.width(24.dp), style = MaterialTheme.typography.headlineSmall, color = colors.accent)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(day.date.format(dateText) + if (analysis.active?.date == day.date && trip.days.count { it.steps != null } > 1) l(R.string.daytess_most_steps_0580) else "",
                            style = MaterialTheme.typography.labelMedium)
                        Text(listOfNotNull(day.steps?.let { l(R.string.daytess_text_1_steps, number(it)) }, day.km?.let { l(R.string.daytess_text_1_km, km(it)) },
                            day.sleep?.let { l(R.string.daytess_sleep_1, duration(it)) }).joinToString(" · ").ifBlank { l(R.string.daytess_no_records) },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        day.manual?.let { walk ->
                            TextButton(onClick = { walkDate = day.date.toEpochDay() }, contentPadding = PaddingValues(0.dp)) {
                                Text(l(R.string.daytess_manual_walk_entry, walkingSummary(walk.steps, walk.km)),
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Icon(painterResource(R.drawable.band_arrow_forward), l(R.string.daytess_open_day), Modifier.size(17.dp), colors.accent)
                }
            }
        }

        FilledTonalButton(onClick = recap, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text(l(R.string.daytess_travel_recap))
        }
    }
    walkDate?.let { stamp ->
        ManualWalkSheet(trip, LocalDate.ofEpochDay(stamp), stepLengthCm, dismiss = { walkDate = null }, save = saveWalk)
    }
    if (confirmFinish && !finishCovered) TravelFinishSheet(trip, error, dismiss = { confirmFinish = false }, confirm = finish)
}

private fun signed(value: Long) = if (value > 0) "+${value}" else value.toString().replace('-', '−')
private fun km(value: Double) = String.format(appLocale, "%.1f", value)
private fun nightCount(count: Int): String = "${count} " + when {
    appLocale.language != "ru" -> if (count == 1) l(R.string.daytess_night_0585) else l(R.string.daytess_nights)
    count % 100 in 11..14 -> l(R.string.daytess_nights)
    count % 10 == 1 -> l(R.string.daytess_night_0585)
    count % 10 in 2..4 -> l(R.string.daytess_nights_0586)
    else -> l(R.string.daytess_nights)
}

@Composable
private fun TravelHero(trip: Journey, analysis: TravelAnalysis) {
    var entered by remember(trip.id) { mutableStateOf(false) }
    LaunchedEffect(trip.id) { entered = true }
    val progress by animateFloatAsState(if (entered) 1f else 0f, tween(1100, easing = FastOutSlowInEasing), label = "Journey reveal")
    val colors = categoryColors(Category.SLEEP)
    Box(Modifier.fillMaxWidth().travelSharedBounds("travel-hero").clip(DaytessSpace.summary).background(insightGradient())) {
        TravelLandscape(Modifier.matchParentSize(), progress, colors)
        Column(Modifier.padding(22.dp).padding(bottom = 36.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(l(R.string.daytess_your_trip),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp), color = colors.text)
            Text(trip.startDate.format(dateText),
                style = MaterialTheme.typography.labelSmall, color = colors.text)
            Spacer(Modifier.height(4.dp))
            Text(analysis.steps?.let { number((it * progress).roundToLong()) } ?: "—",
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 42.sp, letterSpacing = (-1.6).sp), color = colors.text)
            Text(l(R.string.daytess_steps_on_this_trip), style = MaterialTheme.typography.bodySmall, color = colors.text)
            Text(analysis.km?.let { l(R.string.daytess_text_1_km, km(it * progress)) } ?: l(R.string.daytess_km_0588), style = MaterialTheme.typography.headlineSmall, color = colors.text)
            Text(l(R.string.daytess_distance_on_this_trip), style = MaterialTheme.typography.bodySmall, color = colors.text)
        }
    }
}

@Composable
internal fun TravelLandscape(modifier: Modifier, progress: Float, colors: MetricColors) {
    val green = categoryColors(Category.ACTIVITY)
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val sky = progress.travelPhase(0f, .4f)
        val horizon = progress.travelPhase(.04f, .68f)
        drawCircle(Color(0xFFF2D4AA).copy(alpha = .8f * sky), w * .083f * (.8f + .2f * sky), Offset(w * .82f, h * .21f))
        val far = Path().apply { moveTo(w * .5f, h); lineTo(w * .5f, h * .75f)
            cubicTo(w * .72f, h * .28f, w * .79f, h * .47f, w * 1.15f, h * .7f); lineTo(w, h); close() }
        withTransform({ translate(0f, h * .12f * (1f - horizon)) }) { drawPath(far, colors.medium.copy(alpha = .35f * horizon)) }
        val near = Path().apply { moveTo(0f, h); cubicTo(w * .35f, h * .96f, w * .53f, h * .58f, w, h * .76f); lineTo(w, h); close() }
        withTransform({ translate(0f, h * .18f * (1f - horizon)) }) { drawPath(near, green.medium.copy(alpha = .7f * horizon)) }
        val front = Path().apply { moveTo(w * .25f, h); cubicTo(w * .65f, h * .82f, w * .83f, h * .89f, w, h * .84f); lineTo(w, h); close() }
        drawPath(front, green.surface.copy(alpha = .7f * horizon))
        val route = Path().apply { moveTo(w * .47f, h * 1.05f); cubicTo(w * .48f, h * .8f, w * .7f, h * .77f, w * .91f, h * .8f) }
        val path = PathMeasure().apply { setPath(route, false) }
        val routeProgress = progress.travelPhase(.26f, 1f)
        val reveal = Path(); path.getSegment(0f, path.length * routeProgress, reveal)
        drawPath(reveal, Color.White.copy(alpha = .9f), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 7.dp.toPx()))))
        val point = path.getPosition(path.length * routeProgress)
        drawCircle(colors.accent.copy(alpha = .15f), 12.dp.toPx(), point)
        drawCircle(Color.White, 6.dp.toPx(), point); drawCircle(colors.accent, 4.dp.toPx(), point)
    }
}

@Composable
private fun SmallTravelFact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TravelMetricCard(title: String, icon: Int, category: Category, value: String?, caption: String,
                             bars: List<Float?>, modifier: Modifier, open: () -> Unit) {
    val colors = categoryColors(category)
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val reveal by animateFloatAsState(if (entered) 1f else 0f, tween(700, delayMillis = 180), label = "Travel columns")
    Surface(onClick = open, modifier = modifier, shape = DaytessSpace.metric, color = colors.surface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(icon), null, Modifier.size(20.dp), colors.accent)
            Text(title, style = MaterialTheme.typography.labelMedium, color = colors.text)
            Text(value ?: "—", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 25.sp), color = colors.text)
            Canvas(Modifier.fillMaxWidth().height(40.dp)) {
                val count = bars.size.coerceAtLeast(4); val max = bars.filterNotNull().maxOrNull()?.coerceAtLeast(1f) ?: 1f
                val gap = 6.dp.toPx(); val width = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
                bars.forEachIndexed { index, bar ->
                    val h = (bar?.div(max) ?: 0f) * size.height * reveal
                    if (bar != null) drawRoundRect(if (index == bars.lastIndex) colors.accent else colors.medium,
                        Offset(index * (width + gap), size.height - maxOf(h, 2.dp.toPx())), Size(width, maxOf(h, 2.dp.toPx())), CornerRadius(4.dp.toPx()))
                }
            }
            Text(caption, style = MaterialTheme.typography.labelSmall, color = colors.text)
        }
    }
}

@Composable
internal fun TravelClocks(trip: Journey, now: Instant) {
    val colors = categoryColors(Category.OXYGEN)
    val here = now.atZone(ZoneId.systemDefault()); val home = now.atZone(ZoneId.of(trip.homeZone))
    val delta = (here.offset.totalSeconds - home.offset.totalSeconds) / 60L
    if (delta == 0L) {
        Surface(shape = DaytessSpace.metric, color = colors.surface) {
            Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(l(R.string.daytess_local_time), style = MaterialTheme.typography.titleSmall, color = colors.text)
                }
                Text(here.format(DateTimeFormatter.ofPattern("HH:mm")), style = MaterialTheme.typography.headlineSmall, color = colors.text)
            }
        }
        return
    }
    Surface(shape = DaytessSpace.metric, color = colors.surface) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(l(R.string.daytess_local_time), style = MaterialTheme.typography.titleSmall, color = colors.text)
            Row(Modifier.fillMaxWidth()) {
                SmallTravelFact(l(R.string.daytess_here), here.format(DateTimeFormatter.ofPattern("HH:mm")), Modifier.weight(1f))
                SmallTravelFact(l(R.string.daytess_home_0592), home.format(DateTimeFormatter.ofPattern("HH:mm")), Modifier.weight(1f))
            }
            Text(l(R.string.daytess_time_difference_from_home_1_2, if (delta > 0) "+" else "−", duration(abs(delta))),
                style = MaterialTheme.typography.labelSmall, color = colors.text)
        }
    }
}

@Composable
internal fun TravelGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val p = Path().apply { moveTo(size.width * .15f, size.height * .8f); quadraticTo(size.width * .1f, 0f, size.width * .6f, size.height * .42f)
            quadraticTo(size.width * 1.1f, size.height * .85f, size.width * .8f, size.height * .1f) }
        drawPath(p, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))))
        drawCircle(color, 3.dp.toPx(), Offset(size.width * .8f, size.height * .1f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TravelArchive(trips: List<Journey>, dismiss: () -> Unit, open: (String) -> Unit) {
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    ModalBottomSheet(onDismissRequest = dismiss, shape = DaytessSpace.sheet,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }, contentColor = MaterialTheme.colorScheme.onSurface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 24.dp + navigationBottom), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(l(R.string.daytess_my_trips), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                ActionIcon(R.drawable.band_close, l(R.string.daytess_close), dismiss)
            }
            trips.sortedByDescending { it.started }.forEach { trip ->
                Surface(onClick = { open(trip.id) }, shape = DaytessSpace.metric, color = categoryColors(Category.SLEEP).surface) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(trip.name, style = MaterialTheme.typography.titleMedium)
                            Text("${trip.startDate.format(dateText)} — ${trip.endDate.format(dateText)}", style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(painterResource(R.drawable.band_arrow_forward), l(R.string.daytess_open_recap), Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
