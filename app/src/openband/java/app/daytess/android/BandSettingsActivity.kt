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
import app.daytess.ui.DeviceSettingsNotice
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsActivity
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSpecificSettings
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSpecificSettingsScreen
import nodomain.freeyourgadget.gadgetbridge.R as BridgeR
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSpecificSettingsFragment

/** Keep the coordinator's actual preferences and command handlers; replace their presentation. */
class BandSettingsActivity : DeviceSettingsActivity() {
    internal var feedback by mutableStateOf<Pair<String, String>?>(null)
    private val feedbackHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var feedbackToast: Runnable? = null
    internal fun report(title: String, detail: String, toast: Int) {
        feedback = title to detail
        feedbackToast?.let(feedbackHandler::removeCallbacks)
        feedbackToast = Runnable { app.daytess.ui.showSettingsFeedback(this, l(toast)) }
            .also { feedbackHandler.postDelayed(it, 150) }
    }
    override fun onDestroy() {
        feedbackToast?.let(feedbackHandler::removeCallbacks)
        super.onDestroy()
    }
    override fun newFragment(): PreferenceFragmentCompat = BandSettingsFragment().apply {
        arguments = super.newFragment().arguments
        // Open a known section directly so the full settings list isn't inflated and drawn first.
        val settings = arguments?.getParcelable<DeviceSpecificSettings>("deviceSpecificSettings") ?: return@apply
        val screen = when (intent.getStringExtra("daytess_section")) {
            "NOTIFICATIONS" -> listOf(DeviceSpecificSettingsScreen.CALLS_AND_NOTIFICATIONS, DeviceSpecificSettingsScreen.NOTIFICATIONS)
                .firstOrNull { it.xml in settings.rootScreens }?.key
            "DISPLAY" -> DeviceSpecificSettingsScreen.DISPLAY.takeIf { it.xml in settings.rootScreens }?.key
            "HEALTH" -> when {
                DeviceSpecificSettingsScreen.HEALTH.xml in settings.rootScreens -> DeviceSpecificSettingsScreen.HEALTH.key
                BridgeR.xml.devicesettings_heartrate_sleep_alert_activity_stress_spo2 in settings.rootScreens -> "pref_screen_heartrate_monitoring"
                BridgeR.xml.devicesettings_heartrate_sleep_alert_activity_stress in settings.rootScreens ||
                    BridgeR.xml.devicesettings_heartrate_sleep_activity in settings.rootScreens -> "heartrate_monitoring_key"
                else -> null
            }
            else -> null
        }
        if (screen != null) arguments?.putString(PreferenceFragmentCompat.ARG_PREFERENCE_ROOT, screen)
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
    private var routed = false
    private var observedAdapter: RecyclerView.Adapter<*>? = null
    override fun onResume() {
        super.onResume()
        revision++
    }
    override fun notifyPreferenceChanged(preferenceKey: String) {
        // The preference listener runs before persistence. Dispatch only after the value is stored.
        listView.post {
            if (!isAdded) return@post
            val activity = requireActivity() as BandSettingsActivity
            val title = findPreference<Preference>(preferenceKey)?.let(::settingsTitle)
                ?: l(UiR.string.daytess_band_settings)
            val detail = when {
                DemoBandSettings.isFixture(getDevice()) -> l(UiR.string.daytess_settings_demo_saved)
                !canSend() -> l(UiR.string.daytess_settings_not_sent)
                else -> runCatching {
                    GBApplication.deviceService(getDevice()).onSendConfiguration(preferenceKey)
                    l(UiR.string.daytess_settings_sent_unconfirmed)
                }.getOrElse { l(UiR.string.daytess_settings_send_failed) }
            }
            val toast = if (detail == l(UiR.string.daytess_settings_send_failed) || detail == l(UiR.string.daytess_settings_not_sent))
                UiR.string.daytess_settings_failed_short else UiR.string.daytess_settings_saved_short
            activity.report(title, detail, toast)
            revision++
        }
    }
    private fun canSend(): Boolean = (requireContext().applicationContext as GBApplication).deviceManager.devices
        .any { it.address == getDevice().address && it.isInitialized && !it.isBusy }

    private fun editable(pref: Preference): Boolean = pref.isEnabled &&
        (DemoBandSettings.isFixture(getDevice()) || canSend() || pref is PreferenceScreen ||
            pref.key in localSettingKeys || pref.key?.endsWith("_permission_hint") == true ||
            pref.key == "pref_xiaomi_vibration_patterns")

    private fun localFeedback(pref: Preference) {
        (requireActivity() as BandSettingsActivity).report(settingsTitle(pref), l(
            if (DemoBandSettings.isFixture(getDevice())) UiR.string.daytess_settings_demo_saved
            else if (pref.key in localSettingKeys) UiR.string.daytess_settings_phone_saved else UiR.string.daytess_settings_saved_unconfirmed),
            UiR.string.daytess_settings_saved_short)
    }

    private fun click(pref: Preference) {
        if (pref.key == "pref_xiaomi_vibration_patterns") {
            startActivity(android.content.Intent(requireContext(), BandVibrationsActivity::class.java)
                .putExtra(GBDevice.EXTRA_DEVICE, getDevice()))
        } else if (editable(pref)) {
            val old = (pref as? TwoStatePreference)?.isChecked
            pref.performClick()
            if (old != null && old != (pref as TwoStatePreference).isChecked) localFeedback(pref)
        }
        revision++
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
            if (this.view !== view || !isAdded) return@post
            observedAdapter = listView.adapter
            observedAdapter?.registerAdapterDataObserver(observer)
            revision++
            if (!routed && savedInstanceState == null && !parentFragmentManager.isStateSaved && arguments?.containsKey(ARG_PREFERENCE_ROOT) != true) {
                routed = true
                val keys = when (requireActivity().intent.getStringExtra("daytess_section")) {
                    "HEALTH" -> listOf("pref_screen_health", "pref_screen_heartrate_monitoring", "heartrate_monitoring_key")
                    "NOTIFICATIONS" -> listOf("pref_screen_calls_and_notifications", "pref_screen_notifications")
                    "DISPLAY" -> listOf("pref_screen_display")
                    "QUIET" -> listOf("pref_screen_do_not_disturb", "prefs_sleep_mode_schedule", "pref_screen_sound")
                    else -> emptyList()
                }
                keys.firstNotNullOfOrNull { findPreference<Preference>(it) as? PreferenceScreen }?.let {
                    // This section is the entry point, not a child of an invisible settings root.
                    // Back returns to Bracelet; deeper user-opened screens retain their normal stack.
                    val next = BandSettingsFragment().apply {
                        arguments = Bundle(this@BandSettingsFragment.requireArguments()).apply {
                            putString(ARG_PREFERENCE_ROOT, it.key)
                        }
                    }
                    parentFragmentManager.beginTransaction()
                        .replace(nodomain.freeyourgadget.gadgetbridge.R.id.settings_container, next)
                        .commit()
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
        val fixture = DemoBandSettings.isFixture(getDevice())
        val feedback = (requireActivity() as BandSettingsActivity).feedback
        DisposableEffect(Unit) {
            val broadcasts = androidx.localbroadcastmanager.content.LocalBroadcastManager.getInstance(requireContext())
            val receiver = object : android.content.BroadcastReceiver() {
                override fun onReceive(context: android.content.Context, intent: android.content.Intent) { revision++ }
            }
            broadcasts.registerReceiver(receiver, android.content.IntentFilter(GBDevice.ACTION_DEVICE_CHANGED))
            onDispose { broadcasts.unregisterReceiver(receiver) }
        }
        Surface(Modifier.fillMaxSize(), color = scheme.background) {
            Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { requireActivity().onBackPressedDispatcher.onBackPressed() }) {
                        Icon(painterResource(UiR.drawable.band_chevron_left), l(UiR.string.daytess_back), Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(settingsTitle(screen), style = MaterialTheme.typography.titleLarge)
                        Text(getDevice().aliasOrName, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "delivery") {
                        if (entries.isEmpty()) DeviceSettingsNotice(l(UiR.string.daytess_settings_empty), l(UiR.string.daytess_settings_empty_detail))
                        else DeviceSettingsNotice(
                            feedback?.first ?: l(if (fixture) UiR.string.daytess_settings_preview else if (canSend()) UiR.string.daytess_settings_connected else UiR.string.daytess_settings_offline),
                            feedback?.second ?: l(if (fixture) UiR.string.daytess_settings_demo_detail else if (canSend()) UiR.string.daytess_settings_delivery_detail else UiR.string.daytess_settings_offline_detail))
                    }
                    if (screen.key in listOf("pref_screen_notifications", "pref_screen_calls_and_notifications") || screen.key == null) {
                        item {
                            SettingsLink(l(UiR.string.daytess_quiet_title), l(UiR.string.daytess_do_not_disturb_and_schedule), UiR.drawable.band_nights_stay) {
                                startActivity(android.content.Intent(requireContext(), BandQuietHoursActivity::class.java).putExtra("demo", fixture))
                            }
                        }
                        item {
                            SettingsLink(l(UiR.string.daytess_apps), l(UiR.string.daytess_choose_notification_apps), UiR.drawable.band_dashboard) {
                                startActivity(android.content.Intent(requireContext(), NotificationAppsActivity::class.java).putExtra("demo", fixture))
                            }
                        }
                        item {
                            SettingsLink(l(UiR.string.daytess_calls_title), l(UiR.string.daytess_calls_summary), UiR.drawable.band_watch) {
                                startActivity(android.content.Intent(requireContext(), CallsActivity::class.java).putExtra("demo", fixture))
                            }
                        }
                    }
                    items(entries.filterNot { it in advanced }, key = { it.key ?: "pref_${entries.indexOf(it)}" }) { pref ->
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
    }
    @Composable private fun SettingRow(pref: Preference, version: Int) {
        val colors = MaterialTheme.colorScheme
        val hint = pref.key?.endsWith("_permission_hint") == true
        val hardwareOnly = DemoBandSettings.isFixture(getDevice()) && pref.key in setOf(
            "canned_messages_dismisscall_send", "canned_messages_generic_send", "reprocess_activity_files")
        val enabled = (editable(pref) || pref.key == "pref_xiaomi_vibration_patterns") && !hardwareOnly
        val summary = when {
            pref.key == "phone_silent_mode" && pref is ListPreference -> phoneSoundLabel(pref.value)
            hardwareOnly -> l(UiR.string.daytess_connect_your_band_to_save)
            pref.key == "pref_xiaomi_vibration_patterns" -> l(UiR.string.daytess_vibration_summary)
            hint -> l(UiR.string.daytess_grant_on_phone)
            pref.key == "navigation_update_rate" && pref is EditTextPreference -> pref.text?.toLongOrNull()?.let {
                java.math.BigDecimal.valueOf(it).movePointLeft(3).stripTrailingZeros().toPlainString().replace('.', ',') + l(UiR.string.daytess_s)
            }.orEmpty()
            else -> pref.summary?.toString().orEmpty()
        }
        Surface(onClick = { click(pref) }, enabled = enabled && pref.isSelectable,
            shape = RoundedCornerShape(22.dp), color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pref.icon?.let { icon ->
                        val bitmap = remember(pref, icon) { icon.toBitmap(64, 64).asImageBitmap() }
                        Surface(shape = RoundedCornerShape(14.dp), color = colors.primaryContainer.copy(alpha = .65f)) {
                            Image(bitmap, null, Modifier.padding(10.dp).size(21.dp), colorFilter = ColorFilter.tint(colors.primary))
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(settingsTitle(pref), style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurface.copy(alpha = if (enabled) 1f else .5f))
                        if (summary.isNotBlank()) Text(summary,
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    when (pref) {
                        is TwoStatePreference -> DeviceSettingsToggle(pref.isChecked, { click(pref) }, enabled, settingsTitle(pref))
                        is SeekBarPreference -> Text(pref.value.toString(), style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        else -> if (pref.isSelectable) Icon(painterResource(UiR.drawable.band_chevron_left), null,
                            Modifier.size(15.dp).graphicsLayer { rotationZ = 180f }, tint = colors.onSurfaceVariant)
                    }
                }
                if (pref is SeekBarPreference) {
                    var value by remember(pref, version) { mutableFloatStateOf(pref.value.toFloat()) }
                    if (pref.max > pref.min) Slider(value, { value = it }, enabled = enabled,
                        valueRange = pref.min.toFloat()..pref.max.toFloat(), onValueChangeFinished = {
                            val next = value.toInt()
                            if (editable(pref) && next != pref.value && pref.callChangeListener(next)) { pref.value = next; localFeedback(pref) }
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
        val initialOrder = remember(pref) {
            val known = orderedPref?.entryValues.orEmpty().map(CharSequence::toString).toSet()
            orderedPref?.value?.split(',')?.filter { it in known }.orEmpty()
        }
        var order by remember { mutableStateOf((initialOrder + orderedPref?.entryValues.orEmpty().map(CharSequence::toString)).distinct()) }
        var orderedSelection by remember { mutableStateOf(initialOrder.toSet()) }
        var text by remember { mutableStateOf((pref as? EditTextPreference)?.text.orEmpty()) }
        var time by remember { mutableStateOf((pref as? nodomain.freeyourgadget.gadgetbridge.util.XTimePreference)?.prefValue ?: "07:00") }
        fun changed(value: Any, save: () -> Unit) {
            if (!editable(pref)) { editor = null; return }
            if (pref.callChangeListener(value)) { save(); localFeedback(pref); editor = null; revision++ }
        }
        AlertDialog(onDismissRequest = { editor = null }, shape = RoundedCornerShape(28.dp),
            title = { Text(when (pref.key) {
                "navigation_update_rate" -> l(UiR.string.daytess_interval_ms)
                "phone_silent_mode" -> settingsTitle(pref)
                else -> settingsTitle(pref)
            }, style = MaterialTheme.typography.titleLarge) },
            text = {
                when (pref) {
                    is DragSortListPreference -> LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        // Anchor scrolling to the row position when the first visible item moves.
                        items(order.size) { index ->
                            val value = order[index]
                            val entryIndex = pref.entryValues.indexOfFirst { it.toString() == value }
                            if (entryIndex >= 0) Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                                val label = pref.entries[entryIndex].toString()
                                Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 10.dp)) {
                                    Text(label, style = MaterialTheme.typography.bodyMedium)
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = {
                                            order = order.toMutableList().apply { add(index - 1, removeAt(index)) }
                                        }, enabled = index > 0) {
                                            Icon(painterResource(UiR.drawable.band_chevron_left), "$label · ${l(UiR.string.daytess_up)}", Modifier.size(16.dp).graphicsLayer { rotationZ = 90f })
                                        }
                                        IconButton(onClick = {
                                            order = order.toMutableList().apply { add(index + 1, removeAt(index)) }
                                        }, enabled = index < order.lastIndex) {
                                            Icon(painterResource(UiR.drawable.band_chevron_left), "$label · ${l(UiR.string.daytess_down)}", Modifier.size(16.dp).graphicsLayer { rotationZ = -90f })
                                        }
                                        Spacer(Modifier.weight(1f))
                                        key(value) {
                                            DeviceSettingsToggle(value in orderedSelection, {
                                                orderedSelection = if (it) orderedSelection + value else orderedSelection - value
                                            }, true, label)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    is ListPreference -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(pref.entries.indices.toList()) { index ->
                            val value = pref.entryValues[index].toString()
                            Surface(onClick = { if (pref.value == value) editor = null else changed(value) { pref.value = value } }, shape = RoundedCornerShape(16.dp),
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
                }) { Text(l(UiR.string.daytess_save)) }
            }, dismissButton = { TextButton(onClick = { editor = null }) { Text(l(UiR.string.daytess_cancel)) } })
    }
}

@Composable
private fun SettingsLink(title: String, summary: String, icon: Int, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = click, shape = RoundedCornerShape(22.dp), color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = RoundedCornerShape(14.dp), color = colors.primaryContainer.copy(alpha = .65f)) {
                Icon(painterResource(icon), null, Modifier.padding(10.dp).size(21.dp), tint = colors.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Icon(painterResource(UiR.drawable.band_chevron_left), null,
                Modifier.size(15.dp).graphicsLayer { rotationZ = 180f }, tint = colors.onSurfaceVariant)
        }
    }
}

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

private val localSettingKeys = setOf("send_app_notifications", "autoremove_notifications", "transliteration",
    "send_sms_notifications", "send_call_notifications", "sync_calendar", "sync_birthdays", "notification_filter")
