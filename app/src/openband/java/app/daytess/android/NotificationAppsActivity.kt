package app.daytess.android

import app.daytess.ui.l
import app.daytess.ui.R as UiR

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.activities.notifications.apps.NotificationAppListViewModel
import nodomain.freeyourgadget.gadgetbridge.activities.notifications.apps.NotificationAppListItem
import nodomain.freeyourgadget.gadgetbridge.activities.notifications.apps.NotificationAppEditor
import nodomain.freeyourgadget.gadgetbridge.externalevents.notifications.apps.*
import app.daytess.ui.DeviceSettingsTheme
import app.daytess.ui.DeviceSettingsToggle
import app.daytess.ui.showSettingsFeedback

class NotificationAppsActivity : AbstractGBActivity() {
    private val model: NotificationAppListViewModel by viewModels()
    private var notificationAccess by mutableStateOf(false)
    override fun onResume() {
        super.onResume()
        notificationAccess = packageName in androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(this)
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val demo = BuildConfig.DEBUG && BuildConfig.DAYTESS_DEMO && intent.getBooleanExtra("demo", false)
        val preferences = if (demo) getSharedPreferences("daytess_demo_notification_apps", 0) else GBApplication.getPrefs().preferences
        setContentView(ComposeView(this).apply {
            setContent { DeviceSettingsTheme { NotificationAppPicker(model, preferences, demo, notificationAccess,
                permission = { startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, back = { finish() }) } }
        })
        supportActionBar?.hide()
    }
}

@Composable
private fun NotificationAppPicker(model: NotificationAppListViewModel, prefs: SharedPreferences, demo: Boolean, access: Boolean, permission: () -> Unit, back: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val rows by model.items.collectAsState()
    val query by model.query.collectAsState()
    val system by model.showSystemApps.collectAsState()
    var selectedOnly by rememberSaveable { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    val pending = remember { mutableStateMapOf<String, Boolean>() }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> version++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val defaultOn = remember(version) { prefs.getString(NotificationAppRepository.PREF_DEFAULT_ACTION, "SEND") != "DO_NOT_SEND" }
    fun enabled(app: NotificationAppListItem.App): Boolean = pending[app.packageName] ?: if (demo) {
        prefs.getBoolean(app.packageName, defaultOn)
    } else when (app.config?.sendState) {
        NotificationAppSendState.ALWAYS -> true
        NotificationAppSendState.NEVER -> false
        else -> defaultOn
    }
    val apps = rows?.filterIsInstance<NotificationAppListItem.App>().orEmpty().filter { it.installed }
    // Keep an optimistic switch until the ordered background write is reflected by the repository.
    LaunchedEffect(rows) {
        if (!demo) apps.forEach { app ->
            val expected = when (app.config?.sendState) { NotificationAppSendState.ALWAYS -> true; NotificationAppSendState.NEVER -> false; else -> null }
            if (pending.containsKey(app.packageName) && pending[app.packageName] == expected) {
                pending.remove(app.packageName)
                showSettingsFeedback(context)
            }
        }
    }
    fun change(app: NotificationAppListItem.App, value: Boolean) {
        if (demo) { prefs.edit().putBoolean(app.packageName, value).apply(); version++; showSettingsFeedback(context) }
        else {
            pending[app.packageName] = value
            NotificationAppEditor.update(app.packageName, onFailure = { pending.remove(app.packageName) }) {
                it.copy(sendState = if (value) NotificationAppSendState.ALWAYS else NotificationAppSendState.NEVER)
            }
        }
    }
    val visible = apps.filter { !selectedOnly || enabled(it) }
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(painterResource(UiR.drawable.band_chevron_left), l(UiR.string.daytess_back), Modifier.size(20.dp)) }
                Text(l(UiR.string.daytess_apps), style = MaterialTheme.typography.titleLarge)
            }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(query, model::setQuery, singleLine = true, placeholder = { Text(l(UiR.string.daytess_find_an_app)) },
                    shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(focusedContainerColor = colors.surfaceContainerHigh, unfocusedContainerColor = colors.surfaceContainerHigh,
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent, unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent),
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { model.setQuery("") }) { Icon(painterResource(UiR.drawable.band_close), l(UiR.string.daytess_clear), Modifier.size(18.dp)) } })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NotificationFilter(l(UiR.string.daytess_selected), selectedOnly) { selectedOnly = !selectedOnly }
                    NotificationFilter(l(UiR.string.daytess_system), system) { model.setShowSystemApps(!system) }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (query.isBlank() && !selectedOnly) {
                if (!demo && !access) item {
                    Surface(onClick = permission, shape = RoundedCornerShape(22.dp), color = colors.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(l(UiR.string.daytess_notification_access), style = MaterialTheme.typography.bodyLarge)
                            Text(l(UiR.string.daytess_grant_on_phone_0916), style = MaterialTheme.typography.bodySmall, color = colors.primary)
                        }
                    }
                }
                item {
                    Surface(shape = RoundedCornerShape(22.dp), color = colors.primaryContainer) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(l(UiR.string.daytess_other_apps), style = MaterialTheme.typography.bodyLarge)
                                Text(l(UiR.string.daytess_no_app_selection), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            DeviceSettingsToggle(defaultOn, {
                                val action = if (it) NotificationDefaultAction.SEND else NotificationDefaultAction.DO_NOT_SEND
                                if (demo) prefs.edit().putString(NotificationAppRepository.PREF_DEFAULT_ACTION, action.name).apply()
                                else model.setDefaultAction(action)
                                version++
                                showSettingsFeedback(context)
                            }, true, l(UiR.string.daytess_other_apps))
                        }
                    }
                }
                item { Text(l(if (demo) UiR.string.daytess_settings_demo_detail else UiR.string.daytess_your_selection_applies_to_all_bands), Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
                }
                if (rows == null) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) } }
                else if (visible.isEmpty()) item { Text(if (selectedOnly) l(UiR.string.daytess_no_selected_apps) else l(UiR.string.daytess_nothing_found), Modifier.padding(16.dp), color = colors.onSurfaceVariant) }
                items(visible, key = { it.packageName }) { app ->
                    val checked = enabled(app)
                    Surface(onClick = { change(app, !checked) }, shape = RoundedCornerShape(22.dp), color = colors.surfaceContainer) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            NotificationAppIcon(app.packageName)
                            Text(app.label, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                            DeviceSettingsToggle(checked, { change(app, it) }, true, app.label)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationAppIcon(packageName: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val icon by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) { runCatching { context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96).asImageBitmap() }.getOrNull() }
    }
    Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
        icon?.let { Image(it, null, Modifier.fillMaxSize()) }
            ?: Icon(painterResource(UiR.drawable.band_dashboard), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun NotificationFilter(label: String, selected: Boolean, change: () -> Unit) {
    Surface(onClick = change, shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) {
        Text(if (selected) "✓ ${label}" else label, Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge)
    }
}
