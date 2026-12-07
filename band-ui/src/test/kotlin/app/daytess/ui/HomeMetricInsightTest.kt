package app.daytess.ui

import app.daytess.api.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class HomeMetricInsightTest : DaytessTest() {
    private val date = LocalDate.of(2026, 12, 7)
    private val zone = ZoneId.of("Europe/Moscow")
    private fun at(day: LocalDate, hour: Int, minute: Int = 0) = day.atTime(hour, minute).atZone(zone).toEpochSecond()

    private fun day(date: LocalDate, value: Int = 60) = BandDay(date, null, emptyList(), emptyList(),
        (0..6).map { Pulse(at(date, 7) + it * 600, value) },
        stress = (0..6).map { Measurement(at(date, 7) + it * 600, value) },
        oxygen = listOf(Measurement(at(date, 8), 98)), zoneId = zone.id)

    private fun state(current: BandDay = day(date), past: List<BandDay> = (1L..6L).map { day(date.minusDays(it)) }) =
        BandScreenState(days = past + current, through = date, goals = DailyGoals(8000, 350, 12), loading = false)

    @Test fun recentPulseIsComparedWithEarlierDaysInTheSameLocalWindow() {
        val now = Instant.ofEpochSecond(at(date, 8))
        val result = metricComparison(state(), Metric.PULSE, now)!!
        assertEquals(60L, result.value)
        assertEquals(6, result.profile.days)
        assertEquals(l(R.string.daytess_heart_rate_as_usual), result.title)
        assertTrue(result.caption.contains("07:00–08:00"))
        assertEquals(l(R.string.daytess_heart_rate_above_usual),
            metricComparison(state(day(date, 70)), Metric.PULSE, now)!!.title)
        assertEquals(l(R.string.daytess_heart_rate_below_usual),
            metricComparison(state(day(date, 50)), Metric.PULSE, now)!!.title)
    }

    @Test fun staleReadingsAndHistoricalDatesDoNotDescribeThisHour() {
        for (metric in listOf(Metric.PULSE, Metric.STRESS, Metric.OXYGEN)) {
            assertNull(metricComparison(state(), metric, Instant.ofEpochSecond(at(date, 20))))
            assertNull(metricComparison(state(), metric, Instant.ofEpochSecond(at(date.plusDays(1), 8))))
        }
    }

    @Test fun oldValuesCannotDominateTheCurrentHourAndFutureSamplesAreExcluded() {
        val current = day(date).copy(pulse = day(date, 120).pulse +
            listOf(Pulse(at(date, 8, 10), 60), Pulse(at(date, 8, 20), 60), Pulse(at(date, 8, 30), 60),
                Pulse(at(date, 9), 200)))
        val history = (1L..6L).map { offset ->
            val d = date.minusDays(offset)
            day(d).copy(pulse = current.pulse.map { it.copy(epochSeconds = it.epochSeconds - offset * 86400) })
        }
        val result = metricComparison(state(current, history), Metric.PULSE, Instant.ofEpochSecond(at(date, 8, 45)))!!
        // 07:45..08:45: two 120s and three 60s. Anchoring to the last sample
        // instead would include 07:30 and 07:40, incorrectly raising the median to 120.
        assertEquals(60L, result.value)
        assertTrue(result.caption.contains("07:45–08:45"))
        assertEquals(60.0, result.profile.median, 0.0)
    }

    @Test fun isolatedFreshReadingDoesNotReviveStalePulseOrStress() {
        val current = day(date).copy(pulse = day(date).pulse + Pulse(at(date, 20), 70),
            stress = day(date).stress + Measurement(at(date, 20), 70))
        for (metric in listOf(Metric.PULSE, Metric.STRESS))
            assertNull(metricComparison(state(current), metric, Instant.ofEpochSecond(at(date, 20))))
    }

    @Test fun insufficientHistoryAndConflictingReadingsSuppressComparison() {
        val now = Instant.ofEpochSecond(at(date, 8))
        assertNull(metricComparison(state(past = (1L..4L).map { day(date.minusDays(it)) }), Metric.PULSE, now))
        val pulses = listOf(Pulse(at(date, 7, 40), 60), Pulse(at(date, 7, 50), 60), Pulse(at(date, 8), 60))
        assertNotNull(metricComparison(state(day(date).copy(pulse = pulses + pulses)), Metric.PULSE, now))
        assertNull(metricComparison(state(day(date).copy(pulse = pulses + Pulse(at(date, 7, 50), 90))), Metric.PULSE, now))
    }

    @Test fun repeatedClockHourDoesNotCompareDifferentLocalWindows() {
        val newYork = ZoneId.of("America/New_York")
        val now = Instant.parse("2026-11-01T06:20:00Z")
        val localDate = now.atZone(newYork).toLocalDate()
        val days = (0L..6L).map { offset ->
            val date = localDate.minusDays(offset)
            val end = if (offset == 0L) now.epochSecond else date.atTime(1, 20).atZone(newYork).toEpochSecond()
            day(date).copy(zoneId = newYork.id, pulse = (0..6).map { Pulse(end - it * 600, 60) })
        }
        val state = state().copy(days = days, through = localDate)
        assertNull(metricComparison(state, Metric.PULSE, now))
    }
}
