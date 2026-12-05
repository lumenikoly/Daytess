package app.openband.analytics

import app.openband.api.*
import java.time.*
import kotlin.math.*

data class SleepPrediction(val onset: ClockRange, val wake: ClockRange, val minutes: Distribution,
                          val count: Int, val socialShift: Int?, val bedtimeSlope: Double?)

fun sleepPrediction(nights: List<Night>, target: LocalDate, zone: ZoneId): SleepPrediction? {
    fun local(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone)
    fun minutes(ms: Long) = local(ms).let { it.hour * 60 + it.minute }
    fun weekend(day: LocalDate) = day.dayOfWeek.value >= 6
    val primary = nights.filter { it.sleepMinutes > 0 && it.endMillis > it.startMillis }
        .groupBy { local(it.endMillis).toLocalDate() }.filterKeys { it < target }.mapValues { it.value.maxBy(Night::sleepMinutes) }.toSortedMap()
    if (primary.size < 5) return null
    val nearest = primary.entries.sortedWith(compareBy<Map.Entry<LocalDate, Night>> { weekend(it.key) != weekend(target) }.thenByDescending { it.key }).take(14)
    val pool = nearest.map { it.value }
    // Recent comparable nights receive greater weight in the clock forecast.
    val weighted = nearest.flatMap { entry ->
        List(if (entry.key >= target.minusDays(7)) 3 else if (entry.key >= target.minusDays(21)) 2 else 1) { entry.value }
    }
    fun mids(group: Boolean) = primary.filterKeys { weekend(it) == group }.values.map {
        minutes(it.startMillis + (it.endMillis - it.startMillis) / 2)
    }.takeIf { it.size >= 2 }?.let(::circularRange)?.middle
    val free = mids(true)
    val work = mids(false)
    val onset = circularRange(weighted.map { minutes(it.startMillis) }) ?: return null
    val waking = circularRange(weighted.map { minutes(it.endMillis) }) ?: return null
    val startOffsets = primary.mapValues { (_, n) -> (Math.floorMod(minutes(n.startMillis) - onset.middle + 720, 1440) - 720).toDouble() }
    return SleepPrediction(onset, waking, distribution(pool.map { it.sleepMinutes.toInt() })!!, pool.size,
        if (free != null && work != null) Math.floorMod(free - work + 720, 1440) - 720 else null,
        personalProfile(startOffsets, target, 90)?.changePerDay)
}
