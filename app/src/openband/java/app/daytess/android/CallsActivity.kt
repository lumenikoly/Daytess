package app.daytess.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import app.daytess.ui.DeviceSettingsTheme
import app.daytess.ui.DeviceSettingsNotice
import app.daytess.ui.DeviceSettingsToggle
import app.daytess.ui.l
import app.daytess.ui.R as UiR
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.util.permissions.GBPermission

class CallsActivity : AbstractGBActivity() {
    private var revision by mutableIntStateOf(0)
    private var pendingEnablePhone = false
    private var lastGranted: Set<String>? = null
    private val demo by lazy { BuildConfig.DEBUG && BuildConfig.DAYTESS_DEMO && intent.getBooleanExtra("demo", false) }
    private val prefs by lazy {
        if (demo) getSharedPreferences("daytess_demo_calls", 0) else GBApplication.getPrefs().preferences
    }
    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    private val phonePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        prefs.edit().putBoolean("daytess_phone_permission_asked", true)
            .putString("notification_mode_calls", if (granted) "always" else "never").apply()
        if (granted) app.daytess.ui.showSettingsFeedback(this)
        pendingEnablePhone = false
        refresh()
    }
    private val callerPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        prefs.edit().putBoolean("daytess_caller_permissions_asked", true).apply()
        refresh()
    }
    private val settingsRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (pendingEnablePhone && granted(Manifest.permission.READ_PHONE_STATE)) {
            prefs.edit().putString("notification_mode_calls", "always").apply()
            app.daytess.ui.showSettingsFeedback(this)
        }
        pendingEnablePhone = false
        refresh()
    }
    private fun refresh() {
        if (demo) return
        val current = listOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)
            .filter(::granted).toSet()
        if ((current - (lastGranted ?: current)).isNotEmpty()) {
            LocalBroadcastManager.getInstance(this).sendBroadcast(Intent(GBPermission.ACTION_PERMISSIONS_GRANTED)
                .putStringArrayListExtra(GBPermission.EXTRA_PERMISSIONS, arrayListOf(GBPermission.CALLS.name, GBPermission.CONTACTS.name)))
        }
        lastGranted = current
        revision++
    }
    override fun onResume() { super.onResume(); refresh() }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("pendingEnablePhone", pendingEnablePhone)
        super.onSaveInstanceState(outState)
    }
    private fun appSettings() = settingsRequest.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    private fun saveVoip(enabled: Boolean) {
        prefs.edit().putBoolean("notification_support_voip_calls", enabled).apply()
        app.daytess.ui.showSettingsFeedback(this)
        revision++
    }
    private val notificationSettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (packageName in NotificationManagerCompat.getEnabledListenerPackages(this)) saveVoip(true)
        else app.daytess.ui.showSettingsFeedback(this, l(UiR.string.daytess_grant_permission_on_your_phone))
    }
    private fun enablePhone(enabled: Boolean) {
        if (demo || !enabled || granted(Manifest.permission.READ_PHONE_STATE)) {
            pendingEnablePhone = false
            prefs.edit().putString("notification_mode_calls", if (enabled) "always" else "never").apply()
            app.daytess.ui.showSettingsFeedback(this)
            revision++
        } else {
            pendingEnablePhone = true
            phonePermission.launch(Manifest.permission.READ_PHONE_STATE)
        }
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        pendingEnablePhone = state?.getBoolean("pendingEnablePhone") ?: false
        refresh()
        supportActionBar?.hide()
        setContentView(ComposeView(this).apply { setContent { DeviceSettingsTheme {
            val version = revision
            val phone = demo || granted(Manifest.permission.READ_PHONE_STATE)
            val enabled = prefs.getString("notification_mode_calls", "always") != "never"
            val missing = if (demo) emptyList() else listOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS).filterNot(::granted)
            val notificationAccess = demo || packageName in NotificationManagerCompat.getEnabledListenerPackages(this@CallsActivity)
            val voip = prefs.getBoolean("notification_support_voip_calls", false)
            val scheme = MaterialTheme.colorScheme
            Surface(Modifier.fillMaxSize(), color = scheme.background) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { finish() }) {
                            Icon(painterResource(UiR.drawable.band_chevron_left), l(UiR.string.daytess_back), Modifier.size(20.dp))
                        }
                        Text(l(UiR.string.daytess_calls_title), style = MaterialTheme.typography.headlineSmall)
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (demo) DeviceSettingsNotice(l(UiR.string.daytess_settings_preview), l(UiR.string.daytess_settings_demo_detail))
                        CallCard(l(UiR.string.daytess_calls_phone), l(UiR.string.daytess_calls_phone_hint), enabled && phone, ::enablePhone)
                        if (!phone) Surface(color = scheme.primaryContainer, shape = RoundedCornerShape(22.dp)) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(l(UiR.string.daytess_calls_permission), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                                Column {
                                    TextButton(onClick = { enablePhone(true) }, contentPadding = PaddingValues(0.dp)) {
                                        Text(l(UiR.string.daytess_calls_allow))
                                    }
                                    if (prefs.getBoolean("daytess_phone_permission_asked", false) && !shouldShowRequestPermissionRationale(Manifest.permission.READ_PHONE_STATE)) {
                                        TextButton(onClick = { pendingEnablePhone = true; appSettings() }, contentPadding = PaddingValues(0.dp)) {
                                            Text(l(UiR.string.daytess_permission_settings))
                                        }
                                    }
                                }
                            }
                        }
                        Surface(color = scheme.surface, shape = RoundedCornerShape(24.dp)) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(l(UiR.string.daytess_calls_caller), style = MaterialTheme.typography.titleMedium)
                                Text(l(if (missing.isNotEmpty() && prefs.getBoolean("daytess_caller_permissions_asked", false)) UiR.string.daytess_calls_caller_partial else UiR.string.daytess_calls_caller_hint),
                                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                                if (!demo && missing.isEmpty()) Text(l(UiR.string.daytess_calls_ready), color = scheme.primary)
                                else if (!demo) Column {
                                    TextButton(onClick = { callerPermissions.launch(missing.toTypedArray()) }, contentPadding = PaddingValues(0.dp)) {
                                        Text(l(UiR.string.daytess_calls_caller_allow))
                                    }
                                    if (prefs.getBoolean("daytess_caller_permissions_asked", false) && missing.all { !shouldShowRequestPermissionRationale(it) }) {
                                        TextButton(onClick = { appSettings() }, contentPadding = PaddingValues(0.dp)) {
                                            Text(l(UiR.string.daytess_permission_settings))
                                        }
                                    }
                                }
                            }
                        }
                        CallCard(l(UiR.string.daytess_calls_voip), l(UiR.string.daytess_calls_voip_hint), voip && notificationAccess) { value ->
                            if (value && !notificationAccess) {
                                try {
                                    notificationSettings.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                } catch (_: android.content.ActivityNotFoundException) {
                                    app.daytess.ui.showSettingsFeedback(this@CallsActivity, l(UiR.string.daytess_grant_permission_on_your_phone))
                                }
                            } else saveVoip(value)
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        } } })
    }
}

@Composable
private fun CallCard(title: String, hint: String, checked: Boolean, change: (Boolean) -> Unit) {
    Surface(onClick = { change(!checked) }, color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(24.dp)) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DeviceSettingsToggle(checked, change, true, title)
        }
    }
}
