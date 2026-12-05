package app.openband.analytics

import java.time.LocalDate
import kotlin.math.*

data class Change(val date: LocalDate, val direction: Int)

fun sustainedChanges(values: Map<LocalDate, Double>): List<Change> {
    val entries = values.filterValues(Double::isFinite).toSortedMap().entries.toList()
    val changes = mutableListOf<Change>()
    var positive = 0.0
    var negative = 0.0
    var last: LocalDate? = null
    for (i in 14 until entries.size) {
        val (date, value) = entries[i]
        if (entries[i - 1].key != date.minusDays(1)) { positive = 0.0; negative = 0.0 }
        if (last?.let { date < it.plusDays(7) } == true) continue
        val past = entries.subList(i - 14, i).map { it.value }.sorted()
        val center = past.quantile(.5)
        val scale = past.map { abs(it - center) }.sorted().quantile(.5) * 1.4826
        if (scale == 0.0) continue
        val z = ((value - center) / scale).coerceIn(-2.0, 2.0)
        positive = max(0.0, positive + z - .5)
        negative = min(0.0, negative + z + .5)
        if (positive >= 5 || negative <= -5) {
            changes += Change(date, if (positive >= 5) 1 else -1)
            positive = 0.0
            negative = 0.0
            last = date
        }
    }
    return changes
}

fun similarDays(target: PatternDay, days: List<PatternDay>): List<LocalDate> {
    val previous = days.filter { it.date < target.date }
    fun features(d: PatternDay) = listOf(d.sleep, d.steps, d.stress, d.energy)
    val feature = features(target)
    val dimensions = feature.indices.mapNotNull { i ->
        val values = previous.mapNotNull { features(it)[i] }.sorted()
        if (feature[i] == null || values.size < 5) return@mapNotNull null
        val scale = values.quantile(.75) - values.quantile(.25)
        if (scale > 0) i to scale else null
    }
    if (dimensions.size < 2) return emptyList()
    return previous.mapNotNull { d ->
        val f = features(d)
        if (dimensions.any { f[it.first] == null }) return@mapNotNull null
        d.date to dimensions.sumOf { (i, scale) -> ((f[i]!! - feature[i]!!) / scale).pow(2) }
    }.sortedWith(compareBy<Pair<LocalDate, Double>> { it.second }.thenByDescending { it.first }).take(3).map { it.first }
}

data class WeekForecast(val low: Long, val high: Long, val probability: Double, val trials: Int)
data class Accuracy(val n: Int, val mae: Double, val coverage: Double)

fun weekForecast(steps: Map<LocalDate, Long>, start: LocalDate, goal: Int): WeekForecast? {
    val known = steps.filter { (date, value) -> date < start && date >= start.minusDays(90) && value >= 0 }
    val completeWeeks = (1..12).mapNotNull { offset ->
        val week = start.minusWeeks(offset.toLong())
        val total = (0L..6L).map { known[week.plusDays(it)] ?: return@mapNotNull null }.sum()
        offset to total
    }
    if (completeWeeks.size < 4) return null
    val draws = completeWeeks.flatMap { (offset, total) ->
        List(max(1, (10 * .86.pow(offset - 1)).roundToInt())) { total.toDouble() }
    }.sorted()
    return WeekForecast(draws.quantile(.1).roundToLong(), draws.quantile(.9).roundToLong(),
        draws.count { it >= goal * 7L }.toDouble() / draws.size, completeWeeks.size)
}

fun testWeekForecast(steps: Map<LocalDate, Long>, end: LocalDate, goal: Int): Accuracy? {
    val errors = (1..12).mapNotNull { weeks ->
        val start = end.minusWeeks(weeks.toLong()).plusDays(1)
        val actual = (0L..6L).map { steps[start.plusDays(it)] ?: return@mapNotNull null }.sum()
        val predicted = weekForecast(steps, start, goal) ?: return@mapNotNull null
        abs(actual - (predicted.low + predicted.high) / 2.0) to (actual in predicted.low..predicted.high)
    }
    if (errors.size < 3) return null
    return Accuracy(errors.size, errors.map { it.first }.average(), errors.count { it.second }.toDouble() / errors.size)
}
