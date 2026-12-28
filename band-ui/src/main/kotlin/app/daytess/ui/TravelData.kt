package app.daytess.ui

import android.content.Context
import androidx.compose.runtime.*
import app.daytess.analytics.nightPulse
import app.daytess.api.*
import java.time.*
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

internal data class TravelDay(
    val date: LocalDate, val bandSteps: Long?, val bandKm: Double?, val sleep: Long?, val pulse: Double?,
    val manual: ManualWalk? = null,
) {
    val steps = manual?.let { (bandSteps ?: 0L) + it.steps } ?: bandSteps
    val km = manual?.let { (bandKm ?: 0.0) + it.km } ?: bandKm
}
internal data class TravelBaseline(val steps: Double?, val sleep: Double?, val pulse: Double?, val mad: Double?, val count: Int)
internal enum class TravelScope(private val titleRes: Int) {
    ORDINARY(R.string.daytess_ordinary_days_0489), TRAVEL(R.string.daytess_trips), ALL(R.string.daytess_all);
    fun includes(day: BandDay) = this == ALL || (day.travelId != null) == (this == TRAVEL);
    val title: String get() = l(titleRes)
}
internal data class Journey(val id: String, val source: String, val name: String, val started: Long, val homeZone: String,
                            val planned: Int, val ended: Long?, val baseline: TravelBaseline, val sleepGoal: Long?, val days: List<TravelDay>,
                            val finishDate: LocalDate? = null) {
    val startDate: LocalDate get() = Instant.ofEpochMilli(started).atZone(ZoneId.of(homeZone)).toLocalDate()
    val endDate: LocalDate get() = (finishDate ?: ended?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.of(homeZone)).toLocalDate()
    } ?: LocalDate.now()).coerceAtLeast(startDate)
    fun contains(day: BandDay): Boolean {
        return day.date in startDate..endDate
    }
}

internal fun ordinaryDays(days: List<BandDay>, date: LocalDate, count: Int) = days.filter {
    it.travelId == null && it.date < date && it.date >= date.minusDays(90)
}.distinctBy { it.date }.sortedBy { it.date }.takeLast(count)

internal fun median(values: List<Double>): Double? {
    val sorted = values.filter(Double::isFinite).sorted()
    if (sorted.isEmpty()) return null
    return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2
}

internal fun travelDays(days: List<BandDay>): List<TravelDay> {
    val pulses = days.flatMap { it.pulse }
    return days.distinctBy { it.date }.sortedBy { it.date }.map { day ->
        TravelDay(day.date, day.steps?.takeIf { it >= 0 }, day.distanceKm?.takeIf { it.isFinite() && it >= 0 },
            day.sleepMinutes?.takeIf { it > 0 }, day.nights.maxByOrNull { it.sleepMinutes }?.let {
                nightPulse(it, pulses)?.takeIf { result -> result.count >= 3 }?.median })
    }
}

internal fun travelBaseline(days: List<BandDay>): TravelBaseline {
    val values = travelDays(days.filter { it.travelId == null })
    fun enough(list: List<Double>) = if (list.size >= 5) median(list) else null
    val pulse = enough(values.mapNotNull { it.pulse })
    return TravelBaseline(enough(values.mapNotNull { it.steps?.toDouble() }), enough(values.mapNotNull { it.sleep?.toDouble() }), pulse,
        pulse?.let { center -> median(values.mapNotNull { it.pulse?.let { p -> abs(p - center) } }) }, values.count { it.steps != null })
}

