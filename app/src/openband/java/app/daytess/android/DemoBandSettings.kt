package app.daytess.android

import android.content.Context
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsPreferenceConst as Pref
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsUtils
import nodomain.freeyourgadget.gadgetbridge.devices.huami.HuamiConst
import nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi.XiaomiPreferences
import app.daytess.ui.R as UiR
import app.daytess.ui.l
import app.daytess.api.BandSetting

/** Synthetic capabilities use the real coordinator, isolated from every paired device. */
internal object DemoBandSettings {
    const val ADDRESS = "02:00:00:00:DA:7E"
    fun isFixture(device: GBDevice) = BuildConfig.DEBUG && BuildConfig.DAYTESS_DEMO && device.address == ADDRESS
    fun create(context: Context): GBDevice? {
        if (!BuildConfig.DEBUG || !BuildConfig.DAYTESS_DEMO) return null
        val app = context.applicationContext as GBApplication
        if (app.daytessBand() != null) return null
        val prefs = app.scopedPrefs.getDeviceSpecificSharedPrefs(ADDRESS)
        val edit = prefs.edit()
        for (key in listOf("feat_stress", "feat_spo2", "feat_inactivity", "feat_sleep_mode_schedule", "feat_goal_notification",
            "feat_vitality_score", "feat_screen_on_on_notifications", "feat_wear_mode")) {
            if (!prefs.contains(key)) edit.putBoolean(key, true)
        }
        if (!prefs.contains("alarm_slots")) edit.putInt("alarm_slots", 10)
        // The coordinator hides menu ordering until it has both item IDs and localized labels.
        val menu = linkedMapOf(
            "workouts" to UiR.string.daytess_workouts,
            "heart" to UiR.string.daytess_heart_rate,
            "sleep" to UiR.string.daytess_sleep,
            "stress" to UiR.string.daytess_stress,
            "alarms" to UiR.string.daytess_alarms,
            "timer" to UiR.string.daytess_timer,
        )
        val menuKey = HuamiConst.PREF_DISPLAY_ITEMS_SORTABLE
        edit.putBoolean(XiaomiPreferences.FEAT_DISPLAY_ITEMS, true)
            .putString(DeviceSettingsUtils.getPrefPossibleValuesKey(menuKey), menu.keys.joinToString(","))
            .putString(DeviceSettingsUtils.getPrefPossibleValueLabelsKey(menuKey), menu.values.joinToString(",") { l(it) })
        if (!prefs.contains(menuKey)) edit.putString(menuKey, menu.keys.joinToString(","))
        val previous = app.getSharedPreferences("daytess_demo_band", 0)
        for ((setting, key) in mapOf(
            BandSetting.SLEEP_MONITORING to Pref.PREF_HEARTRATE_USE_FOR_SLEEP_DETECTION,
            BandSetting.STRESS_MONITORING to Pref.PREF_HEARTRATE_STRESS_MONITORING,
            BandSetting.MOVE_REMINDERS to Pref.PREF_INACTIVITY_ENABLE,
            BandSetting.STRESS_REMINDERS to Pref.PREF_HEARTRATE_STRESS_RELAXATION_REMINDER,
        )) if (!prefs.contains(key)) edit.putBoolean(key, previous.getBoolean(setting.name, setting != BandSetting.MOVE_REMINDERS))
        edit.apply()
        return GBDevice(ADDRESS, "Smart Band 10", null, null, DeviceType.MIBAND10).apply {
            // Editable preview only: never registered in DeviceManager or connected over Bluetooth.
            setState(GBDevice.State.INITIALIZED)
        }
    }
}
