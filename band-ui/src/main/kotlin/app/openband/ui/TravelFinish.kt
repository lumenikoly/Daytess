package app.openband.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import java.time.temporal.ChronoUnit
import kotlin.math.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TravelFinishSheet(trip: Journey, error: String?, dismiss: () -> Unit, confirm: (Offset) -> Boolean) {
    val colors = categoryColors(Category.SLEEP)
    val analysis = remember(trip) { analyzeTravel(trip) }
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val reveal = remember { Animatable(0f) }
    var committing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var buttonCenter by remember { mutableStateOf(Offset.Unspecified) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    ModalBottomSheet(onDismissRequest = { if (!committing) dismiss() },
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }, contentColor = MaterialTheme.colorScheme.onSurface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true,
            confirmValueChange = { !committing || it != SheetValue.Hidden }),
        shape = DaytessSpace.sheet, containerColor = MaterialTheme.colorScheme.background,
        scrimColor = colors.text.copy(alpha = .24f), dragHandle = null) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 24.dp + navigationBottom),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(l(R.string.daytess_end_this_ntrip), style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold, letterSpacing = (-.8).sp))
                    Text(trip.name, style = MaterialTheme.typography.bodyLarge, color = colors.accent)
                }
                ActionIcon(R.drawable.band_close, l(R.string.daytess_keep_travelling), dismiss, enabled = !committing)
            }
            Box(Modifier.fillMaxWidth().height(154.dp).clip(DaytessSpace.metric).background(insightGradient())) {
                Canvas(Modifier.matchParentSize()) {
                    val w = size.width; val h = size.height
                    val route = Path().apply { moveTo(w * .08f, h * .7f)
                        cubicTo(w * .35f, h * .03f, w * .55f, h * .98f, w * .84f, h * .35f) }
                    val measure = PathMeasure().apply { setPath(route, false) }
                    val visible = Path(); measure.getSegment(0f, measure.length * reveal.value, visible)
                    drawPath(route, colors.accent.copy(alpha = .08f), style = Stroke(24.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(visible, colors.accent.copy(alpha = .6f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()))))
                    val dots = (ChronoUnit.DAYS.between(trip.startDate, trip.endDate) + 1).toInt().coerceIn(2, 7)
                    repeat(dots) { index ->
                        val position = index.toFloat() / (dots - 1)
                        if (position <= reveal.value) {
                            val point = measure.getPosition(measure.length * position)
                            drawCircle(Color.White, 4.dp.toPx(), point)
                            drawCircle(colors.accent, 2.5.dp.toPx(), point)
                        }
                    }
                    val end = measure.getPosition(measure.length)
                    drawCircle(colors.accent.copy(alpha = .1f), 24.dp.toPx(), end)
                    drawCircle(Color.White.copy(alpha = .85f), 17.dp.toPx(), end)
                    val flag = Path().apply { moveTo(end.x - 4.dp.toPx(), end.y + 8.dp.toPx())
                        lineTo(end.x - 4.dp.toPx(), end.y - 8.dp.toPx())
                        cubicTo(end.x + 1.dp.toPx(), end.y - 11.dp.toPx(), end.x + 4.dp.toPx(), end.y - 4.dp.toPx(), end.x + 9.dp.toPx(), end.y - 8.dp.toPx())
                        lineTo(end.x + 9.dp.toPx(), end.y); cubicTo(end.x + 4.dp.toPx(), end.y + 4.dp.toPx(), end.x + 1.dp.toPx(), end.y - 3.dp.toPx(), end.x - 4.dp.toPx(), end.y) }
                    drawPath(flag, colors.accent, style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                Row(Modifier.align(Alignment.BottomStart).padding(18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(analysis.steps?.let { l(R.string.daytess_text_1_steps, number(it)) } ?: "—", style = MaterialTheme.typography.labelLarge, color = colors.text)
                    analysis.km?.let { Text(String.format(appLocale, l(R.string.daytess_text_1f_km), it), style = MaterialTheme.typography.labelLarge, color = colors.text) }
                }
            }
            if (failed) Text(error ?: l(R.string.daytess_could_not_save_the_recap_please_try_again), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error)
            Button(onClick = {
                if (!committing) {
                    committing = true
                    if (!confirm(buttonCenter)) { committing = false; failed = true }
                }
            }, enabled = !committing, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(54.dp)
                .onGloballyPositioned { buttonCenter = it.boundsInWindow().center },
                colors = ButtonDefaults.buttonColors(disabledContainerColor = colors.accent, disabledContentColor = MaterialTheme.colorScheme.onPrimary)) {
                Text(l(R.string.daytess_finish), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(10.dp))
                Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.size(19.dp))
            }
        }
    }
}

