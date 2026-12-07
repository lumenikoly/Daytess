package app.daytess.android

import app.daytess.api.Pulse
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyPulseTest {
    @Test
    fun keepsManualOnlyReadingsAndPrefersManualOnTheSameSecond() {
        val activity = listOf(Pulse(240, 66), Pulse(120, 71))
        val manual = listOf(Pulse(120, 89), Pulse(121, 86), Pulse(121, 86))

        assertEquals(
            listOf(Pulse(120, 89), Pulse(121, 86), Pulse(240, 66)),
            mergeDailyPulse(activity, manual),
        )
    }
}
