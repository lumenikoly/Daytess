package app.openband.analytics

import java.time.LocalDate
import java.util.Random
import kotlin.math.abs

data class ExperimentResult(val pairs: Int, val difference: Double, val low: Double, val high: Double,
                            val randomizationP: Double)

/** Each pair of consecutive dates contains both conditions, in a seeded random order. */
fun experimentSchedule(start: LocalDate, seed: Long, pairs: Int = 7): Map<LocalDate, Boolean> {
    require(pairs in 1..30)
    val random = Random(seed)
    return buildMap {
        repeat(pairs) { block ->
            val condition = random.nextBoolean()
            put(start.plusDays(2L * block), condition)
            put(start.plusDays(2L * block + 1), !condition)
        }
    }
}

fun experimentResult(schedule: Map<LocalDate, Boolean>, followed: Set<LocalDate>,
                     outcomes: Map<LocalDate, Double>, seed: Long): ExperimentResult? {
    val differences = schedule.keys.sorted().chunked(2).mapNotNull { pair ->
        if (pair.size != 2 || !followed.containsAll(pair)) return@mapNotNull null
        val first = outcomes[pair[0]]?.takeIf(Double::isFinite) ?: return@mapNotNull null
        val second = outcomes[pair[1]]?.takeIf(Double::isFinite) ?: return@mapNotNull null
        if (schedule.getValue(pair[0])) first - second else second - first
    }
    if (differences.size < 5) return null
    val random = Random(seed)
    val effect = differences.sorted().quantile(0.5)
    val boot = List(2000) {
        List(differences.size) { differences[random.nextInt(differences.size)] }.sorted().quantile(0.5)
    }.sorted()
    val extreme = (1..2000).count {
        val permuted = differences.map { if (random.nextBoolean()) it else -it }.sorted().quantile(0.5)
        abs(permuted) >= abs(effect)
    }
    return ExperimentResult(differences.size, effect, boot.quantile(.025), boot.quantile(.975), (extreme + 1) / 2001.0)
}
