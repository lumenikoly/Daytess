package app.daytess.analytics

import app.daytess.api.BandDay
import app.daytess.api.Night
import app.daytess.api.Pulse
import app.daytess.api.SleepPhase
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Comparable daily observations for patterns. A missing measurement stays null. */
fun patternRecords(days: List<BandDay>, through: LocalDate, now: Instant = Instant.now()): List<PatternDay> {
    val home = days.groupBy { it.date }.mapNotNull { (date, rows) ->
        rows.distinct().singleOrNull()?.takeIf { it.travelId == null }?.let { date to it }
    }.toMap()
    return home.values.sortedBy { it.date }.mapNotNull { day ->
        val zone = runCatching { ZoneId.of(day.zoneId) }.getOrNull() ?: return@mapNotNull null
        val finished = minOf(through, now.atZone(zone).toLocalDate().minusDays(1))
        if (day.date !in finished.minusDays(89)..finished) return@mapNotNull null
        val start = day.date.atStartOfDay(zone).toInstant()
        val end = day.date.plusDays(1).atStartOfDay(zone).toInstant()
        val activityCovered = day.hasPatternActivityCoverage(start.epochSecond, end.epochSecond)
        val workoutCount = day.workouts.distinct().count {
            it.startMillis in start.toEpochMilli() until end.toEpochMilli() &&
                it.endMillis > it.startMillis && it.endMillis <= now.toEpochMilli()
        }
        val night = day.patternNight(zone, start.toEpochMilli(), end.toEpochMilli())
        val pulse = home[day.date.minusDays(1)]?.pulse.orEmpty() + day.pulse
        PatternDay(
            date = day.date,
            sleep = night?.sleepMinutes?.toDouble(),
            steps = day.steps?.takeIf { activityCovered && it >= 0 }?.toDouble(),
            stress = day.patternStress(zone),
            energy = null,
            workouts = workoutCount.takeIf { it > 0 || activityCovered }?.toDouble(),
            nightPulse = night?.patternNightPulse(pulse),
        )
    }
}

private fun BandDay.hasPatternActivityCoverage(start: Long, end: Long): Boolean {
    if (activitySamples < 0 || notWornSamples !in 0..activitySamples ||
        (activitySamples > 0 && notWornSamples.toDouble() / activitySamples > .3)) return false
    // A pulse reading cannot establish coverage of the step counter.
    val hours = intervals.asSequence().filter { it.steps >= 0 && it.epochSeconds in start until end }
        .map { (it.epochSeconds - start) / 3600 }.toSet()
    return hours.size >= 12 && hours.max() - hours.min() >= 14
}

private fun BandDay.patternNight(zone: ZoneId, dayStart: Long, dayEnd: Long): Night? {
    // Require two hours in the local overnight window ending on the date assigned by the repository.
    val nightStart = date.minusDays(1).atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
    val nightEnd = date.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
    return nights.filter {
        it.endMillis in dayStart until dayEnd && it.endMillis - it.startMillis in 1..86_400_000 &&
            it.sleepMinutes in 180..960 &&
            it.sleepMinutes * 60_000 <= it.endMillis - it.startMillis + 60_000 &&
            minOf(it.endMillis, nightEnd) - maxOf(it.startMillis, nightStart) >= 120 * 60_000
    }.maxByOrNull { it.sleepMinutes }
}

private fun Night.patternNightPulse(pulses: List<Pulse>): Double? {
    // Without stage timestamps, only use episodes whose duration is accounted for by sleep.
    if (stages.isEmpty() && (awakeMinutes > 0 || endMillis - startMillis - sleepMinutes * 60_000 > 60_000)) return null
    val readings = pulses.filter { sample ->
        val stamp = sample.epochSeconds * 1000
        sample.bpm in 1..254 && stamp in startMillis until endMillis
    }.distinct().groupBy { it.epochSeconds }.mapNotNull { (_, samples) -> samples.singleOrNull() }
        .filter { sample ->
            val stamp = sample.epochSeconds * 1000
            val phases = stages.filter { stamp in it.startMillis until it.endMillis }
            stages.isEmpty() || (phases.isNotEmpty() && phases.none { it.awake || it.phase == SleepPhase.AWAKE })
        }
    val bins = readings.groupBy { (it.epochSeconds * 1000 - startMillis) / 1_800_000 }
    if (readings.size < 12 || bins.size < 8) return null
    return bins.values.map { bin -> bin.map { it.bpm.toDouble() }.sorted().quantile(.5) }.sorted().quantile(.5)
}

private fun BandDay.patternStress(zone: ZoneId): Double? {
    val start = date.atTime(9, 0).atZone(zone).toEpochSecond()
    val end = date.atTime(21, 0).atZone(zone).toEpochSecond()
    val clean = seriesQuality(stress.filter { it.value in 0..100 && it.epochSeconds in start until end }).clean
    val bins = clean.groupBy { (it.epochSeconds - start) / 7200 }
    if (clean.size < 12 || bins.size < 4) return null
    return bins.values.map { bin -> bin.map { it.value.toDouble() }.sorted().quantile(.5) }.sorted().quantile(.5)
}
