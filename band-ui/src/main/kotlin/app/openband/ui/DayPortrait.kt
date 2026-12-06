package app.openband.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.openband.api.*
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private enum class DayLight(private val labelRes: Int, private val greetingRes: Int) {
    MORNING(R.string.daytess_morning, R.string.daytess_good_morning), DAY(R.string.daytess_day, R.string.daytess_good_afternoon),
    EVENING(R.string.daytess_evening, R.string.daytess_good_evening), NIGHT(R.string.daytess_night, R.string.daytess_good_night);

    val label: String get() = l(labelRes)
    val greeting: String get() = l(greetingRes)

    companion object {
        fun at(hour: Int) = when (hour) { in 6..10 -> MORNING; in 11..16 -> DAY; in 17..21 -> EVENING; else -> NIGHT }
    }
}

private data class SceneLight(val sky: Color, val horizon: Color, val sun: Color, val tint: Color)

private fun DayLight.colors(dark: Boolean) = if (dark) when (this) {
    DayLight.MORNING -> SceneLight(Color(0xFF403246), Color(0xFF423834), Color(0xFFFFD1AA), Color(0xFFADA0B8))
    DayLight.DAY -> SceneLight(Color(0xFF29394C), Color(0xFF343E49), Color(0xFFF9E5BB), Color(0xFFA8B5C8))
    DayLight.EVENING -> SceneLight(Color(0xFF403047), Color(0xFF4A343D), Color(0xFFF5B89F), Color(0xFFB098AD))
    DayLight.NIGHT -> SceneLight(Color(0xFF24233B), Color(0xFF302D44), Color(0xFFE6DEF8), Color(0xFF777790))
} else when (this) {
    DayLight.MORNING -> SceneLight(Color(0xFFF7E3D8), Color(0xFFF4EAE7), Color(0xFFFFDAA8), Color(0xFFFFF3E9))
    DayLight.DAY -> SceneLight(Color(0xFFDCEBF6), Color(0xFFF0EFF4), Color(0xFFFFE7AF), Color.White)
    DayLight.EVENING -> SceneLight(Color(0xFFE5D7ED), Color(0xFFF3DAD7), Color(0xFFF7BEA3), Color(0xFFF6DDE5))
    DayLight.NIGHT -> SceneLight(Color(0xFFD8D1E9), Color(0xFFE9E2F2), Color(0xFFFFF7E5), Color(0xFFB6AFCB))
}

