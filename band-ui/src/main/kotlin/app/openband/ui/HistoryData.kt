package app.openband.ui

import androidx.compose.runtime.*
import app.openband.analytics.personalProfile
import app.openband.analytics.seriesQuality
import app.openband.api.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException

internal enum class HistoryPeriod(private val titleRes: Int, val days: Int) {
    DAY(R.string.daytess_day, 1), WEEK(R.string.daytess_week, 7), MONTH(R.string.daytess_text_30_days, 30);
    val title: String get() = l(titleRes)
}

internal data class HistoryWindow(val days: List<BandDay>, val loading: Boolean, val failed: Boolean)

internal data class HistoryCacheKey(val end: LocalDate, val period: HistoryPeriod, val source: String,
                                    val transfer: Long?, val previous: Boolean)
internal data class ContextKey(val end: LocalDate, val length: Int, val source: String, val transfer: Long?)

/** Small UI-lifetime cache: returning to a tab must not shrink its scroll content. */
internal class HistoryWindowCache {
    private val windows = LinkedHashMap<HistoryCacheKey, List<BandDay>>(6, .75f, true)
    private val contexts = LinkedHashMap<ContextKey, List<BandDay>>(5, .75f, true)
    fun context(key: ContextKey): List<BandDay>? = contexts[key]
    fun rememberContext(key: ContextKey, days: List<BandDay>) {
        contexts[key] = days
        if (contexts.size > 5) contexts.remove(contexts.keys.first())
    }
    fun read(key: HistoryCacheKey): List<BandDay>? = windows[key]
    fun write(key: HistoryCacheKey, days: List<BandDay>) {
        windows[key] = days
        if (windows.size > 6) windows.remove(windows.keys.first())
    }
}

/** Additional reference data never changes the selected date or the main page's loading state. */
@Composable
internal fun analysisContext(state: BandScreenState, length: Int, load: suspend (LocalDate) -> List<BandDay>,
                             cache: HistoryWindowCache, retry: Int = 0): HistoryWindow {
    val key = ContextKey(state.through, length, state.status.source, state.status.lastTransferMillis)
    val cached = cache.context(key)
    val first = state.through.minusDays(length - 1L)
    fun merge(records: List<BandDay>) = (records + state.days).associateBy { it.date }.values
        .filter { it.date in first..state.through }.sortedBy { it.date }
    var days by remember(key) { mutableStateOf(merge(cached.orEmpty())) }
    var loading by remember(key) { mutableStateOf(cached == null) }
    var failed by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key, state.days, state.loading, retry) {
        days = merge(cached.orEmpty())
        failed = false
        if (state.loading) { loading = true; return@LaunchedEffect }
        if (cached != null && retry == 0) { loading = false; return@LaunchedEffect }
        loading = true
        try {
            val records = state.days.associateBy { it.date }.toMutableMap()
            for (offset in 7 until length step 7) load(state.through.minusDays(offset.toLong())).forEach { records[it.date] = it }
            days = merge(records.values.toList())
            cache.rememberContext(key, days)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
        finally { loading = false }
    }
    return HistoryWindow(days, loading || state.loading, failed)
}

