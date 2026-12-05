package app.openband.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import app.openband.ui.showPairingKey
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.activities.AuthKeyActivity
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsPreferenceConst
import nodomain.freeyourgadget.gadgetbridge.impl.GBDeviceCandidate
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import nodomain.freeyourgadget.gadgetbridge.util.DeviceHelper
import nodomain.freeyourgadget.gadgetbridge.util.kotlin.getParcelableCompat

class BandKeyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val candidate = intent.getParcelableCompat<GBDeviceCandidate>(AuthKeyActivity.EXTRA_DEVICE_CANDIDATE)
        if (candidate == null || DeviceHelper.getInstance().resolveDeviceType(candidate) != DeviceType.MIBAND10) {
            finish()
            return
        }
        enableEdgeToEdge()
        val prefs = GBApplication.getDeviceSpecificSharedPrefs(candidate.macAddress)
        val preference = DeviceSettingsPreferenceConst.PREF_AUTH_KEY
        showPairingKey(prefs.getString(preference, "").orEmpty()) { key ->
            prefs.edit().putString(preference, key).apply()
            setResult(RESULT_OK, Intent().putExtra(AuthKeyActivity.EXTRA_DEVICE_CANDIDATE_RESULT, candidate))
            finish()
        }
    }
}
