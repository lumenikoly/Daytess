package app.daytess.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import app.daytess.api.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun DeviceScreen(state: BandScreenState, connect: () -> Unit, sync: () -> Unit,
                          find: (Boolean) -> Unit, pair: () -> Unit, notifications: () -> Unit,
                          setSetting: (BandSetting, Boolean) -> Unit, retry: () -> Unit,
                          saveAlarm: (BandAlarm, Boolean) -> Unit = { _, _ -> }, configure: (BandConfig) -> Unit = {},
                          selectDevice: (String) -> Unit = {}, setAutoSync: (Boolean) -> Unit = {}, setSyncPeriod: (Int) -> Unit = {}, travel: @Composable () -> Unit = {}) {
    val status = state.status
    val colors = categoryColors(Category.DEVICE)
    val busy = status.connection == Connection.CONNECTING ||
        (status.connection == Connection.READY && (status.busy != null || state.awaitingSync))
    val editable = status.connection == Connection.READY && !busy
    val demo = status.source == DEMO_SOURCE
    var menu by remember { mutableStateOf(false) }
    var languageSheet by rememberSaveable { mutableStateOf(false) }
    var demoConfig by rememberSaveable(status.source) { mutableStateOf<BandConfig?>(null) }
    var library by rememberSaveable(status.source) { mutableStateOf<BandConfig?>(null) }
    fun openConfig(section: BandConfig) { if (demo) demoConfig = section else configure(section) }
    DisposableEffect(Unit) { onDispose { find(false) } }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        WellnessHeading(l(R.string.daytess_band)) {
            ThemeToggle()
            Box {
                IconButton(onClick = { menu = true }) { Text("···", style = MaterialTheme.typography.headlineSmall) }
                DropdownMenu(menu, { menu = false }, shape = DaytessSpace.metric) {
                    if (status.devices.size > 1) status.devices.forEach { device ->
                        DropdownMenuItem(text = { Text((if (device.source == status.source) "✓ " else "") + device.name) },
                            onClick = { menu = false; selectDevice(device.source) })
                    }
                    DropdownMenuItem(text = { Text(l(R.string.daytess_connect_a_band)) }, onClick = { menu = false; pair() })
                    val appearance = LocalThemeControl.current
                    DropdownMenuItem(text = { Text(l(R.string.daytess_use_device_theme)) }, onClick = { menu = false; appearance.followSystem() })
                    DropdownMenuItem(text = { Text(l(R.string.daytess_language)) }, onClick = { menu = false; languageSheet = true })
                }
            }
        }
        HistoryCard(colors, spacing = 8.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BandPortrait(status.battery, status.connection == Connection.READY, Modifier.width(44.dp).height(72.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(status.deviceName, style = MaterialTheme.typography.titleMedium)
                    if (status.experimental) Text(l(R.string.daytess_experimental_support), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(6.dp).background(if (editable) categoryColors(Category.ACTIVITY).accent else colors.medium, CircleShape)
                            .semantics { contentDescription = status.connection.label() })
                        if (status.connection == Connection.READY) Text(status.battery?.let { "${it} %" } ?: "—", style = MaterialTheme.typography.labelMedium, color = colors.text)
                        else Text(status.connection.label(), style = MaterialTheme.typography.labelSmall, color = colors.text)
                    }
                    status.lastTransferMillis?.let { stamp -> Text(time(stamp / 1000), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (busy) CircularProgressIndicator(Modifier.size(24.dp), color = colors.accent, strokeWidth = 2.dp)
                else ActionIcon(R.drawable.band_sync, when (status.connection) {
                    Connection.UNPAIRED -> l(R.string.daytess_connect_a_band); Connection.OFFLINE -> l(R.string.daytess_connect); else -> l(R.string.daytess_sync_data)
                }, { when (status.connection) { Connection.UNPAIRED -> pair(); Connection.OFFLINE -> connect(); Connection.READY -> sync(); else -> Unit } })
                if (editable) ActionIcon(R.drawable.band_watch, if (state.finding) l(R.string.daytess_stop_finding_band) else l(R.string.daytess_find_my_band), { find(!state.finding) })
            }
            state.syncMessage?.takeIf { !busy }?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = colors.text) }
        }
        if (state.error != null) Surface(shape = DaytessSpace.metric, color = MaterialTheme.colorScheme.errorContainer) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(l(R.string.daytess_could_not_update_records), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = retry) { Text(l(R.string.daytess_try_again)) }
            }
        }
        travel()
        BandAlarms(status, editable, saveAlarm)
        if (status.connection != Connection.UNPAIRED) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(BandConfig.WATCHFACES to l(R.string.daytess_watch_faces), BandConfig.APPS to l(R.string.daytess_apps)).forEach { (kind, title) ->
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
        if (!demo && status.alarmSlots > 0) HistoryAction(l(R.string.daytess_all_alarm_settings), l(R.string.daytess_more_band_features), R.drawable.band_nights_stay, colors) { configure(BandConfig.ALARMS) }
        if (status.connection != Connection.UNPAIRED) {
            Text(l(R.string.daytess_band_settings), style = MaterialTheme.typography.titleLarge)
            HistoryAction(l(R.string.daytess_display_and_gestures), l(R.string.daytess_brightness_wake_up_and_appearance), R.drawable.band_watch, colors) { openConfig(BandConfig.DISPLAY) }
            HistoryAction(l(R.string.daytess_quiet_mode), l(R.string.daytess_do_not_disturb_and_schedule), R.drawable.band_nights_stay, colors) { openConfig(BandConfig.QUIET) }
        }
        if (status.settings.isNotEmpty()) {
            Text(l(R.string.daytess_everyday_settings), style = MaterialTheme.typography.titleLarge)
            Surface(shape = DaytessSpace.metric, color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    status.settings.forEach { (setting, checked) ->
                        val label = when (setting) {
                            BandSetting.SLEEP_MONITORING -> l(R.string.daytess_detailed_sleep_tracking)
                            BandSetting.STRESS_MONITORING -> l(R.string.daytess_track_stress_throughout_the_day)
                            BandSetting.MOVE_REMINDERS -> l(R.string.daytess_remind_me_to_move)
                            BandSetting.STRESS_REMINDERS -> l(R.string.daytess_remind_me_to_take_a_break)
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
            if (!editable) Text(l(R.string.daytess_connect_your_band_and_wait_for_sync_to_finish_before_changing_set),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (status.connection != Connection.UNPAIRED) HistoryAction(l(R.string.daytess_notifications), if (status.notificationAccess) l(R.string.daytess_choose_notifications_for_your_band)
            else l(R.string.daytess_grant_permission_on_your_phone), R.drawable.band_dashboard, colors) { if (demo || status.notificationAccess) openConfig(BandConfig.NOTIFICATIONS) else notifications() }
        if (status.connection != Connection.UNPAIRED) HistoryAction(l(R.string.daytess_calls_title), l(R.string.daytess_calls_summary), R.drawable.band_watch, colors) { configure(BandConfig.CALLS) }
        if (status.connection != Connection.UNPAIRED) HistoryAction(l(R.string.daytess_health_and_tracking), l(R.string.daytess_tracking_frequency_and_reminders), R.drawable.band_heart, colors) { openConfig(BandConfig.HEALTH) }
        if (status.connection != Connection.UNPAIRED) HistoryAction(l(R.string.daytess_all_band_settings), l(R.string.daytess_all_available_features), R.drawable.band_bar_chart, colors) { openConfig(BandConfig.ALL) }
        Surface(shape = DaytessSpace.metric, color = MaterialTheme.colorScheme.surface) {
            Column {
                Row(Modifier.fillMaxWidth().toggleable(state.status.autoSync, role = Role.Switch, onValueChange = setAutoSync)
                    .padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(l(R.string.daytess_auto_sync), style = MaterialTheme.typography.titleSmall)
                        Text(l(R.string.daytess_auto_sync_connected), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SoftToggle(state.status.autoSync, null, true)
                }
                Row(Modifier.fillMaxWidth().selectableGroup().padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to R.string.daytess_sync_one_hour, 3 to R.string.daytess_sync_three_hours, 5 to R.string.daytess_sync_five_hours).forEach { (hours, title) ->
                        val selected = state.status.syncPeriodHours == hours
                        Surface(shape = DaytessSpace.softControl,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.weight(1f).selectable(selected, role = Role.RadioButton, onClick = { if (!selected) setSyncPeriod(hours) })) {
                            Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                                Text(l(title), style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        HistoryAction(l(R.string.daytess_backup), l(R.string.daytess_save_to_a_file_or_restore), R.drawable.band_sync, colors) { configure(BandConfig.BACKUP) }
        if (status.connection == Connection.OFFLINE) TextButton(onClick = pair, shape = CircleShape) { Text(l(R.string.daytess_reconnect)) }
    }
    if (languageSheet) HomeSheet(l(R.string.daytess_language), { languageSheet = false }) {
        val language = LocalLanguageControl.current
        listOf("default" to l(R.string.daytess_language_system), "ru" to "Русский", "en" to "English").forEach { (code, title) ->
            val selected = language.selected == code
            Surface(onClick = { languageSheet = false; if (!selected) language.select(code) },
                shape = DaytessSpace.softControl,
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (selected) Text("✓", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    demoConfig?.let { DemoBandConfiguration(it, applications = { configure(BandConfig.NOTIFICATION_APPS) }) { demoConfig = null } }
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
