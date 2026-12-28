package app.daytess.ui

import app.daytess.api.BandDay
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.RuntimeEnvironment

class ManualWalkTest : DaytessTest() {
    private val context get() = RuntimeEnvironment.getApplication()
    private val today get() = LocalDate.now()
    private val baseline = TravelBaseline(null, null, null, null, 0)

    @Test fun convertsEitherUnitUsingTheSavedStepLength() {
        val walk = ManualWalk.parse(" 1,234 ", true, 75)!!
        assertEquals(walk, ManualWalk.parse("1.234", true, 75))
        assertEquals(1.234, walk.km, 0.000001)
        assertEquals(1645L, walk.steps)
        assertEquals(3.6, ManualWalk.parse("5000", false, 72)!!.km, 0.000001)
        assertEquals(1L, ManualWalk.parse("0,001", true, 75)!!.steps)
    }

    @Test fun rejectsInvalidOrAmbiguousValues() {
        listOf("", " ", "0", "-1", "+2", "1e2", "NaN", "1,2.3", "999999999999999999999").forEach {
            assertNull(it, ManualWalk.parse(it, true, 75))
            assertNull(it, ManualWalk.parse(it, false, 75))
        }
        assertNull(ManualWalk.parse("1.5", false, 75))
        assertNull(ManualWalk.parse("1.0001", true, 75))
        assertNull(ManualWalk.parse("300.001", true, 75))
        assertNull(ManualWalk.parse("300001", false, 75))
        assertNull(ManualWalk.parse("3", true, 0))
    }

    @Test fun updatingAnExistingTripPreservesTheLegacyArchive() {
        // The release with versionCode 258 saved only band measurements, with no manual field.
        val prefs = context.getSharedPreferences("daytess_travel", 0)
        val yesterday = today.minusDays(1)
        val start = yesterday.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val archive = """
            [{"id":"old","source":"watch","name":"Trip","started":$start,"zone":"UTC","planned":3,
              "baseline":{"steps":7000,"count":10},"sleepGoal":480,
              "days":[{"date":"$yesterday","steps":3200,"km":2.4,"sleep":420,"pulse":61.0},
                      {"date":"$today","steps":500,"km":0.4}]}]
        """.trimIndent()
        assertTrue(prefs.edit().putString("journeys", archive).commit())
        val store = TravelStore(context)
        val before = store.journeys.single()
        assertEquals(3700L, analyzeTravel(before).steps)
        val walk = ManualWalk(1500, true, 75)
        store.setManualWalk("old", today, walk)
        val updated = TravelStore(context).journeys.single()
        assertEquals(before.copy(days = listOf(before.days.first(), before.days.last().copy(manual = walk))), updated)
        assertEquals(5700L, analyzeTravel(updated).steps)
        assertEquals(4.3, analyzeTravel(updated).km!!, 0.000001)
    }

    @Test fun manualOnlyDaySurvivesRestartAndFinishing() {
        val store = TravelStore(context)
        val trip = store.start("a", "Trip", 0, baseline, null)
        val walk = ManualWalk.parse("3,75", true, 75)!!
        store.setManualWalk(trip.id, today, walk)
        store.finish(trip.id)
        val restored = TravelStore(context).journeys.single()
        assertEquals(walk, restored.days.single().manual)
        val recap = analyzeTravel(restored)
        assertEquals(5000L, recap.steps)
        assertEquals(3.75, recap.km!!, 0.000001)
        assertEquals(today, recap.active?.date)
        assertNull(recap.coverage)
        assertThrows(IllegalArgumentException::class.java) { store.setManualWalk(trip.id, today, null) }
        store.resume(trip.id)
        store.setManualWalk(trip.id, today, null)
        assertTrue(TravelStore(context).journeys.single().days.isEmpty())
    }

    @Test fun editsReplaceOnlyTheManualPartAcrossBandRefreshes() {
        val original = TravelStore(context)
        val trip = original.start("a", "Trip", 0, baseline, null)
        val band = TravelDay(today, 1000L, 0.8, 430L, 60.0)
        original.record(trip.id, listOf(band))
        val store = TravelStore(context)
        val walk = ManualWalk.parse("2", true, 80)!!
        store.setManualWalk(trip.id, today, walk)
        store.setManualWalk(trip.id, today, walk)
        val partial = TravelDay(today, 1500L, null, null, null)
        repeat(2) { store.record(trip.id, listOf(partial)) }
        val refreshed = TravelStore(context)
        val day = refreshed.journeys.single().days.single()
        assertEquals(4000L, day.steps)
        assertEquals(2.8, day.km!!, 0.000001)
        assertEquals(430L, day.sleep)
        assertEquals(60.0, day.pulse!!, 0.000001)
        refreshed.setManualWalk(trip.id, today, ManualWalk.parse("500", false, 80))
        assertEquals(2000L, analyzeTravel(refreshed.journeys.single()).steps)
        val raw = BandDay(today, 1500L, emptyList(), emptyList(), emptyList())
        assertEquals(raw.copy(travelId = trip.id), refreshed.annotate("a", listOf(raw)).single())
        assertNull(refreshed.annotate("b", listOf(raw)).single().travelId)
        refreshed.setManualWalk(trip.id, today, null)
        assertEquals(band.copy(bandSteps = 1500L), TravelStore(context).journeys.single().days.single())
    }

    @Test fun onlyTripDatesCanBeLogged() {
        val store = TravelStore(context)
        val trip = store.start("a", "Trip", 0, baseline, null)
        val walk = ManualWalk.parse("10", false, 75)
        assertThrows(IllegalArgumentException::class.java) { store.setManualWalk(trip.id, today.minusDays(1), walk) }
        assertThrows(IllegalArgumentException::class.java) { store.setManualWalk(trip.id, today.plusDays(1), walk) }
        assertTrue(store.journeys.single().days.isEmpty())
    }
}