/** Local, source-scoped metadata. Bracelet history remains untouched. */
internal class TravelStore(context: Context) {
    private val prefs = context.getSharedPreferences("daytess_travel", 0)
    private var readFailed = false
    var journeys by mutableStateOf(read())
        private set
    private fun read(): List<Journey> = runCatching {
        val root = JSONArray(prefs.getString("journeys", "[]"))
        (0 until root.length()).map { i ->
            val row = root.getJSONObject(i)
            fun JSONObject.number(key: String) = if (has(key) && !isNull(key)) getDouble(key) else null
            val base = row.getJSONObject("baseline")
            val data = row.getJSONArray("days")
            Journey(row.getString("id"), row.getString("source"), row.getString("name"), row.getLong("started"), row.getString("zone"),
                row.optInt("planned", 0), row.number("ended")?.toLong(), TravelBaseline(base.number("steps"), base.number("sleep"),
                    base.number("pulse"), base.number("mad"), base.optInt("count")), row.number("sleepGoal")?.toLong(),
                (0 until data.length()).map { j -> val d = data.getJSONObject(j)
                    TravelDay(LocalDate.parse(d.getString("date")), d.number("steps")?.toLong(), d.number("km"), d.number("sleep")?.toLong(), d.number("pulse"),
                        d.optJSONObject("manual")?.let { walk ->
                            ManualWalk(walk.getLong("amount"), walk.getBoolean("byDistance"), walk.getInt("stepLengthCm"))
                        }) },
                row.optString("finishDate").takeIf { it.isNotBlank() }?.let(LocalDate::parse))
        }
    }.getOrElse { readFailed = true; emptyList() }
    private fun persist(updated: List<Journey>) {
        check(!readFailed) { l(R.string.daytess_could_not_read_the_travel_archive) }
        val json = JSONArray()
        updated.forEach { trip ->
            val baseline = JSONObject().put("steps", trip.baseline.steps).put("sleep", trip.baseline.sleep)
                .put("pulse", trip.baseline.pulse).put("mad", trip.baseline.mad).put("count", trip.baseline.count)
            val days = JSONArray()
            trip.days.forEach { day ->
                val record = JSONObject().put("date", day.date.toString()).put("steps", day.bandSteps)
                    .put("km", day.bandKm).put("sleep", day.sleep).put("pulse", day.pulse)
                day.manual?.let { walk ->
                    record.put("manual", JSONObject().put("amount", walk.amount).put("byDistance", walk.byDistance)
                        .put("stepLengthCm", walk.stepLengthCm))
                }
                days.put(record)
            }
            json.put(JSONObject().put("id", trip.id).put("source", trip.source).put("name", trip.name).put("started", trip.started)
                .put("zone", trip.homeZone).put("planned", trip.planned).put("ended", trip.ended).put("baseline", baseline)
                .put("sleepGoal", trip.sleepGoal).put("days", days).put("finishDate", trip.finishDate?.toString()))
        }
        check(prefs.edit().putString("journeys", json.toString()).commit()) { l(R.string.daytess_could_not_save_the_trip) }
        journeys = updated
    }
    fun start(source: String, name: String, planned: Int, baseline: TravelBaseline, sleepGoal: Long?): Journey {
        check(journeys.none { it.source == source && (it.ended == null || it.endDate >= LocalDate.now()) })
        val trip = Journey(UUID.randomUUID().toString(), source, name.trim().ifBlank { l(R.string.daytess_my_trip) }, System.currentTimeMillis(),
            ZoneId.systemDefault().id, planned, null, baseline, sleepGoal, emptyList())
        persist(journeys + trip)
        return trip
    }
    fun finish(id: String) { persist(journeys.map { if (it.id == id && it.ended == null)
        it.copy(ended = System.currentTimeMillis(), finishDate = LocalDate.now().coerceAtLeast(it.startDate)) else it }) }
    fun resume(id: String, name: String? = null) {
        val trip = journeys.first { it.id == id }
        check(trip.ended != null && trip.endDate == LocalDate.now())
        check(journeys.none { it.source == trip.source && it.ended == null })
        persist(journeys.map { if (it.id == id) it.copy(ended = null, finishDate = null,
            name = name?.trim()?.takeIf(String::isNotBlank)?.take(40) ?: it.name) else it })
    }
    fun rename(id: String, name: String) {
        val trimmed = name.trim().take(40)
        if (trimmed.isNotBlank() && journeys.any { it.id == id && it.name != trimmed })
            persist(journeys.map { if (it.id == id) it.copy(name = trimmed) else it })
    }
    /** Called only for the feature-flagged synthetic source; real journeys are untouched. */
    fun ensureDemoTravel(end: LocalDate, baseline: TravelBaseline) {
        if (prefs.getInt("demo_five_day_fixture", 0) >= 1) return
        val existing = journeys.lastOrNull { it.source == DEMO_SOURCE && it.endDate == end }
        val zone = existing?.homeZone ?: ZoneId.systemDefault().id
        val start = end.minusDays(4).atTime(9, 0).atZone(ZoneId.of(zone)).toInstant().toEpochMilli()
        val trip = if (existing != null) {
            if (existing.startDate <= end.minusDays(4)) existing else existing.copy(started = start, planned = 0)
        } else Journey("daytess-five-day-travel", DEMO_SOURCE, l(R.string.daytess_singapore), start, zone, 0,
            end.atTime(18, 0).atZone(ZoneId.of(zone)).toInstant().toEpochMilli(), baseline, null, emptyList(), end)
        persist(if (existing == null) journeys + trip else journeys.map { if (it.id == existing.id) trip else it })
        check(prefs.edit().putInt("demo_five_day_fixture", 1).commit())
    }
    fun setManualWalk(id: String, date: LocalDate, walk: ManualWalk?) {
        val trip = journeys.first { it.id == id }
        require(trip.ended == null && date in trip.startDate..trip.endDate && date <= LocalDate.now())
        val days = trip.days.associateBy { it.date }.toMutableMap()
        val current = days[date] ?: TravelDay(date, null, null, null, null)
        if (current.manual == walk) return
        val updated = current.copy(manual = walk)
        if (updated.steps == null && updated.km == null && updated.sleep == null && updated.pulse == null)
            days.remove(date)
        else days[date] = updated
        persist(journeys.map { if (it.id == id) it.copy(days = days.values.sortedBy { day -> day.date }) else it })
    }
    fun record(id: String, records: List<TravelDay>) {
        val trip = journeys.find { it.id == id } ?: return
        val merged = trip.days.associateBy { it.date }.toMutableMap()
        records.filter { it.date in trip.startDate..trip.endDate }.forEach { day ->
            val old = merged[day.date]
            merged[day.date] = day.copy(bandSteps = day.bandSteps ?: old?.bandSteps, bandKm = day.bandKm ?: old?.bandKm,
                sleep = day.sleep ?: old?.sleep, pulse = day.pulse ?: old?.pulse, manual = old?.manual)
        }
        val sorted = merged.values.sortedBy { it.date }
        if (trip.days != sorted) persist(journeys.map { if (it.id == id) it.copy(days = sorted) else it })
    }
    fun annotate(source: String, days: List<BandDay>): List<BandDay> {
        val trips = journeys.filter { it.source == source }
        return days.map { day -> day.copy(travelId = trips.lastOrNull { it.contains(day) }?.id) }
    }
}

