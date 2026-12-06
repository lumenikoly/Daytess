package app.openband.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView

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
