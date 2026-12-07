package app.daytess.android

import app.daytess.analytics.associations
import app.daytess.analytics.patternRecords
import app.daytess.ui.DaytessStrings
import java.time.ZonedDateTime
import nodomain.freeyourgadget.gadgetbridge.test.TestBase
import org.junit.Assert.*
import org.junit.Test

class DemoPatternsTest : TestBase() {
    @Test fun demoHistoryProducesPatternsThroughTheRealAnalyticsWithTravelExcluded() {
        DaytessStrings.initialize(app)
        for (now in listOf(
            ZonedDateTime.parse("2026-12-07T23:00:00+03:00[Europe/Moscow]"),
            ZonedDateTime.parse("2026-03-09T12:00:00-04:00[America/New_York]"),
        )) {
            val today = now.toLocalDate()
            val tripEnd = today.minusDays(1)
            val days = (0..91 step 7).flatMap { demoHistory(today.minusDays(it.toLong()), tripEnd, now) }
                .distinctBy { it.date }.sortedBy { it.date }.map {
                    if (it.date in tripEnd.minusDays(4)..tripEnd) it.copy(travelId = "demo-trip") else it
                }
            val results = associations(patternRecords(days, today, now.toInstant()))
            println("Demo associations at $now: $results")
            assertTrue(results.any { it.kind == "sleep_steps" && it.rho > 0 })
            assertTrue(results.any { it.kind == "stress_steps" && it.rho < 0 })
            days.forEach { day ->
                assertEquals(day.steps, day.intervals.sumOf { it.steps.toLong() })
                assertTrue(day.intervals.all { it.steps >= 0 && it.epochSeconds <= now.toEpochSecond() })
            }
        }
    }
}
