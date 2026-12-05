package app.openband.analytics

import app.openband.api.*
import java.time.LocalDate
import java.time.ZoneId

/** Reuse hourly aggregates across synchronizations. Corrections at an existing timestamp
 * and backfilled samples invalidate just the changed day. All input values participate
 * in equality so a hash collision cannot cause a stale result. */
class HourlyStepCache(private val capacity: Int = 90) {
    private data class Key(val source: String, val date: LocalDate, val zone: ZoneId)
    private data class Entry(val input: List<StepInterval>, val hours: List<StepInterval>)
    private val cache = LinkedHashMap<Key, Entry>(16, .75f, true)

    @Synchronized
    fun hours(source: String, date: LocalDate, zone: ZoneId, input: List<StepInterval>): List<StepInterval> {
        val key = Key(source, date, zone)
        val old = cache[key]
        if (old != null && old.input == input) return old.hours
        val hours = hourlySteps(input, zone)
        cache[key] = Entry(input.toList(), hours)
        if (cache.size > capacity) cache.remove(cache.keys.first())
        return hours
    }
}
