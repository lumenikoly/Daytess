package app.daytess.ui

import app.daytess.api.BandDay
import app.daytess.api.Pulse
import app.daytess.api.StepInterval
import app.daytess.api.hourlySteps
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistorySeriesTest {
    private val date = LocalDate.of(2026, 12, 2)
    private val zone = ZoneId.of("Pacific/Honolulu")
    private val day = BandDay(date, null, emptyList(), emptyList(), emptyList(), zoneId = zone.id)

    @Test fun dailyPulseConnectsEveryTenMinuteReadingAndBreaksAfterTenMinutes() {
        val start = date.atStartOfDay(zone).toEpochSecond()
        val regular = List(144) { Pulse(start + it * 600L, 70) }
        val points = historyDayPoints(day.copy(pulse = regular), Metric.PULSE)
        assertEquals(144, points.size)
        assertEquals(143, points.zipWithNext().count { (before, after) -> after.connectsTo(before, HistoryPeriod.DAY) })

        val earlyPoints = historyDayPoints(day.copy(pulse = listOf(regular[0], regular[1], Pulse(start + 1201, 70))), Metric.PULSE)
        assertTrue(earlyPoints[1].connectsTo(earlyPoints[0], HistoryPeriod.DAY))
        assertFalse(earlyPoints[2].connectsTo(earlyPoints[1], HistoryPeriod.DAY))
    }

    @Test fun weeklyAndMonthlyPointsUseConsecutiveDayPositions() {
        for (period in listOf(HistoryPeriod.WEEK, HistoryPeriod.MONTH)) {
            val before = HistoryPoint(.5f / period.days, 70L, "", date)
            val nextDay = HistoryPoint(1.5f / period.days, 72L, "", date.plusDays(1))
            val twoDaysLater = HistoryPoint(2.5f / period.days, 71L, "", date.plusDays(2))
            assertTrue(nextDay.connectsTo(before, period))
            assertFalse(twoDaysLater.connectsTo(before, period))
        }
    }

    @Test fun pulseAndStepsUseRecordedLocalTime() {
        val stamp = epoch("2026-12-02T18:35:00Z")
        val record = day.copy(pulse = listOf(Pulse(stamp, 70)), intervals = listOf(StepInterval(stamp, 7)))
        assertEquals("08:35", historyDayPoints(record, Metric.PULSE).single().label)
        assertEquals("18:35", time(stamp, ZoneId.of("UTC")))

        val points = historyDayPoints(record, Metric.STEPS)
        assertEquals(24, points.size)
        assertEquals(7L, points[8].value)
        assertEquals("08:00 — 09:00", points[8].label)
    }

    @Test fun repeatedAndSkippedHoursUseActualDayLength() {
        val newYork = ZoneId.of("America/New_York")
        val fall = day.copy(date = LocalDate.of(2026, 11, 1), zoneId = newYork.id, intervals = listOf(
            StepInterval(epoch("2026-11-01T05:30:00Z"), 7),
            StepInterval(epoch("2026-11-01T06:30:00Z"), 11),
        ))
        val fallHours = historyDayPoints(fall, Metric.STEPS)
        assertEquals(25, fallHours.size)
        assertEquals(listOf(7L, 11L), fallHours.mapNotNull { it.value })
        assertTrue(fallHours[1].label.startsWith("01:00 (-04:00)"))
        assertTrue(fallHours[2].label.startsWith("01:00 (-05:00)"))
        assertEquals(7f / 25, historyDayTicks(fall.date, newYork)[1].first, .0001f)

        val spring = day.copy(date = LocalDate.of(2026, 3, 8), zoneId = newYork.id)
        assertEquals(23, historyDayPoints(spring, Metric.STEPS).size)
        assertEquals(5f / 23, historyDayTicks(spring.date, newYork)[1].first, .0001f)
    }

    @Test fun halfHourSpringChangeKeepsPartialAndLaterWholeHours() {
        val lordHowe = ZoneId.of("Australia/Lord_Howe")
        val spring = day.copy(date = LocalDate.of(2026, 10, 4), zoneId = lordHowe.id, intervals = listOf(
            StepInterval(epoch("2026-10-03T15:25:00Z"), 3), // 01:55
            StepInterval(epoch("2026-10-03T15:35:00Z"), 7), // 02:35
            StepInterval(epoch("2026-10-03T16:05:00Z"), 11), // 03:05
            StepInterval(epoch("2026-10-03T23:05:00Z"), 13), // 10:05
        ))
        val points = historyDayPoints(spring.copy(intervals = hourlySteps(spring.intervals, lordHowe)), Metric.STEPS)
        assertEquals(24, points.size)
        assertEquals(listOf(3L, 7L, 11L, 13L), points.mapNotNull { it.value })
        val partial = points.single { it.value == 7L }
        assertEquals("02:30 — 03:00", partial.label)
        assertEquals(.5f / 23.5f, checkNotNull(partial.widthFraction), .0001f)
        assertEquals("10:00 — 11:00", points.single { it.value == 13L }.label)

        val start = spring.date.atStartOfDay(lordHowe).toEpochSecond()
        val springLength = spring.date.plusDays(1).atStartOfDay(lordHowe).toEpochSecond() - start
        val beforeChange = (epoch("2026-10-03T15:25:00Z") - start).toFloat() / springLength
        val selected = checkNotNull(historyPointIndex(points, beforeChange))
        assertEquals(3L, points[selected].value)
    }

    @Test fun halfHourFallChangeKeepsBothOccurrencesAndLaterWholeHours() {
        val lordHowe = ZoneId.of("Australia/Lord_Howe")
        val fall = day.copy(date = LocalDate.of(2026, 4, 5), zoneId = lordHowe.id, intervals = listOf(
            StepInterval(epoch("2026-04-04T14:45:00Z"), 3), // 01:45 before the change
            StepInterval(epoch("2026-04-04T15:15:00Z"), 7), // 01:45 after the change
            StepInterval(epoch("2026-04-04T15:35:00Z"), 11), // 02:05
            StepInterval(epoch("2026-04-04T23:35:00Z"), 13), // 10:05
        ))
        val points = historyDayPoints(fall.copy(intervals = hourlySteps(fall.intervals, lordHowe)), Metric.STEPS)
        assertEquals(25, points.size)
        assertEquals(listOf(3L, 7L, 11L, 13L), points.mapNotNull { it.value })
        val partial = points.single { it.value == 7L }
        assertEquals("01:30 (+10:30) — 02:00", partial.label)
        assertEquals(.5f / 24.5f, checkNotNull(partial.widthFraction), .0001f)
        assertEquals("10:00 — 11:00", points.single { it.value == 13L }.label)
    }

    @Test fun dayRhythmEndsMovementAtTheNextLocalHourAfterHalfHourFallChange() {
        val lordHowe = ZoneId.of("Australia/Lord_Howe")
        val fall = day.copy(date = LocalDate.of(2026, 4, 5), zoneId = lordHowe.id, intervals = hourlySteps(listOf(
            StepInterval(epoch("2026-04-04T15:15:00Z"), 7), // 01:45 after the clock went back
            StepInterval(epoch("2026-04-04T23:35:00Z"), 13), // Future movement at 10:05
        ), lordHowe))
        val until = epoch("2026-04-04T17:00:00Z") * 1000
        assertEquals(listOf(DaySpan(
            epoch("2026-04-04T15:00:00Z") * 1000, // second 01:30
            epoch("2026-04-04T15:30:00Z") * 1000, // 02:00
            DayMoment.MOVEMENT,
        )), daySpans(fall, until))
    }

    private fun epoch(value: String) = Instant.parse(value).epochSecond
}
