package app.daytess.android

import app.daytess.ui.l
import app.daytess.ui.R as UiR

import app.daytess.api.*
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import app.daytess.analytics.HourlyStepCache
import nodomain.freeyourgadget.gadgetbridge.activities.devicesettings.DeviceSettingsPreferenceConst as Pref
import androidx.core.app.NotificationManagerCompat
import java.util.Date
import java.time.Instant
import nodomain.freeyourgadget.gadgetbridge.activities.workouts.statistics.isStatisticsSport
import nodomain.freeyourgadget.gadgetbridge.database.DBHelper
import nodomain.freeyourgadget.gadgetbridge.devices.XiaomiDailySummarySampleProvider
import nodomain.freeyourgadget.gadgetbridge.devices.xiaomi.XiaomiManualSampleProvider
import nodomain.freeyourgadget.gadgetbridge.entities.BaseActivitySummaryDao
import nodomain.freeyourgadget.gadgetbridge.entities.DaoSession
import nodomain.freeyourgadget.gadgetbridge.entities.XiaomiManualSampleDao.Properties as ManualSample
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySummaryEntries
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySummaryJsonSummary
import nodomain.freeyourgadget.gadgetbridge.model.ActivityUser
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.activities.HeartRateUtils
import nodomain.freeyourgadget.gadgetbridge.activities.charts.steps.StepsDailyChartData
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import nodomain.freeyourgadget.gadgetbridge.model.RecordedDataTypes

internal class GadgetbridgeBand(private val app: GBApplication) : BandRepository {
    private val stepCache = HourlyStepCache()
    private val demoInitialTransfer = System.currentTimeMillis() - 180000
    private val demoPrefs get() = app.getSharedPreferences("daytess_demo_band", 0)
    private val demo get() = band() == null && BuildConfig.DEBUG && BuildConfig.DAYTESS_DEMO
    private val demoTravelEnd by lazy {
        val saved = demoPrefs.getLong("travel_fixture_end", Long.MIN_VALUE)
        if (saved != Long.MIN_VALUE) LocalDate.ofEpochDay(saved) else {
            val recent = runCatching {
                val rows = org.json.JSONArray(app.getSharedPreferences("daytess_travel", 0).getString("journeys", "[]"))
                (0 until rows.length()).map { rows.getJSONObject(it) }.lastOrNull { it.optString("source") == DEMO_SOURCE }?.let {
                    it.optString("finishDate").takeIf(String::isNotBlank)?.let(LocalDate::parse) ?: LocalDate.now()
                }
            }.getOrNull() ?: LocalDate.now().minusDays(1)
            demoPrefs.edit().putLong("travel_fixture_end", recent.toEpochDay()).commit()
            recent
        }
    }
    private fun demoAlarms(): List<BandAlarm> = (0 until 10).mapNotNull { slot ->
        val raw = demoPrefs.getString("alarm_${slot}", if (slot == 0) "7,30,31,true,false" else if (slot == 1) "9,0,96,false,false" else null) ?: return@mapNotNull null
        if (raw == "deleted") return@mapNotNull null
        val parts = raw.split(',')
        if (parts.size != 5) return@mapNotNull null
        BandAlarm(slot, parts[0].toInt(), parts[1].toInt(), parts[2].toInt(), parts[3].toBoolean(), parts[4].toBoolean())
    }
    override fun saveAlarm(alarm: BandAlarm, delete: Boolean) {
        require(alarm.hour in 0..23 && alarm.minute in 0..59 && alarm.days in 0..127)
        if (demo) {
            require(alarm.slot in 0 until 10)
            demoPrefs.edit().putString("alarm_${alarm.slot}", if (delete) "deleted" else
                "${alarm.hour},${alarm.minute},${alarm.days},${alarm.enabled},${alarm.smart}").apply()
            return
        }
        val device = checkNotNull(band()?.takeIf { it.isInitialized && !it.isBusy }) { l(UiR.string.daytess_connect_your_band_to_save) }
        val alarms = DBHelper.getAlarms(device).toMutableList()
        if (alarms.isEmpty()) {
            alarms += nodomain.freeyourgadget.gadgetbridge.util.AlarmUtils.readAlarmsFromPrefs(device)
            alarms.forEach { DBHelper.store(it) }
        }
        DBHelper.fillMissingAlarms(device, alarms)
        val target = checkNotNull(alarms.find { it.position == alarm.slot }) { l(UiR.string.daytess_no_free_alarm_slots) }
        target.hour = alarm.hour; target.minute = alarm.minute; target.repetition = alarm.days
        target.enabled = !delete && alarm.enabled; target.unused = delete
        target.smartWakeup = device.deviceCoordinator.supportsSmartWakeup(device, alarm.slot) && alarm.smart
        DBHelper.store(target)
        app.deviceServiceInstance.forDevice(device).onSetAlarms(java.util.ArrayList(alarms))
    }
    private data class DayKey(val source: String, val date: LocalDate, val zone: ZoneId)
    private data class DayInput(val activity: List<Int>, val sleep: List<Night>, val workouts: List<Workout>,
                                val summary: List<Int?>, val oxygen: List<Measurement>, val stress: List<Measurement>,
                                val pulse: List<Pulse>, val stepLength: Double)
    private data class CachedDay(val input: DayInput, val result: BandDay)
    private val dayCache = android.util.LruCache<DayKey, CachedDay>(21)

