package app.daytess.android

import android.content.Intent
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import app.daytess.ui.DeviceSettingsTheme
import app.daytess.ui.l
import app.daytess.ui.R as UiR
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.util.permissions.GBPermission
import nodomain.freeyourgadget.gadgetbridge.util.permissions.MissingPermissions
import nodomain.freeyourgadget.gadgetbridge.util.PermissionsUtils

/** Same entry point for permission hints, device setup and real/demo settings. */
class BandPermissionsActivity : AbstractGBActivity() {
    private var revision by mutableIntStateOf(0)
    private var unavailable by mutableStateOf(false)
    private var device: GBDevice? = null
    private var kinds = emptyList<GBPermission>()
    private var lastGranted: Set<String>? = null
    private val prefs get() = GBApplication.getPrefs().preferences
    private val request = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val edit = prefs.edit()
        result.keys.forEach { edit.putBoolean("daytess_permission_asked_$it", true) }
        edit.apply()
        refresh()
    }
    private fun refresh() {
        revision++
        val granted = kinds.flatMap { it.androidPermissions }.filter { PermissionsUtils.checkPermission(this, it) }.toSet()
        val added = granted - (lastGranted ?: granted)
        lastGranted = granted
        if (added.isNotEmpty()) {
            val changed = kinds.filter { permission -> permission.androidPermissions.any { it in added } }.map { it.name }
            LocalBroadcastManager.getInstance(this).sendBroadcast(Intent(GBPermission.ACTION_PERMISSIONS_GRANTED)
                .putStringArrayListExtra(GBPermission.EXTRA_PERMISSIONS, ArrayList(changed)))
        }
    }
    override fun onResume() { super.onResume(); refresh() }
    override fun onDestroy() {
        if (isFinishing && intent.getStringArrayListExtra("needed").isNullOrEmpty()) {
            device?.let { MissingPermissions.save(this, it) }
        }
        super.onDestroy()
    }
    private fun missing(permission: GBPermission) = permission.androidPermissions.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    private fun runtime(permission: GBPermission) = permission == GBPermission.LOCATION ||
        permission == GBPermission.BACKGROUND_LOCATION || !permission.isRequestedAlone
    private fun settingsFallback(permission: GBPermission) = runtime(permission) && missing(permission).let { values ->
        values.isNotEmpty() && values.all { prefs.getBoolean("daytess_permission_asked_$it", false) && !ActivityCompat.shouldShowRequestPermissionRationale(this, it) }
    }
    private fun ask(permission: GBPermission) {
        if (permission.isGranted(this)) return
        if (permission == GBPermission.BACKGROUND_LOCATION && !GBPermission.LOCATION.isGranted(this)) {
            ask(GBPermission.LOCATION)
            return
        }
        if (!runtime(permission)) { permission.request(this); return }
        val values = missing(permission)
        val declared = packageManager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
        if (values.any { it !in declared }) { unavailable = true; return }
        try {
            if (backgroundSettings(permission)) {
                appSettings()
            } else {
                // Android 12+ requires fine and coarse location in the same request, including precision upgrades.
                val requested = if (permission == GBPermission.LOCATION) permission.androidPermissions else values
                request.launch(requested.toTypedArray())
            }
        } catch (_: ActivityNotFoundException) { unavailable = true }
    }
    private fun appSettings() {
        try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
        catch (_: ActivityNotFoundException) { unavailable = true }
    }
    private fun backgroundSettings(permission: GBPermission) = permission == GBPermission.BACKGROUND_LOCATION &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && GBPermission.LOCATION.isGranted(this)
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        supportActionBar?.hide()
        device = intent.getParcelableExtra<GBDevice>(GBDevice.EXTRA_DEVICE)
        val needed = intent.getStringArrayListExtra("needed").orEmpty()
        kinds = (if (needed.isNotEmpty()) GBPermission.entries.filter { it.name in needed }
            else device?.let { it.deviceCoordinator.getPermissions(it).map { listed -> listed.permission } }.orEmpty())
            .distinct().filter { it.isAvailable(this) }
        refresh()
        setContentView(ComposeView(this).apply { setContent { DeviceSettingsTheme {
            val states = remember(revision) {
                kinds.associateWith { Triple(it.isGranted(this@BandPermissionsActivity), settingsFallback(it), backgroundSettings(it)) }
            }
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { finish() }) { Icon(painterResource(UiR.drawable.band_chevron_left), l(UiR.string.daytess_back), Modifier.size(20.dp)) }
                        Text(l(UiR.string.daytess_band_permissions), style = MaterialTheme.typography.headlineSmall)
                    }
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(kinds, key = { it.name }) { permission ->
                            val (granted, denied, background) = states.getValue(permission)
                            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
                                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(when (permission) {
                                        GBPermission.GADGETBRIDGE_NOTIFICATIONS -> l(UiR.string.daytess_permission_app_notifications)
                                        GBPermission.CALL_CONTROL -> l(UiR.string.daytess_permission_call_control)
                                        GBPermission.BATTERY_OPTIMIZATION -> l(UiR.string.daytess_permission_background)
                                        else -> getString(permission.title)
                                    }, style = MaterialTheme.typography.titleMedium)
                                    Text(when (permission) {
                                        GBPermission.CALLS -> l(UiR.string.daytess_calls_phone_hint)
                                        GBPermission.LOCATION -> l(UiR.string.daytess_permission_location_summary)
                                        GBPermission.DND_ACCESS -> l(UiR.string.daytess_permission_dnd_summary)
                                        else -> getString(permission.rationale)
                                    }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (granted) Text(l(UiR.string.daytess_permission_granted), color = MaterialTheme.colorScheme.primary)
                                    else {
                                        if (background) Text(l(UiR.string.daytess_permission_background_hint), style = MaterialTheme.typography.bodySmall)
                                        else if (denied) Text(l(UiR.string.daytess_permission_settings_hint), style = MaterialTheme.typography.bodySmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                            TextButton(onClick = { ask(permission) }, contentPadding = PaddingValues(0.dp)) {
                                                Text(l(if (background || !runtime(permission)) UiR.string.daytess_calls_settings else UiR.string.daytess_request_permission))
                                            }
                                            if (denied && !background) TextButton(onClick = { appSettings() }, contentPadding = PaddingValues(0.dp)) {
                                                Text(l(UiR.string.daytess_permission_settings))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (unavailable) AlertDialog(onDismissRequest = { unavailable = false },
                text = { Text(l(UiR.string.daytess_permission_unavailable)) },
                confirmButton = { TextButton(onClick = { unavailable = false }) { Text(l(UiR.string.daytess_done)) } })
        } } })
    }
}
