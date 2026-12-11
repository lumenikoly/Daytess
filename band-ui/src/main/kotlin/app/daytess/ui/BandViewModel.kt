package app.daytess.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.daytess.api.*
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
    private var appInForeground = false
    private var syncOnOpen: BandStatus? = null

    /** One request per foreground session; configuration changes retain this ViewModel. */
    fun onAppForeground(): Boolean {
        if (appInForeground) return false
        appInForeground = true
        syncOnOpen = repository.status()
        refresh()
        return true
    }

    fun onAppBackground() {
        appInForeground = false
        syncOnOpen = null
    }

    fun refresh(reload: Boolean = false) {
        val before = mutable.value.status
        val now = repository.status()
        if (before.source != now.source) {
            find(false)
            finishWaiting(null)
            mutable.update { it.copy(settingsMessage = null) }
            initialSyncRequested = false
        }
        mutable.update { it.copy(status = now, days = if (before.source != now.source) emptyList() else it.days, finding = it.finding && now.connection == Connection.READY) }
        if (mutable.value.awaitingSync) {
            when {
                now.lastTransferMillis != null && now.lastTransferMillis != before.lastTransferMillis -> finishWaiting(null)
                now.connection != Connection.READY -> finishWaiting(l(R.string.daytess_connection_lost_connect_your_band_and_sync_again))
            }
        } else if (now.lastTransferMillis != null && now.lastTransferMillis != before.lastTransferMillis) {
            mutable.update { it.copy(syncMessage = null) }
        }
        syncOnOpen?.let { opening ->
            // A transfer already in progress when the app opened satisfies this request too.
            if (mutable.value.awaitingSync || (opening.source == now.source && now.lastTransferMillis != null &&
                    now.lastTransferMillis != opening.lastTransferMillis)) syncOnOpen = null
        }
        if (now.connection == Connection.READY && now.busy == null &&
            (syncOnOpen != null || (!initialSyncRequested && now.lastTransferMillis == null))) {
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

    suspend fun workoutPulse(workout: Workout): List<Pulse> = repository.workoutPulse(workout)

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
                mutable.update { it.copy(loading = false, error = l(R.string.daytess_could_not_load_history)) }
            }
        }
    }

    fun setSyncPeriod(hours: Int) {
        repository.setSyncPeriod(hours)
        settingFeedback(R.string.daytess_settings_saved_short)
        refresh()
    }

    fun setAutoSync(enabled: Boolean) {
        repository.setAutoSync(enabled)
        settingFeedback(R.string.daytess_settings_saved_short)
        refresh()
    }

    fun setSetting(setting: BandSetting, enabled: Boolean) {
        val status = repository.status()
        if (status.source != mutable.value.status.source || status.connection != Connection.READY || status.busy != null || mutable.value.awaitingSync) {
            mutable.update { it.copy(settingsMessage = l(R.string.daytess_settings_offline_detail)) }
            settingFeedback(R.string.daytess_settings_failed_short)
            refresh()
            return
        }
        try {
            repository.setSetting(setting, enabled)
            settingFeedback(R.string.daytess_settings_saved_short)
            mutable.update { it.copy(settingsMessage = l(if (status.source == DEMO_SOURCE)
                R.string.daytess_settings_demo_saved else R.string.daytess_settings_sent_unconfirmed)) }
        } catch (_: Exception) {
            settingFeedback(R.string.daytess_settings_failed_short)
            mutable.update { it.copy(settingsMessage = l(R.string.daytess_settings_send_failed)) }
        }
        refresh()
    }
    fun selectDevice(source: String) {
        if (source == mutable.value.status.source) return
        find(false)
        repository.selectDevice(source)
        mutable.update { it.copy(settingsMessage = null) }
        refresh(reload = true)
    }
    fun saveAlarm(alarm: BandAlarm, delete: Boolean): Boolean {
        val status = repository.status()
        val shown = mutable.value.status
        if (status.source != shown.source || status.connection != Connection.READY || status.busy != null || mutable.value.awaitingSync) {
            mutable.update { it.copy(settingsMessage = l(R.string.daytess_settings_offline_detail)) }
            settingFeedback(R.string.daytess_settings_failed_short)
            refresh()
            return false
        }
        if (status.alarms.find { it.slot == alarm.slot } != shown.alarms.find { it.slot == alarm.slot }) {
            settingFeedback(R.string.daytess_alarm_changed)
            mutable.update { it.copy(settingsMessage = l(R.string.daytess_alarm_changed)) }
            refresh()
            return false
        }
        try {
            repository.saveAlarm(alarm, delete)
        } catch (_: Exception) {
            mutable.update { it.copy(settingsMessage = l(R.string.daytess_could_not_save_alarm)) }
            settingFeedback(R.string.daytess_could_not_save_alarm)
            return false
        }
        val demo = status.source == DEMO_SOURCE
        val detail = l(if (demo) R.string.daytess_settings_demo_saved else R.string.daytess_settings_sent_unconfirmed)
        mutable.update { it.copy(settingsMessage = detail) }
        settingFeedback(if (demo) R.string.daytess_settings_saved_short else R.string.daytess_alarm_settings_sent)
        refresh()
        return true
    }

    private fun settingFeedback(message: Int) {
        mutable.update { it.copy(settingsFeedbackId = it.settingsFeedbackId + 1, settingsFeedback = l(message)) }
    }

    fun saveGoals(goals: DailyGoals) {
        require(goals.valid)
        repository.saveGoals(goals)
        settingFeedback(R.string.daytess_settings_saved_short)
        mutable.update { it.copy(goals = goals) }
    }

    fun connect() {
        mutable.update { it.copy(syncMessage = null) }
        try {
            repository.connect()
        } catch (_: RuntimeException) {
            mutable.update { it.copy(syncMessage = l(R.string.daytess_could_not_send_request)) }
        }
    }
    fun sync() {
        val status = repository.status()
        if (mutable.value.awaitingSync || status.connection != Connection.READY || status.busy != null) return
        syncOnOpen = null
        initialSyncRequested = true
        mutable.update { it.copy(awaitingSync = true, syncMessage = l(R.string.daytess_request_sent)) }
        try {
            repository.sync()
        } catch (_: RuntimeException) {
            finishWaiting(l(R.string.daytess_could_not_sync_data))
            return
        }
        if (status.source == DEMO_SOURCE) {
            refresh()
            if (mutable.value.awaitingSync) finishWaiting(null)
            return
        }
        waiting = viewModelScope.launch {
            val graceMillis = 45_000L
            val pollMillis = 5_000L
            var elapsed = graceMillis
            delay(graceMillis)
            // Match the worker's three-minute wait without cancelling the Bluetooth transfer.
            while (mutable.value.awaitingSync) {
                refresh()
                if (!mutable.value.awaitingSync) break
                if (mutable.value.status.busy == null || elapsed >= 180_000L) {
                    finishWaiting(l(R.string.daytess_your_band_did_not_respond_try_syncing_again))
                    break
                }
                delay(pollMillis)
                elapsed += pollMillis
            }
        }
    }

    private fun finishWaiting(message: String?) {
        mutable.update { it.copy(awaitingSync = false, syncMessage = message) }
        waiting?.cancel()
    }
    fun find(start: Boolean) {
        if (start == mutable.value.finding) return
        try {
            repository.find(start)
            mutable.update { it.copy(finding = start) }
        } catch (_: RuntimeException) {
            mutable.update { it.copy(syncMessage = l(R.string.daytess_could_not_send_request)) }
        }
    }
}
