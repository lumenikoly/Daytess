package app.openband.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.random.Random

private data class SkyStar(val x: Float, val y: Float, val radius: Float, val light: Float)

// Fixed positions keep the sky still across recompositions, dates and animation frames.
private val skyStars = Random(417).let { random ->
    List(84) { SkyStar(.025f + random.nextFloat() * .95f, random.nextFloat(),
        .45f + random.nextFloat() * .65f, .35f + random.nextFloat() * .5f) }
}

internal fun DrawScope.drawEveningStars(alpha: Float, dark: Boolean, moon: Offset,
                                       moonRadius: Float, foregroundHeight: Float) {
    if (alpha <= 0) return
    val skyHeight = size.height - foregroundHeight * .64f
    val textBottom = size.height - foregroundHeight
    val ink = if (dark) Color(0xFFE0D7F8) else Color(0xFF8C79AC)
    val pearl = Color(0xFFFFF2DB)
    fun behindWords(point: Offset) = point.x > 24.dp.toPx() && point.x < size.width * .76f &&
        point.y < textBottom + 8.dp.toPx()
    fun nearMoon(point: Offset) = (point - moon).getDistance() < moonRadius * 1.65f
    skyStars.forEach { star ->
        val point = Offset(size.width * star.x, skyHeight * star.y)
        if (!nearMoon(point)) {
            val opacity = alpha * star.light * if (behindWords(point)) .12f else .82f
            drawCircle(ink.copy(alpha = opacity), star.radius.dp.toPx(), point)
            if (star.radius > .85f && !behindWords(point)) {
                val glow = 3.8.dp.toPx()
                drawCircle(Brush.radialGradient(listOf(pearl.copy(alpha = alpha * .24f), Color.Transparent),
                    point, glow), glow, point)
                drawCircle(pearl.copy(alpha = alpha * .8f), .45f.dp.toPx(), point)
            }
        }
    }
    listOf(.81f to .06f, .94f to .28f, .8f to .55f, .13f to .84f, .52f to .93f, .91f to .9f)
        .forEachIndexed { index, (x, y) ->
            val point = Offset(size.width * x, skyHeight * y)
            if (!nearMoon(point) && !behindWords(point)) {
                val arm = (if (index % 2 == 0) 3.7f else 2.8f).dp.toPx()
                val star = Path().apply {
                    moveTo(point.x, point.y - arm)
                    quadraticTo(point.x + arm * .15f, point.y - arm * .15f, point.x + arm, point.y)
                    quadraticTo(point.x + arm * .15f, point.y + arm * .15f, point.x, point.y + arm)
                    quadraticTo(point.x - arm * .15f, point.y + arm * .15f, point.x - arm, point.y)
                    quadraticTo(point.x - arm * .15f, point.y - arm * .15f, point.x, point.y - arm)
                    close()
                }
                drawCircle(Brush.radialGradient(listOf(pearl.copy(alpha = alpha * .4f), Color.Transparent),
                    point, arm * 3.5f), arm * 3.5f, point)
                drawPath(star, ink.copy(alpha = alpha * .65f))
                drawPath(star, pearl.copy(alpha = alpha * .85f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(.55f.dp.toPx()))
            }
        }
}

/** Overlapping radial veils break up the straight bottom edge before the final feather. */
internal fun DrawScope.drawLandscapeMist(background: Color) {
    listOf(Offset(-size.width * .08f, size.height * 1.06f),
        Offset(size.width * .46f, size.height * 1.23f),
        Offset(size.width * 1.04f, size.height * 1.02f)).forEachIndexed { index, center ->
        val radius = size.width * if (index == 1) .48f else .42f
        drawRect(Brush.radialGradient(listOf(background.copy(alpha = .8f), Color.Transparent), center, radius))
    }
    drawRect(Brush.verticalGradient(0f to Color.Transparent, .5f to Color.Transparent,
        .7f to background.copy(alpha = .08f), .88f to background.copy(alpha = .68f), 1f to background))
}