    private fun band() = app.daytessBand()

    override fun selectDevice(source: String) {
        if (app.daytessBands().none { it.address == source }) return
        app.defaultSharedPreferences.edit().putString(ACTIVE_BAND, source).apply()
        nodomain.freeyourgadget.gadgetbridge.util.GB.refreshDaytessNotification(app)
    }

    private val settingKeys = mapOf(
        BandSetting.SLEEP_MONITORING to Pref.PREF_HEARTRATE_USE_FOR_SLEEP_DETECTION,
        BandSetting.STRESS_MONITORING to Pref.PREF_HEARTRATE_STRESS_MONITORING,
        BandSetting.MOVE_REMINDERS to Pref.PREF_INACTIVITY_ENABLE,
        BandSetting.STRESS_REMINDERS to Pref.PREF_HEARTRATE_STRESS_RELAXATION_REMINDER,
    )

    override fun setSyncPeriod(hours: Int) = DaytessAutoSync.setPeriod(app, hours)

    override fun setAutoSync(enabled: Boolean) = DaytessAutoSync.setEnabled(app, enabled)

    override fun setSetting(setting: BandSetting, enabled: Boolean) {
        if (demo) {
            app.scopedPrefs.getDeviceSpecificSharedPrefs(DemoBandSettings.ADDRESS).edit()
                .putBoolean(settingKeys.getValue(setting), enabled).apply()
            return
        }
        val device = checkNotNull(band()?.takeIf { it.isInitialized && !it.isBusy }) { "Band is not ready" }
        val prefs = app.scopedPrefs.getDeviceSpecificSharedPrefs(device.address)
        val key = settingKeys.getValue(setting)
        check(prefs.contains(key)) { "Setting is not supported" }
        prefs.edit().putBoolean(key, enabled).apply()
        app.deviceServiceInstance.forDevice(device).onSendConfiguration(key)
    }

