package app.openband.analytics

import app.openband.api.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max

enum class WellnessMetric { SLEEP, STEPS, NIGHT_PULSE, STRESS, BEDTIME }
enum class WellnessKind { SHORT_SLEEP, IRREGULAR_SLEEP, LESS_MOVEMENT, RECOVERY, NIGHT_PULSE, STRESS, STEADY_SLEEP, STEADY_MOVEMENT }
data class WellnessPoint(val date: LocalDate, val value: Double?, val usual: Double?)
data class WellnessSeries(val metric: WellnessMetric, val points: List<WellnessPoint>, val referenceDays: Int) {
    val observed get() = points.mapNotNull { it.value }
    val typical get() = points.filter { it.value != null }.mapNotNull { it.usual }.takeIf { it.isNotEmpty() }?.average()
    val difference get() = typical?.let { usual -> observed.takeIf { it.isNotEmpty() }?.average()?.minus(usual) }
    val ready get() = observed.size >= 4 && referenceDays >= 7
}
data class WellnessRecommendation(val kind: WellnessKind, val series: List<WellnessSeries>)
data class WellnessReport(
    val start: LocalDate, val end: LocalDate, val travelId: String?,
    val series: List<WellnessSeries>, val recommendations: List<WellnessRecommendation>, val recordedDays: Int,
)

private fun Iterable<Double>.middle(): Double? = toList().sorted().takeIf { it.isNotEmpty() }?.quantile(.5)
private fun Night.usable() = endMillis > startMillis && sleepMinutes in 1..960 &&
    sleepMinutes * 60_000 <= endMillis - startMillis + 60_000

/** Conservative coverage gates: a missing/partially worn day is never a low-activity day. */
internal fun BandDay.wellnessSteps(): Double? {
    if (activitySamples > 0 && notWornSamples.toDouble() / activitySamples > .3) return null
    val zone = runCatching { ZoneId.of(zoneId) }.getOrNull() ?: return null
    val start = date.atStartOfDay(zone).toEpochSecond()
    val end = date.plusDays(1).atStartOfDay(zone).toEpochSecond()
    val observed = (intervals.filter { it.steps >= 0 }.map { it.epochSeconds } + pulse.filter { it.bpm in 1..254 }.map { it.epochSeconds })
        .filter { it in start until end }.map { (it - start) / 3600 }.distinct().sorted()
    if (observed.size < 12 || observed.last() - observed.first() < 14) return null
    return steps?.takeIf { it >= 0 }?.toDouble()
}

internal fun BandDay.wellnessSleep(): Double? = nights.takeIf {
    it.any { night -> night.sleepMinutes >= 120 } && it.all(Night::usable)
}?.sumOf { it.sleepMinutes }?.takeIf { it <= 1440 }?.toDouble()

private fun BandDay.wellnessStress(): Double? {
    val zone = runCatching { ZoneId.of(zoneId) }.getOrNull() ?: return null
    val start = date.atTime(9, 0).atZone(zone).toEpochSecond()
    val end = date.atTime(21, 0).atZone(zone).toEpochSecond()
    val samples = seriesQuality(stress.filter { it.value in 0..100 && it.epochSeconds in start until end }).clean
    // Equal weight per two-hour bin, so dense sampling in one stressful hour cannot dominate.
    val bins = samples.groupBy { (it.epochSeconds - start) / 7200 }
    if (samples.size < 12 || bins.size < 4) return null
    return bins.values.mapNotNull { bin -> bin.map { it.value.toDouble() }.middle() }.middle()
}

private fun BandDay.wellnessNightPulse(pulses: List<Pulse>): Double? {
    val night = nights.filter { it.usable() && it.sleepMinutes >= 180 }.maxByOrNull { it.sleepMinutes } ?: return null
    val clean = pulses.filter { sample ->
        val stamp = sample.epochSeconds * 1000
        sample.bpm in 1..254 && stamp in night.startMillis until night.endMillis &&
            (night.stages.isEmpty() || night.stages.any { !it.awake && stamp in it.startMillis until it.endMillis })
    }.groupBy { it.epochSeconds }.mapNotNull { (_, at) -> at.distinct().singleOrNull() }
    if (clean.size < 12 || clean.map { (it.epochSeconds * 1000 - night.startMillis) / 1_800_000 }.distinct().size < 8) return null
    return clean.map { it.bpm.toDouble() }.middle()
}

/** Minutes since local noon make 23:50 and 00:10 close, rather than a day apart. */
private fun BandDay.wellnessBedtime(): Double? {
    val night = nights.filter { it.usable() && it.sleepMinutes >= 180 }.maxByOrNull { it.sleepMinutes } ?: return null
    val zone = runCatching { ZoneId.of(zoneId) }.getOrNull() ?: return null
    val time = Instant.ofEpochMilli(night.startMillis).atZone(zone)
    return ((time.hour * 60 + time.minute + 720) % 1440).toDouble()
}

/** Completed calendar days only. A trip is a separate cohort; it never enters the home reference.
 * Reference is the 30 days BEFORE the observation week, not a window containing that week.
 * These are product sensitivity thresholds, not clinical cut-offs or diagnoses.
 */
