package app.openband.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openband.api.*
import java.time.*
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.*
import kotlin.math.*

/** A finite entrance and departure, rather than a looping decoration. */
@Composable
internal fun TravelLaunch(store: TravelStore, source: String, load: suspend (LocalDate) -> List<BandDay>,
                          dismiss: () -> Unit, started: () -> Unit) {
    val previous = remember(source) { store.journeys.lastOrNull { it.source == source && (it.ended == null || it.endDate == LocalDate.now()) } }
    var name by rememberSaveable { mutableStateOf(previous?.name.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val entrance = remember { Animatable(0f) }
    val departure = remember { Animatable(0f) }
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val colors = categoryColors(Category.SLEEP)
    val scheme = MaterialTheme.colorScheme
    LaunchedEffect(Unit) { entrance.animateTo(1f, tween(1500, easing = LinearEasing)) }
    BackHandler { if (!busy) dismiss() }
    fun begin() {
        if (busy) return
        focus.clearFocus(); busy = true; error = null
        scope.launch {
            try {
                check(source.isNotBlank())
                supervisorScope {
                val prepared = async {
                    val active = store.journeys.lastOrNull { it.source == source && it.ended == null }
                    if (active != null) { store.rename(active.id, name); return@async active }
                    val finished = store.journeys.lastOrNull { it.source == source && it.ended != null && it.endDate == LocalDate.now() }
                    if (finished != null) { store.resume(finished.id, name); return@async finished }
                    val today = LocalDate.now()
                    val records = mutableMapOf<LocalDate, BandDay>()
                    for (offset in 1..90 step 7) load(today.minusDays(offset.toLong())).forEach { records[it.date] = it }
                    val baseline = withContext(Dispatchers.Default) {
                        travelBaseline(records.values.filter { it.travelId == null && it.date < today && it.date >= today.minusDays(90) })
                    }
                    store.start(source, name, 0, baseline, null)
                }
                departure.animateTo(1f, tween(1250, easing = LinearEasing))
                prepared.await()
                }
                started()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                error = if (source.isBlank()) l(R.string.daytess_connect_your_band_first) else l(R.string.daytess_could_not_start_the_trip_try_again)
                departure.animateTo(0f, tween(350)); busy = false
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(scheme.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val illustrationHeight = (maxHeight * .42f).coerceIn(200.dp, 350.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                ActionIcon(R.drawable.band_close, l(R.string.daytess_back_to_band), dismiss, enabled = !busy)
            }
            Column(Modifier.graphicsLayer {
                val p = entrance.value.travelPhase(.06f, .4f)
                alpha = p * (1f - departure.value.travelPhase(.1f, .8f))
                translationY = (1f - p) * 28.dp.toPx() - departure.value * 24.dp.toPx()
            }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (previous == null) l(R.string.daytess_ready_for_na_trip) else l(R.string.daytess_continue_nthe_trip), style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-1.3).sp, fontWeight = FontWeight.Bold))
            }
            Box(Modifier.fillMaxWidth().height(illustrationHeight).graphicsLayer {
                scaleX = 1f + departure.value * .25f; scaleY = scaleX
                translationY = -departure.value * 60.dp.toPx()
            }) { TravelDepartureArt(Modifier.fillMaxSize(), entrance.value, departure.value) }
            Column(Modifier.fillMaxWidth().travelReveal({ entrance.value }, .38f, .76f).graphicsLayer {
                alpha = 1f - departure.value.travelPhase(0f, .5f)
            }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(l(R.string.daytess_trip_name), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp), color = colors.accent)
                BasicTextField(name, { name = it.take(40) }, enabled = !busy, singleLine = true,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = l(R.string.daytess_trip_name_0521) },
                    textStyle = MaterialTheme.typography.titleLarge.copy(color = scheme.onSurface), cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    decorationBox = { input ->
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                if (name.isEmpty()) Text(l(R.string.daytess_my_trip), style = MaterialTheme.typography.titleLarge, color = scheme.onSurfaceVariant.copy(alpha = .65f))
                                input()
                            }
                            HorizontalDivider(color = colors.medium.copy(alpha = .6f))
                        }
                    })
            }
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.error) }
            Spacer(Modifier.height(6.dp))
            Button(onClick = ::begin, enabled = !busy, modifier = Modifier.fillMaxWidth().height(56.dp)
                .travelReveal({ entrance.value }, .52f, .9f), shape = CircleShape,
                colors = ButtonDefaults.buttonColors(disabledContainerColor = colors.accent, disabledContentColor = scheme.onPrimary)) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = scheme.onPrimary, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(l(R.string.daytess_setting_off))
                } else {
                    Text(l(R.string.daytess_let_s_go), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(12.dp))
                    Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
internal fun TravelDepartureArt(modifier: Modifier, entrance: Float, departure: Float) {
    val colors = categoryColors(Category.SLEEP)
    val green = categoryColors(Category.ACTIVITY)
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val objectReveal = entrance.travelPhase(.1f, .78f)
        val routeReveal = entrance.travelPhase(0f, .9f)
        val flight = departure.travelPhase(.16f, 1f)
        val center = Offset(w * .5f, h * .53f)
        drawCircle(Brush.radialGradient(listOf(colors.medium.copy(alpha = .35f), Color.Transparent), center, w * .56f), w * .56f, center)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE4BF), Color(0xFFF2CDB1))), w * .1f * entrance, Offset(w * .82f, h * .2f))
        val route = Path().apply { moveTo(w * .04f, h * .79f)
            cubicTo(w * .02f, h * .28f, w * .62f, h * .2f, w * .83f, h * .47f)
            cubicTo(w * 1.03f, h * .7f, w * .62f, h * .99f, w * .5f, h * .85f) }
        val measure = PathMeasure().apply { setPath(route, false) }
        val path = Path(); measure.getSegment(0f, measure.length * routeReveal, path)
        drawPath(path, colors.accent.copy(alpha = .38f), style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 7.dp.toPx()))))
        drawOval(Brush.radialGradient(listOf(colors.accent.copy(alpha = .16f * (1f - departure)), Color.Transparent),
            Offset(w * .5f, h * .9f), w * .32f), Offset(w * .16f, h * .82f), Size(w * .68f, h * .15f))
        withTransform({
            translate(w * (.5f + .06f * (1f - objectReveal)), h * (.52f + (1f - objectReveal) * .3f - flight * .12f))
            rotate(-26f + objectReveal * 20f - flight * 12f)
            scale(.55f + objectReveal * .45f + .025f * sin(objectReveal * PI).toFloat())
        }) {
            val bw = w * .46f; val bh = h * .52f
            drawRoundRect(colors.accent.copy(alpha = .3f), Offset(-bw * .56f, -bh * .5f), Size(bw * 1.07f, bh), CornerRadius(28.dp.toPx()))
            drawRoundRect(Brush.linearGradient(listOf(Color(0xFFE7E0FC), colors.medium, colors.accent.copy(alpha = .7f)),
                Offset(-bw / 2, -bh / 2), Offset(bw / 2, bh / 2)), Offset(-bw / 2, -bh / 2), Size(bw, bh), CornerRadius(25.dp.toPx()))
            drawRoundRect(Color.White.copy(alpha = .4f), Offset(-bw * .44f, -bh * .44f), Size(bw * .88f, bh * .88f), CornerRadius(21.dp.toPx()), style = Stroke(1.dp.toPx()))
            drawRoundRect(colors.accent, Offset(-bw * .19f, -bh * .64f), Size(bw * .38f, bh * .16f), CornerRadius(8.dp.toPx()), style = Stroke(4.dp.toPx()))
            listOf(-.24f, .05f, .33f).forEach { x ->
                drawLine(colors.accent.copy(alpha = .16f), Offset(bw * x, -bh * .3f), Offset(bw * x, bh * .32f), 5.dp.toPx(), StrokeCap.Round)
                drawLine(Color.White.copy(alpha = .3f), Offset(bw * x - 1.dp.toPx(), -bh * .3f), Offset(bw * x - 1.dp.toPx(), bh * .32f), 1.2.dp.toPx(), StrokeCap.Round)
            }
            listOf(-.31f, .31f).forEach { x -> drawRoundRect(colors.accent, Offset(bw * x - 4.dp.toPx(), bh * .46f),
                Size(8.dp.toPx(), 10.dp.toPx()), CornerRadius(3.dp.toPx())) }
            rotate(17f, Offset(bw * .27f, -bh * .2f)) {
                drawRoundRect(green.surface, Offset(bw * .08f, -bh * .34f), Size(bw * .46f, bh * .31f), CornerRadius(7.dp.toPx()))
                drawCircle(green.medium, bw * .09f, Offset(bw * .31f, -bh * .2f))
                drawLine(green.accent, Offset(bw * .27f, -bh * .2f), Offset(bw * .35f, -bh * .2f), 1.5.dp.toPx(), StrokeCap.Round)
            }
        }
        val flightPath = Path().apply { moveTo(w * .75f, h * .27f)
            cubicTo(w * .93f, h * .22f, w, -h * .2f, w * 1.55f, -h * .24f) }
        val flightMeasure = PathMeasure().apply { setPath(flightPath, false) }
        val distance = flightMeasure.length * flight
        val point = flightMeasure.getPosition(distance)
        val tangent = flightMeasure.getPosition(minOf(distance + 1f, flightMeasure.length)) -
            flightMeasure.getPosition(maxOf(0f, distance - 1f))
        val heading = atan2(tangent.y, tangent.x) * 180f / PI.toFloat()
        val pullback = departure.travelPhase(0f, .2f) * (1f - flight)
        val planePosition = point + Offset(-w * .035f * pullback, h * (.015f * pullback + (1f - objectReveal) * .18f))
        if (flight > 0) {
            val trail = Path(); flightMeasure.getSegment(0f, distance, trail)
            drawPath(trail, colors.accent.copy(alpha = .24f * (1f - flight)), style = Stroke(1.4.dp.toPx(), cap = StrokeCap.Round))
        }
        withTransform({ translate(planePosition.x, planePosition.y); rotate(heading - 8f * sin(flight * PI).toFloat()) }) {
            val s = 22.dp.toPx() * objectReveal
            val plane = Path().apply { moveTo(s, 0f); lineTo(-s, -s * .58f); lineTo(-s * .58f, 0f); lineTo(-s, s * .58f); close() }
            drawPath(plane, Color.White); drawPath(plane, colors.accent.copy(alpha = .4f), style = Stroke(1.dp.toPx(), join = StrokeJoin.Round))
            drawLine(colors.medium, Offset(-s * .58f, 0f), Offset(s * .75f, 0f), 1.dp.toPx())
        }
    }
}

