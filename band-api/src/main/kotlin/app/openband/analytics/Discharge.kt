package app.openband.analytics

import app.openband.api.*

data class ConfigurationStamp(val epochSeconds: Long, val settings: String)
data class DischargeLeg(val start: Measurement, val end: Measurement) {
    val rate get() = 86400.0 * (start.value - end.value) / (end.epochSeconds - start.epochSeconds)
}

fun dischargeLegs(samples: List<Measurement>): List<DischargeLeg> {
    val points = samples.filter { it.value in 0..100 }.distinctBy { it.epochSeconds }.sortedBy { it.epochSeconds }
    val result = mutableListOf<DischargeLeg>()
    if (points.size < 2) return result
    var first = points.first()
    fun finish(end: Measurement) {
        if (end.epochSeconds - first.epochSeconds >= 6 * 3600 && end.value < first.value) result += DischargeLeg(first, end)
    }
    for ((a, b) in points.zipWithNext()) {
        if (b.value > a.value || b.epochSeconds - a.epochSeconds > 86400) { finish(a); first = b }
    }
    finish(points.last())
    return result
}
