package app.daytess.android

import app.daytess.ui.l
import app.daytess.ui.R as UiR

import android.content.SharedPreferences
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.devices.VibrationPatternData
import nodomain.freeyourgadget.gadgetbridge.devices.xiaomi.XiaomiVibrationDataSource
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import app.daytess.ui.DeviceSettingsTheme
import app.daytess.ui.DeviceSettingsNotice
import androidx.compose.ui.platform.LocalContext
import nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi.services.XiaomiVibrationManager

class BandVibrationsActivity : AbstractGBActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val device = intent.getParcelableExtra<GBDevice>(GBDevice.EXTRA_DEVICE) ?: run { finish(); return }
        val source = XiaomiVibrationDataSource(this, device)
        val prefs = (application as GBApplication).scopedPrefs.getDeviceSpecificSharedPrefs(device.address)
        setContentView(ComposeView(this).apply { setContent { DeviceSettingsTheme {
            VibrationScreen(device, source, prefs, { finish() }) { message -> Toast.makeText(this@BandVibrationsActivity, message, Toast.LENGTH_SHORT).show() }
        } } })
        supportActionBar?.hide()
    }
}

@Composable
private fun VibrationScreen(device: GBDevice, source: XiaomiVibrationDataSource, prefs: SharedPreferences, back: () -> Unit, message: (String) -> Unit) {
    var revision by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<VibrationPatternData.PatternEntry?>(null) }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var received by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val demo = DemoBandSettings.isFixture(device)
    fun connected(): Boolean = !demo && (GBApplication.getContext() as GBApplication).deviceManager.devices
        .any { it.address == device.address && it.isInitialized && !it.isBusy }
    var available by remember { mutableStateOf(connected()) }
    DisposableEffect(context) {
        val broadcasts = androidx.localbroadcastmanager.content.LocalBroadcastManager.getInstance(context)
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
                available = connected()
                if (!available) {
                    received = false
                    feedback = null
                }
            }
        }
        broadcasts.registerReceiver(receiver, android.content.IntentFilter(GBDevice.ACTION_DEVICE_CHANGED))
        onDispose { broadcasts.unregisterReceiver(receiver) }
    }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == XiaomiVibrationManager.PREF_PATTERNS_RECEIVED) {
                revision++; busy = false; received = true
                feedback = l(UiR.string.daytess_vibration_received)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    LaunchedEffect(busy) { if (busy) { delay(12000); busy = false; feedback = l(UiR.string.daytess_vibration_timeout) } }
    val data = remember(revision) { runCatching { source.loadData() }.getOrNull() }
    val writable = device.deviceCoordinator.supportsCustomVibrationPatterns(device) && GBApplication.getPrefs().experimentalSettings()
    fun send(action: () -> Unit): Boolean {
        if (busy) return false
        if (!connected()) { available = false; feedback = l(UiR.string.daytess_vibration_offline); message(l(UiR.string.daytess_settings_failed_short)); return false }
        busy = true
        feedback = l(UiR.string.daytess_vibration_waiting)
        return try {
            action()
            message(l(UiR.string.daytess_request_sent_to_band))
            true
        } catch (_: RuntimeException) {
            busy = false
            feedback = l(UiR.string.daytess_could_not_send_request)
            message(l(UiR.string.daytess_settings_failed_short))
            false
        }
    }
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(painterResource(UiR.drawable.band_chevron_left), l(UiR.string.daytess_back), Modifier.size(20.dp)) }
                Text(l(UiR.string.daytess_vibration), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = { send { source.requestRefresh() } }, enabled = available && !busy) {
                    if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(painterResource(UiR.drawable.band_sync), l(UiR.string.daytess_refresh), Modifier.size(20.dp))
                }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    DeviceSettingsNotice(l(if (demo) UiR.string.daytess_settings_preview else if (available) UiR.string.daytess_settings_connected else UiR.string.daytess_settings_offline),
                        if (demo) l(UiR.string.daytess_vibration_demo) else if (!available) l(UiR.string.daytess_vibration_offline)
                        else feedback ?: l(UiR.string.daytess_vibration_empty_detail))
                }
                if (!writable && !demo) item { Text(l(UiR.string.daytess_vibration_read_only), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
                if (writable && !demo) item {
                    OutlinedButton(onClick = { adding = true }, enabled = available && !busy, modifier = Modifier.fillMaxWidth()) {
                        Text(l(UiR.string.daytess_add_pattern))
                    }
                }
                if (demo) return@LazyColumn
                if (data == null) item { Text(l(UiR.string.daytess_could_not_load_vibration_patterns), style = MaterialTheme.typography.bodyMedium) }
                else {
                    if (data.typeMappings.isEmpty() && data.customPatterns.isEmpty()) item {
                        Surface(shape = RoundedCornerShape(24.dp), color = colors.primaryContainer) {
                            Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(l(UiR.string.daytess_vibration_empty), style = MaterialTheme.typography.titleMedium)
                                Text(l(UiR.string.daytess_vibration_empty_detail), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                                if (available) TextButton(onClick = { send { source.requestRefresh() } }, enabled = !busy) { Text(l(UiR.string.daytess_refresh)) }
                            }
                        }
                    }
                    if (!received && (data.typeMappings.isNotEmpty() || data.customPatterns.isNotEmpty())) item {
                        Text(l(UiR.string.daytess_vibration_cached), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    }
                    items(data.typeMappings, key = { "type_${it.typeId}" }) { entry ->
                        Surface(shape = RoundedCornerShape(22.dp), color = colors.surfaceContainer) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(entry.typeName, style = MaterialTheme.typography.bodyLarge)
                                Text(entry.patternName, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                    if (data.customPatterns.isNotEmpty()) item { Text(l(UiR.string.daytess_custom_patterns), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall, color = colors.primary) }
                    items(data.customPatterns, key = { "pattern_${it.id}" }) { entry ->
                        Surface(shape = RoundedCornerShape(22.dp), color = colors.surfaceContainer) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) { Text(entry.name, style = MaterialTheme.typography.bodyLarge); Text(entry.typeName, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
                                    if (writable && entry.canDelete) IconButton(onClick = { deleting = entry }, enabled = available && !busy) { Icon(painterResource(UiR.drawable.band_delete), l(UiR.string.daytess_delete_pattern), Modifier.size(20.dp)) }
                                }
                                VibrationWave(entry.segments)
                            }
                        }
                    }
                }
            }
        }
    }
    deleting?.let { pattern ->
        AlertDialog(onDismissRequest = { deleting = null }, shape = RoundedCornerShape(28.dp), title = { Text(l(UiR.string.daytess_delete_1, pattern.name)) },
            text = { Text(l(UiR.string.daytess_vibration_delete_detail)) },
            confirmButton = { TextButton(onClick = { if (send { source.deletePattern(pattern.id) }) deleting = null }, enabled = available && !busy) { Text(l(UiR.string.daytess_delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(l(UiR.string.daytess_cancel)) } })
    }
    if (adding) NewVibration(source, { adding = false }) { name, type, segments ->
        if (send { source.addPattern(name, type, segments) }) adding = false
    }
}

@Composable
private fun VibrationWave(segments: List<VibrationPatternData.Segment>) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(40.dp)) {
        val total = segments.sumOf { it.durationMs.toLong().coerceAtLeast(1) }.coerceAtLeast(1)
        var left = 0f
        segments.forEach { segment ->
            val width = size.width * (segment.durationMs.toLong().coerceAtLeast(1).toDouble() / total).toFloat()
            val height = if (segment.on) size.height * (.35f + .65f * segment.strengthPercent.coerceIn(0, 100) / 100f) else 3.dp.toPx()
            drawRoundRect(if (segment.on) color.copy(alpha = .6f) else color.copy(alpha = .15f), Offset(left, (size.height - height) / 2),
                Size((width - 3.dp.toPx()).coerceAtLeast(1f), height), CornerRadius(4.dp.toPx()))
            left += width
        }
    }
}