@Composable
internal fun historyWindow(state: BandScreenState, period: HistoryPeriod, retry: Int,
                           load: suspend (LocalDate) -> List<BandDay>, includePrevious: Boolean = true,
                           cache: HistoryWindowCache? = null): HistoryWindow {
    if (period == HistoryPeriod.DAY) return HistoryWindow(state.days, state.loading, false)
    val compare = includePrevious && state.through < LocalDate.now()
    val cacheKey = HistoryCacheKey(state.through, period, state.status.source, state.status.lastTransferMillis, compare)
    val cached = cache?.read(cacheKey)
    val seed = (cached.orEmpty() + state.days).associateBy { it.date }.values.sortedBy { it.date }
    var days by remember(cacheKey) { mutableStateOf(seed) }
    var loading by remember(cacheKey) { mutableStateOf(state.loading || (cached == null && (period.days > 7 || compare))) }
    var failed by remember(state.through, period, state.status.source) { mutableStateOf(false) }
    LaunchedEffect(state.through, period, state.days, state.loading, state.status.source,
        state.status.lastTransferMillis, retry, includePrevious) {
        days = seed
        failed = false
        if (state.loading) { loading = true; return@LaunchedEffect }
        if (cached != null && retry == 0) {
            cache?.write(cacheKey, seed)
            loading = false
            return@LaunchedEffect
        }
        loading = true
        try {
            val records = seed.associateBy { it.date }.toMutableMap()
            // Load the displayed window and its predecessor. Neither aggregates nor
            // comparisons use records outside their explicitly selected date ranges.
            for (offset in 0 until period.days * (if (compare) 2 else 1) step 7) {
                if (offset == 0 && state.days.isNotEmpty()) continue
                load(state.through.minusDays(offset.toLong())).forEach { records[it.date] = it }
                days = records.values.sortedBy { it.date }
            }
            cache?.write(cacheKey, records.values.sortedBy { it.date })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }
    return HistoryWindow(days, loading || state.loading, failed)
}

internal fun historySamples(day: BandDay, metric: Metric): List<Measurement> {
    val samples = when (metric) {
        Metric.PULSE -> day.pulse.filter { it.bpm in 1..254 }.map { Measurement(it.epochSeconds, it.bpm) }
        Metric.OXYGEN -> day.oxygen.filter { it.value in 1..100 }
        Metric.STRESS -> day.stress.filter { it.value in 0..100 }
        else -> emptyList()
    }
    val zone = ZoneId.of(day.zoneId)
    val start = day.date.atStartOfDay(zone).toEpochSecond()
    val end = day.date.plusDays(1).atStartOfDay(zone).toEpochSecond()
    return seriesQuality(samples.filter { it.epochSeconds in start until end }).clean
}

internal fun historyValue(day: BandDay, metric: Metric): Long? = when (metric) {
    Metric.PULSE -> historySamples(day, metric).takeIf { it.isNotEmpty() }?.map { it.value }?.average()?.roundToLong()
    Metric.OXYGEN -> day.averageOxygen?.takeIf { it in 1..100 }?.toLong()
        ?: historySamples(day, metric).takeIf { it.isNotEmpty() }?.map { it.value }?.average()?.roundToLong()
    Metric.STRESS -> day.averageStress?.takeIf { it in 0..100 }?.toLong()
        ?: historySamples(day, metric).takeIf { it.isNotEmpty() }?.map { it.value }?.average()?.roundToLong()
    else -> metricValue(day, metric)?.takeIf { it >= 0 }
}

internal fun Metric.isCumulative() = this in listOf(Metric.STEPS, Metric.ENERGY, Metric.STANDING)
internal fun historyNumber(value: Long, metric: Metric) = if (metric == Metric.SLEEP) duration(value) else number(value)
internal fun historyUnit(metric: Metric) = when (metric) {
    Metric.STEPS -> l(R.string.daytess_steps); Metric.ENERGY -> l(R.string.daytess_kcal); Metric.STANDING -> l(R.string.daytess_h)
    Metric.SLEEP -> l(R.string.daytess_of_sleep); Metric.PULSE -> l(R.string.daytess_bpm); Metric.OXYGEN -> "%"; Metric.STRESS -> l(R.string.daytess_out_of_100)
}

internal data class HistoryObservation(val title: String, val detail: String, val comparison: Boolean = false)

internal fun historyObservation(days: List<BandDay>, end: LocalDate, period: HistoryPeriod,
                                metric: Metric, goal: Int?): HistoryObservation? {
    val start = end.minusDays(period.days - 1L)
    val current = days.filter { it.date in start..end }.mapNotNull { day -> historyValue(day, metric)?.let { day.date to it } }
    if (current.isEmpty()) return null
    val now = LocalDate.now()
    if (period == HistoryPeriod.DAY) {
        val value = current.last().second
        if (goal != null && value >= goal) return HistoryObservation(l(R.string.daytess_daily_goal_reached),
            l(R.string.daytess_daily_total) + historyNumber(value, metric) + " " + historyUnit(metric) + ".")
        if (end < now || !metric.isCumulative()) {
            val past = days.filter { it.travelId == null && it.date < end }.mapNotNull { day -> historyValue(day, metric)?.let { day.date to it.toDouble() } }.toMap()
            val profile = personalProfile(past, end, 14)
            if (profile != null) {
                val delta = value - profile.median
                val threshold = when (metric) { Metric.SLEEP -> 30.0; Metric.PULSE -> 5.0; Metric.OXYGEN -> 2.0; Metric.STRESS -> 10.0; else -> maxOf(1.0, profile.median * .15) }
                val direction = when { delta > threshold -> l(R.string.daytess_higher); delta < -threshold -> l(R.string.daytess_lower); else -> null }
                return HistoryObservation(if (direction == null) l(R.string.daytess_about_the_same_as_usual) else l(R.string.daytess_text_1_than_usual, if (direction == l(R.string.daytess_higher)) l(R.string.daytess_more) else l(R.string.daytess_less)),
                    l(R.string.daytess_previous_days_about) + historyNumber(profile.median.roundToLong(), metric) + " " + historyUnit(metric) + ".")
            }
        }
        return null
    }
    val previous = days.filter { it.date >= start.minusDays(period.days.toLong()) && it.date < start }
        .mapNotNull { historyValue(it, metric) }
    if (end < now && current.size == period.days && previous.size == period.days) {
        val average = current.map { it.second }.average()
        val before = previous.average()
        if (before > 0) {
            val percent = (average - before) / before * 100
            if (abs(percent) >= 5) return HistoryObservation(
                if (metric.isCumulative()) (if (percent > 0) l(R.string.daytess_more_movement) else l(R.string.daytess_less_movement))
                else l(R.string.daytess_previous_period_average_1, if (percent > 0) l(R.string.daytess_higher) else l(R.string.daytess_lower)),
                l(R.string.daytess_text_1_compared_with_the_previous_2_days, abs(percent).roundToLong(), period.days), comparison = true)
        }
    }
    if (current.size < 2) return HistoryObservation(l(R.string.daytess_your_first_records_are_here), l(R.string.daytess_data_available_for_1_of_2_days, current.size, period.days))
    val peak = current.maxBy { it.second }
    return when (metric) {
        Metric.STEPS, Metric.ENERGY, Metric.STANDING -> HistoryObservation(l(R.string.daytess_most_movement) + peak.first.format(dateText),
            historyNumber(peak.second, metric) + " " + historyUnit(metric) + l(R.string.daytess_that_day_0200))
        Metric.SLEEP -> HistoryObservation(l(R.string.daytess_most_time_for_sleep) + peak.first.format(dateText), duration(peak.second) + l(R.string.daytess_of_sleep_that_day))
        else -> HistoryObservation(l(R.string.daytess_day_to_day_variation), l(R.string.daytess_daily_averages_range_from) + current.minOf { it.second } + l(R.string.daytess_to) + peak.second + " " + historyUnit(metric) + ".")
    }
}

internal data class HistoryPoint(val x: Float, val value: Long?, val label: String, val date: LocalDate? = null)

internal fun historyDayPoints(day: BandDay, metric: Metric): List<HistoryPoint> {
    val zone = ZoneId.of(day.zoneId)
    val start = day.date.atStartOfDay(zone)
    val end = day.date.plusDays(1).atStartOfDay(zone)
    val span = (end.toEpochSecond() - start.toEpochSecond()).toFloat()
    if (metric == Metric.STEPS) {
        val byHour = hourlySteps(day.intervals, zone).associateBy { it.epochSeconds }
        val points = mutableListOf<HistoryPoint>()
        var hour = start
        while (hour < end) {
            val stamp = hour.toEpochSecond()
            points += HistoryPoint((stamp - start.toEpochSecond() + 1800) / span,
                byHour[stamp]?.steps?.toLong(), "%02d:00 — %02d:00".format(hour.hour, hour.plusHours(1).hour))
            hour = hour.plusHours(1)
        }
        return points
    }
    return historySamples(day, metric).filter { it.epochSeconds in start.toEpochSecond() until end.toEpochSecond() }.map {
        HistoryPoint((it.epochSeconds - start.toEpochSecond()) / span, it.value.toLong(),
            Instant.ofEpochSecond(it.epochSeconds).atZone(zone).toLocalTime().toString().take(5))
    }
}