@Composable
internal fun TravelDayPortrait(trip: Journey) {
    val colors = categoryColors(Category.SLEEP)
    val background = MaterialTheme.colorScheme.background
    var entered by remember(trip.id) { mutableStateOf(false) }
    LaunchedEffect(trip.id) { entered = true }
    val reveal by animateFloatAsState(if (entered) 1f else 0f, tween(1600, easing = LinearEasing), label = "Travel home horizon")
    Box(Modifier.fillMaxWidth().height(300.dp).background(Brush.verticalGradient(listOf(background, colors.surface, categoryColors(Category.OXYGEN).surface, background)))) {
        TravelLandscape(Modifier.matchParentSize().graphicsLayer { scaleX = 1.08f - .08f * reveal; scaleY = scaleX }, reveal, colors)
        Canvas(Modifier.matchParentSize()) { drawLandscapeMist(background) }
        Column(Modifier.padding(start = 28.dp, end = 28.dp, top = 24.dp).graphicsLayer {
            val words = reveal.travelPhase(.1f, .52f)
            alpha = words; translationY = (1f - words) * 20.dp.toPx()
        }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(l(R.string.daytess_travelling_0524), style = MaterialTheme.typography.headlineLarge.copy(fontSize = 36.sp, letterSpacing = (-1.4).sp))
            Text(l(R.string.daytess_text_1_day_2, trip.name, ChronoUnit.DAYS.between(trip.startDate, trip.endDate) + 1),
                modifier = Modifier.fillMaxWidth(.8f), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 26.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun TravelMainSummary(trip: Journey, open: () -> Unit) {
    val analysis = remember(trip) { analyzeTravel(trip) }
    val colors = categoryColors(Category.SLEEP)
    Surface(onClick = open, shape = DaytessSpace.metric, color = colors.surface) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TravelGlyph(Modifier.size(22.dp), colors.accent)
                Text(l(R.string.daytess_trip), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = colors.text)
                Icon(painterResource(R.drawable.band_arrow_forward), l(R.string.daytess_the_whole_trip), Modifier.size(19.dp), colors.accent)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(analysis.steps?.let(::number) ?: "—", style = MaterialTheme.typography.headlineSmall, color = colors.text)
                    Text(l(R.string.daytess_steps_on_this_trip), style = MaterialTheme.typography.bodySmall, color = colors.text)
                }
                Column(Modifier.weight(1f)) {
                    Text(analysis.km?.let { String.format(appLocale, l(R.string.daytess_text_1f_km), it) } ?: "—", style = MaterialTheme.typography.headlineSmall, color = colors.text)
                    Text(l(R.string.daytess_total_distance), style = MaterialTheme.typography.bodySmall, color = colors.text)
                }
            }
        }
    }
}

