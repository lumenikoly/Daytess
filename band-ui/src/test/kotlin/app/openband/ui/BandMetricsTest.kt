package app.openband.ui

import app.openband.api.BandDay
import app.openband.api.Measurement
import app.openband.api.Night
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class BandMetricsTest {
    private val day = BandDay(LocalDate.of(2026, 12, 2), null, emptyList(), emptyList(), emptyList())

    @Test fun russianDateUsesTheGenitiveMonth() {
        assertEquals("3 декабря", LocalDate.of(2026, 12, 3).format(dateText))
        assertEquals("1 мая", LocalDate.of(2026, 5, 1).format(dateText))
    }

    @Test fun missingMovementIsDistinctFromZero() {
        assertNull(metricValue(day, Metric.ENERGY))
        assertEquals(0L, metricValue(day.copy(kcal = 0), Metric.ENERGY))
    }

    @Test fun weeklyChartUsesBandAverageOrFallsBackToRecordedSamples() {
        val records = listOf(Measurement(0, 94), Measurement(1800, 97))
        assertNull(metricValue(day, Metric.OXYGEN))
        assertEquals(96L, metricValue(day.copy(oxygen = records), Metric.OXYGEN))
        assertEquals(98L, metricValue(day.copy(oxygen = records, averageOxygen = 98), Metric.OXYGEN))
        assertEquals(32L, metricValue(day.copy(averageStress = 32), Metric.STRESS))
    }

    @Test fun insightDistinguishesMissingDataFromRecordedZero() {
        assertTrue(dailyInsight(day, emptyList()).body.contains("Синхронизируйте"))
        assertTrue(dailyInsight(day.copy(steps = 0), emptyList()).body.contains("0 шагов"))
    }

    @Test fun sleepInsightRequiresThreeEarlierNightsAndExcludesFutureRecords() {
        fun sleeping(date: LocalDate, minutes: Long) = day.copy(date = date, nights = listOf(Night(0, 0, minutes)))
        val current = sleeping(day.date, 480)
        val earlier = (1L..3L).map { sleeping(day.date.minusDays(it), 420) }
        assertEquals(Metric.SLEEP, dailyInsight(current, earlier).metric)
        assertTrue(dailyInsight(current, earlier).body.contains("дольше на 1 ч"))
        val incomplete = earlier.take(2) + sleeping(day.date.plusDays(1), 60)
        assertFalse(dailyInsight(current, incomplete).body.contains("дольше"))
        assertFalse(dailyInsight(current, incomplete).body.contains("короче"))
    }
}
