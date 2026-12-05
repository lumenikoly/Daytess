package app.openband.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.openband.api.*
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BandViewModel(private val repository: BandRepository) : ViewModel() {
    private val mutable = MutableStateFlow(BandScreenState(goals = repository.goals()))
    val state = mutable.asStateFlow()
    private var reading: Job? = null
    private val historyCache = LinkedHashMap<LocalDate, List<BandDay>>(8, .75f, true)
    private var historyGeneration = 0L
    private var initialSyncRequested = false
    private var waiting: Job? = null

    fun refresh(reload: Boolean = false) {
        val before = mutable.value.status
        val now = repository.status()
        mutable.update { it.copy(status = now, days = if (before.source != now.source) emptyList() else it.days, finding = it.finding && now.connection == Connection.READY) }
        if (mutable.value.awaitingSync) {
            when {
                now.lastTransferMillis != before.lastTransferMillis -> finishWaiting(null)
                now.connection != Connection.READY -> finishWaiting("Связь прервана. Подключите браслет и повторите обмен.")
            }
        }
        if (!initialSyncRequested && now.connection == Connection.READY && now.busy == null && now.lastTransferMillis == null) {
            initialSyncRequested = true
            sync()
        }
        if (reload || before.source != now.source || (before.connection == Connection.UNPAIRED) != (now.connection == Connection.UNPAIRED)
            || before.lastTransferMillis != now.lastTransferMillis) {
            historyGeneration++
            historyCache.clear()
            read(mutable.value.through)
        }
    }

    suspend fun history(through: LocalDate): List<BandDay> {
        historyCache.get(through)?.let { return it }
        val generation = historyGeneration
        val days = repository.history(through)
        if (generation == historyGeneration) {
            historyCache[through] = days
            if (historyCache.size > 8) historyCache.remove(historyCache.keys.first())
        }
        return days
    }

    fun read(date: LocalDate) {
        reading?.cancel()
        mutable.update { it.copy(through = date, loading = true, error = null,
            days = if (it.through == date) it.days else emptyList()) }
        reading = viewModelScope.launch {
            try {
                val days = repository.history(date)
                mutable.update { it.copy(days = days, loading = false) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.e("OpenBand", "Could not read local history", failure)
                mutable.update { it.copy(loading = false, error = "Не удалось прочитать историю") }
            }
        }
    }

    fun setSetting(setting: BandSetting, enabled: Boolean) {
        repository.setSetting(setting, enabled)
        refresh()
    }
    fun saveAlarm(alarm: BandAlarm, delete: Boolean) {
        try { repository.saveAlarm(alarm, delete); mutable.update { it.copy(syncMessage =
            if (it.status.source == DEMO_SOURCE) "Будильник сохранён" else "Настройки будильника отправлены") }; refresh() }
        catch (failure: Exception) { mutable.update { it.copy(syncMessage = failure.message ?: "Не удалось сохранить будильник") } }
    }

    fun saveGoals(goals: DailyGoals) {
        require(goals.valid)
        repository.saveGoals(goals)
        mutable.update { it.copy(goals = goals) }
    }

    fun connect() {
        mutable.update { it.copy(syncMessage = null) }
        repository.connect()
    }
    fun sync() {
        if (mutable.value.awaitingSync || repository.status().connection != Connection.READY) return
        mutable.update { it.copy(awaitingSync = true, syncMessage = "Запрос отправлен") }
        repository.sync()
        if (mutable.value.status.source == DEMO_SOURCE) { refresh(); return }
        waiting = viewModelScope.launch {
            delay(45_000)
            // Transfers can take minutes when the band has several days of history.
            while (repository.status().busy != null) delay(5_000)
            refresh()
            if (mutable.value.awaitingSync) finishWaiting("Нет подтверждения обмена. Можно повторить запрос.")
        }
    }

    private fun finishWaiting(message: String?) {
        mutable.update { it.copy(awaitingSync = false, syncMessage = message) }
        waiting?.cancel()
    }
    fun find(start: Boolean) {
        if (start == mutable.value.finding) return
        repository.find(start)
        mutable.update { it.copy(finding = start) }
    }
}
