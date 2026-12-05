package app.openband.analytics

import app.openband.api.Night
import java.time.Instant
import java.time.ZoneId
import kotlin.math.*

data class ClockRange(val middle: Int, val low: Int, val high: Int, val deviationMinutes: Int)
data class SleepTiming(val count: Int, val bedtime: ClockRange, val waking: ClockRange)

internal fun circularRange(minutes: List<Int>): ClockRange? {
    val angles = minutes.map { it * 2 * PI / 1440 }
    val x = angles.map(::cos).average()
    val y = angles.map(::sin).average()
    val concentration = hypot(x, y).coerceAtMost(1.0)
    if (concentration < 0.5) return null
    val center = atan2(y, x) * 1440 / (2 * PI)
    val offsets = minutes.map { ((it - center + 2160) % 1440) - 720 }.sorted()
    fun clock(p: Double) = Math.floorMod((center + offsets.quantile(p)).roundToInt(), 1440)
    return ClockRange(clock(0.5), clock(0.1), clock(0.9),
        (sqrt(-2 * ln(concentration)) * 1440 / (2 * PI)).roundToInt())
}

fun sleepTiming(nights: List<Night>, zone: ZoneId): SleepTiming? {
    fun local(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone)
    fun minutes(ms: Long) = local(ms).let { it.hour * 60 + it.minute }
    val primary = nights.distinct().filter { it.endMillis > it.startMillis && it.sleepMinutes > 0 }
        .groupBy { local(it.endMillis).toLocalDate() }.values.map { episodes -> episodes.maxBy { it.sleepMinutes } }
    if (primary.size < 3) return null
    return SleepTiming(primary.size, circularRange(primary.map { minutes(it.startMillis) }) ?: return null,
        circularRange(primary.map { minutes(it.endMillis) }) ?: return null)
}
