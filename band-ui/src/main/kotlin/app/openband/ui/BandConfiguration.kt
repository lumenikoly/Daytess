package app.openband.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.openband.api.*

internal fun alarmDays(mask: Int): String = when (mask) {
    0 -> l(R.string.daytess_once); 31 -> l(R.string.daytess_weekdays); 96 -> l(R.string.daytess_weekends); 127 -> l(R.string.daytess_every_day)
    else -> listOf(l(R.string.daytess_mon), l(R.string.daytess_tue), l(R.string.daytess_wed), l(R.string.daytess_thu), l(R.string.daytess_fri), l(R.string.daytess_sat), l(R.string.daytess_sun)).filterIndexed { i, _ -> mask and (1 shl i) != 0 }.joinToString(" · ")
}

@Composable
internal fun BandAlarms(status: BandStatus, editable: Boolean, save: (BandAlarm, Boolean) -> Unit) {
    if (status.alarmSlots <= 0) return
    var editing by rememberSaveable(status.source) { mutableIntStateOf(-1) }
    var adding by rememberSaveable(status.source) { mutableStateOf(false) }
    val freeSlot = (0 until status.alarmSlots).firstOrNull { slot -> status.alarms.none { it.slot == slot } }
    val colors = categoryColors(Category.SLEEP)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(l(R.string.daytess_alarms) + if (status.alarms.size > 2) " · ${status.alarms.size}" else "", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { adding = true; editing = freeSlot ?: -1 }, enabled = editable && freeSlot != null) { Text(l(R.string.daytess_add)) }
        }
        if (status.alarms.isEmpty()) Surface(onClick = { adding = true; editing = freeSlot ?: -1 }, enabled = editable && freeSlot != null,
            shape = DaytessSpace.metric, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(l(R.string.daytess_no_alarms_yet), style = MaterialTheme.typography.titleMedium)
                Text(l(R.string.daytess_add_an_alarm_to_your_band), style = MaterialTheme.typography.bodySmall, color = colors.text)
            }
        }
        val listScroll = rememberScrollState()
        Column(Modifier.fillMaxWidth().heightIn(max = 232.dp).verticalScroll(listScroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        status.alarms.sortedWith(compareBy<BandAlarm> { it.hour }.thenBy { it.minute }).forEach { alarm ->
            Surface(shape = DaytessSpace.metric, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clip(DaytessSpace.softControl).clickable(enabled = editable, role = Role.Button) {
                        adding = false; editing = alarm.slot
                    }.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("%02d:%02d".format(alarm.hour, alarm.minute), style = MaterialTheme.typography.headlineMedium,
                            color = colors.text.copy(alpha = if (alarm.enabled) 1f else .45f))
                        Text(alarmDays(alarm.days), style = MaterialTheme.typography.bodySmall, color = colors.text)
                    }
                    SoftToggle(alarm.enabled, { save(alarm.copy(enabled = it), false) }, editable, Category.SLEEP,
                        l(R.string.daytess_alarm_02d_02d).format(alarm.hour, alarm.minute))
                }
            }
        }
        }
        if (listScroll.maxValue > 0) LinearProgressIndicator(progress = { listScroll.value.toFloat() / listScroll.maxValue },
            modifier = Modifier.fillMaxWidth().height(2.dp), color = colors.medium, trackColor = colors.surface, drawStopIndicator = {})
        if (!editable) Text(l(R.string.daytess_connect_your_band_to_edit_alarms), style = MaterialTheme.typography.bodySmall)
        else if (freeSlot == null) Text(l(R.string.daytess_all_alarm_slots_are_in_use), style = MaterialTheme.typography.bodySmall)
    }
    if (editing >= 0) {
        val original = status.alarms.find { it.slot == editing }
        AlarmEditor(original ?: BandAlarm(editing, 7, 30, 31), !adding, editable, status.smartAlarm,
            dismiss = { editing = -1 }, save = { alarm, delete -> save(alarm, delete); editing = -1 })
    }
}

