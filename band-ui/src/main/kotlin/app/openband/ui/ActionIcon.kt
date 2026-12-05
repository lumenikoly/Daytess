package app.openband.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

@Composable
internal fun ActionIcon(icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                        enabled: Boolean = true, destructive: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(44.dp).background(
        if (destructive) scheme.errorContainer.copy(alpha = .45f) else scheme.surfaceContainerHigh.copy(alpha = .65f), CircleShape)) {
        Icon(painterResource(icon), label, Modifier.size(19.dp), tint =
            (if (destructive) scheme.error else scheme.onSurfaceVariant).copy(alpha = if (enabled) 1f else .38f))
    }
}
