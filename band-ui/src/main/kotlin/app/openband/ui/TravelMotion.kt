package app.openband.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalSharedTransitionApi::class)
internal class TravelSharedMotion(val shared: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

internal val LocalTravelSharedMotion = staticCompositionLocalOf<TravelSharedMotion?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.travelSharedBounds(key: String): Modifier {
    val motion = LocalTravelSharedMotion.current ?: return this
    return with(motion.shared) {
        this@travelSharedBounds.sharedBounds(rememberSharedContentState(key), motion.visibility,
            boundsTransform = { _, _ -> spring(dampingRatio = .92f, stiffness = 160f) })
    }
}

internal fun Float.travelPhase(start: Float, end: Float): Float =
    CubicBezierEasing(.18f, .8f, .24f, 1f).transform(((this - start) / (end - start)).coerceIn(0f, 1f))

internal fun Modifier.travelReveal(progress: () -> Float, start: Float, end: Float, distance: Float = 24f) = graphicsLayer {
    val value = progress().travelPhase(start, end)
    alpha = value
    translationY = (1f - value) * distance.dp.toPx()
    scaleX = .975f + .025f * value
    scaleY = scaleX
}