private data class VibrationDraft(val on: Boolean = true, val ms: String = "200", val strength: Float = 60f)

@Composable
private fun NewVibration(source: XiaomiVibrationDataSource, close: () -> Unit, save: (String, Int, List<VibrationPatternData.Segment>) -> Unit) {
    var name by remember { mutableStateOf("") }
    val types = remember(source) { source.selectableNotificationTypeIds }
    var type by remember { mutableIntStateOf(types.firstOrNull() ?: 0) }
    var menu by remember { mutableStateOf(false) }
    val segments = remember { mutableStateListOf(VibrationDraft()) }
    val valid = name.isNotBlank() && segments.any { it.on } && segments.all { (it.ms.toIntOrNull() ?: 0) > 0 } && type != 0
    val preview = segments.map { VibrationPatternData.Segment(it.on, it.ms.toIntOrNull() ?: 200, it.strength.toInt()) }
    AlertDialog(onDismissRequest = close, shape = RoundedCornerShape(28.dp), title = { Text(l(UiR.string.daytess_new_pattern), style = MaterialTheme.typography.titleLarge) },
        text = {
            LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(l(UiR.string.daytess_name)) },
                    supportingText = { Text(l(UiR.string.daytess_vibration_name_required)) }, shape = RoundedCornerShape(16.dp)) }
                item { Box {
                    TextButton(onClick = { menu = true }) { Text(source.getNotificationTypeName(type)) }
                    DropdownMenu(menu, { menu = false }) { types.forEach { id -> DropdownMenuItem(text = { Text(source.getNotificationTypeName(id)) }, onClick = { type = id; menu = false }) } }
                } }
                item { VibrationWave(preview) }
                items(segments.size) { index ->
                    val segment = segments[index]
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(segment.on, { segments[index] = segment.copy(on = !segment.on) }, label = { Text(if (segment.on) l(UiR.string.daytess_pulse) else l(UiR.string.daytess_pause)) })
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { segments.removeAt(index) }) { Icon(painterResource(UiR.drawable.band_delete), l(UiR.string.daytess_delete_pattern_segment), Modifier.size(18.dp)) }
                            }
                            OutlinedTextField(segment.ms, { segments[index] = segment.copy(ms = it.filter(Char::isDigit)) }, label = { Text(l(UiR.string.daytess_duration_ms)) },
                                singleLine = true, isError = (segment.ms.toIntOrNull() ?: 0) <= 0, shape = RoundedCornerShape(14.dp),
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                            if (segment.on) {
                                Text(if (segment.strength.toInt() == 0) l(UiR.string.daytess_intensity_set_by_band) else l(UiR.string.daytess_intensity_1, segment.strength.toInt()), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall)
                                Slider(segment.strength, { segments[index] = segment.copy(strength = it) }, valueRange = 0f..100f)
                            }
                        }
                    }
                }
                item { TextButton(onClick = { segments.add(VibrationDraft(on = segments.lastOrNull()?.on != true)) }) { Text(l(UiR.string.daytess_pattern_segment)) } }
            }
        }, confirmButton = { TextButton(onClick = { save(name.trim(), type, preview) }, enabled = valid) { Text(l(UiR.string.daytess_save)) } },
        dismissButton = { TextButton(onClick = close) { Text(l(UiR.string.daytess_cancel)) } })
}
