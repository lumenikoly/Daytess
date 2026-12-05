package app.openband.analytics

import app.openband.api.BandDay
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.sqrt

data class StepForecast(val current: Long, val typical: Double, val low: Double, val high: Double,
                        val goalFraction: Double, val matched: Int, val available: Int, val hour: Int)

/** Compare fully observed hourly prefixes. A recorded zero is valid, an absent hour is unknown. */
fun stepForecast(today: BandDay, history: List<BandDay>, now: Instant, zone: ZoneId, goal: Int): StepForecast? {
    val clock = now.atZone(zone)
    val hour = clock.hour
    if (clock.toLocalDate() != today.date || hour == 0 || goal <= 0) return null
    fun prefix(day: BandDay): Long? {
        val start = day.date.atStartOfDay(zone)
        val cutoff = day.date.atTime(hour, 0).atZone(zone)
        val byHour = day.intervals.associateBy { it.epochSeconds }
        var cursor = start
        var total = 0L
        while (cursor < cutoff) {
            val value = byHour[cursor.toEpochSecond()]?.steps ?: return null
            if (value < 0) return null
            total += value
            cursor = cursor.plusHours(1)
        }
        return total
    }
    val current = prefix(today) ?: return null
    val candidates = history.filter { it.date < today.date }.mapNotNull { day ->
        val prefix = prefix(day) ?: return@mapNotNull null
        val total = day.steps ?: return@mapNotNull null
        if (total < prefix) return@mapNotNull null
        prefix to total - prefix
    }
    if (candidates.size < 5) return null
    val k = sqrt(candidates.size.toDouble()).toInt().coerceAtLeast(5)
    val closest = candidates.sortedBy { abs(current - it.first) }.take(k)
    val forecasts = closest.map { (current + it.second).toDouble() }.sorted()
    return StepForecast(current, candidates.map { it.first.toDouble() }.sorted().quantile(0.5),
        forecasts.quantile(0.1), forecasts.quantile(0.9),
        forecasts.count { it >= goal }.toDouble() / forecasts.size, k, candidates.size, hour)
}