@Composable
internal fun TravelMainInsights(trip: Journey, now: Instant, open: () -> Unit) {
    val analysis = remember(trip, now.atZone(ZoneId.systemDefault()).toLocalDate()) { analyzeTravel(trip) }
    if (analysis.relative != null || analysis.sleepChange != null || analysis.pulseChange != null) {
        val colors = categoryColors(Category.SLEEP)
        Surface(onClick = open, shape = DaytessSpace.metric, color = colors.surface.copy(alpha = .7f)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(l(R.string.daytess_on_a_trip), style = MaterialTheme.typography.labelMedium, color = colors.accent)
                Text(analysis.observation, style = MaterialTheme.typography.titleLarge, color = colors.text)
            }
        }
    }
    TravelClocks(trip, now)
}

@Composable
internal fun DeviceTravelEntry(active: Journey?, hasArchive: Boolean, open: () -> Unit, archive: () -> Unit) {
    val colors = categoryColors(Category.SLEEP)
    Surface(onClick = open, shape = DaytessSpace.metric, color = colors.surface) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TravelGlyph(Modifier.size(25.dp), colors.accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (active == null) l(R.string.daytess_start_a_trip) else l(R.string.daytess_trip), style = MaterialTheme.typography.titleMedium, color = colors.text)
                if (active != null) Text(active.name, style = MaterialTheme.typography.bodySmall, color = colors.text)
            }
            if (hasArchive) ActionIcon(R.drawable.band_bar_chart, l(R.string.daytess_past_trips), archive)
            else Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.size(20.dp), colors.accent)
        }
    }
}
