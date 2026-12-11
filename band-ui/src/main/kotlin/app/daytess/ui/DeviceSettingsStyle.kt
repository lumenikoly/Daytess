package app.daytess.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private var settingsToast: android.widget.Toast? = null

/** One short confirmation at a time, also visible above alarm/editor dialogs. */
fun showSettingsFeedback(context: android.content.Context, message: String = l(R.string.daytess_settings_saved_short)) {
    settingsToast?.cancel()
    settingsToast = android.widget.Toast.makeText(context.applicationContext, message, android.widget.Toast.LENGTH_SHORT).also { it.show() }
}

/** Persistent, accessible feedback. Sending a command is not a device acknowledgement. */
@Composable
fun DeviceSettingsNotice(title: String, detail: String, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

/** Shared appearance for the real device preference bridge. */
@Composable
fun DeviceSettingsTheme(content: @Composable () -> Unit) = BandTheme {
    val view = LocalView.current
    val background = MaterialTheme.colorScheme.background.toArgb()
    SideEffect {
        (view.context as? android.app.Activity)?.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(background))
            statusBarColor = background
            navigationBarColor = background
            if (android.os.Build.VERSION.SDK_INT >= 29) isNavigationBarContrastEnforced = false
        }
    }
    content()
}

@Composable
fun DeviceSettingsToggle(checked: Boolean, change: (Boolean) -> Unit, enabled: Boolean, label: String = l(R.string.daytess_switch)) =
    SoftToggle(checked, change, enabled, label = label)

@Composable
fun DeviceSettingsTime(hour: Int, minute: Int, hourChange: (Int) -> Unit, minuteChange: (Int) -> Unit) =
    AlarmTimeWheels(hour, minute, true, hourChange, minuteChange)
