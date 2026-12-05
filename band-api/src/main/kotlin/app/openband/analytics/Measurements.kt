package app.openband.analytics

import app.openband.api.*

data class Distribution(val count: Int, val median: Double, val low: Double, val high: Double)

fun distribution(values: List<Int>): Distribution? {
    if (values.isEmpty()) return null
    val sorted = values.map(Int::toDouble).sorted()
    return Distribution(sorted.size, sorted.quantile(0.5), sorted.quantile(0.1), sorted.quantile(0.9))
}

/** Ignore conflicting readings with the same timestamp; exact duplicates count once. */
fun nightPulse(night: Night, pulses: List<Pulse>): Distribution? {
    val readings = pulses.filter {
        val time = it.epochSeconds * 1000
        time in night.startMillis until night.endMillis && it.bpm in 1..254 &&
            (night.stages.isEmpty() || night.stages.any { stage -> !stage.awake && time in stage.startMillis until stage.endMillis })
    }.groupBy { it.epochSeconds }.mapNotNull { (_, samples) -> samples.map { it.bpm }.distinct().singleOrNull() }
    return distribution(readings)
}

data class SportVolume(val sport: String, val sessions: Int, val seconds: Long,
                       val measuredMeters: Double?, val distances: Int)

fun sportVolumes(workouts: List<Workout>): List<SportVolume> =
    workouts.distinct().filter { it.endMillis > it.startMillis }.groupBy { it.sport }.map { (sport, sessions) ->
        val distances = sessions.mapNotNull { it.meters?.takeIf { m -> m.isFinite() && m >= 0 } }
        SportVolume(sport, sessions.size, sessions.sumOf { (it.endMillis - it.startMillis) / 1000 },
            distances.takeIf { it.isNotEmpty() }?.sum(), distances.size)
    }.sortedWith(compareByDescending<SportVolume> { it.seconds }.thenBy { it.sport })