    override fun status(): BandStatus {
        val device = band() ?: return if (demo) BandStatus(Connection.READY, battery = 78,
            lastTransferMillis = demoPrefs.getLong("transfer", demoInitialTransfer), notificationAccess = true, autoSync = DaytessAutoSync.enabled(), syncPeriodHours = DaytessAutoSync.periodHours(),
            source = DEMO_SOURCE, stepLengthCm = 73, settings = settingKeys.mapValues { (setting, key) ->
                app.scopedPrefs.getDeviceSpecificSharedPrefs(DemoBandSettings.ADDRESS)
                    .getBoolean(key, demoPrefs.getBoolean(setting.name, setting != BandSetting.MOVE_REMINDERS))
            },
            alarms = demoAlarms(), alarmSlots = 10, smartAlarm = true, deviceName = "Smart Band 10") else BandStatus(autoSync = DaytessAutoSync.enabled(), syncPeriodHours = DaytessAutoSync.periodHours())
        val connection = when {
            device.isInitialized -> Connection.READY
            device.isConnecting || device.isConnected -> Connection.CONNECTING
            else -> Connection.OFFLINE
        }
        val prefs = app.scopedPrefs.getDeviceSpecificSharedPrefs(device.address)
        val completed = prefs.getLong("openband_last_transfer", 0L)
        val settings = settingKeys.filterValues(prefs::contains).mapValues { prefs.getBoolean(it.value, false) }
        return BandStatus(connection, device.getBatteryLevel(0).takeIf { it in 0..100 },
            device.busyTask, completed.takeIf { it > 0 },
            app.packageName in NotificationManagerCompat.getEnabledListenerPackages(app),
            settings, device.address, alarms = DBHelper.getAlarms(device).ifEmpty {
                nodomain.freeyourgadget.gadgetbridge.util.AlarmUtils.readAlarmsFromPrefs(device) }.filter { !it.unused }.map {
                BandAlarm(it.position, it.hour, it.minute, it.repetition, it.enabled, it.smartWakeup) },
            alarmSlots = device.deviceCoordinator.getAlarmSlotCount(device), smartAlarm = device.deviceCoordinator.supportsSmartWakeup(device, 0),
            deviceName = app.getString(device.deviceCoordinator.deviceNameResource),
            stepLengthCm = ActivityUser().stepLengthCm,
            devices = app.daytessBands().map { BandDevice(it.address, it.aliasOrName) },
            experimental = device.deviceCoordinator.isExperimental, autoSync = DaytessAutoSync.enabled(), syncPeriodHours = DaytessAutoSync.periodHours())
    }

    override fun goals() = ActivityUser().let { DailyGoals(it.stepsGoal, it.caloriesBurntGoal, it.standingTimeGoalHours) }

    override fun saveGoals(goals: DailyGoals) {
        require(goals.valid)
        app.defaultSharedPreferences.edit()
            .putInt(ActivityUser.PREF_USER_STEPS_GOAL, goals.steps)
            .putInt(ActivityUser.PREF_USER_CALORIES_BURNT, goals.kcal)
            .putInt(ActivityUser.PREF_USER_GOAL_STANDING_TIME_HOURS, goals.standing)
            .apply()
        band()?.takeIf { it.isInitialized }?.let {
            app.deviceServiceInstance.forDevice(it).onSendConfiguration(ActivityUser.PREF_USER_STEPS_GOAL)
        }
    }

    private fun workouts(device: GBDevice, session: DaoSession, through: LocalDate, zone: ZoneId): List<Workout> {
        val id = DBHelper.findDevice(device, session)?.id ?: return emptyList()
        val start = BaseActivitySummaryDao.Properties.StartTime
        val rows = session.baseActivitySummaryDao.queryBuilder().where(
            BaseActivitySummaryDao.Properties.DeviceId.eq(id),
            BaseActivitySummaryDao.Properties.EndTime.ge(Date.from(through.minusDays(8).atStartOfDay(zone).toInstant())),
            start.lt(Date.from(through.plusDays(2).atStartOfDay(zone).toInstant()))
        ).orderDesc(start).list()
        val parser = device.deviceCoordinator.getActivitySummaryParser(device, app)
        return rows.mapNotNull { row ->
            val kind = ActivityKind.fromCode(row.activityKind)
            if (!isStatisticsSport(kind)) return@mapNotNull null
            val data = try {
                ActivitySummaryJsonSummary(parser, row).getSummaryData(false)
            } catch (e: Exception) {
                android.util.Log.w("OpenBand", "Could not read workout metrics", e)
                null
            }
            fun number(key: String) = data?.takeIf { it.has(key) }?.getNumber(key, null)?.toDouble()
                ?.takeIf { it.isFinite() && it >= 0 }
            Workout(row.startTime.time, row.endTime.time, kind.getLabel(app),
                number(ActivitySummaryEntries.DISTANCE_METERS),
                (number(ActivitySummaryEntries.CALORIES_BURNT) ?: number(ActivitySummaryEntries.CALORIES_TOTAL))?.toInt(),
                number(ActivitySummaryEntries.HR_AVG)?.toInt()?.takeIf { it > 0 },
                source = device.address, summaryId = row.id)
        }
    }

