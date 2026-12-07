package app.daytess.analytics

import app.daytess.api.Pulse
import app.daytess.api.Workout
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutPulseTest {
    private val workout = Workout(100_000, 200_000, "run", null, null, null)

    @Test
    fun usesDetailedReadingsAndKeepsDailyFallbackAndRecovery() {
        val daily = listOf(Pulse(100, 103), Pulse(120, 110), Pulse(190, 129), Pulse(260, 100))
        val detailed = listOf(Pulse(190, 151), Pulse(140, 123), Pulse(140, 123), Pulse(200, 150), Pulse(260, 230))

        val merged = mergeWorkoutPulse(workout, detailed, daily)

        assertEquals(
            listOf(Pulse(100, 103), Pulse(120, 110), Pulse(140, 123), Pulse(190, 151), Pulse(200, 150), Pulse(260, 100)),
            merged,
        )
        assertEquals(50, pulseRecovery(workout, merged).difference)
    }

    @Test
    fun fallsBackWhenTheWorkoutTrackHasOnlyMissingOrConflictingValues() {
        val daily = listOf(Pulse(175, 140), Pulse(200, 127), Pulse(260, 90))
        val detailed = listOf(Pulse(175, 255), Pulse(200, 152), Pulse(200, 163))

        assertEquals(daily, mergeWorkoutPulse(workout, detailed, daily))
        assertEquals(daily, mergeWorkoutPulse(workout, emptyList(), daily))
    }

    @Test
    fun usesWorkoutTrackForZoneCoverageAndDailyReadingsForRecovery() {
        val daily = listOf(Pulse(100, 103), Pulse(200, 125), Pulse(260, 100))
        val detailed = listOf(Pulse(100, 155), Pulse(150, 165), Pulse(200, 170))
        val limits = listOf(110, 130, 150, 165)

        assertEquals(0L, trainingPulse(workout, daily, limits)?.covered)
        val result = trainingPulse(workout, mergeWorkoutPulse(workout, detailed, daily), limits)
        assertEquals(100L, result?.covered)
        assertEquals(listOf(0L, 0L, 0L, 50L, 50L), result?.zoneSeconds)
        assertEquals(70, result?.recovery)
    }
}
