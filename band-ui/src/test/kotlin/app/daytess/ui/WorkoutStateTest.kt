package app.daytess.ui

import app.daytess.api.Workout
import org.junit.Assert.*
import org.junit.Test

class WorkoutStateTest : DaytessTest() {
    private val workout = Workout(1000, 2000, "Бег", 0.0, 0, 130, "band-a", 42, "+09:00")

    @Test fun recreationPreservesWorkoutIdentityAndRecordedZone() {
        assertEquals(workout, restoreWorkout(saveWorkout(workout, "band-a"), "band-a"))
    }

    @Test fun changingDevicesDoesNotRestoreAnotherBandsWorkout() {
        assertNull(restoreWorkout(saveWorkout(workout, "band-a"), "band-b"))
        assertNull(restoreWorkout(saveWorkout(workout, "band-b"), "band-b"))
    }

    @Test fun sourceLessWorkoutsAreStillScopedToTheirOwner() {
        val demo = workout.copy(source = null, summaryId = null, zoneId = null)
        val saved = saveWorkout(demo, "demo")
        assertEquals(demo, restoreWorkout(saved, "demo"))
        assertNull(restoreWorkout(saved, "band-a"))
    }
}
