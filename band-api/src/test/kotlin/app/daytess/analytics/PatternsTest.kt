package app.daytess.analytics

import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class PatternsTest {
    private val monday = LocalDate.of(2026, 6, 1)

    private fun weekdayHistory(count: Int) = (0 until count).map { offset ->
        val date = monday.plusDays(offset.toLong())
        val weekday = date.dayOfWeek.value
        PatternDay(date, 420.0 + 10 * weekday, 2000.0 + 1000 * weekday, null, null, null)
    }

    @Test fun missingSundaysDoNotTurnWeeklyScheduleIntoSignificantAssociation() {
        val history = weekdayHistory(70)
        for (days in listOf(history, history.filter { it.date.dayOfWeek.value != 7 })) {
            assertTrue(associations(days).isEmpty())
        }
    }

    @Test fun partialWeeksAndDifferentMissingWeekdaysPreserveCalendarSchedule() {
        val history = weekdayHistory(90).drop(2).dropLast(3).filterIndexed { index, day ->
            day.date.dayOfWeek.value != (if (index / 7 % 2 == 0) 7 else 3)
        }
        assertTrue(associations(history).isEmpty())
    }

    @Test fun genuineAssociationSurvivesCalendarGapsAndIsDeterministic() {
        for (sign in listOf(-1, 1)) {
            val random = Random(42)
            val history = (0 until 84).map { offset ->
                val value = random.nextDouble()
                PatternDay(monday.plusDays(offset.toLong()), 400 + value * 100,
                    8000 + sign * value * 5000, null, null, null)
            }.filter { it.date.dayOfWeek.value != 7 }
            val result = associations(history)
            val association = result.single { it.kind == "sleep_steps" }
            assertEquals(72, association.count)
            assertEquals(sign.toDouble(), association.rho, 1e-10)
            assertTrue(association.low * association.high > 0)
            assertEquals(result, associations(history.reversed()))
        }
    }

    @Test fun tiedValuesCanStillProduceSupportedAssociation() {
        val random = Random(135)
        val history = (0 until 84).map { offset ->
            val value = random.nextInt(0, 4)
            PatternDay(monday.plusDays(offset.toLong()), 360.0 + value * 40,
                3000.0 + value * 2000, null, null, null)
        }
        val result = associations(history).single { it.kind == "sleep_steps" }
        assertEquals(1.0, result.rho, 1e-10)
        assertEquals(1.0, result.low, 1e-10)
        assertEquals(1.0, result.high, 1e-10)
    }

    @Test fun insufficientConstantOrReversingSeriesDoNotProduceInsight() {
        assertTrue(associations(weekdayHistory(27)).isEmpty())
        assertTrue(associations(weekdayHistory(84).map { it.copy(steps = 3000.0) }).isEmpty())
        val random = Random(9)
        val reversing = (0 until 84).map { offset ->
            val value = random.nextDouble()
            PatternDay(monday.plusDays(offset.toLong()), 400 + value * 100,
                8000 + (if (offset < 42) 1 else -1) * value * 5000, null, null, null)
        }
        assertFalse(associations(reversing).any { it.kind == "sleep_steps" })
    }

    @Test fun duplicateConflictingAndNonfiniteDaysCannotInflatePairCount() {
        val row = PatternDay(monday, 420.0, 3000.0, null, null, null)
        assertEquals(listOf(420.0 to 3000.0), patternPairs("sleep_steps", List(40) { row }))
        assertTrue(associations(List(40) { row }).isEmpty())
        assertTrue(patternPairs("sleep_steps", listOf(row, row.copy(steps = 9000.0))).isEmpty())
        assertTrue(patternPairs("sleep_steps", listOf(row.copy(sleep = Double.NaN))).isEmpty())
        assertTrue(patternPairs("sleep_steps", listOf(row.copy(steps = Double.POSITIVE_INFINITY))).isEmpty())
    }

    @Test fun nextNightPairsNeverBridgeAMissingDate() {
        val history = weekdayHistory(5).filter { it.date != monday.plusDays(2) }
        assertEquals(listOf(3000.0 to 440.0, 6000.0 to 470.0), patternPairs("steps_sleep", history))
    }
}
