package app.openband.android

import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import nodomain.freeyourgadget.gadgetbridge.util.OpenBandDeviceTypes

internal const val ACTIVE_BAND = "daytess_active_band"

internal fun GBApplication.daytessBands(): List<GBDevice> =
    deviceManager.devices.filter { OpenBandDeviceTypes.supports(it.type) }.sortedBy { it.address }

/** Keep the same source while offline; never switch history just because another band connects. */
internal fun GBApplication.daytessBand(): GBDevice? {
    val devices = daytessBands()
    val selected = defaultSharedPreferences.getString(ACTIVE_BAND, null)
    val device = devices.firstOrNull { it.address == selected }
        ?: devices.firstOrNull { it.type == DeviceType.MIBAND10 }
        ?: devices.firstOrNull()
    if (device != null && device.address != selected) {
        defaultSharedPreferences.edit().putString(ACTIVE_BAND, device.address).apply()
    }
    return device
}
