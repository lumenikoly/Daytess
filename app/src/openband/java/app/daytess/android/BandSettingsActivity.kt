package app.daytess.android

import app.daytess.ui.l
import app.daytess.ui.R as UiR

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.Image
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.preference.*
import com.mobeta.android.dslv.DragSortListPreference
import androidx.recyclerview.widget.RecyclerView
import app.daytess.ui.DeviceSettingsTheme
import app.daytess.ui.DeviceSettingsToggle
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsActivity
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSpecificSettingsFragment

/** Keep the coordinator's actual preferences and command handlers; replace their presentation. */
class BandSettingsActivity : DeviceSettingsActivity() {
    override fun newFragment(): PreferenceFragmentCompat = BandSettingsFragment().apply {
        arguments = super.newFragment().arguments
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        findViewById<View>(nodomain.freeyourgadget.gadgetbridge.R.id.settings_container)?.let {
            (it.parent as? View)?.let { parent ->
                (parent.layoutParams as? ViewGroup.MarginLayoutParams)?.apply { setMargins(0, 0, 0, 0); parent.layoutParams = this }
            }
        }
    }
}

class BandSettingsFragment : DeviceSpecificSettingsFragment() {
    private var revision by mutableIntStateOf(0)
    private var editor by mutableStateOf<Preference?>(null)
    private var information by mutableStateOf<Preference?>(null)
    private var routed = false
    private var observedAdapter: RecyclerView.Adapter<*>? = null
    override fun onResume() {
        super.onResume()
        revision++
    }
    override fun notifyPreferenceChanged(preferenceKey: String) {
        if (!DemoBandSettings.isFixture(getDevice())) super.notifyPreferenceChanged(preferenceKey)
    }
    private val observer = object : RecyclerView.AdapterDataObserver() {
        override fun onChanged() { revision++ }
        override fun onItemRangeChanged(start: Int, count: Int) { revision++ }
        override fun onItemRangeInserted(start: Int, count: Int) { revision++ }
        override fun onItemRangeRemoved(start: Int, count: Int) { revision++ }
        override fun onItemRangeMoved(from: Int, to: Int, count: Int) { revision++ }
    }
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val native = super.onCreateView(inflater, container, state)
        return FrameLayout(requireContext()).apply {
            addView(native, FrameLayout.LayoutParams(-1, -1))
            native.visibility = View.INVISIBLE
            addView(ComposeView(context).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setContent { DeviceSettingsTheme { this@BandSettingsFragment.SettingsContent() } }
            }, FrameLayout.LayoutParams(-1, -1))
        }
    }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (DemoBandSettings.isFixture(getDevice())) {
            // This handler sends directly, bypassing notifyPreferenceChanged.
            findPreference<Preference>("phone_silent_mode")?.setOnPreferenceChangeListener { _, _ -> true }
        }
        view.post {
            if (this.view == null) return@post
            observedAdapter = listView.adapter
            observedAdapter?.registerAdapterDataObserver(observer)
            revision++
            if (!routed && savedInstanceState == null && arguments?.containsKey(ARG_PREFERENCE_ROOT) != true) {
                routed = true
                val keys = when (requireActivity().intent.getStringExtra("daytess_section")) {
                    "HEALTH" -> listOf("pref_screen_health", "pref_screen_heartrate_monitoring", "heartrate_monitoring_key")
                    "NOTIFICATIONS" -> listOf("pref_screen_calls_and_notifications", "pref_screen_notifications")
                    "DISPLAY" -> listOf("pref_screen_display")
                    "QUIET" -> listOf("pref_screen_do_not_disturb", "prefs_sleep_mode_schedule", "pref_screen_sound")
                    else -> emptyList()
                }
                keys.firstNotNullOfOrNull { findPreference<Preference>(it) as? PreferenceScreen }?.let {
                    (requireActivity() as BandSettingsActivity).onPreferenceStartScreen(this, it)
                }
            }
        }
    }
    override fun onDestroyView() {
        observedAdapter?.unregisterAdapterDataObserver(observer)
        observedAdapter = null
        editor = null
        super.onDestroyView()
    }
    override fun onDisplayPreferenceDialog(preference: Preference) {
        if (preference is ListPreference || preference is MultiSelectListPreference || preference is EditTextPreference ||
            preference is nodomain.freeyourgadget.gadgetbridge.util.XTimePreference) editor = preference
        else super.onDisplayPreferenceDialog(preference)
    }
    private fun rows(group: PreferenceGroup): List<Preference> = buildList {
        for (i in 0 until group.preferenceCount) {
            val p = group.getPreference(i)
            if (!p.isVisible || p.key == "searchPreference") continue
            add(p)
            if (p is PreferenceGroup && p !is PreferenceScreen) addAll(rows(p))
        }
    }
    @Composable private fun SettingsContent() {
        val version = revision
        val screen = preferenceScreen ?: return
        val entries = remember(screen, version) { rows(screen) }
        val advanced = if (screen.key.isNullOrBlank()) entries.filter { it.key in advancedSettingsKeys } else emptyList()
        var advancedExpanded by rememberSaveable { mutableStateOf(false) }
        val scheme = MaterialTheme.colorScheme
        Surface(Modifier.fillMaxSize(), color = scheme.background) {
            Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(scheme.primaryContainer.copy(alpha = .45f), scheme.background)))
                    .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { requireActivity().onBackPressedDispatcher.onBackPressed() }) {
                        Icon(painterResource(UiR.drawable.band_chevron_left), l(UiR.string.daytess_back), Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(settingsTitle(screen), style = MaterialTheme.typography.titleLarge)
                    }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (screen.key in listOf("pref_screen_notifications", "pref_screen_calls_and_notifications") || screen.key == null) {
                        item {
                            Surface(onClick = { startActivity(android.content.Intent(requireContext(), BandQuietHoursActivity::class.java)
                                .putExtra("demo", DemoBandSettings.isFixture(getDevice()))) },
                                shape = RoundedCornerShape(22.dp), color = scheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Icon(painterResource(UiR.drawable.band_nights_stay), null, Modifier.size(22.dp))
                                    Text(l(UiR.string.daytess_quiet_title), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                    Icon(painterResource(UiR.drawable.band_chevron_left), null, Modifier.size(15.dp).graphicsLayer { rotationZ = 180f })
                                }
                            }
                        }
                        item {
                            Surface(onClick = { startActivity(android.content.Intent(requireContext(), NotificationAppsActivity::class.java)
                                .putExtra("demo", DemoBandSettings.isFixture(getDevice()))) },
                                shape = RoundedCornerShape(22.dp), color = scheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(l(UiR.string.daytess_apps), style = MaterialTheme.typography.bodyLarge)
                                        Text(l(UiR.string.daytess_choose_notification_apps), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                    }
                                    Icon(painterResource(UiR.drawable.band_chevron_left), null, Modifier.size(15.dp).graphicsLayer { rotationZ = 180f })
                                }
                            }
                        }
                    }
                    if (screen.key in listOf("pref_screen_notifications", "pref_screen_calls_and_notifications") || screen.key == null) {
                        item {
                            Surface(onClick = { startActivity(android.content.Intent(requireContext(), CallsActivity::class.java)) },
                                shape = RoundedCornerShape(22.dp), color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(l(UiR.string.daytess_calls_title), style = MaterialTheme.typography.bodyLarge)
                                    Text(l(UiR.string.daytess_calls_summary), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    items(entries.filterNot { it in advanced }) { pref ->
                        if (pref is PreferenceCategory) Text(pref.title?.toString().orEmpty(), Modifier.padding(top = 16.dp, bottom = 4.dp),
                            style = MaterialTheme.typography.titleSmall, color = scheme.primary)
                        else SettingRow(pref, version)
                    }
                    if (advanced.isNotEmpty()) {
                        item {
                            Surface(onClick = { advancedExpanded = !advancedExpanded }, shape = RoundedCornerShape(22.dp),
                                color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(l(UiR.string.daytess_more_settings), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                    Icon(painterResource(UiR.drawable.band_chevron_left), if (advancedExpanded) l(UiR.string.daytess_collapse) else l(UiR.string.daytess_expand),
                                        Modifier.size(16.dp).graphicsLayer { rotationZ = if (advancedExpanded) 90f else -90f })
                                }
                            }
                        }
                        if (advancedExpanded) items(advanced) { pref -> SettingRow(pref, version) }
                    }
                }
            }
        }
        editor?.let { pref -> key(pref) { Editor(pref) } }
        information?.let { pref ->
            AlertDialog(onDismissRequest = { information = null }, shape = RoundedCornerShape(28.dp),
                title = { Text(settingsTitle(pref), style = MaterialTheme.typography.titleLarge) },
                text = { Text(pref.summary?.toString().orEmpty(), style = MaterialTheme.typography.bodyMedium) },
                confirmButton = { IconButton(onClick = { information = null }) { Icon(painterResource(UiR.drawable.band_close), l(UiR.string.daytess_close), Modifier.size(20.dp)) } })
        }
    }
    @Composable private fun SettingRow(pref: Preference, version: Int) {
        val colors = MaterialTheme.colorScheme
        val hint = pref.key?.endsWith("_permission_hint") == true
        val hardwareOnly = DemoBandSettings.isFixture(getDevice()) && pref.key in setOf(
            "pref_xiaomi_vibration_patterns", "canned_messages_dismisscall_send", "canned_messages_generic_send", "reprocess_activity_files")
        val summary = when {
            pref.key == "phone_silent_mode" && pref is ListPreference -> phoneSoundLabel(pref.value)
            hardwareOnly -> l(UiR.string.daytess_connect_your_band_to_save)
            hint -> l(UiR.string.daytess_grant_on_phone)
            pref.key == "navigation_update_rate" && pref is EditTextPreference -> pref.text?.toLongOrNull()?.let {
                java.math.BigDecimal.valueOf(it).movePointLeft(3).stripTrailingZeros().toPlainString().replace('.', ',') + l(UiR.string.daytess_s)
            }.orEmpty()
            else -> pref.summary?.toString().orEmpty()
        }
        val valueSummary = pref is ListPreference || pref is MultiSelectListPreference || pref is EditTextPreference ||
            pref is SeekBarPreference || pref is nodomain.freeyourgadget.gadgetbridge.util.XTimePreference
        val explanation = !hint && !valueSummary && summary.length > 44
        Surface(onClick = {
            if (pref.key == "pref_xiaomi_vibration_patterns") startActivity(android.content.Intent(requireContext(), BandVibrationsActivity::class.java)
                .putExtra(nodomain.freeyourgadget.gadgetbridge.impl.GBDevice.EXTRA_DEVICE, getDevice()))
            else pref.performClick()
            revision++
        }, enabled = pref.isEnabled && pref.isSelectable && !hardwareOnly,
            shape = RoundedCornerShape(22.dp), color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (pref is PreferenceScreen) pref.icon?.let { icon ->
                        val bitmap = remember(pref, icon) { icon.toBitmap(64, 64).asImageBitmap() }
                        Surface(shape = RoundedCornerShape(14.dp), color = colors.primaryContainer.copy(alpha = .65f)) {
                            Image(bitmap, null, Modifier.padding(10.dp).size(21.dp), colorFilter = ColorFilter.tint(colors.primary))
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(settingsTitle(pref), style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurface.copy(alpha = if (pref.isEnabled) 1f else .5f))
                        if (summary.isNotBlank() && !explanation) Text(summary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    if (explanation || (valueSummary && summary.length > 60)) IconButton(onClick = { information = pref }, Modifier.size(36.dp)) {
                        Icon(painterResource(nodomain.freeyourgadget.gadgetbridge.R.drawable.ic_info), l(UiR.string.daytess_details), Modifier.size(19.dp), tint = colors.primary)
                    }
                    when (pref) {
                        is TwoStatePreference -> DeviceSettingsToggle(pref.isChecked, { pref.performClick(); revision++ }, pref.isEnabled, settingsTitle(pref))
                        is SeekBarPreference -> Text(pref.value.toString(), style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        else -> if (pref.isSelectable) Icon(painterResource(UiR.drawable.band_chevron_left), null,
                            Modifier.size(15.dp).graphicsLayer { rotationZ = 180f }, tint = colors.onSurfaceVariant)
                    }
                }
                if (pref is SeekBarPreference) {
                    var value by remember(pref, version) { mutableFloatStateOf(pref.value.toFloat()) }
                    if (pref.max > pref.min) Slider(value, { value = it }, enabled = pref.isEnabled,
                        valueRange = pref.min.toFloat()..pref.max.toFloat(), onValueChangeFinished = {
                            val next = value.toInt()
                            if (pref.callChangeListener(next)) pref.value = next
                            revision++
                        })
                }
            }
        }
    }
    @Composable private fun Editor(pref: Preference) {
        val inputColor = MaterialTheme.colorScheme.onSurface.toArgb()
        val inputFill = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
        val inputStroke = MaterialTheme.colorScheme.outlineVariant.toArgb()
        var selected by remember { mutableStateOf((pref as? MultiSelectListPreference)?.values?.toSet().orEmpty()) }
        val orderedPref = pref as? DragSortListPreference
        val initialOrder = remember(pref) { orderedPref?.value?.split(',')?.filter(String::isNotEmpty).orEmpty() }
        var order by remember { mutableStateOf((initialOrder + orderedPref?.entryValues.orEmpty().map(CharSequence::toString)).distinct()) }
        var orderedSelection by remember { mutableStateOf(initialOrder.toSet()) }
        var text by remember { mutableStateOf((pref as? EditTextPreference)?.text.orEmpty()) }
        var time by remember { mutableStateOf((pref as? nodomain.freeyourgadget.gadgetbridge.util.XTimePreference)?.prefValue ?: "07:00") }
        fun changed(value: Any, save: () -> Unit) {
            if (!pref.isEnabled) { editor = null; return }
            if (pref.callChangeListener(value)) { save(); editor = null; revision++ }
        }
        AlertDialog(onDismissRequest = { editor = null }, shape = RoundedCornerShape(28.dp),
            title = { Text(when (pref.key) {
                "navigation_update_rate" -> l(UiR.string.daytess_interval_ms)
                "phone_silent_mode" -> settingsTitle(pref)
                else -> pref.dialogTitle()
            }, style = MaterialTheme.typography.titleLarge) },
            text = {
                when (pref) {
                    is DragSortListPreference -> LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(order, key = { it }) { value ->
                            val index = order.indexOf(value)
                            val entryIndex = pref.entryValues.indexOfFirst { it.toString() == value }
                            if (entryIndex >= 0) Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(pref.entries[entryIndex].toString(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    IconButton(onClick = {
                                        order = order.toMutableList().apply { add(index - 1, removeAt(index)) }
                                    }, enabled = index > 0) {
                                        Icon(painterResource(UiR.drawable.band_chevron_left), l(UiR.string.daytess_up), Modifier.size(14.dp).graphicsLayer { rotationZ = 90f })
                                    }
                                    IconButton(onClick = {
                                        order = order.toMutableList().apply { add(index + 1, removeAt(index)) }
                                    }, enabled = index < order.lastIndex) {
                                        Icon(painterResource(UiR.drawable.band_chevron_left), l(UiR.string.daytess_down), Modifier.size(14.dp).graphicsLayer { rotationZ = -90f })
                                    }
                                    DeviceSettingsToggle(value in orderedSelection, {
                                        orderedSelection = if (it) orderedSelection + value else orderedSelection - value
                                    }, true)
                                }
                            }
                        }
                    }
                    is ListPreference -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(pref.entries.indices.toList()) { index ->
                            val value = pref.entryValues[index].toString()
                            Surface(onClick = { changed(value) { pref.value = value } }, shape = RoundedCornerShape(16.dp),
                                color = if (pref.value == value) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (pref.key == "phone_silent_mode") phoneSoundLabel(value) else pref.entries[index].toString(), Modifier.weight(1f))
                                    if (pref.value == value) Text("✓", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    is MultiSelectListPreference -> LazyColumn {
                        items(pref.entries.indices.toList()) { index ->
                            val value = pref.entryValues[index].toString()
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(pref.entries[index].toString(), Modifier.weight(1f))
                                DeviceSettingsToggle(value in selected, { selected = if (it) selected + value else selected - value }, true)
                            }
                        }
                    }
                    is EditTextPreference -> androidx.compose.ui.viewinterop.AndroidView(factory = { context ->
                        android.widget.EditText(context).apply {
                            setText(text)
                            setTextColor(inputColor)
                            textSize = 16f
                            val density = resources.displayMetrics.density
                            setPadding((16 * density).toInt(), (12 * density).toInt(), (16 * density).toInt(), (12 * density).toInt())
                            background = android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = 16 * density
                                setColor(inputFill)
                                setStroke(density.toInt().coerceAtLeast(1), inputStroke)
                            }
                            androidx.preference.DaytessEditTextBinding.bind(pref, this)
                            addTextChangedListener(object : android.text.TextWatcher {
                                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { text = s.toString() }
                                override fun afterTextChanged(s: android.text.Editable?) {}
                            })
                        }
                    }, modifier = Modifier.fillMaxWidth())
                    is nodomain.freeyourgadget.gadgetbridge.util.XTimePreference -> {
                        val parts = time.split(':')
                        app.daytess.ui.DeviceSettingsTime(parts[0].toInt(), parts[1].toInt(), { time = "%02d:%s".format(it, parts[1]) },
                            { time = "%s:%02d".format(parts[0], it) })
                    }
                }
            },
            confirmButton = {
                if (pref !is ListPreference || pref is DragSortListPreference) TextButton(onClick = {
                    when (pref) {
                        is DragSortListPreference -> {
                            val values = order.filter { it in orderedSelection }.map { it as CharSequence }.toTypedArray()
                            changed(values) { pref.value = values.joinToString(",") }
                        }
                        is MultiSelectListPreference -> changed(selected) { pref.values = selected }
                        is EditTextPreference -> changed(text) { pref.text = text }
                        is nodomain.freeyourgadget.gadgetbridge.util.XTimePreference -> changed(time) {
                            val parts = time.split(':'); pref.setValue(parts[0].toInt(), parts[1].toInt())
                        }
                    }
                }) { Text(l(UiR.string.daytess_done)) }
            }, dismissButton = { IconButton(onClick = { editor = null }) { Icon(painterResource(UiR.drawable.band_close), l(UiR.string.daytess_cancel), Modifier.size(20.dp)) } })
    }
}

