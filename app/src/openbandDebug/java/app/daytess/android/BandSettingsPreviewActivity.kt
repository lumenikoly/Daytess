package app.daytess.android

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsActivity

/** Manual debug preview using the same isolated fixture as the demo screen. */
class BandSettingsPreviewActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        DemoBandSettings.create(this)?.let { device ->
            val section = intent.getStringExtra("section") ?: "ALL"
            val target = when (section) {
                "PERMISSIONS" -> BandPermissionsActivity::class.java
                "QUIET" -> BandQuietHoursActivity::class.java
                else -> BandSettingsActivity::class.java
            }
            startActivity(Intent(this, target)
                .putExtra(GBDevice.EXTRA_DEVICE, device)
                .putExtra("demo", true)
                .putStringArrayListExtra("needed", arrayListOf<String>().apply {
                    intent.getStringExtra("permission")?.let { name ->
                        if (nodomain.freeyourgadget.gadgetbridge.util.permissions.GBPermission.entries.any { it.name == name }) add(name)
                    }
                })
                .putExtra(DeviceSettingsActivity.MENU_ENTRY_POINT, DeviceSettingsActivity.MENU_ENTRY_POINTS.DEVICE_SETTINGS)
                .putExtra("daytess_section", section))
        }
        finish()
    }
}