    override suspend fun workoutPulse(workout: Workout): List<Pulse> = withContext(Dispatchers.IO) {
        val summaryId = workout.summaryId ?: return@withContext emptyList()
        val device = app.daytessBands().firstOrNull { it.address == workout.source }
            ?: return@withContext emptyList()
        val summary = app.databaseManager.acquireReadOnly().use { db ->
            val session = db.daoSession
            val deviceId = DBHelper.findDevice(device, session)?.id ?: return@use null
            session.baseActivitySummaryDao.load(summaryId)?.takeIf {
                it.deviceId == deviceId && it.startTime?.time == workout.startMillis &&
                    it.endTime?.time == workout.endMillis
            }
        } ?: return@withContext emptyList()
        val track = device.deviceCoordinator.getActivityTrackProvider(device, app)?.getActivityTrack(summary)
        track?.allPoints.orEmpty().mapNotNull { point ->
            val time = point.time?.time ?: return@mapNotNull null
            val bpm = point.heartRate
            if (time in workout.startMillis..workout.endMillis && bpm in 1..249) Pulse(time / 1000, bpm) else null
        }.sortedBy(Pulse::epochSeconds)
    }

    override fun connect() {
        band()?.let { app.deviceServiceInstance.forDevice(it).connect() }
    }

    override fun sync() {
        if (demo) { demoPrefs.edit().putLong("transfer", System.currentTimeMillis()).apply(); return }
        band()?.takeIf { it.isInitialized && !it.isBusy }?.let {
            app.deviceServiceInstance.forDevice(it).onFetchRecordedData(RecordedDataTypes.TYPE_SYNC)
        }
    }

    override fun find(start: Boolean) {
        band()?.takeIf { it.isInitialized }?.let {
            app.deviceServiceInstance.forDevice(it).onFindDevice(start)
        }
    }

