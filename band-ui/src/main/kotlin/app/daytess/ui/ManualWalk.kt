package app.daytess.ui

import kotlin.math.roundToLong

/** One day's untracked walking. Keep the original unit and stride so later profile edits don't change the trip. */
internal data class ManualWalk(val amount: Long, val byDistance: Boolean, val stepLengthCm: Int) {
    init {
        require(amount in 1L..300_000L && stepLengthCm > 0)
    }

    // Distance is stored in whole metres, steps in whole steps.
    val steps = if (byDistance) (amount * 100.0 / stepLengthCm).roundToLong().coerceAtLeast(1) else amount
    val km = if (byDistance) amount / 1000.0 else amount * stepLengthCm.toDouble() / 100_000.0

    companion object {
        private val distance = Regex("""[0-9]{0,3}([.,][0-9]{1,3})?""")
        private val steps = Regex("""[0-9]{1,6}""")

        fun parse(text: String, byDistance: Boolean, stepLengthCm: Int): ManualWalk? {
            val input = text.trim()
            val amount = if (byDistance) {
                if (!distance.matches(input)) return null
                input.replace(',', '.').toBigDecimalOrNull()?.movePointRight(3)?.toLong() ?: return null
            } else {
                if (!steps.matches(input)) return null
                input.toLong()
            }
            if (amount !in 1L..300_000L || stepLengthCm <= 0) return null
            return ManualWalk(amount, byDistance, stepLengthCm)
        }
    }
}
