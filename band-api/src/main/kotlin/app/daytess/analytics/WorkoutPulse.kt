package app.daytess.analytics

import app.daytess.api.Pulse
import app.daytess.api.Workout

/** Supplement the workout track with daily readings, including after the workout for recovery. */
fun mergeWorkoutPulse(workout: Workout, detailed: List<Pulse>, daily: List<Pulse>): List<Pulse> {
    val workoutSeconds = workout.startMillis / 1000..workout.endMillis / 1000
    val detailedBySecond = detailed.filter { it.epochSeconds in workoutSeconds && it.bpm in 1..249 }
        .distinct().groupBy(Pulse::epochSeconds).mapNotNull { (second, readings) ->
            readings.singleOrNull()?.let { second to it }
        }.toMap()
    return (daily.filterNot { it.epochSeconds in detailedBySecond } + detailedBySecond.values)
        .distinct().sortedBy(Pulse::epochSeconds)
}
