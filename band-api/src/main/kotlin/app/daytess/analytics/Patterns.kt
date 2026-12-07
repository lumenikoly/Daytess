package app.daytess.analytics

import java.time.LocalDate
import java.util.Random
import kotlin.math.*

data class PatternDay(val date: LocalDate, val sleep: Double?, val steps: Double?, val stress: Double?,
                      val energy: Double?, val workouts: Double?, val bedtime: Double? = null,
                      val waking: Double? = null, val nightPulse: Double? = null, val eveningSteps: Double? = null,
                      val tags: Set<String>? = null)
data class Association(val kind: String, val count: Int, val rho: Double, val low: Double, val high: Double, val p: Double)

private fun ranks(values: List<Double>): List<Double> {
    val sorted = values.indices.sortedBy { values[it] }
    val result = DoubleArray(values.size)
    var i = 0
    while (i < sorted.size) {
        var end = i + 1
        while (end < sorted.size && values[sorted[end]] == values[sorted[i]]) end++
        for (j in i until end) result[sorted[j]] = (i + end - 1) / 2.0
        i = end
    }
    return result.toList()
}

private fun correlation(x: List<Double>, y: List<Double>): Double? {
    val mx = x.average()
    val my = y.average()
    val denominator = sqrt(x.sumOf { (it - mx).pow(2) } * y.sumOf { (it - my).pow(2) })
    if (denominator == 0.0) return null
    return x.indices.sumOf { (x[it] - mx) * (y[it] - my) } / denominator
}

private data class DatedPatternPair(val date: LocalDate, val x: Double, val y: Double)

private fun spearman(x: List<Double>, y: List<Double>): Double? = correlation(ranks(x), ranks(y))

private fun association(kind: String, pairs: List<DatedPatternPair>): Association? {
    if (pairs.size < 28) return null
    val valuesX = pairs.map { it.x }
    val valuesY = pairs.map { it.y }
    val x = ranks(valuesX)
    val y = ranks(valuesY)
    val rho = correlation(x, y) ?: return null
    val half = x.size / 2
    val first = spearman(valuesX.take(half), valuesY.take(half)) ?: return null
    val second = spearman(valuesX.drop(half), valuesY.drop(half)) ?: return null
    if (first * rho <= 0 || second * rho <= 0) return null
    val random = Random(kind.hashCode().toLong())
    // Keep calendar weeks intact, including their missing days. Only exchange weeks
    // with the same observed weekdays: Monday must never be compared with Sunday
    // merely because missing observations were removed from the series.
    val weeks = pairs.indices.groupBy { index ->
        val date = pairs[index].date
        date.minusDays(date.dayOfWeek.value - 1L)
    }.values.toList()
    val strata = weeks.groupBy { week -> week.map { pairs[it].date.dayOfWeek.value } }.values
    var extreme = 0
    val bootstrap = mutableListOf<Double>()
    repeat(499) {
        val permuted = x.indices.toMutableList()
        val indices = mutableListOf<Int>()
        strata.forEach { blocks ->
            blocks.zip(blocks.shuffled(random)).forEach { (target, source) ->
                target.zip(source).forEach { (to, from) -> permuted[to] = from }
            }
            repeat(blocks.size) { indices += blocks[random.nextInt(blocks.size)] }
        }
        val shuffled = correlation(x, permuted.map(y::get)) ?: 0.0
        if (abs(shuffled) >= abs(rho) - 1e-12) extreme++
        // A bootstrap sample changes multiplicities and ties, so recompute ranks.
        spearman(indices.map(valuesX::get), indices.map(valuesY::get))?.let(bootstrap::add)
    }
    if (bootstrap.size < 400) return null
    bootstrap.sort()
    return Association(kind, pairs.size, rho, bootstrap.quantile(.025), bootstrap.quantile(.975), (extreme + 1) / 500.0)
}

private fun datedPatternPairs(kind: String, days: List<PatternDay>): List<DatedPatternPair> {
    // An exact duplicate is one observation; conflicting versions are unknown.
    val dates = days.groupBy { it.date }.mapNotNull { (date, rows) ->
        rows.distinct().singleOrNull()?.let { date to it }
    }.toMap()
    return dates.values.sortedBy { it.date }.mapNotNull { d ->
        val next = dates[d.date.plusDays(1)]
        val previous = dates[d.date.minusDays(1)]
        val (x, y) = when (kind) {
            "sleep_steps" -> d.sleep to d.steps
            "steps_sleep" -> d.steps to next?.sleep
            "stress_sleep" -> d.stress to next?.sleep
            "sleep_energy" -> d.sleep to d.energy
            "onset_pulse" -> d.bedtime to d.nightPulse
            "wake_steps" -> d.waking to d.steps
            "workout_pulse" -> d.workouts to next?.nightPulse
            "workout_sleep" -> d.workouts to next?.sleep
            "evening_onset" -> d.eveningSteps to next?.bedtime
            "stress_steps" -> d.stress to d.steps
            "regular_energy" -> d.waking?.let { time -> previous?.waking?.let { abs(time - it) } } to d.energy
            else -> {
                val required = kind.removePrefix("tag:").split(" + ")
                d.tags?.let { if (it.containsAll(required)) 1.0 else 0.0 } to next?.sleep
            }
        }
        if (x != null && y != null && x.isFinite() && y.isFinite()) DatedPatternPair(d.date, x, y) else null
    }
}

fun patternPairs(kind: String, days: List<PatternDay>): List<Pair<Double, Double>> =
    datedPatternPairs(kind, days).map { it.x to it.y }

fun associations(days: List<PatternDay>): List<Association> {
    val frequent = days.flatMap { it.tags.orEmpty() }.groupingBy { it }.eachCount().filterValues { it >= 10 }
        .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(4).map { it.key }
    val combinations = frequent.flatMapIndexed { i, first -> frequent.drop(i + 1).map { "$first + $it" } }
    val kinds = listOf("sleep_steps", "steps_sleep", "stress_sleep", "sleep_energy", "onset_pulse",
        "wake_steps", "workout_pulse", "workout_sleep", "evening_onset", "stress_steps", "regular_energy") +
        (frequent + combinations).map { "tag:$it" }
    val tests = kinds.map { kind ->
        val pairs = datedPatternPairs(kind, days)
        if (kind.startsWith("tag:") && (pairs.count { it.x == 0.0 } < 10 || pairs.count { it.x == 1.0 } < 10)) null
        else association(kind, pairs)
    }
    val ranked = tests.filterNotNull().sortedBy { it.p }
    val accepted = ranked.indices.lastOrNull { ranked[it].p <= .05 * (it + 1) / tests.size } ?: return emptyList()
    return ranked.take(accepted + 1).filter { it.low * it.high > 0 }
}