    override suspend fun history(through: LocalDate): List<BandDay> {
        val device = band() ?: return if (demo) withContext(Dispatchers.Default) { demoHistory(through, demoTravelEnd) } else emptyList()
        val zone = ZoneId.systemDefault()
        return withContext(Dispatchers.IO) {
            app.databaseManager.acquireReadOnly().use { db ->
                val coordinator = device.deviceCoordinator
                val provider = requireNotNull(coordinator.getSampleProvider(device, db.daoSession))
                val sleep = coordinator.getSleepSessionProvider(device, db.daoSession)
                val summaries = XiaomiDailySummarySampleProvider(device, db.daoSession)
                val oxygen = coordinator.getSpo2SampleProvider(device, db.daoSession)
                val stress = coordinator.getStressSampleProvider(device, db.daoSession)
                val dailySummaries = summaries.getAllSamples(
                    through.minusDays(8).atStartOfDay(zone).toInstant().toEpochMilli(),
                    through.plusDays(3).atStartOfDay(zone).toInstant().toEpochMilli()
                ).groupBy { row ->
                    val instant = Instant.ofEpochMilli(row.timestamp)
                    val recorded = row.timezone?.takeIf { it in -72..72 }?.let { java.time.ZoneOffset.ofTotalSeconds(it * 900) }
                    instant.atZone(recorded ?: zone).toLocalDate()
                }
                val workouts = workouts(device, db.daoSession, through, zone)
                val lower = through.minusDays(8).atStartOfDay(zone).toEpochSecond()
                val upper = through.plusDays(3).atStartOfDay(zone).toEpochSecond()
                val validHeartRate = HeartRateUtils.getInstance()::isValidHeartRateValue
                val allManualPulse = DBHelper.findDevice(device, db.daoSession)?.id?.let { deviceId ->
                    db.daoSession.xiaomiManualSampleDao.queryBuilder().where(
                        ManualSample.DeviceId.eq(deviceId),
                        ManualSample.Type.eq(XiaomiManualSampleProvider.TYPE_HR),
                        ManualSample.Timestamp.ge(lower * 1000),
                        ManualSample.Timestamp.lt(upper * 1000),
                    ).list().mapNotNull { row ->
                        row.value?.takeIf(validHeartRate)?.let { Pulse(row.timestamp / 1000, it) }
                    }
                }.orEmpty()
                val sessions = sleep.getSleepSessionsEndingIn(lower.toInt(), upper.toInt()).map {
                    Night(it.startTime, it.endTime, it.totalSleepDuration / 60, it.lightSleepDuration / 60,
                        it.deepSleepDuration / 60, it.remSleepDuration / 60, it.awakeSleepDuration / 60,
                        it.stages.map { stage -> StageInterval(stage.startTime, stage.endTime, stage.kind == ActivityKind.AWAKE_SLEEP,
                            when (stage.kind) {
                                ActivityKind.DEEP_SLEEP -> SleepPhase.DEEP
                                ActivityKind.LIGHT_SLEEP -> SleepPhase.LIGHT
                                ActivityKind.REM_SLEEP -> SleepPhase.REM
                                ActivityKind.AWAKE_SLEEP -> SleepPhase.AWAKE
                                else -> null
                            }) })
                }
                val allOxygen = oxygen?.getAllSamples(lower * 1000, upper * 1000).orEmpty().filter { it.spo2 in 1..100 }
                    .map { Measurement(it.timestamp / 1000, it.spo2) }.sortedBy { it.epochSeconds }
                val allStress = stress?.getAllSamples(lower * 1000, upper * 1000).orEmpty().filter { it.stress in 1..100 }
                    .map { Measurement(it.timestamp / 1000, it.stress) }.sortedBy { it.epochSeconds }
                val stepLength = ActivityUser().stepLengthCm.toDouble()
                (6 downTo 0).map { offset ->
                    ensureActive()
                    val date = through.minusDays(offset.toLong())
                    val summary = dailySummaries[date].orEmpty().sortedByDescending { it.timestamp }
                    val offsetZone = summary.firstOrNull()?.timezone?.takeIf { it in -72..72 }?.let { java.time.ZoneOffset.ofTotalSeconds(it * 900) }
                    val dayZone = if (offsetZone == null || zone.rules.getOffset(Instant.ofEpochMilli(summary.first().timestamp)) == offsetZone) zone else offsetZone
                    val start = date.atStartOfDay(dayZone).toEpochSecond().toInt()
                    val end = date.plusDays(1).atStartOfDay(dayZone).toEpochSecond().toInt() - 1
                    val samples = provider.getAllActivitySamples(start, end)
                    val overlapping = sessions.filter { it.startMillis < (end + 1L) * 1000 && it.endMillis >= start * 1000L }
                    val nights = overlapping.filter { it.endMillis / 1000 in start.toLong()..end.toLong() }
                    val from = start * 1000L
                    val until = end * 1000L + 999
                    val dayWorkouts = workouts.filter { it.startMillis <= until && it.endMillis > from }
                    fun forDay(all: List<Measurement>) = all.filter { it.epochSeconds in start.toLong()..end.toLong() }
                    val dayOxygen = forDay(allOxygen)
                    val dayStress = forDay(allStress)
                    val activityPulse = samples.mapNotNull { sample ->
                        sample.heartRate.takeIf(validHeartRate)?.let { Pulse(sample.timestamp.toLong(), it) }
                    }
                    val manualPulse = allManualPulse.filter { it.epochSeconds in start.toLong()..end.toLong() }
                    val pulse = mergeDailyPulse(activityPulse, manualPulse)
                    val key = DayKey(device.address, date, dayZone)
                    val input = DayInput(samples.flatMap {
                        listOf(it.timestamp, it.rawKind, it.kind.ordinal, it.steps, it.distanceCm, it.activeCalories, it.heartRate)
                    }, overlapping, dayWorkouts, summary.flatMap { listOf(it.steps, it.activeCalories, it.standing,
                        it.spo2Avg, it.stressAvg, it.hrResting, it.vitalityCurrent, it.vitalityIncreaseLight,
                        it.vitalityIncreaseModerate, it.vitalityIncreaseHigh) }, dayOxygen, dayStress, pulse, stepLength)
                    dayCache.get(key)?.takeIf { it.input == input }?.let { return@map it.result }
                    val steps = samples.filter { it.steps >= 0 }
                    val intervals = stepCache.hours(device.address, date, dayZone, steps.map { StepInterval(it.timestamp.toLong(), it.steps) })
                    val totals = steps.takeIf { it.isNotEmpty() }?.let { StepsDailyChartData.buildDailyTotals(samples) }
                    val calories = summary.firstNotNullOfOrNull { it.activeCalories } ?: samples
                        .map { it.activeCalories }.filter { it >= 0 }.takeIf { it.isNotEmpty() }
                        ?.sumOf { it.toLong() }?.div(1000)?.toInt()
                    val dailySteps = listOfNotNull(summary.firstNotNullOfOrNull { it.steps }?.toLong(), totals?.steps).maxOrNull()
                    val distance = when {
                        dailySteps == null -> null
                        totals != null && dailySteps == totals.steps -> totals.distanceKm
                        else -> dailySteps * stepLength / 100000.0
                    }
                    BandDay(date = date, steps = dailySteps,
                        intervals = intervals, nights = nights, pulse = pulse, kcal = calories, distanceKm = distance,
                        standing = summary.firstNotNullOfOrNull { it.standing }?.let(::standingHours),
                        oxygen = dayOxygen, stress = dayStress,
                        activitySamples = samples.size,
                        notWornSamples = samples.count { it.kind == ActivityKind.NOT_WORN },
                        stillTimes = samples.filter { it.steps == 0 && it.kind == ActivityKind.ACTIVITY &&
                            HeartRateUtils.getInstance().isValidHeartRateValue(it.heartRate) }.map { it.timestamp.toLong() },
                        walkTimes = samples.filter { it.kind == ActivityKind.WALKING }.map { it.timestamp.toLong() },
                        workouts = dayWorkouts.filter { it.startMillis in from..until }.map { it.copy(zoneId = dayZone.id) },
                        timelineWorkouts = dayWorkouts,
                        timelineNights = overlapping,
                        zoneId = dayZone.id,
                        restingBpm = summary.firstNotNullOfOrNull { it.hrResting?.takeIf { bpm -> bpm in 1..249 } },
                        averageOxygen = summary.firstNotNullOfOrNull { it.spo2Avg?.takeIf { value -> value in 1..100 } },
                        averageStress = summary.firstNotNullOfOrNull { it.stressAvg?.takeIf { value -> value in 1..100 } },
                        vitality = Vitality(
                            summary.firstNotNullOfOrNull { it.vitalityCurrent?.takeIf { value -> value in 0..10000 } },
                            summary.firstNotNullOfOrNull { it.vitalityIncreaseLight?.takeIf { value -> value in 0..255 } },
                            summary.firstNotNullOfOrNull { it.vitalityIncreaseModerate?.takeIf { value -> value in 0..255 } },
                            summary.firstNotNullOfOrNull { it.vitalityIncreaseHigh?.takeIf { value -> value in 0..255 } },
                        ).takeIf { it.score != null || it.gained != null }).also { dayCache.put(key, CachedDay(input, it)) }
                }
            }
        }
    }
}

/** When the band records both sources in a second, prefer the explicit measurement. */
internal fun mergeDailyPulse(activity: List<Pulse>, manual: List<Pulse>): List<Pulse> =
    (manual + activity).distinctBy(Pulse::epochSeconds).sortedBy(Pulse::epochSeconds)
