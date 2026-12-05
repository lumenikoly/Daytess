package app.openband.ui

import app.openband.analytics.distribution
import app.openband.analytics.personalProfile
import app.openband.analytics.seriesQuality
import app.openband.analytics.stepForecast
import app.openband.api.*
import java.time.Instant
import java.time.ZoneId

internal data class HomeBrief(val text: String, val metric: Metric? = null)

/** One useful observation. No goal celebration or filler when history is insufficient. */
internal fun homeBrief(day: BandDay?, days: List<BandDay>, goals: DailyGoals, now: Instant): HomeBrief {
    if (day == null) return HomeBrief("")
    val zone = ZoneId.of(day.zoneId)
    val today = day.date == now.atZone(zone).toLocalDate()
    val history = ordinaryDays(days, day.date, 14)
    fun profile(value: (BandDay) -> Double?) = personalProfile(
        history.mapNotNull { record -> value(record)?.let { record.date to it } }.toMap(), day.date, 90)
    val sleep = day.sleepMinutes?.takeIf { it > 0 }
    val usualSleep = profile { it.sleepMinutes?.takeIf { minutes -> minutes > 0 }?.toDouble() }
    if (sleep != null && usualSleep != null) {
        if (sleep - usualSleep.median <= -40) return HomeBrief("Сегодня сна было меньше обычного.", Metric.SLEEP)
        if (sleep - usualSleep.median >= 40) return HomeBrief("Сегодня сна было больше обычного.", Metric.SLEEP)
    }
    val activity = if (today) stepForecast(day, history, now, zone, goals.steps)?.let { pace ->
        if (pace.current > pace.typical * 1.2 && pace.current - pace.typical >= 750)
            "Сегодня двигаешься больше обычного." else null
    } else day.steps?.let { steps -> profile { it.steps?.toDouble() }?.let { usual ->
        when {
            steps > usual.median * 1.2 && steps - usual.median >= 1000 -> "В этот день шагов было больше обычного."
            steps < usual.median * .8 && usual.median - steps >= 1000 -> "В этот день шагов было меньше обычного."
            else -> null
        }
    } }
    if (activity != null) return HomeBrief(activity, Metric.STEPS)
    val resting = day.restingBpm?.takeIf { it in 1..254 }
    val usualPulse = profile { it.restingBpm?.takeIf { bpm -> bpm in 1..254 }?.toDouble() }
    if (resting != null && usualPulse != null && resting - usualPulse.median >= 5)
        return HomeBrief("Пульс в покое выше, чем обычно.", Metric.PULSE)
    fun stressMedian(record: BandDay): Double? {
        val cutoff = now.atZone(zone).let { it.hour * 60 + it.minute }
        val recordZone = ZoneId.of(record.zoneId)
        val clean = seriesQuality(record.stress.filter {
            val clock = Instant.ofEpochSecond(it.epochSeconds).atZone(recordZone)
            it.value in 0..100 && it.epochSeconds <= now.epochSecond && clock.hour * 60 + clock.minute <= cutoff
        }).clean
        return clean.takeIf { it.size >= 10 }?.let { distribution(it.map(Measurement::value))?.median }
    }
    val stress = stressMedian(day)
    val usualStress = profile(::stressMedian)
    if (stress != null && usualStress != null && usualStress.median - stress >= 10)
        return HomeBrief("Сегодня замеры стресса ниже обычного.", Metric.STRESS)
    if (sleep != null && usualSleep != null)
        return HomeBrief("Сна было примерно столько же, сколько обычно.", Metric.SLEEP)
    return HomeBrief("")
}
