package app.openband.analytics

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

private fun association(kind: String, pairs: List<Pair<Double, Double>>): Association? {
    if (pairs.size < 28) return null
    val x = ranks(pairs.map { it.first })
    val y = ranks(pairs.map { it.second })
    val rho = correlation(x, y) ?: return null
    val half = x.size / 2
    val first = correlation(x.take(half), y.take(half)) ?: return null
    val second = correlation(x.drop(half), y.drop(half)) ?: return null
    if (first * rho <= 0 || second * rho <= 0) return null
    val random = Random(kind.hashCode().toLong())
    val blocks = x.indices.chunked(7)
    var extreme = 0
    val bootstrap = mutableListOf<Double>()
    repeat(499) {
        val permuted = blocks.shuffled(random).flatten()
        val shuffled = correlation(x, permuted.map(y::get)) ?: 0.0
        if (abs(shuffled) >= abs(rho)) extreme++
        val indices = blocks.flatMap { blocks[random.nextInt(blocks.size)] }
        correlation(indices.map(x::get), indices.map(y::get))?.let(bootstrap::add)
    }
    if (bootstrap.size < 400) return null
    bootstrap.sort()
    return Association(kind, pairs.size, rho, bootstrap.quantile(.025), bootstrap.quantile(.975), (extreme + 1) / 500.0)
}

fun patternPairs(kind: String, days: List<PatternDay>): List<Pair<Double, Double>> {
    val dates = days.associateBy { it.date }
    return days.sortedBy { it.date }.mapNotNull { d ->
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
        if (x != null && y != null) x to y else null
    }
}

fun associations(days: List<PatternDay>): List<Association> {
    val frequent = days.flatMap { it.tags.orEmpty() }.groupingBy { it }.eachCount().filterValues { it >= 10 }
        .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(4).map { it.key }
    val combinations = frequent.flatMapIndexed { i, first -> frequent.drop(i + 1).map { "$first + $it" } }
    val kinds = listOf("sleep_steps", "steps_sleep", "stress_sleep", "sleep_energy", "onset_pulse",
        "wake_steps", "workout_pulse", "workout_sleep", "evening_onset", "stress_steps", "regular_energy") +
        (frequent + combinations).map { "tag:$it" }
    val tests = kinds.map { kind ->
        val pairs = patternPairs(kind, days)
        if (kind.startsWith("tag:") && (pairs.count { it.first == 0.0 } < 10 || pairs.count { it.first == 1.0 } < 10)) null
        else association(kind, pairs)
    }
    val ranked = tests.filterNotNull().sortedBy { it.p }
    val accepted = ranked.indices.lastOrNull { ranked[it].p <= .05 * (it + 1) / tests.size } ?: return emptyList()
    return ranked.take(accepted + 1).filter { it.low * it.high > 0 }
}
