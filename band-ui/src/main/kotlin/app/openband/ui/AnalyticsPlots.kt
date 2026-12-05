package app.openband.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.openband.api.*
import java.time.*

@Composable
internal fun IntervalPlot(low: Double, high: Double, point: Double, description: String,
                          color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val surface = MaterialTheme.colorScheme.surface
    Canvas(Modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = description }) {
        val spread = maxOf(high - low, kotlin.math.abs(point) * .05, 1.0)
        val start = minOf(low, point) - spread * .2
        val end = maxOf(high, point) + spread * .2
        fun x(value: Double) = ((value - start) / (end - start) * size.width).toFloat()
        drawLine(track.copy(alpha = .6f), Offset(0f, center.y), Offset(size.width, center.y), 3.dp.toPx(), StrokeCap.Round)
        val rangeLeft = x(low)
        val rangeWidth = (x(high) - rangeLeft).coerceAtLeast(2.dp.toPx())
        drawRoundRect(Brush.horizontalGradient(listOf(color.copy(alpha = .13f), color.copy(alpha = .4f), color.copy(alpha = .13f))),
            Offset(rangeLeft, center.y - 5.dp.toPx()), Size(rangeWidth, 10.dp.toPx()), CornerRadius(5.dp.toPx()))
        listOf(low, high).forEach { value -> drawLine(color.copy(alpha = .4f), Offset(x(value), center.y - 3.dp.toPx()),
            Offset(x(value), center.y + 3.dp.toPx()), 1.dp.toPx(), StrokeCap.Round) }
        drawChartPearl(Offset(x(point), center.y), color, surface)
    }
}