private fun finishCenter(progress: Float, width: Float, height: Float, origin: Offset): Offset {
    val t = progress.travelPhase(0f, 1f); val q = 1f - t
    val from = origin.takeIf { it.x.isFinite() && it.y.isFinite() } ?: Offset(width * .5f, height * .86f)
    val first = Offset(width * .08f, height * .7f)
    val second = Offset(width * .24f, height * .23f)
    val end = Offset(width * .82f, height * .307f)
    return from * (q * q * q) + first * (3 * q * q * t) + second * (3 * q * t * t) + end * (t * t * t)
}

/** Above the confirmation window: cover it before dismissing, then reveal the recap. */
@Composable
internal fun TravelFinishTransition(trip: Journey, origin: Offset, covered: () -> Unit, finished: () -> Unit) {
    val progress = remember(trip.id) { Animatable(0f) }
    val onCovered by rememberUpdatedState(covered)
    val onFinished by rememberUpdatedState(finished)
    val colors = categoryColors(Category.SLEEP)
    val palette = insightGradientColors()
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false,
        dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        DisposableEffect(view) {
            (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
            onDispose { }
        }
        LaunchedEffect(trip.id) {
            progress.animateTo(.4f, tween(650, easing = LinearEasing))
            onCovered()
            progress.animateTo(.62f, tween(220, easing = LinearEasing))
            progress.animateTo(1f, tween(850, easing = LinearEasing))
            onFinished()
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val width = with(density) { maxWidth.toPx() }; val height = with(density) { maxHeight.toPx() }
            Canvas(Modifier.fillMaxSize()) {
                val p = progress.value
                val point = finishCenter(p, size.width, size.height, origin)
                val open = p.travelPhase(0f, .4f); val close = p.travelPhase(.62f, 1f)
                val radius = (maxOf(size.width, size.height) * 1.4f * open) * (1f - close) + 26.dp.toPx() * close
                val fade = 1f - p.travelPhase(.93f, 1f)
                drawCircle(Brush.radialGradient(listOf(palette[0].copy(alpha = fade), palette[1].copy(alpha = fade), palette[2].copy(alpha = fade)),
                    point, radius.coerceAtLeast(1f)), radius, point)
                val medalRadius = (40f - 18f * close).dp.toPx()
                val medalAlpha = p.travelPhase(.12f, .32f) * fade
                drawCircle(Color.White.copy(alpha = .65f * medalAlpha), medalRadius, point)
                drawCircle(colors.accent.copy(alpha = .12f * medalAlpha), medalRadius * 1.4f, point)
                val check = Path().apply { moveTo(point.x - 12.dp.toPx(), point.y)
                    lineTo(point.x - 3.dp.toPx(), point.y + 9.dp.toPx()); lineTo(point.x + 14.dp.toPx(), point.y - 10.dp.toPx()) }
                val measure = PathMeasure().apply { setPath(check, false) }
                val trace = Path(); measure.getSegment(0f, measure.length * p.travelPhase(.2f, .48f), trace)
                drawPath(trace, colors.accent.copy(alpha = medalAlpha * (1f - close)), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val compass = Path().apply { moveTo(point.x + 5.dp.toPx(), point.y - 12.dp.toPx())
                    lineTo(point.x + 5.dp.toPx(), point.y + 3.dp.toPx()); lineTo(point.x - 5.dp.toPx(), point.y + 12.dp.toPx())
                    lineTo(point.x - 5.dp.toPx(), point.y - 3.dp.toPx()); close() }
                drawPath(compass, colors.accent.copy(alpha = close * fade))
            }
            Column(Modifier.align(Alignment.Center).graphicsLayer {
                val p = progress.value
                val center = finishCenter(p, width, height, origin)
                translationX = center.x - width / 2
                translationY = center.y - height / 2 + 88.dp.toPx()
                alpha = p.travelPhase(.18f, .38f) * (1f - p.travelPhase(.52f, .72f))
                scaleX = 1f - .08f * p.travelPhase(.5f, .8f); scaleY = scaleX
            }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(trip.name, style = MaterialTheme.typography.headlineSmall, color = colors.text)
                Text(l(R.string.daytess_travel_recap), style = MaterialTheme.typography.bodySmall, color = colors.accent)
            }
        }
    }
}
