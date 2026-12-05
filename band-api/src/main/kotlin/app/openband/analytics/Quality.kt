package app.openband.analytics

import app.openband.api.Measurement
import kotlin.math.abs

const val ANALYTICS_VERSION = "1.0"

data class SeriesQuality(val clean: List<Measurement>, val duplicates: Int, val conflicts: Int,
                         val cadence: Long?, val gaps: Int, val unusual: Set<Long>)

fun seriesQuality(samples: List<Measurement>): SeriesQuality {
    val groups = samples.groupBy { it.epochSeconds }
    val distinct = samples.distinct()
    val clean = distinct.groupBy { it.epochSeconds }.mapNotNull { it.value.singleOrNull() }.sortedBy { it.epochSeconds }
    val diffs = clean.zipWithNext { a, b -> b.epochSeconds - a.epochSeconds }
    val cadence = diffs.takeIf { it.size >= 4 }?.map(Long::toDouble)?.sorted()?.quantile(.5)?.toLong()
    val unusual = mutableSetOf<Long>()
    for (i in 3 until clean.size - 3) {
        val window = clean.subList(i - 3, i + 4)
        if (cadence == null || window.last().epochSeconds - window.first().epochSeconds > 12 * cadence) continue
        val values = window.map { it.value.toDouble() }.sorted()
        val median = values.quantile(.5)
        val mad = values.map { abs(it - median) }.sorted().quantile(.5)
        if (mad > 0 && abs(clean[i].value - median) > 3 * 1.4826 * mad) unusual += clean[i].epochSeconds
    }
    return SeriesQuality(clean, samples.size - distinct.size, groups.size - clean.size, cadence,
        cadence?.let { usual -> diffs.count { it > usual * 3 } } ?: 0, unusual)
}
