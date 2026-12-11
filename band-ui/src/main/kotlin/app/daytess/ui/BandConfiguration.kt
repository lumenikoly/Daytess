package app.daytess.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.selection.toggleable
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
import app.daytess.api.*

internal fun alarmDays(mask: Int): String = when (mask) {
    0 -> l(R.string.daytess_once); 31 -> l(R.string.daytess_weekdays); 96 -> l(R.string.daytess_weekends); 127 -> l(R.string.daytess_every_day)
    else -> listOf(l(R.string.daytess_mon), l(R.string.daytess_tue), l(R.string.daytess_wed), l(R.string.daytess_thu), l(R.string.daytess_fri), l(R.string.daytess_sat), l(R.string.daytess_sun)).filterIndexed { i, _ -> mask and (1 shl i) != 0 }.joinToString(" · ")
}

@Composable
internal fun BandAlarmsScreen(status: BandStatus, editable: Boolean, message: String?,
                              dismiss: () -> Unit, save: (BandAlarm, Boolean) -> Boolean) {
    var editing by rememberSaveable(status.source) { mutableIntStateOf(-1) }
    var adding by rememberSaveable(status.source) { mutableStateOf(false) }
    var requested by rememberSaveable(status.source) { mutableStateOf(false) }
    val freeSlot = (0 until status.alarmSlots).firstOrNull { slot -> status.alarms.none { it.slot == slot } }
    val colors = categoryColors(Category.SLEEP)
    val scheme = MaterialTheme.colorScheme
    val alarms = status.alarms.sortedWith(compareBy<BandAlarm> { it.hour }.thenBy { it.minute })
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = scheme.background) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionIcon(R.drawable.band_chevron_left, l(R.string.daytess_back), dismiss)
                    Text(l(R.string.daytess_alarms), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    ActionIcon(R.drawable.band_add, l(R.string.daytess_add), { adding = true; editing = freeSlot ?: -1 },
                        enabled = editable && freeSlot != null)
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (status.source == DEMO_SOURCE) item {
                        DeviceSettingsNotice(l(R.string.daytess_settings_preview), l(R.string.daytess_alarm_preview))
                    }
                    if (!editable) item {
                        Text(l(R.string.daytess_connect_your_band_to_edit_alarms), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                    if (alarms.isEmpty()) item {
                        Surface(onClick = { adding = true; editing = freeSlot ?: -1 }, enabled = editable && freeSlot != null,
                            shape = DaytessSpace.metric, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(painterResource(R.drawable.band_nights_stay), null, Modifier.size(30.dp), tint = colors.accent)
                                Text(l(R.string.daytess_no_alarms_yet), style = MaterialTheme.typography.titleLarge, color = colors.text)
                                Text(l(R.string.daytess_add_an_alarm_to_your_band), style = MaterialTheme.typography.bodyMedium, color = colors.text)
                            }
                        }
                    }
                    items(alarms, key = { it.slot }) { alarm ->
                        Surface(shape = DaytessSpace.metric, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).clip(DaytessSpace.softControl).clickable(enabled = editable, role = Role.Button) {
                                    adding = false; editing = alarm.slot
                                }.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("%02d:%02d".format(alarm.hour, alarm.minute),
                                        style = MaterialTheme.typography.headlineLarge,
                                        color = colors.text.copy(alpha = if (alarm.enabled) 1f else .45f))
                                    Text(alarmDays(alarm.days), style = MaterialTheme.typography.bodyMedium, color = colors.text)
                                    if (alarm.smart) Text(l(R.string.daytess_smart_wake_up), style = MaterialTheme.typography.labelSmall, color = colors.accent)
                                }
                                SoftToggle(alarm.enabled, { requested = true; save(alarm.copy(enabled = it), false) }, editable, Category.SLEEP,
                                    l(R.string.daytess_alarm_02d_02d).format(alarm.hour, alarm.minute))
                            }
                        }
                    }
                    if (editable && freeSlot == null) item {
                        Text(l(R.string.daytess_all_alarm_slots_are_in_use), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    if (requested && !message.isNullOrBlank()) item {
                        Text(message, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (editing >= 0) {
            val original = status.alarms.find { it.slot == editing }
            val unchanged = remember(editing) { original } == original && adding == (original == null) && editing < status.alarmSlots
            AlarmEditor(original ?: BandAlarm(editing, 7, 30, 31), !adding, editable && unchanged, status.smartAlarm,
                notice = when {
                    !unchanged -> l(R.string.daytess_alarm_changed)
                    !editable -> l(R.string.daytess_settings_offline_detail)
                    status.source == DEMO_SOURCE -> l(R.string.daytess_alarm_preview)
                    else -> null
                },
                dismiss = { editing = -1 }, save = { alarm, delete ->
                    requested = true
                    save(alarm, delete).also { if (it) editing = -1 }
                })
        }
    }
}

@Composable
private fun AlarmEditor(initial: BandAlarm, existing: Boolean, editable: Boolean, smartSupported: Boolean,
                        notice: String?, dismiss: () -> Unit, save: (BandAlarm, Boolean) -> Boolean) {
    var hour by rememberSaveable(initial.slot) { mutableIntStateOf(initial.hour) }
    var minute by rememberSaveable(initial.slot) { mutableIntStateOf(initial.minute) }
    var days by rememberSaveable(initial.slot) { mutableIntStateOf(initial.days) }
    var smart by rememberSaveable(initial.slot) { mutableStateOf(initial.smart) }
    var confirmDelete by rememberSaveable(initial.slot) { mutableStateOf(false) }
    var failed by rememberSaveable(initial.slot) { mutableStateOf(false) }
    val colors = categoryColors(Category.SLEEP)
    HomeSheet(if (existing) l(R.string.daytess_alarm) else l(R.string.daytess_new_alarm), dismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (notice != null) Text(notice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AlarmTimeWheels(hour, minute, editable, { hour = it }, { minute = it })
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(l(R.string.daytess_repeat), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(alarmDays(days), style = MaterialTheme.typography.labelSmall, color = colors.text)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(l(R.string.daytess_mon), l(R.string.daytess_tue), l(R.string.daytess_wed), l(R.string.daytess_thu), l(R.string.daytess_fri), l(R.string.daytess_sat), l(R.string.daytess_sun)).forEachIndexed { index, label ->
                    val checked = days and (1 shl index) != 0
                    Box(Modifier.weight(1f).clip(CircleShape).background(if (checked) colors.accent else colors.surface)
                        .toggleable(checked, enabled = editable, role = Role.Checkbox) { days = days xor (1 shl index) }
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
            if (failed) Text(l(R.string.daytess_could_not_save_alarm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (existing) ActionIcon(R.drawable.band_delete, l(R.string.daytess_delete_alarm), { confirmDelete = true },
                    enabled = editable, destructive = true)
                Button(onClick = { failed = !save(initial.copy(hour = hour, minute = minute, days = days, smart = smart,
                    enabled = if (existing) initial.enabled else true), false) }, enabled = editable,
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp), shape = CircleShape) { Text(l(R.string.daytess_save)) }
            }
        }
    }
    if (confirmDelete && editable) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(l(R.string.daytess_confirm_delete_alarm, "%02d:%02d".format(initial.hour, initial.minute))) },
        confirmButton = {
            TextButton(onClick = { confirmDelete = false; failed = !save(initial, true) }) {
                Text(l(R.string.daytess_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(l(R.string.daytess_cancel)) } }
    )
}
