package app.openband.ui

import androidx.compose.runtime.*
import app.openband.analytics.*
import app.openband.api.*
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class YearReviewCache {
    private val values = linkedMapOf<Int, YearReview>()
    fun get(year: Int) = values[year]
    fun put(year: Int, review: YearReview) {
        values[year] = review
        if (values.size > 2) values.remove(values.keys.first())
    }
}
internal data class YearReviewState(val review: YearReview?, val progress: Float, val failed: Boolean)

@Composable
internal fun rememberYearReview(year: Int, source: String, threshold: Int, trips: List<YearTrip>, cache: YearReviewCache,
                                retry: Int, load: suspend (LocalDate) -> List<BandDay>): YearReviewState {
    var review by remember(year, source, cache) { mutableStateOf(cache.get(year)) }
    var progress by remember(year, source, cache) { mutableFloatStateOf(if (review == null) 0f else 1f) }
    var failed by remember(year, source, cache) { mutableStateOf(false) }
    LaunchedEffect(year, source, cache, retry) {
        if (review != null && retry == 0) return@LaunchedEffect
        failed = false; progress = 0f
        try {
            val first = LocalDate.of(year, 1, 1)
            val last = LocalDate.of(year, 12, 31)
            val compact = linkedMapOf<LocalDate, YearDay>()
            var cursor = first
            // Only a seven-day raw window remains live; the rest is compact daily facts.
            while (cursor <= last) {
                val through = minOf(cursor.plusDays(6), last)
                val batch = load(through)
                val facts = withContext(Dispatchers.Default) { batch.filter { it.date in first..last }.map(::yearDay) }
                facts.forEach { compact[it.date] = it }
                progress = ((through.toEpochDay() - first.toEpochDay() + 1).toFloat() / first.lengthOfYear()).coerceIn(0f, 1f)
                cursor = through.plusDays(1)
            }
            val result = withContext(Dispatchers.Default) { yearReview(year, compact.values.toList(), trips, threshold) }
            cache.put(year, result); review = result
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
    }
    return YearReviewState(review, progress, failed)
}

/** Used only by the feature-flagged synthetic source. No travel preferences or databases are changed. */
internal fun demoYearJourneys(year: Int) = listOf(
    YearTrip("year-demo-${year}-altai", l(R.string.daytess_altai), LocalDate.of(year, 6, 14), LocalDate.of(year, 6, 20)),
    YearTrip("year-demo-${year}-sea", l(R.string.daytess_by_the_sea), LocalDate.of(year, 8, 7), LocalDate.of(year, 8, 16)),
    YearTrip("year-demo-${year}-petersburg", l(R.string.daytess_saint_petersburg), LocalDate.of(year, 11, 1), LocalDate.of(year, 11, 4)),
)
