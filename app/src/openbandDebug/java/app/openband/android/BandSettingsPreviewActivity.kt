package app.openband.android

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsActivity

/** Manual debug preview of the real preference stack, with an unpaired/offline device. */
class BandSettingsPreviewActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (BuildConfig.DEBUG && BuildConfig.DAYTESS_DEMO) {
            val device = GBDevice("02:00:00:00:DA:7E", "Settings preview", null, null, DeviceType.MIBAND10)
            startActivity(Intent(this, BandSettingsActivity::class.java)
                .putExtra(GBDevice.EXTRA_DEVICE, device)
                .putExtra(DeviceSettingsActivity.MENU_ENTRY_POINT, DeviceSettingsActivity.MENU_ENTRY_POINTS.DEVICE_SETTINGS)
                .putExtra("daytess_section", intent.getStringExtra("section") ?: "ALL"))
        }
        finish()
    }
}