@Composable
private fun AlarmEditor(initial: BandAlarm, existing: Boolean, editable: Boolean, smartSupported: Boolean,
                        dismiss: () -> Unit, save: (BandAlarm, Boolean) -> Unit) {
    var hour by rememberSaveable(initial.slot) { mutableIntStateOf(initial.hour) }
    var minute by rememberSaveable(initial.slot) { mutableIntStateOf(initial.minute) }
    var days by rememberSaveable(initial.slot) { mutableIntStateOf(initial.days) }
    var smart by rememberSaveable(initial.slot) { mutableStateOf(initial.smart) }
    val colors = categoryColors(Category.SLEEP)
    HomeSheet(if (existing) l(R.string.daytess_alarm) else l(R.string.daytess_new_alarm), dismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AlarmTimeWheels(hour, minute, editable, { hour = it }, { minute = it })
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(l(R.string.daytess_repeat), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(alarmDays(days), style = MaterialTheme.typography.labelSmall, color = colors.text)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(l(R.string.daytess_mon), l(R.string.daytess_tue), l(R.string.daytess_wed), l(R.string.daytess_thu), l(R.string.daytess_fri), l(R.string.daytess_sat), l(R.string.daytess_sun)).forEachIndexed { index, label ->
                    val checked = days and (1 shl index) != 0
                    Box(Modifier.weight(1f).clip(CircleShape).background(if (checked) colors.accent else colors.surface)
                        .selectable(checked, enabled = editable, role = Role.Checkbox) { days = days xor (1 shl index) }
                        .heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
                        Text(label, style = MaterialTheme.typography.labelSmall,
                            color = if (checked) MaterialTheme.colorScheme.surface else colors.text)
                    }
                }
            }
            if (smartSupported) Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(l(R.string.daytess_smart_wake_up), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                SoftToggle(smart, { smart = it }, editable, Category.SLEEP, l(R.string.daytess_smart_wake_up))
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (existing) ActionIcon(R.drawable.band_delete, l(R.string.daytess_delete_alarm), { save(initial, true) },
                    enabled = editable, destructive = true)
                Button(onClick = { save(initial.copy(hour = hour, minute = minute, days = days, smart = smart,
                    enabled = if (existing) initial.enabled else true), false) }, enabled = editable,
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp), shape = CircleShape) { Text(l(R.string.daytess_save)) }
            }
        }
    }
}
@Composable
internal fun DemoBandConfiguration(section: BandConfig, applications: () -> Unit, dismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("daytess_demo_band", 0) }
    val colors = categoryColors(Category.DEVICE)
    val title = when (section) { BandConfig.DISPLAY -> l(R.string.daytess_display_and_gestures); BandConfig.HEALTH -> l(R.string.daytess_health_and_tracking)
        BandConfig.QUIET -> l(R.string.daytess_quiet_mode); BandConfig.NOTIFICATIONS -> l(R.string.daytess_notifications); BandConfig.ALARMS -> l(R.string.daytess_alarms); else -> l(R.string.daytess_band_settings) }
    HomeSheet(title, dismiss) {
        @Composable fun group(label: String, subtitle: String, icon: Int, content: @Composable ColumnScope.() -> Unit) {
            if (section != BandConfig.ALL) { Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content); return }
            var expanded by rememberSaveable(label) { mutableStateOf(false) }
            Surface(shape = DaytessSpace.metric, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.animateContentSize()) {
                    Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(38.dp).clip(CircleShape).background(colors.surface), contentAlignment = Alignment.Center) {
                            Icon(painterResource(icon), null, Modifier.size(19.dp), colors.accent)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(label, style = MaterialTheme.typography.titleSmall)
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(painterResource(R.drawable.band_chevron_left), if (expanded) l(R.string.daytess_collapse) else l(R.string.daytess_expand),
                            Modifier.size(15.dp).graphicsLayer { rotationZ = if (expanded) 90f else -90f }, colors.text)
                    }
                    if (expanded) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
                }
            }
        }
        @Composable fun toggle(key: String, label: String, default: Boolean = true) {
            var value by remember { mutableStateOf(prefs.getBoolean(key, default)) }
            Surface(onClick = { value = !value; prefs.edit().putBoolean(key, value).apply() }, shape = DaytessSpace.softControl,
                color = colors.surface.copy(alpha = .45f), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    SoftToggle(value, null)
                }
            }
        }
        @Composable fun choice(key: String, label: String, choices: List<String>, default: Int = 0) {
            var value by remember { mutableIntStateOf(prefs.getInt(key, default).coerceIn(0, choices.lastIndex)) }
            var expanded by remember { mutableStateOf(false) }
            Surface(shape = DaytessSpace.softControl, color = colors.surface.copy(alpha = .45f), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.animateContentSize()) {
                    Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                            Text(choices[value], style = MaterialTheme.typography.labelMedium, color = colors.text)
                        }
                        Icon(painterResource(R.drawable.band_chevron_left), if (expanded) l(R.string.daytess_collapse_options) else l(R.string.daytess_choose_a_value),
                            Modifier.size(15.dp).graphicsLayer { rotationZ = if (expanded) 90f else -90f }, colors.text)
                    }
                    if (expanded) Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        choices.forEachIndexed { index, text ->
                            Row(Modifier.fillMaxWidth().clip(DaytessSpace.softControl)
                                .background(if (value == index) colors.accent.copy(alpha = .14f) else MaterialTheme.colorScheme.surface)
                                .selectable(value == index, role = Role.RadioButton) {
                                    value = index; prefs.edit().putInt(key, index).apply(); expanded = false
                                }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = colors.text)
                                if (value == index) Text("✓", style = MaterialTheme.typography.titleMedium, color = colors.accent)
                            }
                        }
                    }
                }
            }
        }
        @Composable fun scheduleTime(key: String, label: String, hour: Int) {
            var value by remember { mutableStateOf(prefs.getString(key, "%02d:00".format(hour))!!) }
            var editing by remember { mutableStateOf(false) }
            Surface(onClick = { editing = true }, shape = DaytessSpace.softControl, color = colors.surface.copy(alpha = .45f), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(value, style = MaterialTheme.typography.titleMedium, color = colors.text)
                }
            }
            if (editing) {
                val parts = value.split(':')
                var pickedHour by remember { mutableIntStateOf(parts[0].toInt()) }
                var pickedMinute by remember { mutableIntStateOf(parts[1].toInt()) }
                AlertDialog(onDismissRequest = { editing = false }, title = { Text(label, style = MaterialTheme.typography.titleLarge) },
                    text = { AlarmTimeWheels(pickedHour, pickedMinute, true, { pickedHour = it }, { pickedMinute = it }) },
                    confirmButton = { TextButton(onClick = { value = "%02d:%02d".format(pickedHour, pickedMinute)
                        prefs.edit().putString(key, value).apply(); editing = false }) { Text(l(R.string.daytess_done)) } },
                    dismissButton = { ActionIcon(R.drawable.band_close, l(R.string.daytess_cancel), { editing = false }) })
            }
        }
        if (section == BandConfig.DISPLAY || section == BandConfig.ALL) group(l(R.string.daytess_display_and_gestures), l(R.string.daytess_brightness_and_wake_up), R.drawable.band_watch) {
            toggle("auto_brightness", l(R.string.daytess_automatic_brightness))
            var brightness by remember { mutableFloatStateOf(prefs.getFloat("brightness", .7f)) }
            Surface(shape = DaytessSpace.softControl, color = colors.surface.copy(alpha = .45f)) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(l(R.string.daytess_brightness), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${(brightness * 100).roundToInt()} %", style = MaterialTheme.typography.labelMedium, color = colors.text)
                    }
                    Slider(brightness, { brightness = it }, onValueChangeFinished = { prefs.edit().putFloat("brightness", brightness).apply() },
                        colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent, inactiveTrackColor = colors.medium.copy(alpha = .3f)))
                }
            }
            toggle("lift", l(R.string.daytess_raise_to_wake))
            toggle("always_on", l(R.string.daytess_always_on_display), false)
            choice("timeout", l(R.string.daytess_screen_timeout), listOf(l(R.string.daytess_text_5_seconds), l(R.string.daytess_text_10_seconds), l(R.string.daytess_text_15_seconds)), 1)
        }
        if (section == BandConfig.QUIET || section == BandConfig.ALL) group(l(R.string.daytess_quiet_mode), l(R.string.daytess_do_not_disturb_and_schedule), R.drawable.band_nights_stay) {
            choice("dnd", l(R.string.daytess_do_not_disturb), listOf(l(R.string.daytess_off), l(R.string.daytess_always), l(R.string.daytess_during_sleep), l(R.string.daytess_scheduled)), 2)
            scheduleTime("dnd_start", l(R.string.daytess_start), 22)
            scheduleTime("dnd_end", l(R.string.daytess_end), 7)
            toggle("dnd_lift", l(R.string.daytess_dim_the_screen_in_quiet_mode))
        }
        if (section == BandConfig.NOTIFICATIONS || section == BandConfig.ALL) group(l(R.string.daytess_notifications), l(R.string.daytess_calls_messages_and_connection), R.drawable.band_dashboard) {
            Surface(onClick = applications, shape = DaytessSpace.softControl, color = colors.surface.copy(alpha = .45f), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(l(R.string.daytess_apps), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Icon(painterResource(R.drawable.band_chevron_left), l(R.string.daytess_choose_apps), Modifier.size(15.dp).graphicsLayer { rotationZ = 180f })
                }
            }
            toggle("messages", l(R.string.daytess_messages_and_apps))
            toggle("calls", l(R.string.daytess_incoming_calls))
            toggle("wake_notifications", l(R.string.daytess_wake_screen_for_notifications))
            toggle("disconnect", l(R.string.daytess_alert_when_disconnected), false)
        }
        if (section == BandConfig.HEALTH || section == BandConfig.ALL) group(l(R.string.daytess_health_and_tracking), l(R.string.daytess_tracking_throughout_the_day), R.drawable.band_heart) {
            choice("pulse_interval", l(R.string.daytess_heart_rate_tracking), listOf(l(R.string.daytess_every_minute), l(R.string.daytess_every_5_minutes), l(R.string.daytess_every_10_minutes), l(R.string.daytess_every_30_minutes)), 1)
            toggle("oxygen", l(R.string.daytess_track_oxygen_during_sleep))
            toggle("workout_detection", l(R.string.daytess_detect_workouts))
            toggle("breathing", l(R.string.daytess_advanced_breathing_monitoring), false)
        }
        if (section == BandConfig.ALL) group(l(R.string.daytess_everyday_settings), l(R.string.daytess_wrist_time_and_units), R.drawable.band_bar_chart) {
            choice("wrist", l(R.string.daytess_wearing_wrist), listOf(l(R.string.daytess_left), l(R.string.daytess_right)))
            choice("clock_format", l(R.string.daytess_time_format), listOf(l(R.string.daytess_text_24_hour), l(R.string.daytess_text_12_hour)))
            choice("units", l(R.string.daytess_distance), listOf(l(R.string.daytess_kilometres), l(R.string.daytess_miles)))
        }
    }
}
