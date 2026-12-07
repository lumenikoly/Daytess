package app.daytess.ui

import app.daytess.api.BandDay
import app.daytess.api.Night
import app.daytess.api.Pulse
import app.daytess.api.StepInterval
import app.daytess.api.Workout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class PatternInsightsTest : DaytessTest() {
    private val start = LocalDate.of(2026, 6, 1)
    private val now = Instant.parse("2026-09-01T00:00:00Z")

    @Test fun onlyCoveredDaysAndOvernightSleepProduceTheNextNightInsight() {
        val random = Random(42)
        val values = List(85) { random.nextInt(0, 100).toLong() }
        fun history(covered: Boolean) = (0..83).map { offset ->
            val date = start.plusDays(offset.toLong())
            val midnight = date.atStartOfDay().toEpochSecond(ZoneOffset.UTC)
            val steps = 2000 + values[offset + 1] * 60
            val sleepStart = midnight + (if (covered) 1 else 14) * 3600
            val minutes = if (covered) 350 + values[offset] else 10 + values[offset] / 5
            val intervals = if (covered) (5..20).map { StepInterval(midnight + it * 3600, (steps / 16).toInt()) }
                else listOf(StepInterval(midnight + 14 * 3600, steps.toInt()))
            BandDay(date, steps, intervals, listOf(Night(sleepStart * 1000, (sleepStart + minutes * 60) * 1000, minutes)),
                emptyList(), zoneId = "UTC")
        }

        assertTrue(patternViews(history(false), start.plusDays(83), now).isEmpty())
        val result = patternViews(history(true), start.plusDays(83), now).single { it.association.kind == "steps_sleep" }
        assertEquals(83, result.association.count)
        assertEquals(result.association.count, result.points.size)
        assertEquals(l(R.string.daytess_sleep_the_following_night), result.y)
    }

    @Test fun clusteredPulseDoesNotProduceAWorkoutInsight() {
        val random = Random(76)
        val sessions = List(84) { random.nextInt(1, 5) }
        fun history(covered: Boolean) = sessions.indices.map { offset ->
            val date = start.plusDays(offset.toLong())
            val midnight = date.atStartOfDay().toEpochSecond(ZoneOffset.UTC)
            val stamp = midnight + 3600
            val bpm = 55 + (sessions.getOrNull(offset - 1) ?: 0) * 7
            val pulse = if (covered) List(16) { Pulse(stamp + it * 1800, bpm) }
                else List(3) { Pulse(stamp + it * 60, bpm) }
            val workouts = List(sessions[offset]) {
                val workoutStart = midnight + (12 + it) * 3600
                Workout(workoutStart * 1000, (workoutStart + 1800) * 1000, "Run", null, null, null)
            }
            BandDay(date, null, emptyList(), listOf(Night(stamp * 1000, (stamp + 8 * 3600) * 1000, 480)),
                pulse, zoneId = "UTC", workouts = workouts)
        }

        assertTrue(patternViews(history(false), start.plusDays(83), now).isEmpty())
        val result = patternViews(history(true), start.plusDays(83), now).single { it.association.kind == "workout_pulse" }
        assertEquals(83, result.association.count)
        assertEquals(result.association.count, result.points.size)
    }
}
