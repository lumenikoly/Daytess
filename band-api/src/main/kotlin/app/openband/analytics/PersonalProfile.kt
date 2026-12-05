package app.openband.analytics

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

object ProfileParameters {
    val windows = listOf(7, 14, 30, 90)
    const val minimumDays = 5
    const val smoothingDays = 7.0
}

data class PersonalProfile(
    val days: Int,
    val median: Double,
    val low: Double,
    val high: Double,
    val mad: Double,
    val smoothed: Double,
    val changePerDay: Double,
    val maximum: Double,
    val weekdayMedian: Double?,
    val weekendMedian: Double?,
    val relativeVariation: Double?,
) {
    fun robustZ(value: Double): Double? = if (mad > 0) 0.67448975 * (value - median) / mad else null
}

internal fun List<Double>.quantile(fraction: Double): Double {
    val position = lastIndex * fraction
    val lower = floor(position).toInt()
    return this[lower] + (this[ceil(position).toInt()] - this[lower]) * (position - lower)
}

/** The reference window excludes the selected day, including during historical review. */
fun personalProfile(history: Map<LocalDate, Double>, date: LocalDate, window: Int): PersonalProfile? {
    require(window in ProfileParameters.windows)
    val observations = history.filter { (day, value) ->
        day < date && day >= date.minusDays(window.toLong()) && value.isFinite()
    }.toSortedMap().entries.toList()
    if (observations.size < ProfileParameters.minimumDays) return null
    val values = observations.map { it.value }.sorted()
    val median = values.quantile(0.5)
    val slopes = mutableListOf<Double>()
    var smoothed = observations.first().value
    for (i in 1 until observations.size) {
        val (day, value) = observations[i]
        val gap = ChronoUnit.DAYS.between(observations[i - 1].key, day)
        val weight = 1 - Math.pow(1 - 2 / (ProfileParameters.smoothingDays + 1), gap.toDouble())
        smoothed += weight * (value - smoothed)
        for (j in 0 until i) {
            val (previous, previousValue) = observations[j]
            slopes += (value - previousValue) / ChronoUnit.DAYS.between(previous, day)
        }
    }
    fun groupMedian(weekend: Boolean): Double? = observations.filter { (day, _) ->
        (day.dayOfWeek.value >= 6) == weekend
    }.map { it.value }.sorted().takeIf { it.size >= 3 }?.quantile(0.5)
    val mean = values.average()
    val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
    return PersonalProfile(values.size, median, values.quantile(0.1), values.quantile(0.9),
        values.map { abs(it - median) }.sorted().quantile(0.5), smoothed, slopes.sorted().quantile(0.5), values.last(), groupMedian(false), groupMedian(true),
        if (mean > 0) kotlin.math.sqrt(variance) / mean else null)
}
