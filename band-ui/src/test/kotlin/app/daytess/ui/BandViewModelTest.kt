package app.daytess.ui

import app.daytess.api.*
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BandViewModelTest : DaytessTest() {
    private val dispatcher = StandardTestDispatcher()
    private val band = FakeBand()
    private lateinit var model: BandViewModel

    @Before fun setup() {
        Dispatchers.setMain(dispatcher)
        model = BandViewModel(band)
    }

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun firstConnectionWaitsForCompletionAndCoalescesTaps() = runTest(dispatcher) {
        band.current = BandStatus(Connection.READY)
        model.refresh()
        model.sync()
        assertEquals(1, band.requests)
        assertTrue(model.state.value.awaitingSync)
        assertNull(model.state.value.status.lastTransferMillis)
        band.current = band.current.copy(lastTransferMillis = 1234L)
        model.refresh()
        runCurrent()
        assertFalse(model.state.value.awaitingSync)
        assertEquals(1234L, model.state.value.status.lastTransferMillis)
    }

    @Test fun disconnectedBandKeepsHistoryAndOffersRetryAfterReconnection() = runTest(dispatcher) {
        band.current = BandStatus(Connection.READY)
        model.refresh()
        band.current = BandStatus(Connection.OFFLINE)
        model.refresh(reload = true)
        runCurrent()
        assertFalse(model.state.value.awaitingSync)
        assertEquals(0L, model.state.value.days.single().steps)
        assertNotNull(model.state.value.syncMessage)
        assertEquals(1, band.requests)
    }

    @Test fun requestWithoutAResponseTimesOut() = runTest(dispatcher) {
        band.current = BandStatus(Connection.READY)
        model.refresh()
        advanceTimeBy(46_000)
        assertFalse(model.state.value.awaitingSync)
        assertNull(model.state.value.status.lastTransferMillis)
    }

    @Test fun goalsPersistOfflineAndSurviveRecreation() {
        val goals = DailyGoals(6500, 280, 9)
        model.saveGoals(goals)
        assertEquals(goals, model.state.value.goals)
        assertEquals(goals, BandViewModel(band).state.value.goals)
    }

    @Test fun switchingBandsClearsOldHistoryAndPendingSync() = runTest(dispatcher) {
        band.current = BandStatus(Connection.READY, source = "old")
        model.refresh()
        runCurrent()
        assertTrue(model.state.value.awaitingSync)
        assertFalse(model.state.value.days.isEmpty())
        model.selectDevice("new")
        assertEquals("new", model.state.value.status.source)
        assertTrue(model.state.value.days.isEmpty())
        assertFalse(model.state.value.awaitingSync)
        assertNull(model.state.value.syncMessage)
        runCurrent()
        assertEquals(9L, model.state.value.days.single().steps)
        advanceTimeBy(46_000)
        assertNull(model.state.value.syncMessage)
    }

    @Test fun everySettingChangeProducesFeedbackEvenWhenTheMessageIsUnchanged() = runTest(dispatcher) {
        band.current = BandStatus(Connection.READY, lastTransferMillis = 1234L)
        model.refresh()
        model.setSetting(BandSetting.MOVE_REMINDERS, true)
        val first = model.state.value
        model.setSetting(BandSetting.MOVE_REMINDERS, false)
        assertEquals(2, band.settingWrites)
        assertEquals(first.settingsFeedbackId + 1, model.state.value.settingsFeedbackId)
        assertEquals(l(R.string.daytess_settings_saved_short), model.state.value.settingsFeedback)
        assertEquals(l(R.string.daytess_settings_sent_unconfirmed), model.state.value.settingsMessage)
    }

    @Test fun alarmsConfirmCreateToggleAndDeleteAndReportFailures() = runTest(dispatcher) {
        band.current = BandStatus(Connection.READY, lastTransferMillis = 1234L)
        model.refresh()
        val alarm = BandAlarm(0, 7, 30, 31)
        model.saveAlarm(alarm, false)
        model.saveAlarm(alarm.copy(enabled = false), false)
        model.saveAlarm(alarm, true)
        assertEquals(3, band.alarmWrites)
        assertEquals(3L, model.state.value.settingsFeedbackId)
        assertEquals(l(R.string.daytess_alarm_settings_sent), model.state.value.settingsFeedback)
        band.failAlarm = true
        assertFalse(model.saveAlarm(alarm, false))
        assertEquals(l(R.string.daytess_could_not_save_alarm), model.state.value.settingsFeedback)
    }

    @Test fun offlineAndBusySettingsNeverReportSuccessOrWriteToTheBand() = runTest(dispatcher) {
        for (status in listOf(BandStatus(Connection.OFFLINE), BandStatus(Connection.READY, busy = "Sync"))) {
            band.current = status
            model.setSetting(BandSetting.MOVE_REMINDERS, true)
            model.saveAlarm(BandAlarm(0, 7, 30, 31), false)
            assertEquals(l(R.string.daytess_settings_failed_short), model.state.value.settingsFeedback)
        }
        assertEquals(0, band.settingWrites)
        assertEquals(0, band.alarmWrites)
    }

    @Test fun failedCommandsAreRecoverableAndDoNotLeaveProgressRunning() = runTest(dispatcher) {
        band.current = BandStatus(Connection.READY, lastTransferMillis = 1234L)
        band.failCommands = true
        model.refresh()
        model.connect()
        assertNotNull(model.state.value.syncMessage)
        model.find(true)
        assertFalse(model.state.value.finding)
        model.sync()
        assertFalse(model.state.value.awaitingSync)
        assertEquals(l(R.string.daytess_could_not_sync_data), model.state.value.syncMessage)
        band.failCommands = false
        model.sync()
        assertTrue(model.state.value.awaitingSync)
        band.current = band.current.copy(lastTransferMillis = 2345L)
        model.refresh()
        assertFalse(model.state.value.awaitingSync)
        assertNull(model.state.value.syncMessage)
    }

    @Test fun longSyncDetectsMissedDisconnectEvenWithStaleBusyFlag() = runTest(dispatcher) {
        band.current = BandStatus(Connection.READY)
        model.refresh()
        band.current = band.current.copy(busy = "Sync")
        advanceTimeBy(46_000)
        assertTrue(model.state.value.awaitingSync)
        band.current = band.current.copy(connection = Connection.OFFLINE)
        advanceTimeBy(5_000)
        assertFalse(model.state.value.awaitingSync)
        assertEquals(Connection.OFFLINE, model.state.value.status.connection)
    }

    @Test fun staleBusyFlagCannotPollForeverAndLateTransferClearsTimeout() = runTest(dispatcher) {
        band.current = BandStatus(Connection.READY)
        model.refresh()
        band.current = band.current.copy(busy = "Sync")
        advanceTimeBy(181_000)
        assertFalse(model.state.value.awaitingSync)
        assertNotNull(model.state.value.syncMessage)
        band.current = band.current.copy(busy = null, lastTransferMillis = 300L)
        model.refresh()
        assertNull(model.state.value.syncMessage)
        assertEquals(1, band.requests)
    }

    @Test fun openSyncCoalescesForegroundEventsAndWaitsForConnection() = runTest(dispatcher) {
        band.current = BandStatus(Connection.OFFLINE, source = "watch", lastTransferMillis = 100L)
        assertTrue(model.onAppForeground())
        assertFalse(model.onAppForeground())
        assertEquals(0, band.requests)
        band.current = band.current.copy(connection = Connection.READY)
        model.refresh()
        model.refresh()
        assertEquals(1, band.requests)
        band.current = band.current.copy(lastTransferMillis = 200L)
        model.refresh()
        model.onAppBackground()
        assertTrue(model.onAppForeground())
        assertEquals(2, band.requests)
        band.current = band.current.copy(lastTransferMillis = 300L)
        model.refresh()
    }

    @Test fun alarmCannotOverwriteANewlyOccupiedSlotOrAnotherDevice() = runTest(dispatcher) {
        val alarm = BandAlarm(0, 7, 30)
        band.current = BandStatus(Connection.READY, source = "first", alarmSlots = 1, lastTransferMillis = 1L)
        model.refresh()
        band.current = band.current.copy(alarms = listOf(alarm.copy(hour = 9)))
        assertFalse(model.saveAlarm(alarm, false))
        band.current = band.current.copy(source = "second", alarms = emptyList())
        assertFalse(model.saveAlarm(alarm, false))
        assertEquals(0, band.alarmWrites)
    }

    private class FakeBand : BandRepository {
        var saved = DailyGoals(8000, 350, 12)
        var settingWrites = 0
        var alarmWrites = 0
        var failAlarm = false
        override fun setSetting(setting: BandSetting, enabled: Boolean) { settingWrites++ }
        override fun saveAlarm(alarm: BandAlarm, delete: Boolean) {
            check(!failAlarm)
            alarmWrites++
        }
        override fun goals() = saved
        override fun saveGoals(goals: DailyGoals) { saved = goals }
        var current = BandStatus()
        var requests = 0
        override fun status() = current
        var failCommands = false
        override fun connect() { check(!failCommands) }
        override fun sync() { check(!failCommands); requests++ }
        override fun find(start: Boolean) { check(!failCommands) }
        override fun selectDevice(source: String) {
            current = BandStatus(Connection.OFFLINE, source = source)
        }
        override suspend fun history(through: LocalDate) =
            listOf(BandDay(through, if (current.source == "new") 9 else 0, emptyList(), emptyList(), emptyList()))
    }
}
