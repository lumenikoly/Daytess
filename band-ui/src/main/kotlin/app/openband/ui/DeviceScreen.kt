package app.openband.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.openband.api.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun DeviceScreen(state: BandScreenState, connect: () -> Unit, sync: () -> Unit,
                          find: (Boolean) -> Unit, pair: () -> Unit, notifications: () -> Unit,
                          setSetting: (BandSetting, Boolean) -> Unit, retry: () -> Unit,
                          saveAlarm: (BandAlarm, Boolean) -> Unit = { _, _ -> }, configure: (BandConfig) -> Unit = {},
                          travel: @Composable () -> Unit = {}) {
    val status = state.status
    val colors = categoryColors(Category.DEVICE)
    val busy = status.connection == Connection.CONNECTING ||
        (status.connection == Connection.READY && (status.busy != null || state.awaitingSync))
    val editable = status.connection == Connection.READY && !busy
    val demo = status.source == DEMO_SOURCE
    var menu by remember { mutableStateOf(false) }
    var demoConfig by rememberSaveable(status.source) { mutableStateOf<BandConfig?>(null) }
    var library by rememberSaveable(status.source) { mutableStateOf<BandConfig?>(null) }
    fun openConfig(section: BandConfig) { if (demo) demoConfig = section else configure(section) }
    DisposableEffect(Unit) { onDispose { find(false) } }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        WellnessHeading("Браслет") {
            ThemeToggle()
            Box {
                IconButton(onClick = { menu = true }) { Text("···", style = MaterialTheme.typography.headlineSmall) }
                DropdownMenu(menu, { menu = false }, shape = DaytessSpace.metric) {
                    DropdownMenuItem(text = { Text("Подключить браслет") }, onClick = { menu = false; pair() })
                    val appearance = LocalThemeControl.current
                    DropdownMenuItem(text = { Text("Тема как на устройстве") }, onClick = { menu = false; appearance.followSystem() })
                }
            }
        }
        HistoryCard(colors, spacing = 8.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BandPortrait(status.battery, status.connection == Connection.READY, Modifier.width(44.dp).height(72.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Smart Band 10", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(6.dp).background(if (editable) categoryColors(Category.ACTIVITY).accent else colors.medium, CircleShape)
                            .semantics { contentDescription = status.connection.label() })
                        if (status.connection == Connection.READY) Text(status.battery?.let { "$it %" } ?: "—", style = MaterialTheme.typography.labelMedium, color = colors.text)
                        else Text(status.connection.label(), style = MaterialTheme.typography.labelSmall, color = colors.text)
                    }
                    status.lastTransferMillis?.let { stamp -> Text(time(stamp / 1000), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (busy) CircularProgressIndicator(Modifier.size(24.dp), color = colors.accent, strokeWidth = 2.dp)
                else ActionIcon(R.drawable.band_sync, when (status.connection) {
                    Connection.UNPAIRED -> "Подключить браслет"; Connection.OFFLINE -> "Подключиться"; else -> "Обновить данные"
                }, { when (status.connection) { Connection.UNPAIRED -> pair(); Connection.OFFLINE -> connect(); Connection.READY -> sync(); else -> Unit } })
                if (editable) ActionIcon(R.drawable.band_watch, if (state.finding) "Остановить поиск браслета" else "Найти браслет", { find(!state.finding) })
            }
            state.syncMessage?.takeIf { !busy }?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = colors.text) }
        }
        if (state.error != null) Surface(shape = DaytessSpace.metric, color = MaterialTheme.colorScheme.errorContainer) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Не удалось обновить записи", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = retry) { Text("Ещё раз") }
            }
        }
        travel()
        BandAlarms(status, editable, saveAlarm)
        if (status.connection != Connection.UNPAIRED) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(BandConfig.WATCHFACES to "Циферблаты", BandConfig.APPS to "Приложения").forEach { (kind, title) ->
                    Surface(onClick = { library = kind }, shape = DaytessSpace.metric, color = colors.surface, modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(painterResource(if (kind == BandConfig.WATCHFACES) R.drawable.band_watch else R.drawable.band_dashboard), null,
                                Modifier.size(24.dp), colors.accent)
                            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.text)
                        }
                    }
                }
            }
        }
        if (!demo && status.alarmSlots > 0) HistoryAction("Все параметры будильников", "Дополнительные возможности браслета", R.drawable.band_nights_stay, colors) { configure(BandConfig.ALARMS) }
        if (status.connection != Connection.UNPAIRED) {
            Text("Под твой день", style = MaterialTheme.typography.titleLarge)
            HistoryAction("Экран и жесты", "Яркость, пробуждение и внешний вид", R.drawable.band_watch, colors) { openConfig(BandConfig.DISPLAY) }
            HistoryAction("Тихий режим", "Не беспокоить и расписание", R.drawable.band_nights_stay, colors) { openConfig(BandConfig.QUIET) }
        }
        if (status.settings.isNotEmpty()) {
            Text("На каждый день", style = MaterialTheme.typography.titleLarge)
            Surface(shape = DaytessSpace.metric, color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    status.settings.forEach { (setting, checked) ->
                        val label = when (setting) {
                            BandSetting.SLEEP_MONITORING -> "Расширенный мониторинг сна"
                            BandSetting.STRESS_MONITORING -> "Измерять стресс в течение дня"
                            BandSetting.MOVE_REMINDERS -> "Напоминать о разминке"
                        }
                        Row(Modifier.fillMaxWidth().toggleable(checked, enabled = editable, role = Role.Switch) { setSetting(setting, it) }
                            .heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (editable) 1f else .55f))
                            SoftToggle(checked, null, editable)
                        }
                    }
                }
            }
            if (!editable) Text("Настройки доступны, когда браслет на связи и обмен завершён.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (status.connection != Connection.UNPAIRED) HistoryAction("Уведомления", if (status.notificationAccess) "Доступ разрешён · настроить пересылку"
            else "Разрешить доступ на телефоне", R.drawable.band_dashboard, colors) { if (demo || status.notificationAccess) openConfig(BandConfig.NOTIFICATIONS) else notifications() }
        if (status.connection != Connection.UNPAIRED) HistoryAction("Здоровье и измерения", "Частота замеров и напоминания", R.drawable.band_heart, colors) { openConfig(BandConfig.HEALTH) }
        if (status.connection != Connection.UNPAIRED) HistoryAction("Все настройки браслета", "Полный список доступных функций", R.drawable.band_bar_chart, colors) { openConfig(BandConfig.ALL) }
        if (status.connection == Connection.OFFLINE) TextButton(onClick = pair, shape = CircleShape) { Text("Повторить сопряжение") }
    }
    demoConfig?.let { DemoBandConfiguration(it) { demoConfig = null } }
    library?.let { kind -> BandLibrary(kind, demo, editable, configure, dismiss = { library = null }) }
}

