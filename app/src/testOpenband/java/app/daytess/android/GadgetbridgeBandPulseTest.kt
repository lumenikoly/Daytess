package app.daytess.android

import app.daytess.api.Pulse
import app.daytess.api.Workout
import io.mockk.every
import io.mockk.mockk
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import kotlinx.coroutines.runBlocking
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.database.DBHelper
import nodomain.freeyourgadget.gadgetbridge.devices.xiaomi.XiaomiManualSampleProvider
import nodomain.freeyourgadget.gadgetbridge.entities.BaseActivitySummary
import nodomain.freeyourgadget.gadgetbridge.entities.DaoSession
import nodomain.freeyourgadget.gadgetbridge.entities.XiaomiActivityFile
import nodomain.freeyourgadget.gadgetbridge.entities.XiaomiActivitySample
import nodomain.freeyourgadget.gadgetbridge.entities.XiaomiManualSample
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi.activity.XiaomiActivityFileId
import nodomain.freeyourgadget.gadgetbridge.test.TestBase
import nodomain.freeyourgadget.gadgetbridge.util.CheckSums
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GadgetbridgeBandPulseTest : TestBase() {
    @get:Rule val files = TemporaryFolder()
    private val date = LocalDate.of(2026, 11, 20)
    private val start = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toEpochSecond()

    @Test
    fun historyRefreshesAfterManualHeartRateArrives() = runBlocking {
        val band = band("00:11:22:33:44:10")
        val otherBand = band("00:11:22:33:44:11")
        registerDeviceWithManager(band)
        val deviceId = requireNotNull(DBHelper.getDevice(band, daoSession).id)
        val otherId = requireNotNull(DBHelper.getDevice(otherBand, daoSession).id)
        daoSession.xiaomiActivitySampleDao.insert(XiaomiActivitySample(start.toInt(), deviceId).apply {
            userId = requireNotNull(DBHelper.getUser(daoSession).id)
            heartRate = 70
            rawKind = ActivityKind.ACTIVITY.code
        })
        releaseDbHandler()

        val repository = GadgetbridgeBand(app)
        assertEquals(listOf(Pulse(start, 70)), repository.history(date).last().pulse)

        GBApplication.acquireDB().use { db ->
            val session = db.daoSession
            val hr = XiaomiManualSampleProvider.TYPE_HR
            insertManual(session, deviceId, start, hr, 88)
            insertManual(session, deviceId, start + 35, hr, 91)
            insertManual(session, deviceId, start + 45, XiaomiManualSampleProvider.TYPE_SPO2, 98)
            insertManual(session, otherId, start + 50, hr, 95)
            insertManual(session, deviceId, start + 55, hr, 255)
        }

        assertEquals(listOf(Pulse(start, 88), Pulse(start + 35, 91)), repository.history(date).last().pulse)
    }

    @Test
    fun workoutTrackUsesSummaryOwnerEvenWhenAnotherBandIsSelected() = runBlocking {
        val band = band("00:11:22:33:44:10")
        val otherBand = band("00:11:22:33:44:11")
        val deviceId = requireNotNull(DBHelper.getDevice(band, daoSession).id)
        val otherId = requireNotNull(DBHelper.getDevice(otherBand, daoSession).id)
        val summaryId = insertWorkout(deviceId, 147)
        insertWorkout(otherId, 185)
        releaseDbHandler()

        val preferences = app.defaultSharedPreferences
        preferences.edit().putString(ACTIVE_BAND, otherBand.address).commit()
        val database = app.databaseManager
        val application = mockk<GBApplication> {
            every { databaseManager } returns database
            every { defaultSharedPreferences } returns preferences
            every { deviceManager.devices } returns listOf(band, otherBand)
        }
        val repository = GadgetbridgeBand(application)
        val workout = Workout(start * 1000, (start + 60) * 1000, "running", null, null, null,
            source = band.address, summaryId = summaryId)

        assertEquals(otherBand.address, application.daytessBand()?.address)
        assertEquals(listOf(Pulse(start, 147), Pulse(start + 1, 148)), repository.workoutPulse(workout))
        assertTrue(repository.workoutPulse(workout.copy(source = otherBand.address)).isEmpty())
        assertTrue(repository.workoutPulse(workout.copy(endMillis = workout.endMillis + 1_000)).isEmpty())
    }

    private fun band(address: String) = GBDevice(address, "Xiaomi Band", "Band", "Band", DeviceType.MIBAND10)

    private fun insertManual(session: DaoSession, device: Long, seconds: Long, sampleType: Int, bpm: Int) {
        session.xiaomiManualSampleDao.insert(XiaomiManualSample().apply {
            deviceId = device
            timestamp = seconds * 1000
            userId = requireNotNull(DBHelper.getUser(session).id)
            type = sampleType
            value = bpm
        })
    }

    private fun insertWorkout(device: Long, firstBpm: Int): Long {
        val summaryId = daoSession.baseActivitySummaryDao.insert(BaseActivitySummary().apply {
            deviceId = device
            userId = requireNotNull(DBHelper.getUser(daoSession).id)
            startTime = Date(start * 1000)
            endTime = Date((start + 60) * 1000)
            activityKind = ActivityKind.RUNNING.code
        })
        val id = XiaomiActivityFileId(Date(start * 1000), 0, 1, 1, 0, 2)
        // A v2 two-reading DETAILS stream, including its little-endian count, start time, and CRC.
        val bytes = ByteBuffer.allocate(26).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(id.toBytes())
            put(0)
            put(0xc0.toByte())
            putInt(2)
            putInt(start.toInt())
            put(0)
            put(firstBpm.toByte())
            put(0)
            put((firstBpm + 1).toByte())
            put(0)
            putInt(CheckSums.getCRC32(array(), 0, position()))
        }.array()
        val details = files.newFile("workout-$device.bin").apply { writeBytes(bytes) }
        daoSession.xiaomiActivityFileDao.insert(XiaomiActivityFile().apply {
            deviceId = device
            timestamp = start
            type = id.typeCode
            subtype = id.subtypeCode
            detailType = id.detailTypeCode
            version = id.version
            filePath = details.absolutePath
        })
        return summaryId
    }
}
