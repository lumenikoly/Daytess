package app.daytess.android

import app.daytess.ui.l
import app.daytess.ui.R as UiR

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
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import app.daytess.ui.showOpenBand
import app.daytess.ui.BandViewModel
import app.daytess.api.BandConfig
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.activities.discovery.DiscoveryRequirementsActivity
import nodomain.freeyourgadget.gadgetbridge.devices.DeviceManager
import nodomain.freeyourgadget.gadgetbridge.externalevents.NotificationListener

class DaytessActivity : ComponentActivity() {
    private var receiverBound = false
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
                Toast.makeText(this, l(UiR.string.daytess_file_added), Toast.LENGTH_SHORT).show()
            } else if (device == null || !device.isInitialized || device.isBusy) {
                Toast.makeText(this, l(UiR.string.daytess_connect_your_band_and_choose_the_file_again), Toast.LENGTH_LONG).show()
            } else {
                val intent = runCatching { nodomain.freeyourgadget.gadgetbridge.activities.install.InstallLauncher.createIntent(this, device, listOf(uri), Bundle.EMPTY) }
                    .onFailure { android.util.Log.w("OpenBand", "Could not open selected package", it) }.getOrNull()
                if (intent == null) Toast.makeText(this, l(UiR.string.daytess_this_file_is_not_compatible_with_your_band), Toast.LENGTH_LONG).show()
                else startActivity(intent)
            }
        }
    }
    private val enableBluetooth = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) model.connect()
    }

    private val connectPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) connectBand()
        else Toast.makeText(this, l(UiR.string.daytess_allow_access_to_nearby_devices_to_connect), Toast.LENGTH_LONG).show()
    }
    private val model: BandViewModel by viewModels {
        viewModelFactory { initializer { BandViewModel(GadgetbridgeBand(application as GBApplication)) } }
    }
    private val foregroundObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_START -> if (!isFinishing && !DaytessBackup.pending(this) && model.onAppForeground()) connectForForegroundSync()
            Lifecycle.Event.ON_STOP -> model.onAppBackground()
            else -> Unit
        }
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            model.refresh(reload = intent.action == GBApplication.ACTION_NEW_DATA)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        GBApplication.setLanguage(GBApplication.getPrefs().getString("language", "default") ?: "default")
        nodomain.freeyourgadget.gadgetbridge.util.AndroidUtils.setLanguage(this, GBApplication.getLanguage())
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setOnExitAnimationListener { screen ->
            screen.view.animate().alpha(0f).setDuration(280L)
                .setInterpolator(android.view.animation.DecelerateInterpolator())
                .withEndAction { screen.remove() }.start()
        }
        if (redirectPendingRestore()) return
        ProcessLifecycleOwner.get().lifecycle.addObserver(foregroundObserver)
        installAddress = savedInstanceState?.getString("installAddress")
        installKind = savedInstanceState?.getString("installKind")
        enableEdgeToEdge()
        showOpenBand(model.state, model::read, ::connectBand, model::sync, model::find,
            pair = { startActivity(Intent(this, DiscoveryRequirementsActivity::class.java)) },
            loadHistory = model::history, loadWorkoutPulse = model::workoutPulse,
            setSetting = model::setSetting, saveGoals = model::saveGoals, notifications = ::manageNotifications,
            saveAlarm = model::saveAlarm, configureBand = ::configureBand, selectDevice = model::selectDevice, setAutoSync = model::setAutoSync, setSyncPeriod = model::setSyncPeriod,
            yearPreview = if (nodomain.freeyourgadget.gadgetbridge.BuildConfig.DEBUG && nodomain.freeyourgadget.gadgetbridge.BuildConfig.DAYTESS_DEMO &&
                (application as GBApplication).daytessBand() == null) intent.getIntExtra("daytess_year_preview", -1)
                    .takeIf { it in 1970 until java.time.LocalDate.now().year } else null,
            language = GBApplication.getPrefs().getString("language", "default") ?: "default",
            changeLanguage = { code ->
                GBApplication.getPrefs().preferences.edit().putString("language", code).apply()
                GBApplication.setLanguage(code)
                app.daytess.ui.showSettingsFeedback(this)
                nodomain.freeyourgadget.gadgetbridge.util.GB.refreshDaytessNotification(this)
                model.refresh(reload = true)
                recreate()
            })
    }
    private fun configureBand(section: BandConfig) {
        val app = application as GBApplication
        val device = app.daytessBand()
        if (section == BandConfig.VIBRATIONS) {
            val target = device ?: DemoBandSettings.create(app) ?: return
            startActivity(Intent(this, BandVibrationsActivity::class.java)
                .putExtra(nodomain.freeyourgadget.gadgetbridge.impl.GBDevice.EXTRA_DEVICE, target))
            return
        }
        if (section == BandConfig.QUIET) {
            startActivity(Intent(this, BandQuietHoursActivity::class.java).putExtra("demo", device == null))
            return
        }
        if (section == BandConfig.CALLS) {
            startActivity(Intent(this, CallsActivity::class.java).putExtra("demo", device == null))
            return
        }
        if (section == BandConfig.BACKUP) { startActivity(Intent(this, BackupActivity::class.java)); return }
        if (section == BandConfig.INSTALL_WATCHFACE || section == BandConfig.INSTALL_APP) {
            if (device == null && !nodomain.freeyourgadget.gadgetbridge.BuildConfig.DAYTESS_DEMO || device != null && (!device.isInitialized || device.isBusy)) {
                Toast.makeText(this, l(UiR.string.daytess_connect_your_band_and_wait_for_sync_to_finish), Toast.LENGTH_LONG).show(); return
            }
            installAddress = device?.address; installKind = section.name
            packagePicker.launch(arrayOf("*/*")); return
        }
        if (section == BandConfig.NOTIFICATION_APPS) {
            startActivity(Intent(this, NotificationAppsActivity::class.java).putExtra("demo",
                device == null && nodomain.freeyourgadget.gadgetbridge.BuildConfig.DEBUG && nodomain.freeyourgadget.gadgetbridge.BuildConfig.DAYTESS_DEMO))
            return
        }
        if (device == null) {
            val preview = DemoBandSettings.create(app) ?: return
            if (section in listOf(BandConfig.DISPLAY, BandConfig.QUIET, BandConfig.HEALTH, BandConfig.NOTIFICATIONS, BandConfig.ALL)) {
                startActivity(Intent(this, BandSettingsActivity::class.java)
                    .putExtra(nodomain.freeyourgadget.gadgetbridge.impl.GBDevice.EXTRA_DEVICE, preview)
                    .putExtra(nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsActivity.MENU_ENTRY_POINT,
                        nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsActivity.MENU_ENTRY_POINTS.DEVICE_SETTINGS)
                    .putExtra("daytess_section", section.name))
            }
            return
        }
        if (section == BandConfig.WATCHFACES || section == BandConfig.APPS) {
            val coordinator = device.deviceCoordinator
            val supported = if (section == BandConfig.WATCHFACES) coordinator.supportsWatchfaceManagement(device) else coordinator.supportsInstalledAppManagement(device)
            if (supported) startActivity(Intent(this, nodomain.freeyourgadget.gadgetbridge.activities.appmanager.AppManagerActivity::class.java)
                .putExtra(nodomain.freeyourgadget.gadgetbridge.impl.GBDevice.EXTRA_DEVICE, device)
                .putExtra(nodomain.freeyourgadget.gadgetbridge.activities.appmanager.AppManagerActivity.EXTRA_INITIAL_TAB,
                    if (section == BandConfig.WATCHFACES) "watchfaces" else "apps"))
            else Toast.makeText(this, l(UiR.string.daytess_this_feature_is_not_available_on_your_band), Toast.LENGTH_LONG).show()
            return
        }
        startActivity(Intent(this, BandSettingsActivity::class.java)
            .putExtra(nodomain.freeyourgadget.gadgetbridge.impl.GBDevice.EXTRA_DEVICE, device)
            .putExtra(nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsActivity.MENU_ENTRY_POINT,
                nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsActivity.MENU_ENTRY_POINTS.DEVICE_SETTINGS)
            .putExtra("daytess_section", section.name))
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

    private fun connectForForegroundSync() {
        if (DaytessBackup.pending(this)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
        val device = (application as GBApplication).daytessBand() ?: return
        if (device.isInitialized || device.isConnecting || device.isConnected || device.isBusy) return
        try {
            if (getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true) model.connect()
        } catch (failure: SecurityException) {
            android.util.Log.w("Daytess", "Bluetooth permission changed before foreground sync", failure)
        } catch (failure: IllegalStateException) {
            android.util.Log.w("Daytess", "Bluetooth service unavailable for foreground sync", failure)
        }
    }

    override fun onDestroy() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(foregroundObserver)
        super.onDestroy()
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

    private fun redirectPendingRestore(): Boolean {
        if (!DaytessBackup.pending(this)) return false
        startActivity(Intent(this, BackupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
        return true
    }

    override fun onStart() {
        super.onStart()
        if (redirectPendingRestore()) return
        receiverBound = true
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
        if (receiverBound) {
            model.find(false)
            LocalBroadcastManager.getInstance(this).unregisterReceiver(receiver)
            receiverBound = false
        }
        super.onStop()
    }
}
