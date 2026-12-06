package app.openband.ui

import app.openband.analytics.distribution
import app.openband.analytics.personalProfile
import app.openband.analytics.seriesQuality
import app.openband.analytics.stepForecast
import app.openband.api.*
import java.time.Instant
import java.time.ZoneId

internal data class HomeBrief(val text: String, val metric: Metric? = null)

/** A short observation for this part of today; absent data never means low activity. */
internal fun homeBrief(day: BandDay?, days: List<BandDay>, goals: DailyGoals, now: Instant): HomeBrief {
    if (day == null) return HomeBrief("")
    val zone = ZoneId.of(day.zoneId)
    val clock = now.atZone(zone)
    if (day.date != clock.toLocalDate()) return HomeBrief("")
    val hour = clock.hour
    val morning = hour in 6..10
    val evening = hour in 18..21
    val night = hour >= 22 || hour < 6
    val history = ordinaryDays(days, day.date, 14)
    fun profile(value: (BandDay) -> Double?) = personalProfile(
        history.mapNotNull { record -> value(record)?.let { record.date to it } }.toMap(), day.date, 90)
    val sleep = day.sleepMinutes?.takeIf { it > 0 }
    val usualSleep = profile { it.sleepMinutes?.takeIf { minutes -> minutes > 0 }?.toDouble() }
    if (morning && sleep != null) {
        return HomeBrief(when {
            usualSleep == null -> l(R.string.daytess_a_new_day_after_a_night_of_sleep)
            sleep - usualSleep.median <= -40 -> l(R.string.daytess_less_sleep_than_usual_take_the_morning_slowly)
            sleep - usualSleep.median >= 40 -> l(R.string.daytess_a_little_more_time_for_sleep_last_night)
            else -> l(R.string.daytess_about_as_much_sleep_as_usual)
        }, Metric.SLEEP)
    }

    // Only recent readings, compared with the same local-clock window in previous days.
    val until = hour * 60 + clock.minute
    val from = maxOf(0, until - 120)
    fun recentStress(record: BandDay): Double? {
        val recordZone = ZoneId.of(record.zoneId)
        val clean = seriesQuality(record.stress.filter {
            val local = Instant.ofEpochSecond(it.epochSeconds).atZone(recordZone)
            it.value in 0..100 && it.epochSeconds <= now.epochSecond &&
                local.toLocalDate() == record.date && local.hour * 60 + local.minute in from..until
        }).clean
        return clean.takeIf { it.size >= 10 }?.let { distribution(it.map(Measurement::value))?.median }
    }
    val stress = recentStress(day)
    val usualStress = profile(::recentStress)
    val highStress = stress != null && usualStress != null && stress - usualStress.median >= 10
    if (!morning && highStress)
        return HomeBrief(if (night) l(R.string.daytess_more_tension_than_usual_time_for_a_break)
            else l(R.string.daytess_more_tension_than_usual_a_short_break_may_help), Metric.STRESS)

    val steps = day.steps?.takeIf { it >= 0 }
    val goalMet = steps != null && goals.steps > 0 && steps >= goals.steps
    if (night) {
        return when {
            goalMet -> HomeBrief(l(R.string.daytess_step_goal_reached_time_to_rest), Metric.STEPS)
            hour >= 22 && sleep != null && usualSleep != null && sleep - usualSleep.median <= -40 ->
                HomeBrief(l(R.string.daytess_last_night_was_short_an_earlier_bedtime_could_help), Metric.SLEEP)
            hour >= 22 && steps != null && steps > 0 -> HomeBrief(l(R.string.daytess_the_day_is_behind_you_time_to_slow_down), Metric.STEPS)
            else -> HomeBrief("")
        }
    }
    if (goalMet) return HomeBrief(if (evening) l(R.string.daytess_step_goal_reached_a_good_time_to_rest)
        else l(R.string.daytess_today_s_step_goal_is_already_reached), Metric.STEPS)

    // Forecast compares complete hourly prefixes; missing hours suppress the comparison.
    val pace = stepForecast(day, history.filter { it.zoneId == day.zoneId }, now, zone, goals.steps)
    if (pace != null) {
        val ahead = pace.current > pace.typical * 1.2 && pace.current - pace.typical >= 750
        val behind = pace.current < pace.typical * .8 && pace.typical - pace.current >= 750
        return HomeBrief(when {
            ahead && evening -> l(R.string.daytess_more_movement_today_time_to_slow_down)
            ahead -> l(R.string.daytess_more_movement_than_usual_by_this_time)
            behind && evening -> l(R.string.daytess_less_movement_today_how_about_a_short_walk)
            behind -> l(R.string.daytess_a_little_less_movement_than_usual_time_for_a_walk)
            evening -> l(R.string.daytess_today_at_your_usual_pace)
            else -> l(R.string.daytess_moving_at_your_usual_pace)
        }, Metric.STEPS)
    }
    if (stress != null && usualStress != null && usualStress.median - stress >= 10)
        return HomeBrief(l(R.string.daytess_calmer_than_usual_at_this_time), Metric.STRESS)
    return HomeBrief("")
}
