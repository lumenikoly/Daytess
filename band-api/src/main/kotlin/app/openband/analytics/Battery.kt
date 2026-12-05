package app.openband.analytics

import app.openband.api.Measurement

data class BatteryHistory(val charges: List<Measurement>, val rate: Double?,
                          val remainingHours: Pair<Double, Double>?, val last: Measurement)

fun batteryHistory(measurements: List<Measurement>): BatteryHistory? {
    val points = measurements.filter { it.value in 0..100 }.distinctBy { it.epochSeconds }.sortedBy { it.epochSeconds }
    val last = points.lastOrNull() ?: return null
    val charges = mutableListOf<Measurement>()
    var start = 0
    var rising = false
    for (i in 1 until points.size) {
        if (points[i].value > points[i - 1].value) {
            if (!rising) charges += points[i]
            rising = true
            start = i
        } else if (points[i].value < points[i - 1].value) rising = false
    }
    // One point per hour bounds pairwise work and reduces sensitivity to burst sampling.
    val discharge = points.drop(start).groupBy { it.epochSeconds / 3600 }.values.map { it.last() }
    val slopes = mutableListOf<Double>()
    for (i in discharge.indices) for (j in 0 until i) {
        val elapsed = discharge[i].epochSeconds - discharge[j].epochSeconds
        if (elapsed >= 6 * 3600) slopes += (discharge[j].value - discharge[i].value) * 86400.0 / elapsed
    }
    slopes.sort()
    val rate = slopes.takeIf { discharge.size >= 4 && it.size >= 3 }?.quantile(0.5)
    val interval = if (rate != null && slopes.quantile(0.1) > 0) {
        last.value * 24 / slopes.quantile(0.9) to last.value * 24 / slopes.quantile(0.1)
    } else null
    return BatteryHistory(charges, rate, interval, last)
}
