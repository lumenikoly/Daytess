package app.daytess.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.daytess.api.*

@Composable
internal fun BandLibrary(kind: BandConfig, demo: Boolean, editable: Boolean, configure: (BandConfig) -> Unit, dismiss: () -> Unit) {
    val faces = kind == BandConfig.WATCHFACES
    val colors = categoryColors(if (faces) Category.SLEEP else Category.DEVICE)
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("daytess_demo_band", 0) }
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var selected by remember { mutableStateOf(prefs.getString("library_active_${kind}", l(R.string.daytess_soft_glow))) }
    HomeSheet(if (faces) l(R.string.daytess_watch_faces) else l(R.string.daytess_apps), dismiss) {
        if (demo) {
            Text(l(R.string.daytess_settings_demo_detail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val names = (if (faces) listOf(l(R.string.daytess_soft_glow), l(R.string.daytess_digits), l(R.string.daytess_heart_rate)) else listOf(l(R.string.daytess_timer), l(R.string.daytess_notes))) +
                remember(revision, faces) { prefs.getStringSet(if (faces) "watchface_files" else "app_files", emptySet()).orEmpty().sorted() }
            names.forEachIndexed { index, name ->
                Surface(onClick = {
                    if (selected != name) {
                        selected = name
                        prefs.edit().putString("library_active_${kind}", name).apply()
                        showSettingsFeedback(context)
                    }
                },
                    shape = DaytessSpace.metric, color = if (selected == name) colors.surface else MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.width(48.dp).height(62.dp).clip(DaytessSpace.softControl)
                            .background(if (index % 2 == 0) colors.medium.copy(alpha = .4f) else colors.surface), contentAlignment = Alignment.Center) {
                            Text(if (faces) "10:08" else name.take(1), style = MaterialTheme.typography.labelMedium, color = colors.text)
                        }
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        if (selected == name) Text("✓", color = colors.accent)
                    }
                }
            }
        } else HistoryAction(l(R.string.daytess_on_your_band), if (faces) l(R.string.daytess_choose_and_delete_watch_faces) else l(R.string.daytess_open_configure_and_delete_apps),
            if (faces) R.drawable.band_watch else R.drawable.band_dashboard, colors) { configure(kind) }
        Button(onClick = { configure(if (faces) BandConfig.INSTALL_WATCHFACE else BandConfig.INSTALL_APP) }, enabled = editable,
            shape = CircleShape, modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.accent)) { Text(l(R.string.daytess_upload_from_file)) }
    }
}
