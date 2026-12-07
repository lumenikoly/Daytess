package app.daytess.analytics

import app.daytess.api.BandDay
import app.daytess.api.Measurement
import app.daytess.api.Night
import app.daytess.api.Pulse
import app.daytess.api.StageInterval
import app.daytess.api.StepInterval
import app.daytess.api.Workout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class PatternRecordsTest {
    private val date = LocalDate.of(2026, 6, 12)
    private val midnight = date.atStartOfDay().toEpochSecond(ZoneOffset.UTC)
    private val now = Instant.ofEpochSecond(midnight + 86_400)
    private val blank = BandDay(date, null, emptyList(), emptyList(), emptyList(), zoneId = "UTC")
    private val covered = (5..20).map { hour -> StepInterval(midnight + hour * 3600, 0) }

    private fun record(day: BandDay, earlier: List<BandDay> = emptyList()): PatternDay =
        patternRecords(earlier + day, date, now).last()

    private fun night(startHour: Int, endHour: Int, minutes: Long = (endHour - startHour) * 60L): Night =
        Night((midnight + startHour * 3600) * 1000, (midnight + endHour * 3600) * 1000, minutes)

    @Test fun stepsAndWorkoutZeroRequireDistributedActivityCoverage() {
        val full = blank.copy(steps = 0, intervals = covered, activitySamples = 100, notWornSamples = 30)
        assertEquals(0.0, record(full).steps)
        assertEquals(0.0, record(full).workouts)
        assertNull(record(full.copy(steps = -1)).steps)

        val sparse = full.copy(intervals = covered.take(1), pulse = covered.map { Pulse(it.epochSeconds, 60) })
        val invalidIntervals = full.copy(intervals = covered.map { it.copy(steps = -1) })
        val outsideDay = full.copy(intervals = covered.map { it.copy(epochSeconds = it.epochSeconds - 86_400) })
        val shortSpan = full.copy(intervals = covered.take(12))
        val notWorn = full.copy(notWornSamples = 31)
        for (day in listOf(sparse, invalidIntervals, outsideDay, shortSpan, notWorn)) {
            assertNull(record(day).steps)
            assertNull(record(day).workouts)
        }
    }

    @Test fun recordedWorkoutSurvivesMissingCoverage() {
        val session = Workout((midnight + 3600) * 1000, (midnight + 7200) * 1000, "Run", null, null, null)
        val previous = session.copy(startMillis = (midnight - 3600) * 1000)
        val invalid = session.copy(endMillis = session.startMillis)
        val future = session.copy(endMillis = now.plusSeconds(1).toEpochMilli())
        val day = blank.copy(activitySamples = 10, notWornSamples = 10,
            workouts = listOf(session, session, previous, invalid, future))
        assertEquals(1.0, record(day).workouts)
        assertNull(record(day).steps)
    }

    @Test fun sleepUsesOnlyTheLongestValidOvernightEpisode() {
        val main = night(-1, 7)
        val napStart = (midnight + 14 * 3600) * 1000
        val nap = Night(napStart, napStart + 20 * 60_000, 20)
        val daytimeSleep = night(13, 22)
        val impossible = night(2, 5, 550)
        val multiday = night(-30, 7, 550)
        val wrongWakeDate = night(-10, -5)
        val earlierMainCandidate = night(0, 4)
        assertNull(record(blank.copy(nights = listOf(nap, daytimeSleep, impossible, multiday, wrongWakeDate))).sleep)
        assertEquals(480.0,
            record(blank.copy(nights = listOf(main, nap, daytimeSleep, impossible, multiday, earlierMainCandidate))).sleep)
    }

    @Test fun nightPulseUsesCleanAsleepReadingsAcrossTheSameEpisode() {
        val main = night(-2, 6).copy(stages = listOf(
            StageInterval((midnight - 7200) * 1000, (midnight + 7200) * 1000, awake = false),
            StageInterval((midnight + 7200) * 1000, (midnight + 4 * 3600) * 1000, awake = true),
        ))
        val other = night(4, 9)
        val clean = List(16) { i -> Pulse(midnight - 7200 + i * 900, 60) }
        val previous = blank.copy(date = date.minusDays(1), pulse = clean.filter { it.epochSeconds < midnight })
        val asleep = clean.filter { it.epochSeconds >= midnight }
        val awake = List(8) { i -> Pulse(midnight + 7200 + i * 900, 120) }
        val anotherEpisode = List(12) { i -> Pulse(midnight + 4 * 3600 + i * 900, 180) }
        val conflict = asleep.first().copy(bpm = 95)
        val invalid = Pulse(midnight + 1, 255)
        val good = blank.copy(nights = listOf(main, other), pulse = asleep + awake + anotherEpisode + asleep + conflict + invalid)
        assertEquals(480.0, record(good, listOf(previous)).sleep)
        assertEquals(60.0, record(good, listOf(previous)).nightPulse)
        assertNull(record(good).nightPulse)
        val clustered = List(15) { i -> Pulse(midnight + i * 60, 60) }
        assertNull(record(good.copy(pulse = clustered + awake + anotherEpisode)).nightPulse)
    }

    @Test fun stageLessPulseRequiresSleepToAccountForTheEpisode() {
        val pulse = List(16) { i -> Pulse(midnight + i * 1800, 60) }
        val day = blank.copy(nights = listOf(night(0, 8)), pulse = pulse)
        assertEquals(60.0, record(day).nightPulse)
        val withAwakeTime = day.copy(nights = listOf(night(0, 8, 420).copy(awakeMinutes = 60)))
        assertEquals(420.0, record(withAwakeTime).sleep)
        assertNull(record(withAwakeTime).nightPulse)
    }

    @Test fun stressUsesOneBalancedDaytimeEstimatorWithoutSummaryFallback() {
        val morning = midnight + 9 * 3600
        val cluster = List(30) { i -> Measurement(morning + i * 60, 100) }
        val spread = (1..3).flatMap { bin ->
            List(4) { i -> Measurement(morning + bin * 7200 + i * 60, 20) }
        }
        val nighttime = List(16) { i -> Measurement(midnight + i * 1800, 100) }
        val summary = blank.copy(averageStress = 80)
        assertNull(record(summary).stress)
        assertNull(record(summary.copy(stress = cluster + nighttime)).stress)
        assertEquals(20.0, record(summary.copy(stress = cluster + spread + nighttime)).stress)
    }

    @Test fun keepsOnlySelectedCompletedHomeDatesInTheirRecordedZone() {
        val nearUtcMidnight = Instant.parse("2026-06-13T00:30:00Z")
        val earlier = blank.copy(date = date.minusDays(1))
        val oldest = blank.copy(date = date.minusDays(89))
        assertEquals(listOf(oldest.date, earlier.date), patternRecords(listOf(
            blank.copy(zoneId = "America/Los_Angeles"),
            earlier,
            oldest,
            oldest.copy(date = oldest.date.minusDays(1)),
            blank.copy(date = date.minusDays(2), zoneId = "invalid"),
            blank.copy(date = date.minusDays(3), travelId = "trip"),
            blank.copy(date = date.plusDays(1)),
        ), date, nearUtcMidnight).map { it.date })
        assertEquals(listOf(date), patternRecords(listOf(blank.copy(zoneId = "Asia/Tokyo")),
            date.plusDays(1), nearUtcMidnight).map { it.date })
        assertTrue(patternRecords(listOf(blank), date.minusDays(1), nearUtcMidnight).isEmpty())
    }

    @Test fun conflictingCopiesAreUnknownAndIdenticalCopiesCountOnce() {
        val coveredDay = blank.copy(steps = 100, intervals = covered)
        val conflict = coveredDay.copy(steps = 200)
        assertEquals(100.0, patternRecords(listOf(coveredDay, coveredDay), date, now).single().steps)
        assertTrue(patternRecords(listOf(coveredDay, conflict), date, now).isEmpty())
        assertTrue(patternRecords(listOf(conflict, coveredDay), date, now).isEmpty())
    }
}
