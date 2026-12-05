package app.openband.analytics

import app.openband.api.*
import java.time.*

data class Regularity(val score: Double, val observedPairs: Int, val comparedDays: Int)

/** Compare only bins with explicit evidence of both states on the two dates. */
fun sleepRegularity(days: List<BandDay>, zone: ZoneId): Regularity? {
    val slots = mutableMapOf<Pair<LocalDate, Int>, MutableSet<Boolean>>()
    fun put(ms: Long, asleep: Boolean) {
        val t = Instant.ofEpochMilli(ms).atZone(zone)
        slots.getOrPut(t.toLocalDate() to (t.hour * 4 + t.minute / 15)) { mutableSetOf() }.add(asleep)
    }
    fun span(start: Long, end: Long, asleep: Boolean) {
        var time = start
        while (time < end && time - start < 86400000L) {
            put(time, asleep)
            time += 60000
        }
    }
    for (day in days) {
        day.nights.flatMap { it.stages }.forEach { span(it.startMillis, it.endMillis, !it.awake) }
        day.walkTimes.forEach { put(it * 1000, false) }
        day.workouts.forEach { span(it.startMillis, it.endMillis, false) }
    }
    var matches = 0
    var total = 0
    var count = 0
    for (date in days.map { it.date }.distinct()) {
        val paired = (0 until 96).mapNotNull { slot ->
            val a = slots[date to slot]?.singleOrNull() ?: return@mapNotNull null
            val b = slots[date.minusDays(1) to slot]?.singleOrNull() ?: return@mapNotNull null
            a == b
        }
        if (paired.size >= 72) {
            matches += paired.count { it }
            total += paired.size
            count++
        }
    }
    return if (count >= 3) Regularity(200.0 * matches / total - 100, total, count) else null
}