fun wellnessReport(days: List<BandDay>, through: LocalDate, today: LocalDate, travelId: String? = null,
                   observationEnd: LocalDate? = null): WellnessReport {
    val finished = minOf(through, today.minusDays(1))
    val unique = days.filter { it.date <= finished }.associateBy { it.date }.values.sortedBy { it.date }
    val cohort = unique.filter { it.travelId == travelId }
    // Explicitly date the last available ordinary week during a trip; never imply that it is today's advice.
    val end = observationEnd ?: (cohort.lastOrNull { it.date >= finished.minusDays(30) }?.date ?: finished)
    val start = end.minusDays(6)
    val current = cohort.filter { it.date in start..end }
    val tripStart = travelId?.let { id -> unique.firstOrNull { it.travelId == id }?.date }
    val referenceEnd = if (travelId == null) start else minOf(start, tripStart ?: start)
    val reference = unique.filter { it.travelId == null && it.date < referenceEnd && it.date >= referenceEnd.minusDays(30) }
    val pulses = unique.flatMap { it.pulse }
    val metrics = WellnessMetric.entries
    val values = (current + reference).associate { day ->
        day.date to mapOf(
            WellnessMetric.SLEEP to day.wellnessSleep(),
            WellnessMetric.STEPS to day.wellnessSteps(),
            WellnessMetric.NIGHT_PULSE to day.wellnessNightPulse(pulses),
            WellnessMetric.STRESS to day.wellnessStress(),
            WellnessMetric.BEDTIME to day.wellnessBedtime(),
        )
    }
    val series = metrics.map { metric ->
        val base = reference.mapNotNull { d -> values[d.date]?.get(metric)?.let { d.date to it } }
        val median = base.map { it.second }.middle()
        WellnessSeries(metric, (0L..6L).map { offset ->
            val date = start.plusDays(offset)
            // Weekday matching matters for steps: weekends are not interchangeable with workdays.
            val matched = if (metric == WellnessMetric.STEPS) base.filter { it.first.dayOfWeek == date.dayOfWeek }.map { it.second }
                .takeIf { it.size >= 3 }?.middle() else null
            WellnessPoint(date, current.find { it.date == date }?.let { values[it.date]?.get(metric) }, matched ?: median)
        }, base.size)
    }
    fun metric(metric: WellnessMetric) = series.first { it.metric == metric }
    val sleep = metric(WellnessMetric.SLEEP)
    val steps = metric(WellnessMetric.STEPS)
    val pulse = metric(WellnessMetric.NIGHT_PULSE)
    val stress = metric(WellnessMetric.STRESS)
    val bedtime = metric(WellnessMetric.BEDTIME)
    fun WellnessSeries.repeated(test: (Double, Double) -> Boolean) = ready &&
        points.count { p -> p.value != null && p.usual != null && test(p.value, p.usual) } >= max(3, (observed.size + 1) / 2)
    val shortSleep = sleep.repeated { value, usual -> value < usual - 30 } && (sleep.difference ?: 0.0) <= -30
    val lowSteps = steps.repeated { value, usual -> usual > 0 && value < usual * .8 } &&
        (steps.typical ?: 0.0) > 0 && steps.observed.average() < steps.typical!! * .8
    val highSteps = steps.repeated { value, usual -> usual > 0 && value > usual * 1.4 }
    fun threshold(metric: WellnessMetric, floor: Double): Double {
        val base = reference.mapNotNull { values[it.date]?.get(metric) }
        val center = base.middle() ?: return floor
        return max(floor, 2.5 * 1.4826 * (base.map { abs(it - center) }.middle() ?: 0.0))
    }
    val highPulse = pulse.repeated { value, usual -> value - usual >= threshold(WellnessMetric.NIGHT_PULSE, 5.0) }
    val highStress = stress.repeated { value, usual -> value - usual >= threshold(WellnessMetric.STRESS, 10.0) }
    val shifts = bedtime.points.zipWithNext().count { (a, b) ->
        a.value != null && b.value != null && abs(a.value - b.value).let { minOf(it, 1440 - it) } >= 60
    }
    val sameZone = current.map { it.zoneId }.distinct().size == 1
    val irregular = bedtime.ready && sameZone && shifts >= 3
    val recommendations = buildList {
        if (highPulse && (shortSleep || highSteps)) add(WellnessRecommendation(WellnessKind.RECOVERY,
            listOf(pulse) + listOfNotNull(sleep.takeIf { shortSleep }, steps.takeIf { highSteps })))
        else if (highPulse) add(WellnessRecommendation(WellnessKind.NIGHT_PULSE, listOf(pulse)))
        if (shortSleep && none { it.kind == WellnessKind.RECOVERY }) add(WellnessRecommendation(WellnessKind.SHORT_SLEEP, listOf(sleep)))
        else if (irregular && !shortSleep) add(WellnessRecommendation(WellnessKind.IRREGULAR_SLEEP, listOf(bedtime)))
        if (lowSteps) add(WellnessRecommendation(WellnessKind.LESS_MOVEMENT, listOf(steps)))
        if (highStress) add(WellnessRecommendation(WellnessKind.STRESS, listOf(stress)))
        if (isEmpty()) {
            if (sleep.ready && sleep.observed.size >= 5 && abs(sleep.difference ?: 100.0) < 30 && !irregular)
                add(WellnessRecommendation(WellnessKind.STEADY_SLEEP, listOf(sleep)))
            if (steps.ready && steps.observed.size >= 5 && (steps.typical ?: 0.0) > 0 &&
                steps.observed.average() in steps.typical!! * .9..steps.typical!! * 1.35)
                add(WellnessRecommendation(WellnessKind.STEADY_MOVEMENT, listOf(steps)))
        }
    }.take(3)
    return WellnessReport(start, end, travelId, series, recommendations,
        current.count { day -> values[day.date]?.values?.any { it != null } == true })
}
