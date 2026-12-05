package app.openband.analytics

import app.openband.api.*

data class TrainingPulse(val zoneSeconds: List<Long>, val covered: Long, val duration: Long,
                         val load: Double?, val recovery: Int?)
data class PulseRecovery(val finish: Pulse?, val after: Pulse?) {
    val difference: Int? get() = if (finish != null && after != null) finish.bpm - after.bpm else null
}

/** Recovery needs actual paired readings, independent of user-defined training zones. */
fun pulseRecovery(workout: Workout, readings: List<Pulse>): PulseRecovery {
    val start = workout.startMillis / 1000
    val end = workout.endMillis / 1000
    if (end <= start) return PulseRecovery(null, null)
    val points = readings.filter { it.epochSeconds in maxOf(start, end - 15)..end + 75 && it.bpm in 1..249 }
        .distinct().groupBy { it.epochSeconds }.mapNotNull { it.value.singleOrNull() }
    return PulseRecovery(points.filter { it.epochSeconds <= end }.maxByOrNull { it.epochSeconds },
        points.filter { it.epochSeconds in end + 45..end + 75 }.minByOrNull { kotlin.math.abs(it.epochSeconds - end - 60) })
}

fun trainingPulse(workout: Workout, readings: List<Pulse>, limits: List<Int>): TrainingPulse? {
    if (limits.size != 4 || limits != limits.distinct().sorted() || limits.any { it !in 1..249 }) return null
    val start = workout.startMillis / 1000
    val end = workout.endMillis / 1000
    if (end <= start) return null
    val points = readings.filter { it.epochSeconds in start..end + 75 && it.bpm in 1..249 }
        .distinct().groupBy { it.epochSeconds }.mapNotNull { it.value.singleOrNull() }.sortedBy { it.epochSeconds }
    val sections = MutableList(5) { 0L }
    for ((a, b) in points.zipWithNext()) {
        val delta = b.epochSeconds - a.epochSeconds
        if (delta !in 1..90 || a.epochSeconds >= end) continue
        val zone = limits.count { a.bpm >= it }
        sections[zone] += minOf(end, b.epochSeconds) - a.epochSeconds
    }
    val coverage = sections.sum()
    val duration = end - start
    val recovery = pulseRecovery(workout, readings).difference
    val load = if (coverage >= .8 * duration) sections.mapIndexed { i, seconds -> (i + 1) * seconds / 60.0 }.sum() else null
    return TrainingPulse(sections, coverage, duration, load, recovery)
}
