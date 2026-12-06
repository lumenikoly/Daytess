package app.openband.analytics

import app.openband.api.*
import java.time.*
import java.time.temporal.TemporalAdjusters

/** Only Monday, 00:00–24:00 in the device's local zone. Never a provisional Sunday report. */
fun weeklyBannerEnd(now: ZonedDateTime): LocalDate? = when {
    now.dayOfWeek == DayOfWeek.MONDAY -> now.toLocalDate().minusDays(1)
    else -> null
}

/** The most recent completed Monday–Sunday week remains available in Statistics. */
fun latestRecapEnd(now: ZonedDateTime): LocalDate = weeklyBannerEnd(now)
    ?: now.toLocalDate().with(TemporalAdjusters.previous(DayOfWeek.SUNDAY))

enum class WeeklyMetric { STEPS, DISTANCE, SLEEP, WORKOUTS }
data class WeeklyPoint(val date: LocalDate, val value: Double?, val previous: Double?)
data class WeekComparison(val current: Double, val previous: Double, val days: Int) {
    val difference get() = current - previous
    val percent get() = previous.takeIf { it > 0 }?.let { difference / it * 100 }
}
data class WeeklyMeasure(val metric: WeeklyMetric, val points: List<WeeklyPoint>, val comparison: WeekComparison?) {
    val count get() = points.count { it.value != null }
    val value get() = points.mapNotNull { it.value }.takeIf { it.isNotEmpty() }?.let {
        if (metric == WeeklyMetric.SLEEP) it.average() else it.sum()
    }
}
data class WeeklyRecap(
    val start: LocalDate, val end: LocalDate, val travelId: String?,
    val measures: List<WeeklyMeasure>, val goalDays: Int, val workoutSeconds: Long,
    val recommendations: WellnessReport,
) {
    fun measure(metric: WeeklyMetric) = measures.first { it.metric == metric }
    val recordedDays get() = measures.flatMap { it.points }.filter { it.value != null }.map { it.date }.distinct().size
}

/** Totals use available observed days. Deltas require complete, matched calendar days in BOTH weeks.
 * Only completed Monday–Sunday weeks may be opened; today's unfinished day never enters a report.
 * A trip cohort never changes the ordinary personal reference or absorbs another trip's records.
 */
fun weeklyRecap(days: List<BandDay>, end: LocalDate, now: ZonedDateTime, stepGoal: Int, travelId: String? = null): WeeklyRecap {
    require(end.dayOfWeek == DayOfWeek.SUNDAY)
    val start = end.minusDays(6)
    val today = now.toLocalDate()
    require(end < today)
    val nowMillis = now.toInstant().toEpochMilli()
    val selected = days.filter { it.date <= today && it.date <= end && it.travelId == travelId }
        .associateBy { it.date }
    val fullSteps = selected.mapValues { (_, day) -> day.wellnessSteps() }
    fun workouts(day: BandDay): List<Workout> = day.workouts.distinct().filter { workout ->
        val date = Instant.ofEpochMilli(workout.startMillis).atZone(ZoneId.of(day.zoneId)).toLocalDate()
        date == day.date && workout.endMillis > workout.startMillis && workout.endMillis <= nowMillis
    }
    val observations = selected.mapValues { (_, day) ->
        // A valid counter is still useful in the sum after partial wear. Only comparisons
        // require full-day evidence, so a short recording cannot become an apparent decline.
        val steps = day.steps?.takeIf { it >= 0 }?.toDouble()
        val sessions = workouts(day)
        mapOf(
            WeeklyMetric.STEPS to steps,
            WeeklyMetric.DISTANCE to day.distanceKm?.takeIf { it.isFinite() && it >= 0 },
            WeeklyMetric.SLEEP to day.wellnessSleep()?.takeIf { day.nights.all { night -> night.endMillis <= nowMillis } },
            WeeklyMetric.WORKOUTS to sessions.size.toDouble().takeIf { fullSteps[day.date] != null || sessions.isNotEmpty() },
        )
    }
    val measures = WeeklyMetric.entries.map { metric ->
        val points = (0L..6L).map { offset ->
            val date = start.plusDays(offset)
            WeeklyPoint(date, observations[date]?.get(metric), observations[date.minusWeeks(1)]?.get(metric))
        }
        val sufficientCoverage = metric == WeeklyMetric.SLEEP || points.all { point ->
            fullSteps[point.date] != null && fullSteps[point.date.minusWeeks(1)] != null
        }
        val comparison = points.takeIf { sufficientCoverage && it.all { p -> p.value != null && p.previous != null } }?.let { matched ->
            val current = matched.sumOf { it.value!! }
            val previous = matched.sumOf { it.previous!! }
            WeekComparison(if (metric == WeeklyMetric.SLEEP) current / matched.size else current,
                if (metric == WeeklyMetric.SLEEP) previous / matched.size else previous, matched.size)
        }
        WeeklyMeasure(metric, points, comparison)
    }
    val goalDays = measures.first { it.metric == WeeklyMetric.STEPS }.points.count { (it.value ?: -1.0) >= stepGoal }
    val sessions = selected.values.filter { it.date in start..end }.flatMap(::workouts).distinct()
    return WeeklyRecap(start, end, travelId, measures, goalDays,
        sessions.sumOf { (it.endMillis - it.startMillis) / 1000 },
        wellnessReport(days, end, today, travelId, observationEnd = end))
}
