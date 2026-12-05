package app.openband.analytics

import java.time.temporal.ChronoUnit
import kotlin.math.abs

data class MatchedEffect(val pairs: Int, val difference: Double, val delta: Double)

fun matchedEffect(kind: String, history: List<PatternDay>): MatchedEffect? {
    if (kind != "workout_pulse" && !kind.startsWith("tag:")) return null
    val byDate = history.associateBy { it.date }
    val tags = kind.removePrefix("tag:").split(" + ")
    fun condition(d: PatternDay): Boolean? = if (kind == "workout_pulse") d.workouts?.let { it > 0 } else d.tags?.containsAll(tags)
    fun outcome(d: PatternDay): Double? {
        val next = byDate[d.date.plusDays(1)] ?: return null
        return if (kind == "workout_pulse") next.nightPulse else next.sleep
    }
    val valid = history.filter { it.sleep != null && outcome(it) != null }
    val controls = valid.filter { condition(it) == false }.toMutableList()
    val pairs = mutableListOf<Pair<Double, Double>>()
    for (day in valid.filter { condition(it) == true }.sortedBy { it.date }) {
        val match = controls.filter {
            it.date.dayOfWeek == day.date.dayOfWeek &&
                abs(ChronoUnit.DAYS.between(day.date, it.date)) <= 56 &&
                abs(day.sleep!! - it.sleep!!) <= 60 &&
                (kind == "workout_pulse" || it.workouts == day.workouts)
        }.minByOrNull { abs(day.sleep!! - it.sleep!!) / 60 + abs(ChronoUnit.DAYS.between(day.date, it.date)) / 56.0 } ?: continue
        controls.remove(match)
        pairs += outcome(day)!! to outcome(match)!!
    }
    if (pairs.size < 8) return null
    val delta = pairs.sumOf { (exposed, _) -> pairs.sumOf { (_, control) -> exposed.compareTo(control) } }.toDouble() / (pairs.size * pairs.size)
    return MatchedEffect(pairs.size, pairs.map { it.first - it.second }.sorted().quantile(.5), delta)
}
