package app.openband.ui

import app.openband.api.*
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BandViewModelTest {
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

    private class FakeBand : BandRepository {
        var saved = DailyGoals(8000, 350, 12)
        override fun setSetting(setting: BandSetting, enabled: Boolean) {}
        override fun goals() = saved
        override fun saveGoals(goals: DailyGoals) { saved = goals }
        var current = BandStatus()
        var requests = 0
        override fun status() = current
        override fun connect() {}
        override fun sync() { requests++ }
        override fun find(start: Boolean) {}
        override suspend fun history(through: LocalDate) =
            listOf(BandDay(through, 0, emptyList(), emptyList(), emptyList()))
    }
}
