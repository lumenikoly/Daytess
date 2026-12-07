package app.daytess.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.daytess.api.*
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w390dp-h844dp-mdpi")
class WorkoutPulseUiTest : DaytessTest() {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val date = LocalDate.of(2026, 12, 1)
    private val start = date.atTime(8, 0).toEpochSecond(ZoneOffset.UTC)
    private val workout = Workout(start * 1000, (start + 120) * 1000, "Бег", null, null, null,
        source = "band", summaryId = 42, zoneId = "UTC")
    private val day = BandDay(date, null, emptyList(), emptyList(), listOf(Pulse(start + 180, 100)),
        workouts = listOf(workout), zoneId = "UTC")
    private val track = (0L..120L).map { Pulse(start + it, if (it == 60L) 170 else 150) }

    @Test fun detailedTrackFeedsTheGraphZonesAndRecoveryWithoutDailyWorkoutSamples() {
        RuntimeEnvironment.getApplication().getSharedPreferences("daytess_training", 0)
            .edit().putString("zones", "100,120,140,160").commit()
        var requested: Workout? = null
        compose.setContent {
            BandTheme {
                WorkoutDetails(workout, listOf(day), { listOf(day) }, { requested = it; track }) {}
            }
        }
        compose.onNodeWithContentDescription(l(R.string.daytess_readings_1_range_2_3, 121, 150, 170))
            .assertExists()
        assertEquals(workout, requested)
        compose.onNodeWithContentDescription(l(R.string.daytess_heart_rate_at_the_finish_1_one_minute_later_2_bpm, 150, 100))
            .assertExists()
        compose.onNodeWithText(l(R.string.daytess_heart_rate_zones)).performScrollTo().performClick()
        compose.onNodeWithText(l(R.string.daytess_heart_rate_recorded_for_1_of_the_workout, 100)).assertExists()
    }

    @Test fun failedTrackLoadCanBeRetried() {
        var attempts = 0
        compose.setContent {
            BandTheme {
                WorkoutDetails(workout, listOf(day), { listOf(day) }, {
                    attempts++
                    if (attempts == 1) error("Temporary read failure")
                    track
                }) {}
            }
        }
        compose.onNodeWithText(l(R.string.daytess_retry_loading_heart_rate)).performScrollTo().performClick()
        compose.onNodeWithContentDescription(l(R.string.daytess_readings_1_range_2_3, 121, 150, 170))
            .assertExists()
        compose.onNodeWithText(l(R.string.daytess_retry_loading_heart_rate)).assertDoesNotExist()
        assertEquals(2, attempts)
    }

    @Test fun historicalWorkoutLoadsItsRecordedDateWhenItIsAbsentFromCurrentDays() {
        val tokyo = ZoneOffset.ofHours(9)
        val tokyoStart = date.atTime(0, 5).toEpochSecond(tokyo)
        val historical = workout.copy(startMillis = tokyoStart * 1000, endMillis = (tokyoStart + 120) * 1000,
            zoneId = tokyo.id)
        var requestedDate: LocalDate? = null
        compose.setContent {
            BandTheme {
                WorkoutDetails(historical, emptyList(), { requestedDate = it; emptyList() }) {}
            }
        }
        compose.waitForIdle()
        assertEquals(date, requestedDate)
        compose.onNodeWithText("${date.format(dateText)} · 00:05 — 00:07").assertExists()
    }

    @Test fun finishReadingIsVisibleAndKeepsZoneEntryAvailable() {
        compose.setContent {
            BandTheme {
                WorkoutDetails(workout, listOf(day), { listOf(day) }, {
                    listOf(Pulse(start, 150), Pulse(start + 120, 170))
                }) {}
            }
        }
        compose.onNodeWithContentDescription(l(R.string.daytess_readings_1_range_2_3, 2, 150, 170)).assertExists()
        compose.onNodeWithText(l(R.string.daytess_heart_rate_zones)).assertExists()
    }
}
