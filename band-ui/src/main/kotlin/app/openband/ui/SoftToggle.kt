package app.openband.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable
internal fun SoftToggle(checked: Boolean, change: ((Boolean) -> Unit)?, enabled: Boolean = true,
                        category: Category = Category.DEVICE, label: String = l(R.string.daytess_switch)) {
    val colors = categoryColors(category)
    val scheme = MaterialTheme.colorScheme
    val position by animateFloatAsState(if (checked) 1f else 0f, tween(180), label = "Toggle position")
    val track by animateColorAsState(if (checked) colors.medium.copy(alpha = .65f) else scheme.outlineVariant.copy(alpha = .55f), tween(180), label = "Toggle tint")
    val touch = if (change == null) Modifier.clearAndSetSemantics { } else Modifier
        .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = change)
        .semantics { contentDescription = label; stateDescription = if (checked) l(R.string.daytess_on) else l(R.string.daytess_off) }
    Box(Modifier.size(width = 56.dp, height = 44.dp).then(touch), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(width = 46.dp, height = 27.dp)) {
            val alpha = if (enabled) 1f else .38f
            drawRoundRect(track.copy(alpha = track.alpha * alpha), cornerRadius = CornerRadius(size.height / 2))
            drawRoundRect(colors.accent.copy(alpha = .12f * alpha), cornerRadius = CornerRadius(size.height / 2), style = Stroke(.7f.dp.toPx()))
            val radius = 10.dp.toPx()
            val center = Offset(13.5f.dp.toPx() + position * (size.width - 27.dp.toPx()), size.height / 2)
            drawCircle(colors.accent.copy(alpha = .10f * alpha), radius + 1.dp.toPx(), center + Offset(0f, 1.dp.toPx()))
            drawCircle(Brush.radialGradient(listOf(lerp(scheme.surface, Color.White, .85f), lerp(scheme.surface, colors.medium, .12f)),
                center - Offset(3.dp.toPx(), 3.dp.toPx()), radius * 2), radius, center, alpha = alpha)
            if (checked) drawCircle(colors.accent.copy(alpha = .75f * alpha), 2.dp.toPx(), center)
        }
    }
}