/** Time controls only the scenery; recorded signals control the separate, factual brief. */
@Composable
internal fun DayPortrait(state: BandScreenState, open: (Metric) -> Unit, now: Instant) {
    val clock = now.atZone(ZoneId.systemDefault())
    val current = DayLight.at(clock.hour)
    val light = current
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < .2f
    val palette = light.colors(dark)
    val sky by animateColorAsState(palette.sky, tween(600), label = "Sky light")
    val horizon by animateColorAsState(palette.horizon, tween(600), label = "Horizon light")
    val sun by animateColorAsState(palette.sun, tween(900), label = "Sun light")
    val tint by animateColorAsState(palette.tint, tween(900), label = "Landscape light")
    val night by animateFloatAsState(if (light == DayLight.NIGHT) 1f else 0f, tween(700), label = "Night sky")
    val starlight by animateFloatAsState(when (light) {
        DayLight.NIGHT -> 1f; DayLight.EVENING -> .65f; else -> 0f
    }, tween(900), label = "Evening stars")
    val sunX by animateFloatAsState(when (light) {
        DayLight.MORNING -> .78f; DayLight.DAY -> .84f; DayLight.EVENING -> .87f; DayLight.NIGHT -> .84f
    }, tween(1000), label = "Sun position")
    val sunY by animateFloatAsState(if (light == DayLight.DAY || light == DayLight.NIGHT) 44f else 64f,
        tween(1000), label = "Sun height")
    val day = state.days.lastOrNull { it.date == state.through }
    val brief = remember(day, state.days, state.goals, now) {
        homeBrief(day, state.days, state.goals, now)
    }
    val background = scheme.background
    Column(Modifier.fillMaxWidth().drawBehind {
        drawRect(Brush.verticalGradient(0f to background, .28f to sky, .6f to horizon, 1f to background))
    }.padding(top = 8.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Crop the transparent sky, keeping the landscape at its original width and scale.
            // The trees and winding path stay visible directly beneath the brief.
            val sceneHeight = (maxWidth * .42f).coerceIn(144.dp, 184.dp)
                Canvas(Modifier.matchParentSize()) {
                    val center = Offset(size.width * sunX, sunY.dp.toPx())
                    val radius = size.width * .075f
                    drawEveningStars(starlight, dark, center, radius, sceneHeight.toPx())
                    drawCircle(Brush.radialGradient(listOf(sun.copy(alpha = .46f), Color.Transparent),
                        center, radius * 3.8f), radius * 3.8f, center)
                    val orbLight = Brush.radialGradient(listOf(Color.White.copy(alpha = .85f), sun),
                        center - Offset(radius * .3f, radius * .4f), radius * 1.6f)
                    drawCircle(orbLight, radius, center, alpha = 1f - night)
                    if (night > 0) {
                        val disc = Path().apply { addOval(Rect(center, radius)) }
                        val cutout = Path().apply { addOval(Rect(center + Offset(radius * .48f, -radius * .3f), radius * .92f)) }
                        drawPath(Path.combine(PathOperation.Difference, disc, cutout), orbLight, alpha = night)
                    }
                    val cloudX = size.width * (.12f + sunX * .16f)
                    val cloudY = size.height - sceneHeight.toPx() * .6f
                    val cloud = Path().apply {
                        moveTo(cloudX - 36.dp.toPx(), cloudY)
                        cubicTo(cloudX - 40.dp.toPx(), cloudY - 17.dp.toPx(), cloudX - 17.dp.toPx(), cloudY - 21.dp.toPx(), cloudX - 9.dp.toPx(), cloudY - 15.dp.toPx())
                        cubicTo(cloudX + 1.dp.toPx(), cloudY - 40.dp.toPx(), cloudX + 32.dp.toPx(), cloudY - 29.dp.toPx(), cloudX + 31.dp.toPx(), cloudY - 13.dp.toPx())
                        cubicTo(cloudX + 54.dp.toPx(), cloudY - 14.dp.toPx(), cloudX + 54.dp.toPx(), cloudY + 9.dp.toPx(), cloudX + 33.dp.toPx(), cloudY + 9.dp.toPx())
                        lineTo(cloudX - 22.dp.toPx(), cloudY + 9.dp.toPx())
                        quadraticTo(cloudX - 36.dp.toPx(), cloudY + 9.dp.toPx(), cloudX - 36.dp.toPx(), cloudY)
                        close()
                    }
                    drawPath(cloud, Brush.verticalGradient(listOf(Color.White.copy(alpha = .5f), Color.White.copy(alpha = .05f)),
                        cloudY - 35.dp.toPx(), cloudY + 9.dp.toPx()), alpha = 1f - night * .65f)
                }
                Column {
                BriefWords(brief, open, caption = current.greeting)
                Box(Modifier.fillMaxWidth().height(sceneHeight).clipToBounds()) {
                Image(painterResource(R.drawable.daytess_landscape_soft), null, Modifier.matchParentSize()
                    .graphicsLayer { translationX = (sunX - .5f) * 10.dp.toPx(); scaleX = 1.04f },
                    contentScale = ContentScale.FillWidth, alignment = Alignment.BottomCenter,
                    colorFilter = ColorFilter.tint(tint, BlendMode.Modulate))
                Canvas(Modifier.matchParentSize()) { drawLandscapeMist(background) }
                }
                }
            }
    }
}

@Composable
private fun BriefWords(brief: HomeBrief, open: (Metric) -> Unit, caption: String) {
    val scheme = MaterialTheme.colorScheme
    AnimatedContent(brief, label = "Day words", modifier = Modifier.fillMaxWidth(),
        transitionSpec = { fadeIn(tween(220)).togetherWith(fadeOut(tween(130))) }) { shown ->
        Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 8.dp, bottom = 4.dp)
            .clickable(enabled = shown.metric != null, role = Role.Button,
                onClickLabel = l(R.string.daytess_more_about_this_metric), onClick = { shown.metric?.let(open) }),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(caption, Modifier.padding(end = 64.dp),
                style = MaterialTheme.typography.headlineLarge.copy(fontFamily = dayGreetingFont,
                    fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Normal, letterSpacing = (-1.4).sp),
                color = scheme.onSurface)
            if (shown.text.isNotBlank()) Text(shown.text, Modifier.fillMaxWidth().padding(end = 64.dp),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 26.sp,
                    fontWeight = FontWeight.Medium, letterSpacing = (-.2).sp),
                color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun sceneClock(): Instant {
    var now by remember { mutableStateOf(Instant.now()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                now = Instant.now()
                // Travel clocks and date boundaries should tick with the system minute.
                delay(60_000 - Math.floorMod(now.toEpochMilli(), 60_000L))
            }
        }
    }
    return now
}
