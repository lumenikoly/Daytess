package app.openband.analytics

data class Walk(val first: Long, val last: Long, val samples: Int)

fun walkingEpisodes(timestamps: List<Long>): List<Walk> {
    val result = mutableListOf<Walk>()
    var first = 0L
    var last = 0L
    var count = 0
    fun finish() {
        if (count >= 3 && last - first >= 120) result += Walk(first, last, count)
    }
    for (time in timestamps.distinct().sorted()) {
        if (count == 0 || time - last > 120) {
            finish()
            first = time
            count = 0
        }
        last = time
        count++
    }
    finish()
    return result
}
