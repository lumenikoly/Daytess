package app.daytess.android

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.model.RecordedDataTypes
import org.slf4j.LoggerFactory
import java.util.concurrent.TimeUnit

/** Persisted phone-side schedule. Reopening the app must not postpone the next run. */
internal object DaytessAutoSync {
    const val PREFERENCE = "daytess_hourly_sync"
    const val PERIOD = "daytess_sync_period_hours"
    const val WORK_NAME = "daytess_hourly_band_sync"
    private val log = LoggerFactory.getLogger(DaytessAutoSync::class.java)

    fun enabled(): Boolean = GBApplication.getPrefs().getBoolean(PREFERENCE, true)

    fun periodHours(): Int = GBApplication.getPrefs().getInt(PERIOD, 3).takeIf { it in setOf(1, 3, 5) } ?: 3

    fun setPeriod(context: Context, hours: Int) {
        require(hours in setOf(1, 3, 5))
        GBApplication.getPrefs().preferences.edit().putInt(PERIOD, hours).apply()
        schedule(context)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        GBApplication.getPrefs().preferences.edit().putBoolean(PREFERENCE, enabled).apply()
        schedule(context)
    }

    fun schedule(context: Context) {
        try {
            val work = WorkManager.getInstance(context)
            if (!enabled()) {
                work.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<DaytessAutoSyncWorker>(periodHours().toLong(), TimeUnit.HOURS)
                .setInitialDelay(periodHours().toLong(), TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .addTag(WORK_NAME)
                .build()
            work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        } catch (failure: IllegalStateException) {
            log.error("Could not schedule background band sync", failure)
        }
    }
}

/** Dispatches the normal full sync to the existing Bluetooth service, which owns the transfer. */
class DaytessAutoSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.Main.immediate) {
        val app = applicationContext as GBApplication
        fun skipped(reason: String): Result {
            LOG.info("Skipping background sync: {}", reason)
            return Result.success()
        }
        if (isStopped || !DaytessAutoSync.enabled()) return@withContext skipped("disabled")
        if (DaytessBackup.pending(app)) return@withContext skipped("restore in progress")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
            return@withContext skipped("Bluetooth permission missing")
        try {
            val adapter = app.getSystemService(BluetoothManager::class.java)?.adapter
            if (adapter?.isEnabled != true) return@withContext skipped("Bluetooth off")
            val device = app.daytessBand() ?: return@withContext skipped("no paired band")
            if (!device.isInitialized) return@withContext skipped("band disconnected")
            if (device.isBusy) return@withContext skipped("band busy")
            val last = app.scopedPrefs.getDeviceSpecificSharedPrefs(device.address).getLong("openband_last_transfer", 0L)
            val age = System.currentTimeMillis() - last
            if (last > 0L && age in 0 until TimeUnit.MINUTES.toMillis(5))
                return@withContext skipped("recent transfer")
            if (isStopped || !DaytessAutoSync.enabled()) return@withContext skipped("cancelled")
            val requestedAt = System.currentTimeMillis()
            app.deviceServiceInstance.forDevice(device).onFetchRecordedData(RecordedDataTypes.TYPE_SYNC)
            // Completion is recorded only by GB.signalActivityDataFinish, never by this request.
            LOG.info("Background sync requested")
            // Keep the worker (and WorkManager's wake lock) alive while the Bluetooth service
            // transfers data. This does not turn a dispatched request into a successful sync.
            val completed = withTimeoutOrNull(180_000L) {
                while (!isStopped && DaytessAutoSync.enabled() && device.isInitialized && !DaytessBackup.pending(app)) {
                    val latest = app.scopedPrefs.getDeviceSpecificSharedPrefs(device.address).getLong("openband_last_transfer", 0L)
                    if (latest != last && latest >= requestedAt) return@withTimeoutOrNull true
                    delay(2_000L)
                }
                false
            } == true
            LOG.info("Background sync {}", if (completed) "completed" else "ended without completion; next attempt in the normal schedule")
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: SecurityException) {
            LOG.warn("Skipping background sync after permission change", failure)
            Result.success()
        } catch (failure: IllegalStateException) {
            LOG.warn("Bluetooth service unavailable for background sync", failure)
            Result.success()
        }
    }
    companion object {
        private val LOG = LoggerFactory.getLogger(DaytessAutoSyncWorker::class.java)
    }
}
