package app.daytess.api

import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

const val DEMO_SOURCE = "daytess-demo"

enum class Connection { UNPAIRED, OFFLINE, CONNECTING, READY }

private val hexKey = Regex("[0-9a-fA-F]{32}")

fun pairingKey(input: String): String? =
    input.trim().removePrefix("0x").takeIf(hexKey::matches)

enum class BandSetting { SLEEP_MONITORING, STRESS_MONITORING, MOVE_REMINDERS, STRESS_REMINDERS }
enum class BandConfig { CALLS, BACKUP, NOTIFICATION_APPS, DISPLAY, HEALTH, QUIET, NOTIFICATIONS, ALL, WATCHFACES, APPS, INSTALL_WATCHFACE, INSTALL_APP, VIBRATIONS }
data class BandAlarm(val slot: Int, val hour: Int, val minute: Int, val days: Int = 0,
                     val enabled: Boolean = true, val smart: Boolean = false)

data class BandDevice(val source: String, val name: String)

data class BandStatus(
    val connection: Connection = Connection.UNPAIRED,
    val battery: Int? = null,
    val busy: String? = null,
    val lastTransferMillis: Long? = null,
    val notificationAccess: Boolean = false,
    val settings: Map<BandSetting, Boolean> = emptyMap(),
    val source: String = "",
    val transfers: List<Long> = emptyList(),
    val configurationHistory: List<app.daytess.analytics.ConfigurationStamp> = emptyList(),
    val alarms: List<BandAlarm> = emptyList(),
    val alarmSlots: Int = 0,
    val smartAlarm: Boolean = false,
    val deviceName: String = "Xiaomi Smart Band",
    val devices: List<BandDevice> = emptyList(),
    val experimental: Boolean = false,
    val autoSync: Boolean = true,
    val syncPeriodHours: Int = 3,
    val stepLengthCm: Int = 75,
)

data class Pulse(val epochSeconds: Long, val bpm: Int)
data class StepInterval(val epochSeconds: Long, val steps: Int)

/** Epoch-based keys keep repeated hours distinct, including partial hours after an offset change. */
fun hourlySteps(samples: Iterable<StepInterval>, zone: ZoneId): List<StepInterval> =
    samples.filter { it.steps >= 0 }.groupBy {
        val instant = Instant.ofEpochSecond(it.epochSeconds)
        val local = instant.atZone(zone)
        val clockHour = local.toLocalDateTime().truncatedTo(ChronoUnit.HOURS).toEpochSecond(local.offset)
        val offsetChange = zone.rules.previousTransition(instant.plusNanos(1))?.instant?.epochSecond
        maxOf(clockHour, offsetChange ?: clockHour)
    }.toSortedMap().map { (hour, values) -> StepInterval(hour, values.sumOf { it.steps }) }
enum class SleepPhase { DEEP, LIGHT, REM, AWAKE }
data class StageInterval(val startMillis: Long, val endMillis: Long, val awake: Boolean, val phase: SleepPhase? = null)

data class Night(
    val startMillis: Long, val endMillis: Long, val sleepMinutes: Long,
    val lightMinutes: Long = 0, val deepMinutes: Long = 0,
    val remMinutes: Long = 0, val awakeMinutes: Long = 0,
    val stages: List<StageInterval> = emptyList(),
)

data class Measurement(val epochSeconds: Long, val value: Int)
data class Workout(
    val startMillis: Long, val endMillis: Long, val sport: String,
    val meters: Double?, val kcal: Int?, val averagePulse: Int?,
    val source: String? = null,
    val summaryId: Long? = null,
    val zoneId: String? = null,
)

data class DailyGoals(val steps: Int, val kcal: Int, val standing: Int) {
    val valid get() = steps in 1..100000 && kcal in 1..10000 && standing in 1..24
}

/** Native Xiaomi values, not an estimate of the proprietary Vitality algorithm. */
data class Vitality(val score: Int?, val light: Int?, val moderate: Int?, val high: Int?) {
    val gained: Int? get() = if (light != null && moderate != null && high != null) light + moderate + high else null
}

fun standingHours(bitmap: Int): Int = Integer.bitCount(bitmap and 0xFFFFFF)

data class BandDay(
    val date: LocalDate,
    val steps: Long?,
    val intervals: List<StepInterval>,
    val nights: List<Night>,
    val pulse: List<Pulse>,
    val kcal: Int? = null,
    val distanceKm: Double? = null,
    val standing: Int? = null,
    val oxygen: List<Measurement> = emptyList(),
    val stress: List<Measurement> = emptyList(),
    val workouts: List<Workout> = emptyList(),
    val averageOxygen: Int? = null,
    val averageStress: Int? = null,
    val batteryLevels: List<Measurement> = emptyList(),
    val notWornSamples: Int = 0,
    val activitySamples: Int = 0,
    val walkTimes: List<Long> = emptyList(),
    val stillTimes: List<Long> = emptyList(),
    val zoneId: String = ZoneId.systemDefault().id,
    val timelineWorkouts: List<Workout> = workouts,
    val timelineNights: List<Night> = nights,
    val restingBpm: Int? = null,
    val travelId: String? = null,
    val vitality: Vitality? = null,
) {
    val sleepMinutes: Long? get() = nights.takeIf { it.isNotEmpty() }?.sumOf { it.sleepMinutes }
}

interface BandRepository {
    fun selectDevice(source: String) {}
    fun setAutoSync(enabled: Boolean) {}
    fun setSyncPeriod(hours: Int) {}
    fun saveAlarm(alarm: BandAlarm, delete: Boolean = false) {}
    fun setSetting(setting: BandSetting, enabled: Boolean)
    fun goals(): DailyGoals
    fun saveGoals(goals: DailyGoals)
    fun status(): BandStatus
    suspend fun history(through: LocalDate): List<BandDay>
    /** Recorded workout track readings, when the source provides them. */
    suspend fun workoutPulse(workout: Workout): List<Pulse> = emptyList()
    fun connect()
    fun sync()
    fun find(start: Boolean)
}

data class BandScreenState(
    val status: BandStatus = BandStatus(),
    val days: List<BandDay> = emptyList(),
    val through: LocalDate = LocalDate.now(),
    val goals: DailyGoals,
    val loading: Boolean = true,
    val error: String? = null,
    val syncMessage: String? = null,
    val awaitingSync: Boolean = false,
    val finding: Boolean = false,
    val settingsMessage: String? = null,
    val settingsFeedbackId: Long = 0,
    val settingsFeedback: String? = null,
)