private fun Preference.dialogTitle() = ((this as? DialogPreference)?.dialogTitle ?: title)?.toString().orEmpty()

private fun settingsTitle(pref: Preference): String = when {
    pref.key?.endsWith("_permission_hint") == true -> when (pref.key?.removeSuffix("_permission_hint")) {
        "sync_calendar" -> l(UiR.string.daytess_calendar_access)
        "sync_birthdays" -> l(UiR.string.daytess_contacts_access)
        "workout_send_gps_to_band" -> l(UiR.string.daytess_location_access)
        else -> l(UiR.string.daytess_permission_needed)
    }
    else -> when (pref.key) {
        "phone_silent_mode" -> l(UiR.string.daytess_phone_sound_toggle)
        "pref_screen_health", "pref_screen_heartrate_monitoring", "heartrate_monitoring_key" -> l(UiR.string.daytess_health_and_tracking)
        "pref_screen_notifications", "pref_screen_calls_and_notifications" -> l(UiR.string.daytess_notifications)
        "pref_screen_display" -> l(UiR.string.daytess_display_and_gestures)
        "pref_xiaomi_vibration_patterns" -> l(UiR.string.daytess_vibration)
        "send_app_notifications" -> l(UiR.string.daytess_notifications_on_your_band)
        "autoremove_notifications" -> l(UiR.string.daytess_dismiss_with_phone)
        "navigation_symbols" -> l(UiR.string.daytess_navigation_arrows)
        "navigation_continuous_updates" -> l(UiR.string.daytess_update_route)
        "navigation_update_rate" -> l(UiR.string.daytess_refresh_interval)
        "heartrate_sleep_detection" -> l(UiR.string.daytess_sleep_tracking)
        "heartrate_sleep_breathing_quality_monitoring" -> l(UiR.string.daytess_sleep_breathing_quality)
        "heartrate_sleep_respiratory_rate_monitoring" -> l(UiR.string.daytess_sleep_breathing_rate)
        "heartrate_measurement_interval" -> l(UiR.string.daytess_heart_rate_tracking_frequency)
        "heartrate_stress_monitoring" -> l(UiR.string.daytess_stress_tracking)
        "heartrate_stress_relaxation_reminder" -> l(UiR.string.daytess_remind_me_to_rest)
        "spo2_all_day_monitoring_enabled", "spo2_monitoring_mode" -> l(UiR.string.daytess_blood_oxygen)
        else -> pref.title?.toString()?.takeIf(String::isNotBlank) ?: l(UiR.string.daytess_band_settings)
    }
}

private fun phoneSoundLabel(value: String?) = l(when (value) {
    "normal_vibrate" -> UiR.string.daytess_phone_sound_vibrate
    "vibrate_silent" -> UiR.string.daytess_phone_vibrate_silent
    else -> UiR.string.daytess_phone_sound_silent
})

private val advancedSettingsKeys = setOf("pref_screen_developer", "pref_screen_authentication", "pref_screen_connection",
    "pref_screen_advanced_settings", "pref_screen_experimental", "pref_screen_activity_info")
