package app.openband.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.*

@Composable
internal fun ThemeToggle() {
    val theme = LocalThemeControl.current
    val ink = MaterialTheme.colorScheme.primary
    IconButton(onClick = theme.toggle, modifier = Modifier.size(44.dp)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape).semantics {
            contentDescription = if (theme.dark) l(R.string.daytess_switch_to_light_theme) else l(R.string.daytess_switch_to_dark_theme)
        }) {
        Canvas(Modifier.size(21.dp)) {
            val center = this.center
            if (theme.dark) {
                drawCircle(ink, size.minDimension * .21f, center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.7.dp.toPx()))
                repeat(8) { i ->
                    val a = i * PI.toFloat() / 4
                    val direction = Offset(cos(a), sin(a))
                    drawLine(ink, center + direction * size.minDimension * .35f, center + direction * size.minDimension * .46f,
                        1.6.dp.toPx(), StrokeCap.Round)
                }
            } else {
                val radius = size.minDimension * .4f
                val disc = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, radius)) }
                val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center + Offset(radius * .48f, -radius * .35f), radius * .9f)) }
                drawPath(Path.combine(PathOperation.Difference, disc, cut), ink)
            }
        }
    }
}