internal data class TravelAnalysis(val steps: Long?, val km: Double?, val sleep: Long?, val active: TravelDay?,
    val relative: Double?, val last3: Long?, val last7: Long?, val streak: Int, val sleepChange: Long?, val pulseChange: Double?,
    val pulseShift: Boolean, val observation: String, val coverage: String?)

internal fun analyzeTravel(trip: Journey): TravelAnalysis {
    val days = trip.days.sortedBy { it.date }
    val steps = days.mapNotNull { it.steps }
    val distances = days.mapNotNull { it.km }
    val sleep = days.mapNotNull { it.sleep }
    val completed = days.filter { it.date < LocalDate.now() && (trip.ended != null || it.date < trip.endDate) }
    val typical = trip.baseline.steps?.takeIf { it > 0 }
    val relative = if (completed.isNotEmpty() && completed.all { it.steps != null } && typical != null)
        completed.map { it.steps!!.toDouble() }.average() / typical - 1 else null
    fun rolling(length: Int): Long? {
        val recent = (0 until length).map { trip.endDate.minusDays(it.toLong()) }
        if (recent.firstOrNull() == null || recent.last() < trip.startDate) return null
        return recent.map { date -> days.find { it.date == date }?.steps ?: return null }.sum()
    }
    var streak = 0
    if (typical != null) {
        var date = minOf(trip.endDate, LocalDate.now().minusDays(1))
        while (date >= trip.startDate && (days.find { it.date == date }?.steps ?: -1).toDouble() > typical * 1.2) { streak++; date = date.minusDays(1) }
    }
    val sleepChange = trip.baseline.sleep?.let { base -> sleep.takeIf { it.isNotEmpty() }?.average()?.minus(base)?.roundToLong() }
    var ewma = trip.baseline.pulse
    days.forEach { day -> day.pulse?.let { ewma = ewma?.let { old -> .3 * it + .7 * old } ?: it } }
    val pulseChange = if (trip.baseline.pulse != null && days.count { it.pulse != null } >= 3) ewma?.minus(trip.baseline.pulse) else null
    val pulseShift = pulseChange != null && abs(pulseChange) > maxOf(5.0, 3 * 1.4826 * (trip.baseline.mad ?: 0.0))
    val shortNights = days.filter { it.date >= trip.endDate.minusDays(2) }
        .count { it.sleep != null && trip.baseline.sleep != null && it.sleep < trip.baseline.sleep - 40 }
    val observation = when {
        relative != null && relative > .2 && shortNights >= 2 -> l(R.string.daytess_more_steps_shorter_nights)
        pulseShift && pulseChange > 0 -> l(R.string.daytess_night_heart_rate_above_usual)
        pulseShift && pulseChange < 0 -> l(R.string.daytess_night_heart_rate_below_usual)
        shortNights >= 2 -> l(R.string.daytess_recent_nights_have_been_shorter_than_usual)
        relative != null && relative > .2 -> l(R.string.daytess_more_movement_on_this_trip)
        relative != null && relative < -.2 -> l(R.string.daytess_less_movement_on_this_trip)
        streak >= 3 -> l(R.string.daytess_several_active_days_in_a_row)
        sleepChange != null && sleepChange <= -40 -> l(R.string.daytess_less_sleep_on_this_trip)
        sleepChange != null && sleepChange >= 40 -> l(R.string.daytess_more_sleep_on_this_trip)
        else -> l(R.string.daytess_compared_with_home)
    }
    val expected = (java.time.temporal.ChronoUnit.DAYS.between(trip.startDate, trip.endDate) + 1).coerceAtLeast(1)
    return TravelAnalysis(steps.takeIf { it.isNotEmpty() }?.sum(), distances.takeIf { it.isNotEmpty() }?.sum(),
        sleep.takeIf { it.isNotEmpty() }?.average()?.roundToLong(), days.filter { it.steps != null }.maxByOrNull { it.steps!! }, relative,
        rolling(3), rolling(7), streak, sleepChange, pulseChange, pulseShift, observation,
        if (steps.size < expected || distances.size < expected) l(R.string.daytess_based_on_available_records) else null)
}
