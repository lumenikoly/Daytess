package app.openband.api

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class BandTest {
    @Test fun countsStandingHoursIn24BitDay() {
        assertEquals(0, standingHours(0))
        assertEquals(3, standingHours(0x800081))
        assertEquals(24, standingHours(-1))
    }

    @Test fun goalBoundaries() {
        assertTrue(DailyGoals(1, 1, 1).valid)
        assertTrue(DailyGoals(100000, 10000, 24).valid)
        assertFalse(DailyGoals(0, 100, 8).valid)
        assertFalse(DailyGoals(8000, 10001, 8).valid)
        assertFalse(DailyGoals(8000, 100, 25).valid)
    }

    @Test fun keyFormat() {
        val key = "1234567890abcdef".repeat(2)
        assertEquals(key, pairingKey("  0x$key "))
        assertNull(pairingKey("f".repeat(31)))
        assertNull(pairingKey("z".repeat(32)))
        assertNull(pairingKey(""))
    }

    @Test fun distinctFallBackHoursAndUnknownValues() {
        val first = Instant.parse("2026-11-01T08:00:00Z").epochSecond
        val second = first + 3600
        val samples = listOf(StepInterval(second + 50, 0), StepInterval(first + 20, 12),
            StepInterval(first + 80, 8), StepInterval(second + 3600, -1))
        assertEquals(listOf(StepInterval(first, 20), StepInterval(second, 0)),
            hourlySteps(samples, ZoneId.of("America/Los_Angeles")))
    }

    @Test fun missingSleepDiffersFromMeasuredZero() {
        val day = BandDay(LocalDate.of(2026, 12, 2), null, emptyList(), emptyList(), emptyList())
        assertNull(day.sleepMinutes)
        assertEquals(0L, day.copy(nights = listOf(Night(0, 1000, 0))).sleepMinutes)
        assertEquals(420L, day.copy(nights = listOf(Night(0, 1, 390), Night(2, 3, 30))).sleepMinutes)
    }
}
