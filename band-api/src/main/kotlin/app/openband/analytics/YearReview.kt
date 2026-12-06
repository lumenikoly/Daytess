package app.openband.analytics

import app.openband.api.*
import java.time.*
import kotlin.math.*

/** Local January 1–5 inclusive. The report always concerns the previous, completed year. */
fun yearReviewBannerYear(now: ZonedDateTime): Int? = (now.year - 1).takeIf { now.monthValue == 1 && now.dayOfMonth in 1..5 }

data class YearTrip(val id: String, val name: String, val start: LocalDate, val end: LocalDate)
data class YearSession(val startMillis: Long, val endMillis: Long, val sport: String) {
    val seconds get() = (endMillis - startMillis) / 1000
}
/** Compact daily facts. Never retain a year's minute-level samples in the story cache. */
data class YearDay(val date: LocalDate, val steps: Long?, val km: Double?, val sleep: Double?,
                   val sessions: List<YearSession>, val recorded: Boolean, val travelId: String?)
data class YearMonth(val month: Int, val steps: Long?, val days: Int, val sleep: Double?, val sleepDays: Int) {
    val averageSteps get() = steps?.takeIf { days > 0 }?.toDouble()?.div(days)
}
data class YearStreak(val start: LocalDate, val end: LocalDate, val days: Int)
data class YearReview(
    val year: Int, val recordedDays: Int, val steps: Long?, val km: Double?,
    val movementDays: Int?, val threshold: Int, val thresholdDays: Int?, val streak: YearStreak?,
    val bestDay: YearDay?, val months: List<YearMonth>, val sleep: Double?, val sleepDays: Int,
    val sleepHours: Long?, val sessions: List<YearSession>, val trips: List<YearTrip>, val tripSteps: Long?,
) {
    val calendarDays get() = Year.of(year).length()
    val bestMonth get() = months.filter { it.days >= 14 && (it.averageSteps ?: 0.0) > 0 }.maxByOrNull { it.averageSteps!! }
    val sleepMonth get() = months.filter { it.sleepDays >= 14 && it.sleep != null }.maxByOrNull { it.sleep!! }
    val workoutSeconds get() = sessions.sumOf { it.seconds }
    val sports get() = sessions.groupBy { it.sport }.mapValues { (_, entries) -> entries.sumOf { it.seconds } }.toList().sortedByDescending { it.second }
}

fun yearDay(day: BandDay): YearDay {
    val zone = runCatching { ZoneId.of(day.zoneId) }.getOrDefault(ZoneId.systemDefault())
    val sessions = day.workouts.distinct().filter {
        it.endMillis > it.startMillis && Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate() == day.date
    }.map { YearSession(it.startMillis, it.endMillis, it.sport.ifBlank { "Тренировка" }) }
    val steps = day.steps?.takeIf { it >= 0 }
    val km = day.distanceKm?.takeIf { it.isFinite() && it >= 0 }
    val sleep = day.wellnessSleep()
    return YearDay(day.date, steps, km, sleep, sessions,
        steps != null || km != null || sleep != null || sessions.isNotEmpty() || day.pulse.isNotEmpty() ||
            day.stress.isNotEmpty() || day.oxygen.isNotEmpty() || day.averageStress != null || day.averageOxygen != null,
        day.travelId)
}

/** Descriptive annual totals include travel. They never update the ordinary recommendation profile. */
fun yearReview(year: Int, days: List<YearDay>, trips: List<YearTrip>, threshold: Int): YearReview {
    require(threshold > 0)
    val first = LocalDate.of(year, 1, 1)
    val last = first.withMonth(12).withDayOfMonth(31)
    val journeys = trips.filter { it.start <= last && it.end >= first }.distinctBy { it.id }.sortedBy { it.start }
    val records = days.filter { it.date in first..last }.associateBy { it.date }.values.sortedBy { it.date }.map { day ->
        day.copy(travelId = day.travelId ?: journeys.lastOrNull { day.date in it.start..it.end }?.id)
    }
    val steps = records.mapNotNull { it.steps }
    val distances = records.mapNotNull { it.km }
    val sleep = records.mapNotNull { it.sleep }
    var streak: YearStreak? = null
    var run: YearStreak? = null
    records.forEach { day ->
        run = if (day.steps != null && day.steps >= threshold) {
            val previous = run
            if (previous != null && previous.end.plusDays(1) == day.date) previous.copy(end = day.date, days = previous.days + 1)
            else YearStreak(day.date, day.date, 1)
        } else null
        if ((run?.days ?: 0) > (streak?.days ?: 0)) streak = run
    }
    val months = (1..12).map { month ->
        val entries = records.filter { it.date.monthValue == month }
        val monthSteps = entries.mapNotNull { it.steps }
        val monthSleep = entries.mapNotNull { it.sleep }
        YearMonth(month, monthSteps.takeIf { it.isNotEmpty() }?.sum(), monthSteps.size,
            monthSleep.takeIf { it.isNotEmpty() }?.average(), monthSleep.size)
    }
    val tripSteps = records.filter { it.travelId != null }.mapNotNull { it.steps }
    return YearReview(year, records.count { it.recorded }, steps.takeIf { it.isNotEmpty() }?.sum(),
        distances.takeIf { it.isNotEmpty() }?.sum(), steps.takeIf { it.isNotEmpty() }?.count { it > 0 }, threshold,
        steps.takeIf { it.isNotEmpty() }?.count { it >= threshold }, streak,
        records.filter { (it.steps ?: 0) > 0 }.maxByOrNull { it.steps!! }, months,
        sleep.takeIf { it.isNotEmpty() }?.average(), sleep.size,
        sleep.takeIf { it.isNotEmpty() }?.sum()?.div(60)?.roundToLong(),
        records.flatMap { it.sessions }.distinctBy { Triple(it.startMillis, it.endMillis, it.sport) }.sortedBy { it.startMillis },
        journeys, tripSteps.takeIf { it.isNotEmpty() }?.sum())
}