@Composable
private fun BandPortrait(battery: Int?, connected: Boolean, modifier: Modifier) {
    val colors = categoryColors(Category.DEVICE)
    val activity = categoryColors(Category.ACTIVITY)
    val charge by animateFloatAsState((battery ?: 0).coerceIn(0, 100) / 100f, tween(500), label = "Band battery")
    Canvas(modifier) {
        withTransform({ scale(size.width / 110f, size.height / 176f, pivot = Offset.Zero); rotate(-9f, pivot = Offset(55f, 88f)) }) {
            drawOval(Brush.radialGradient(listOf(colors.accent.copy(alpha = .2f), Color.Transparent), Offset(62f, 127f), 55f),
                Offset(17f, 81f), Size(90f, 85f))
            drawRoundRect(Brush.horizontalGradient(listOf(colors.medium, colors.surface, colors.medium)), Offset(34f, 1f), Size(42f, 174f), CornerRadius(22f))
            repeat(3) { row -> drawCircle(colors.accent.copy(alpha = .18f), 1.5f, Offset(55f, 145f + row * 8)) }
            drawRoundRect(Brush.linearGradient(listOf(colors.surface, colors.medium, colors.accent.copy(alpha = .7f))),
                Offset(19f, 38f), Size(73f, 99f), CornerRadius(27f))
            drawRoundRect(Color(0xFF333B47), Offset(24f, 42f), Size(63f, 91f), CornerRadius(23f))
            drawRoundRect(Brush.linearGradient(listOf(Color(0xFF667588), Color(0xFF28313D))), Offset(28f, 46f), Size(55f, 83f), CornerRadius(20f))
            drawCircle(Brush.radialGradient(listOf(colors.surface.copy(alpha = .5f), Color.Transparent), Offset(44f, 66f), 34f), 34f, Offset(44f, 66f))
            val ribbon = Path().apply { moveTo(36f, 88f); cubicTo(44f, 61f, 62f, 106f, 76f, 73f) }
            drawPath(ribbon, if (connected) activity.medium else colors.medium,
                style = androidx.compose.ui.graphics.drawscope.Stroke(4f, cap = StrokeCap.Round))
            drawRoundRect(colors.surface.copy(alpha = .2f), Offset(39f, 111f), Size(33f, 4f), CornerRadius(2f))
            if (battery != null) drawRoundRect(if (connected) activity.medium else colors.medium, Offset(39f, 111f), Size(maxOf(1f, 33 * charge), 4f), CornerRadius(2f))
        }
    }
}
