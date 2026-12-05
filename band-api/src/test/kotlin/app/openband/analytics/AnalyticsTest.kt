package app.openband.analytics

import app.openband.api.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class AnalyticsTest {
    private val date = LocalDate.of(2026, 12, 1)

    @Test fun comparisonUsesOnlyAvailablePriorDates() {
        val history = (0..5).associate { date.minusDays(it.toLong()) to it.toDouble() } +
            (date.minusDays(8) to 500.0) + (date.minusDays(6) to Double.NaN)
        val profile = personalProfile(history, date, 7)!!
        assertEquals(5, profile.days)
        assertEquals(3.0, profile.median, 0.0001)
        assertEquals(1.4, profile.low, 0.0001)
        assertEquals(4.6, profile.high, 0.0001)
        assertEquals(-1.0, profile.changePerDay, 0.0001)
        assertNull(personalProfile(emptyMap(), date, 90))
    }

    @Test fun constantHistoryHasNoStandardizedDeviation() {
        val history = (1..5).associate { date.minusDays(it.toLong()) to 0.0 }
        assertNull(personalProfile(history, date, 7)!!.robustZ(1.0))
    }

    @Test fun sleepingPulseUsesHalfOpenIntervalAndUniqueMeasurements() {
        val night = Night(1000, 5000, 0)
        val readings = listOf(Pulse(0, 200), Pulse(1, 50), Pulse(1, 50), Pulse(2, 60),
            Pulse(3, 70), Pulse(3, 80), Pulse(4, 255), Pulse(5, 90))
        val profile = nightPulse(night, readings)!!
        assertEquals(2, profile.count)
        assertEquals(55.0, profile.median, 0.0001)
    }

    @Test fun sportsRetainDistanceCoverage() {
        val run = Workout(0, 60000, "Бег", 120.0, null, null)
        val volumes = sportVolumes(listOf(run, run, run.copy(startMillis = 1000, meters = null)))
        assertEquals(SportVolume("Бег", 2, 119, 120.0, 1), volumes.single())
    }

    @Test fun batteryForecastRestartsAfterCharge() {
        val readings = listOf(20, 50, 80, 78, 76, 74).mapIndexed { i, level -> Measurement(i * 21600L, level) }
        val result = batteryHistory(readings)!!
        assertEquals(1, result.charges.size)
        assertEquals(8.0, result.rate!!, 0.0001)
        assertEquals(222.0, result.remainingHours!!.first, 0.0001)
        assertNull(batteryHistory(readings.take(3))!!.remainingHours)
    }

    @Test fun forecastExcludesMissingHoursAndFutureDays() {
        val zone = java.time.ZoneOffset.UTC
        fun day(d: LocalDate): BandDay {
            val start = d.atStartOfDay(zone).toEpochSecond()
            return BandDay(d, 1800, listOf(StepInterval(start, 0), StepInterval(start + 3600, 100)),
                emptyList(), emptyList())
        }
        val current = day(date)
        val now = date.atTime(2, 30).toInstant(zone)
        val history = (1..5).map { day(date.minusDays(it.toLong())) } + day(date.plusDays(1))
        val result = stepForecast(current, history, now, zone, 2000)!!
        assertEquals(5, result.available)
        assertEquals(1800.0, result.low, 0.0001)
        assertEquals(0.0, result.goalFraction, 0.0001)
        assertNull(stepForecast(current.copy(intervals = current.intervals.drop(1)), history, now, zone, 2000))
    }

    @Test fun experimentPairsAndReportsAreReproducible() {
        val schedule = experimentSchedule(date, 42L)
        assertEquals(schedule, experimentSchedule(date, 42L))
        assertTrue(schedule.values.chunked(2).all { it.toSet() == setOf(true, false) })
        val energy = schedule.mapValues { if (it.value) 4.0 else 2.0 }
        assertNull(experimentResult(schedule, emptySet(), energy, 42L))
        val report = experimentResult(schedule, schedule.keys, energy, 42L)!!
        assertEquals(2.0, report.difference, 0.0001)
        assertEquals(report, experimentResult(schedule, schedule.keys, energy, 42L))
    }

    @Test fun bedtimeWrapsAtMidnight() {
        val base = date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val nights = listOf(-10, 0, 10).mapIndexed { i, minute ->
            val start = base + i * 86400000L + minute * 60000L
            Night(start, start + 8 * 3600000, 480)
        }
        val timing = sleepTiming(nights, java.time.ZoneOffset.UTC)!!
        assertEquals(0, timing.bedtime.middle)
        assertEquals(480, timing.waking.middle)
    }

    @Test fun timingUsesRecordedXiaomiSleepFixture() {
        val records = requireNotNull(javaClass.getResourceAsStream("/XIAOMI_SLEEP_TIME_SAMPLE.csv"))
            .bufferedReader().useLines { lines -> lines.drop(1).filter { it.isNotBlank() }.map { line ->
                val row = line.split(',')
                Night(row[0].toLong(), row[1].toLong(), row[3].toLong())
            }.toList() }
        val timing = sleepTiming(records, java.time.ZoneOffset.UTC)!!
        assertEquals(3, timing.count)
        assertTrue(timing.bedtime.deviationMinutes in 1..120)
    }

    @Test fun zoneLoadIsWithheldWhenPulseCoverageIsInsufficient() {
        val workout = Workout(0, 600000, "Бег", null, null, null)
        val readings = (0L..600L step 60).map { Pulse(it, 130) } + Pulse(660, 105)
        val limits = listOf(100, 120, 140, 160)
        val result = trainingPulse(workout, readings, limits)!!
        assertEquals(30.0, result.load!!, .0001)
        assertEquals(25, result.recovery)
        assertNull(trainingPulse(workout, readings.take(3), limits)!!.load)
    }

    @Test fun qualityRetainsOutliersAndSeparatesDuplicateConflicts() {
        val samples = listOf(60, 59, 61, 110, 60, 59, 61).mapIndexed { i, v -> Measurement(i * 60L, v) }
        val result = seriesQuality(samples + samples.first() + Measurement(600, 70) + Measurement(600, 90))
        assertEquals(1, result.duplicates)
        assertEquals(1, result.conflicts)
        assertEquals(setOf(180L), result.unusual)
        assertEquals(7, result.clean.size)
    }

    @Test fun weekPredictionIgnoresUnfinishedAndFutureWeeks() {
        val steps = (1..63).associate { date.minusDays(it.toLong()) to 1000L } + (date to 9999999L)
        val result = weekForecast(steps, date, 900)!!
        assertEquals(7000L, result.low)
        assertEquals(7000L, result.high)
        assertEquals(1.0, result.probability, .0001)
        assertEquals(0.0, testWeekForecast(steps, date.minusDays(1), 900)!!.mae, .0001)
    }

    @Test fun correctedOrBackfilledStepsReplaceOnlyTheirDayAndDevice() {
        val cache = HourlyStepCache()
        val zone = java.time.ZoneOffset.UTC
        val rows = listOf(StepInterval(60, 2))
        val unchanged = cache.hours("first", date, zone, rows)
        assertSame(unchanged, cache.hours("first", date, zone, rows.toList()))
        assertEquals(7, cache.hours("first", date, zone, listOf(StepInterval(60, 3), StepInterval(120, 4))).single().steps)
        assertEquals(2, cache.hours("second", date, zone, rows).single().steps)
    }

    @Test fun patternMatchingUsesTomorrowAndRequiresRecordedOutcomes() {
        val rows = listOf(PatternDay(date, 420.0, 1000.0, null, null, null),
            PatternDay(date.plusDays(2), 480.0, 2000.0, null, null, null))
        assertTrue(patternPairs("steps_sleep", rows).isEmpty())
        assertEquals(2, patternPairs("sleep_steps", rows).size)
        assertTrue(associations(rows).isEmpty())
    }

    @Test fun matchedEstimateUsesDistinctControlsOnSameWeekday() {
        val history = (0L..120L).map { offset ->
            PatternDay(date.plusDays(offset), 480.0, 1000.0, null, null, if ((offset / 7) % 2 == 0L) 1.0 else 0.0,
                nightPulse = if (((offset - 1) / 7) % 2 == 0L) 63.0 else 60.0)
        }
        val effect = matchedEffect("workout_pulse", history)!!
        assertEquals(3.0, effect.difference, .001)
        assertTrue(effect.pairs >= 8)
    }

    @Test fun regularityNeedsMeasuredAwakeTime() {
        val zone = java.time.ZoneOffset.UTC
        val days = (0L..4L).map { offset ->
            val day = date.plusDays(offset)
            val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = start + 8 * 3600000
            BandDay(day, null, emptyList(), listOf(Night(start, end, 480, stages = listOf(StageInterval(start, end, false)))), emptyList())
        }
        assertNull(sleepRegularity(days, zone))
        val covered = days.map { day ->
            val end = day.nights.single().endMillis
            day.copy(walkTimes = (0 until 64).map { end / 1000 + it * 900 })
        }
        assertEquals(100.0, sleepRegularity(covered, zone)!!.score, .001)
    }
}
