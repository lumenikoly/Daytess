package app.openband.android

import android.bluetooth.BluetoothDevice
import io.mockk.every
import io.mockk.mockk
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.impl.GBDeviceCandidate
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import nodomain.freeyourgadget.gadgetbridge.test.TestBase
import nodomain.freeyourgadget.gadgetbridge.util.DeviceHelper
import org.junit.Assert.*
import org.junit.Test

class BandSupportTest : TestBase() {
    @Test fun discoveryRecognizesAllFourBandsAndRejectsOtherModels() {
        val helper = DeviceHelper.getInstance()
        val names = mapOf(
            "Xiaomi Smart Band 8 A123" to DeviceType.MIBAND8,
            "Xiaomi Smart Band 9 B234" to DeviceType.MIBAND9,
            "Xiaomi Smart Band 10 C345" to DeviceType.MIBAND10,
            "Xiaomi Smart Band 11 D456" to DeviceType.MIBAND11,
            "Xiaomi Smart Band 8 Pro A123" to DeviceType.UNKNOWN,
            "Xiaomi Band 9 Active A123" to DeviceType.UNKNOWN,
            "Xiaomi Band 11 Active A123" to DeviceType.UNKNOWN,
            "Redmi Watch 4 A123" to DeviceType.UNKNOWN,
        )
        names.entries.forEachIndexed { index, (name, expected) ->
            val candidate = mockk<GBDeviceCandidate> {
                every { macAddress } returns "00:11:22:33:44:${index.toString().padStart(2, '0')}"
                every { device } returns mockk<BluetoothDevice>()
                every { getName() } returns name
            }
            assertEquals(name, expected, helper.resolveDeviceType(candidate, false))
        }
    }

    @Test fun selectedBandStaysSelectedAcrossConnectionsAndAppRecreation() {
        val prefs = app.defaultSharedPreferences
        prefs.edit().remove(ACTIVE_BAND).commit()
        val eight = band("00:00:00:00:00:08", DeviceType.MIBAND8)
        val ten = band("00:00:00:00:00:10", DeviceType.MIBAND10)
        val application = mockk<GBApplication> {
            every { defaultSharedPreferences } returns prefs
            every { deviceManager.devices } returns listOf(eight, ten)
        }
        // Existing Band 10 installations retain their source on upgrade.
        assertSame(ten, application.daytessBand())
        prefs.edit().putString(ACTIVE_BAND, eight.address).commit()
        assertSame(eight, application.daytessBand())
        assertEquals(eight.address, prefs.getString(ACTIVE_BAND, null))
        val recreated = mockk<GBApplication> {
            every { defaultSharedPreferences } returns prefs
            every { deviceManager.devices } returns listOf(ten, eight)
        }
        assertSame(eight, recreated.daytessBand())
        // A removed device no longer prevents using a remaining supported band.
        every { application.deviceManager.devices } returns listOf(ten)
        assertSame(ten, application.daytessBand())
    }

    @Test fun otherVariantsAreNeverChosenAsTheActiveBand() {
        val application = mockk<GBApplication> {
            every { defaultSharedPreferences } returns app.defaultSharedPreferences
            every { deviceManager.devices } returns listOf(
                band("00:00:00:00:00:01", DeviceType.MIBAND8PRO),
                band("00:00:00:00:00:02", DeviceType.MIBAND11ACTIVE),
            )
        }
        assertTrue(application.daytessBands().isEmpty())
        assertNull(application.daytessBand())
    }

    private fun band(address: String, type: DeviceType): GBDevice = mockk {
        every { getAddress() } returns address
        every { getType() } returns type
    }
}
