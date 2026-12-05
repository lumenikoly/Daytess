package app.openband.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/** Monotone cubic segments. Control points stay inside each pair's measured bounds. */
internal fun softChartPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points.first().x, points.first().y)
    if (points.size == 1) return path
    val slopes = points.zipWithNext { a, b -> (b.y - a.y) / (b.x - a.x).coerceAtLeast(.001f) }
    val tangents = FloatArray(points.size)
    tangents[0] = slopes.first()
    tangents[tangents.lastIndex] = slopes.last()
    for (i in 1 until points.lastIndex) {
        val before = slopes[i - 1]
        val after = slopes[i]
        if (before * after <= 0f) tangents[i] = 0f
        else {
            val a = (points[i].x - points[i - 1].x).coerceAtLeast(.001f)
            val b = (points[i + 1].x - points[i].x).coerceAtLeast(.001f)
            tangents[i] = 3 * (a + b) / ((2 * b + a) / before + (b + 2 * a) / after)
        }
    }
    for (i in 0 until points.lastIndex) {
        val a = points[i]
        val b = points[i + 1]
        val dx = (b.x - a.x) / 3
        val low = min(a.y, b.y)
        val high = max(a.y, b.y)
        path.cubicTo(a.x + dx, (a.y + tangents[i] * dx).coerceIn(low, high),
            b.x - dx, (b.y - tangents[i + 1] * dx).coerceIn(low, high), b.x, b.y)
    }
    return path
}

internal fun DrawScope.drawSoftCurve(points: List<Offset>, baseline: Float, colors: MetricColors, nodes: Boolean = false) {
    if (points.isEmpty()) return
    val path = softChartPath(points)
    if (points.size > 1) {
        val area = Path().apply {
            addPath(path)
            lineTo(points.last().x, baseline)
            lineTo(points.first().x, baseline)
            close()
        }
        val top = points.minOf { it.y }.coerceAtMost(baseline - 1f)
        drawPath(area, Brush.verticalGradient(listOf(colors.accent.copy(alpha = .18f), colors.medium.copy(alpha = .025f)), top, baseline))
        drawPath(path, colors.accent.copy(alpha = .055f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, Brush.verticalGradient(listOf(colors.accent, lerp(colors.accent, colors.medium, .25f)), top, baseline),
            style = Stroke(2.5f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    if (nodes || points.size == 1) points.forEach { drawCircle(colors.accent, 2.4f.dp.toPx(), it) }
    else drawCircle(colors.accent, 2.5f.dp.toPx(), points.last())
}

internal fun DrawScope.drawSoftBar(rect: Rect, colors: MetricColors, emphasis: Float = 1f) {
    if (rect.width <= 0 || rect.height <= 0) return
    val radius = min(rect.width, rect.height) / 2
    val topColor = lerp(colors.medium, colors.accent, .85f * emphasis)
    val bottomColor = lerp(colors.surface, colors.medium, .70f * emphasis)
    drawRoundRect(Brush.linearGradient(listOf(topColor, bottomColor), rect.topLeft, rect.bottomRight),
        rect.topLeft, rect.size, CornerRadius(radius))
    drawRoundRect(colors.accent.copy(alpha = .09f * emphasis), rect.topLeft, rect.size, CornerRadius(radius),
        style = Stroke(.6f.dp.toPx()))
    if (rect.height > 12.dp.toPx() && rect.width > 5.dp.toPx()) {
        drawLine(Color.White.copy(alpha = .22f * emphasis),
            Offset(rect.left + rect.width * .28f, rect.top + radius),
            Offset(rect.left + rect.width * .28f, rect.bottom - radius),
            max(.6f.dp.toPx(), rect.width * .11f), StrokeCap.Round)
    }
}

internal fun DrawScope.drawChartFocus(x: Float, plot: Rect, slot: Float, color: Color) {
    val width = max(15.dp.toPx(), slot * .90f).coerceAtMost(plot.width)
    val left = (x - width / 2).coerceIn(plot.left, plot.right - width)
    drawRoundRect(Brush.verticalGradient(listOf(color.copy(alpha = .085f), color.copy(alpha = .015f)), plot.top, plot.bottom),
        Offset(left, plot.top), Size(width, plot.height), CornerRadius(8.dp.toPx()))
    drawLine(color.copy(alpha = .23f), Offset(x, plot.top), Offset(x, plot.bottom), 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())))
}

internal fun DrawScope.drawChartPearl(point: Offset, color: Color, surface: Color) {
    val glow = 13.dp.toPx()
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = .16f), Color.Transparent), point, glow), glow, point)
    drawCircle(surface, 6.dp.toPx(), point)
    drawCircle(color, 3.8f.dp.toPx(), point)
    drawCircle(Color.White.copy(alpha = .8f), 1.dp.toPx(), point - Offset(1.dp.toPx(), 1.dp.toPx()))
}

internal fun DrawScope.drawChartTooltip(point: Offset, label: String, plot: Rect, colors: MetricColors,
                                       surface: Color, measurer: TextMeasurer, style: TextStyle) {
    val text = measurer.measure(label, style.copy(color = colors.text))
    val width = text.size.width + 20.dp.toPx()
    val height = text.size.height + 12.dp.toPx()
    val left = (point.x - width / 2).coerceIn(plot.left, max(plot.left, plot.right - width))
    val above = point.y - height - 11.dp.toPx()
    val top = if (above >= plot.top) above else (point.y + 12.dp.toPx()).coerceAtMost(plot.bottom - height)
    val corner = CornerRadius(10.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = .035f), Offset(left, top + 3.dp.toPx()), Size(width, height), corner)
    drawRoundRect(surface.copy(alpha = .97f), Offset(left, top), Size(width, height), corner)
    drawRoundRect(colors.accent.copy(alpha = .14f), Offset(left, top), Size(width, height), corner, style = Stroke(.7f.dp.toPx()))
    drawText(text, topLeft = Offset(left + 10.dp.toPx(), top + 6.dp.toPx()))
}
