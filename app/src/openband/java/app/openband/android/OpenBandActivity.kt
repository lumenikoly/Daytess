package app.openband.android

import android.content.BroadcastReceiver
import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import app.openband.ui.showOpenBand
import app.openband.ui.BandViewModel
import app.openband.api.BandConfig
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.activities.discovery.DiscoveryRequirementsActivity
import nodomain.freeyourgadget.gadgetbridge.devices.DeviceManager
import nodomain.freeyourgadget.gadgetbridge.externalevents.NotificationListener

class OpenBandActivity : ComponentActivity() {
    private var installAddress: String? = null
    private var installKind: String? = null
    private val packagePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val address = installAddress
        val kind = installKind
        installAddress = null; installKind = null
        if (uri != null && kind != null) {
            val app = application as GBApplication
            val device = app.deviceManager.devices.firstOrNull { it.address == address }
            if (address == null && nodomain.freeyourgadget.gadgetbridge.BuildConfig.DEBUG && nodomain.freeyourgadget.gadgetbridge.BuildConfig.DAYTESS_DEMO) {
                val name = runCatching { contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: uri.lastPathSegment.orEmpty()
                val prefs = getSharedPreferences("daytess_demo_band", 0)
                val key = if (kind == BandConfig.INSTALL_WATCHFACE.name) "watchface_files" else "app_files"
                prefs.edit().putStringSet(key, prefs.getStringSet(key, emptySet()).orEmpty() + name).apply()
                Toast.makeText(this, "Файл добавлен", Toast.LENGTH_SHORT).show()
            } else if (device == null || !device.isInitialized || device.isBusy) {
                Toast.makeText(this, "Подключи браслет и повтори выбор файла", Toast.LENGTH_LONG).show()
            } else {
                val intent = runCatching { nodomain.freeyourgadget.gadgetbridge.activities.install.InstallLauncher.createIntent(this, device, listOf(uri), Bundle.EMPTY) }
                    .onFailure { android.util.Log.w("OpenBand", "Could not open selected package", it) }.getOrNull()
                if (intent == null) Toast.makeText(this, "Файл не подходит для этого браслета", Toast.LENGTH_LONG).show()
                else startActivity(intent)
            }
        }
    }
    private val enableBluetooth = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) model.connect()
    }

    private val connectPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) connectBand()
        else Toast.makeText(this, "Для подключения разрешите доступ к устройствам поблизости", Toast.LENGTH_LONG).show()
    }
    private val model: BandViewModel by viewModels {
        viewModelFactory { initializer { BandViewModel(GadgetbridgeBand(application as GBApplication)) } }
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            model.refresh(reload = intent.action == GBApplication.ACTION_NEW_DATA)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installAddress = savedInstanceState?.getString("installAddress")
        installKind = savedInstanceState?.getString("installKind")
        enableEdgeToEdge()
        showOpenBand(model.state, model::read, ::connectBand, model::sync, model::find,
            pair = { startActivity(Intent(this, DiscoveryRequirementsActivity::class.java)) },
            loadHistory = model::history, setSetting = model::setSetting, saveGoals = model::saveGoals, notifications = ::manageNotifications,
            saveAlarm = model::saveAlarm, configureBand = ::configureBand)
    }
    private fun configureBand(section: BandConfig) {
        val app = application as GBApplication
        val device = app.deviceManager.devices.firstOrNull { it.type == DeviceType.MIBAND10 }
        if (section == BandConfig.INSTALL_WATCHFACE || section == BandConfig.INSTALL_APP) {
            if (device == null && !nodomain.freeyourgadget.gadgetbridge.BuildConfig.DAYTESS_DEMO || device != null && (!device.isInitialized || device.isBusy)) {
                Toast.makeText(this, "Подключи браслет и дождись завершения обмена", Toast.LENGTH_LONG).show(); return
            }
            installAddress = device?.address; installKind = section.name
            packagePicker.launch(arrayOf("*/*")); return
        }
        if (device == null) return
        if (section == BandConfig.WATCHFACES || section == BandConfig.APPS) {
            val coordinator = device.deviceCoordinator
            val supported = if (section == BandConfig.WATCHFACES) coordinator.supportsWatchfaceManagement(device) else coordinator.supportsInstalledAppManagement(device)
            if (supported) startActivity(Intent(this, nodomain.freeyourgadget.gadgetbridge.activities.appmanager.AppManagerActivity::class.java)
                .putExtra(nodomain.freeyourgadget.gadgetbridge.impl.GBDevice.EXTRA_DEVICE, device)
                .putExtra(nodomain.freeyourgadget.gadgetbridge.activities.appmanager.AppManagerActivity.EXTRA_INITIAL_TAB,
                    if (section == BandConfig.WATCHFACES) "watchfaces" else "apps"))
            else Toast.makeText(this, "Эта функция недоступна на браслете", Toast.LENGTH_LONG).show()
            return
        }
        if (section == BandConfig.ALARMS) {
            startActivity(Intent(this, nodomain.freeyourgadget.gadgetbridge.activities.ConfigureAlarms::class.java)
                .putExtra(nodomain.freeyourgadget.gadgetbridge.impl.GBDevice.EXTRA_DEVICE, device))
            return
        }
        val key = when (section) {
            BandConfig.DISPLAY -> "screen_brightness"
            BandConfig.HEALTH -> nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsPreferenceConst.PREF_HEARTRATE_USE_FOR_SLEEP_DETECTION
            BandConfig.QUIET -> "do_not_disturb"
            BandConfig.NOTIFICATIONS -> "screen_on_on_notifications"
            else -> null
        }
        if (key == null) nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsActivity.start(this, device)
        else nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsActivity.start(this, device, key)
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("installAddress", installAddress)
        outState.putString("installKind", installKind)
        super.onSaveInstanceState(outState)
    }

    private fun connectBand() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            connectPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
            return
        }
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: return
        if (adapter.isEnabled) model.connect()
        else enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    }

    private fun manageNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val component = ComponentName(this, NotificationListener::class.java)
            val details = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
            if (details.resolveActivity(packageManager) != null) {
                startActivity(details)
                return
            }
        }
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    override fun onStart() {
        super.onStart()
        LocalBroadcastManager.getInstance(this).registerReceiver(receiver, IntentFilter().apply {
            addAction(DeviceManager.ACTION_DEVICES_CHANGED)
            addAction(GBApplication.ACTION_NEW_DATA)
            addAction(nodomain.freeyourgadget.gadgetbridge.model.DeviceService.ACTION_SAVE_ALARMS)
        })
        model.refresh(reload = true)
        val app = application as GBApplication
        if (app.deviceManager.devices.isNotEmpty() && (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED)) {
            app.deviceServiceInstance.requestDeviceInfo()
        }
    }

    override fun onStop() {
        model.find(false)
        LocalBroadcastManager.getInstance(this).unregisterReceiver(receiver)
        super.onStop()
    }
}
