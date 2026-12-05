package app.openband.ui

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
import app.openband.api.*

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
    var selected by remember { mutableStateOf(prefs.getString("library_active_$kind", "Тихий свет")) }
    HomeSheet(if (faces) "Циферблаты" else "Приложения", dismiss) {
        if (demo) {
            val names = (if (faces) listOf("Тихий свет", "Цифры", "Пульс") else listOf("Таймер", "Заметки")) +
                remember(revision, faces) { prefs.getStringSet(if (faces) "watchface_files" else "app_files", emptySet()).orEmpty().sorted() }
            names.forEachIndexed { index, name ->
                Surface(onClick = { selected = name; prefs.edit().putString("library_active_$kind", name).apply() },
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
        } else HistoryAction("На браслете", if (faces) "Выбрать и удалить циферблаты" else "Открыть, настроить и удалить приложения",
            if (faces) R.drawable.band_watch else R.drawable.band_dashboard, colors) { configure(kind) }
        Button(onClick = { configure(if (faces) BandConfig.INSTALL_WATCHFACE else BandConfig.INSTALL_APP) }, enabled = editable,
            shape = CircleShape, modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.accent)) { Text("Загрузить из файла") }
    }
}
