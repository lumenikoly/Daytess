package app.daytess.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.daytess.api.*
import java.io.File
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w390dp-h844dp-mdpi")
class BandNavigationTest : DaytessTest() {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun changingLanguageUsesTheSelectedResourcesWithoutRestarting() {
        val previous = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.ENGLISH)
            org.junit.Assert.assertEquals("Alarms", l(R.string.daytess_alarms))
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ru"))
            org.junit.Assert.assertEquals("Будильники", l(R.string.daytess_alarms))
        } finally {
            java.util.Locale.setDefault(previous)
        }
    }

    @Test fun offlineTripCanLogAndRemoveAWalkWithoutBandHistory() {
        TravelStore(compose.activity).start("watch", "Trip", 0, TravelBaseline(null, null, null, null, 0), null)
        val state = BandScreenState(BandStatus(Connection.OFFLINE, source = "watch", stepLengthCm = 80),
            goals = DailyGoals(8000, 350, 12), loading = false)
        compose.setContent { BandApp(state, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }) }
        compose.onNodeWithContentDescription("Вся поездка").performScrollTo().performClick()
        compose.onNodeWithText("Добавить прогулку вручную").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performTextInput("4")
        compose.onNodeWithText("Сохранить").performScrollTo().performClick()
        compose.onNodeWithText("Вручную · " + walkingSummary(5000, 4.0) + " · Изменить").performScrollTo().performClick()
        compose.onNodeWithText("Удалить ручную запись").performScrollTo().performClick()
        compose.onNodeWithText("Удалить").performClick()
        compose.onNodeWithText("Добавить прогулку вручную").assertExists()
        org.junit.Assert.assertTrue(TravelStore(compose.activity).journeys.single().days.isEmpty())
    }

    @Test fun logAndCorrectWalkOnAnEarlierTripDay() {
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val zone = java.time.ZoneId.systemDefault()
        val start = yesterday.atStartOfDay(zone).toInstant().toEpochMilli()
        val trip = Journey("test", "watch", "Trip", start, zone.id, 0, null,
            TravelBaseline(null, null, null, null, 0), null, listOf(TravelDay(yesterday, 1000L, 0.75, null, null)))
        var saved: Pair<LocalDate, ManualWalk?>? = null
        compose.setContent {
            BandTheme {
                ManualWalkSheet(trip, today, 75, dismiss = {}, save = { date, walk -> saved = date to walk })
            }
        }
        compose.onNodeWithContentDescription("Следующий день").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Предыдущий день").performClick()
        compose.onNodeWithText("Сохранить").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("1,5")
        compose.onNodeWithText("Итого за день в поездке — " + walkingSummary(3000, 2.25)).assertExists()
        compose.onNodeWithText("Сохранить").performScrollTo().performClick()
        org.junit.Assert.assertEquals(yesterday to ManualWalk(1500, true, 75), saved)
        compose.onNodeWithText("Шаги").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("2500")
        compose.onNodeWithText("Сохранить").performScrollTo().performClick()
        org.junit.Assert.assertEquals(yesterday to ManualWalk(2500, false, 75), saved)
    }

    @Test fun personalRangeUsesSelectedHistoricalWindow() {
        val date = LocalDate.of(2026, 11, 1)
        val state = BandScreenState(through = date, goals = DailyGoals(8000, 350, 12), loading = false)
        val queried = mutableListOf<LocalDate>()
        compose.setContent {
            ProfilePanel(state, Metric.STEPS) { end ->
                queried += end
                (0L..6L).map { offset -> BandDay(end.minusDays(offset), 1200, emptyList(), emptyList(), emptyList()) }
            }
        }
        compose.onNodeWithText("Посмотреть личный диапазон").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Дней с данными: 7 из 7", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("30 д.").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Дней с данными: 30 из 30", substring = true).fetchSemanticsNodes().isNotEmpty() }
        org.junit.Assert.assertTrue(queried.all { it < date })
    }

    @Test fun dashboardOpensGoalsHealthHistoryAndRecordedWorkout() {
        val today = LocalDate.now()
        val midnight = today.atStartOfDay(java.time.ZoneId.systemDefault()).toEpochSecond()
        val morning = midnight + 8 * 3600
        val day = BandDay(today, 6432, (7..17).map { StepInterval(midnight + it * 3600, listOf(120, 330, 840, 240, 560, 940, 1360, 630, 400, 780, 232)[it - 7]) },
            listOf(Night((midnight - 1800) * 1000, (midnight + 24000) * 1000, 430, 250, 90, 90)),
            (0..20).map { Pulse(morning + it * 300, listOf(64, 68, 72, 66, 70, 75, 69)[it % 7]) }, kcal = 215, standing = 7, distanceKm = 4.71,
            oxygen = listOf(Measurement(morning, 98)), stress = listOf(Measurement(morning, 26)),
            workouts = listOf(Workout(morning * 1000, (morning + 2100) * 1000, "Бег", 5100.0, 330, 141)))
        val state = BandScreenState(BandStatus(Connection.OFFLINE, 72), days = listOf(day),
            goals = DailyGoals(8000, 350, 12), loading = false)
        compose.setContent { BandApp(state, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }) }
        snapshot("today")
        compose.onNodeWithContentDescription("Изменить цели").performScrollTo().performClick()
        compose.onNodeWithText("Сохранить").assertIsEnabled()
        compose.onNodeWithContentDescription("Закрыть").performClick()
        revealMetric(l(R.string.daytess_blood_oxygen))
        snapshot("health")
        compose.onNodeWithText(l(R.string.daytess_blood_oxygen)).performClick()
        compose.onAllNodesWithText("98 %").onLast().assertExists()
        compose.onNodeWithContentDescription("Измерений: 1; диапазон: 98–98").performTouchInput { click(center) }
        compose.onNodeWithText("08:00 · 98").assertExists()
        compose.onNodeWithText("Открыть статистику").performScrollTo().performClick()
        snapshot("history")
        compose.onNodeWithContentDescription("Тренировки").performClick()
        compose.onNodeWithText("Бег").performClick()
        compose.onNodeWithText("141 уд/мин").assertExists()
        compose.onNodeWithContentDescription("Назад").performClick()
        snapshot("workouts")
    }

    @Test fun weeklyBarOpensItsDateAndMetric() {
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val day = BandDay(yesterday, 1234, emptyList(), emptyList(), emptyList())
        val week = listOf(6100L, 3700L, null, 7200L, 0L, 1234L, 4800L).mapIndexed { index, steps ->
            day.copy(date = today.minusDays(6L - index), steps = steps)
        }
        var state by mutableStateOf(BandScreenState(BandStatus(Connection.OFFLINE), week,
            goals = DailyGoals(8000, 350, 12), loading = false))
        compose.setContent {
            BandApp(state, { state = state.copy(through = it) }, {}, {}, {}, {}, {}, {}, { _, _ -> })
        }
        compose.onNodeWithContentDescription("Статистика").performClick()
        compose.onNodeWithText("Неделя").performClick()
        snapshot("week")
        compose.onNodeWithContentDescription("${yesterday.format(dateText)} · ${formatMetric(1234, Metric.STEPS)}")
            .performScrollTo().performClick()
        compose.onNodeWithText("Открыть день").performScrollTo().performClick()
        compose.onNodeWithText("1 234").assertExists()
        org.junit.Assert.assertEquals(yesterday, state.through)
    }

    @Test fun historyKeepsItsDateWhileHomeAlwaysShowsToday() {
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val day = BandDay(yesterday, 1234, emptyList(), emptyList(), emptyList())
        var state by mutableStateOf(BandScreenState(BandStatus(Connection.READY, 80), listOf(day),
            goals = DailyGoals(8000, 350, 12), loading = false))
        compose.setContent {
            BandApp(state, { date -> state = state.copy(through = date) }, {}, {}, {}, {}, {}, {}, { _, _ -> })
        }
        compose.onNodeWithContentDescription("Предыдущий день").assertDoesNotExist()
        compose.onNodeWithContentDescription("Следующий день").assertDoesNotExist()
        compose.onNodeWithContentDescription("Статистика").performClick()
        compose.onNodeWithContentDescription("Следующий день").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Предыдущий день").performClick()
        compose.onNodeWithText("1 234").assertExists()
        compose.onNodeWithContentDescription("Сегодня").performClick()
        compose.onNodeWithContentDescription("Предыдущий день").assertDoesNotExist()
        compose.onNodeWithContentDescription("Следующий день").assertDoesNotExist()
        compose.onNodeWithText("1 234").assertDoesNotExist()
        compose.onNodeWithText(l(R.string.daytess_no_records_yet)).assertExists()
        org.junit.Assert.assertEquals(today, state.through)
        compose.onNodeWithContentDescription("Статистика").performClick()
        compose.onNodeWithText("1 234").assertExists()
        org.junit.Assert.assertEquals(yesterday, state.through)
        compose.onNodeWithText("Сегодня").performClick()
        compose.onNodeWithContentDescription("Следующий день").assertIsNotEnabled()
        compose.onNodeWithText("Нет данных за этот день").assertExists()
    }

    @Test fun onboardingExplainsFirstSyncAndDoesNotInventMeasurements() {
        val state = BandScreenState(goals = DailyGoals(8000, 350, 12), loading = false)
        var paired = false
        compose.setContent { BandApp(state, {}, {}, {}, {}, { paired = true }, {}, {}, { _, _ -> }) }
        compose.onNodeWithText("Дневник самочувствия").assertDoesNotExist()
        compose.onNodeWithText("Личный эксперимент").assertDoesNotExist()
        snapshot("onboarding")
        compose.onNodeWithText("Добавить браслет").performScrollTo().performClick()
        org.junit.Assert.assertTrue(paired)
        compose.onNodeWithText("Движение").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "ru-w320dp-h740dp-night-mdpi")
    fun largeFontDashboardKeepsEmptyMetricsReachable() {
        val state = BandScreenState(BandStatus(Connection.OFFLINE, 72),
            days = listOf(BandDay(LocalDate.now(), 0, emptyList(), emptyList(), emptyList())),
            goals = DailyGoals(8000, 350, 12), loading = false)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.4f)) {
                BandApp(state, {}, {}, {}, {}, {}, {}, {}, { _, _ -> })
            }
        }
        revealMetric(l(R.string.daytess_blood_oxygen))
        snapshot("health-dark-large-font")
        compose.onNodeWithText(l(R.string.daytess_blood_oxygen)).performClick()
        compose.onNodeWithText("Нет данных за этот день").assertExists()
    }

    @Test
    @Config(qualifiers = "ru-w320dp-h740dp-night-mdpi")
    fun narrowDarkScreenShowsSettingsAndKeepsOfflineSwitchDisabled() {
        val state = BandScreenState(
            BandStatus(Connection.OFFLINE, settings = mapOf(BandSetting.MOVE_REMINDERS to true)),
            goals = DailyGoals(8000, 350, 12), loading = false)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.4f)) {
                BandApp(state, {}, {}, {}, {}, {}, {}, {}, { _, _ -> })
            }
        }
        compose.onNodeWithContentDescription("Браслет").performClick()
        compose.onNodeWithText("Напоминать о разминке").performScrollTo().assertIsNotEnabled()
        snapshot("device-dark")
    }

    @Test fun bandMenuSelectsTheDeviceAndShowsItsSupportStatus() {
        val devices = listOf(BandDevice("band8", "Xiaomi Smart Band 8 A123"), BandDevice("band11", "Xiaomi Smart Band 11 B456"))
        var state by mutableStateOf(BandScreenState(
            BandStatus(Connection.OFFLINE, source = "band8", deviceName = "Xiaomi Smart Band 8", devices = devices),
            goals = DailyGoals(8000, 350, 12), loading = false))
        compose.setContent {
            BandApp(state, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, selectDevice = { source ->
                state = state.copy(status = state.status.copy(source = source, deviceName = "Xiaomi Smart Band 11", experimental = true))
            })
        }
        compose.onNodeWithContentDescription("Браслет").performClick()
        compose.onNodeWithText("Xiaomi Smart Band 8").assertExists()
        compose.onNodeWithText("···").performClick()
        compose.onNodeWithText("Xiaomi Smart Band 11 B456").performClick()
        org.junit.Assert.assertEquals("band11", state.status.source)
        compose.onNodeWithText("Xiaomi Smart Band 11").assertExists()
        compose.onNodeWithText("Экспериментальная поддержка").assertExists()
    }

    @Test fun offlineBandKeepsVibrationAndNotificationMenusAccessible() {
        val state = BandScreenState(BandStatus(Connection.OFFLINE, notificationAccess = false),
            goals = DailyGoals(8000, 350, 12), loading = false)
        val opened = mutableListOf<BandConfig>()
        compose.setContent { BandApp(state, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, configureBand = { opened += it }) }
        compose.onNodeWithContentDescription("Браслет").performClick()
        compose.onNodeWithText(l(R.string.daytess_vibration)).performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText(l(R.string.daytess_notifications)).performScrollTo().assertIsEnabled().performClick()
        org.junit.Assert.assertEquals(listOf(BandConfig.VIBRATIONS, BandConfig.NOTIFICATIONS), opened)
    }

    @Test
    @Config(qualifiers = "ru-w740dp-h320dp-land-mdpi")
    fun calendarActionsAreReachableInLandscapeWithLargeText() {
        var result: LocalDate? = null
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.4f)) {
                BandTheme { HomeDatePicker(LocalDate.of(2025, 3, 5), {}) { result = it } }
            }
        }
        compose.onNodeWithText(l(R.string.daytess_today_0120)).performScrollTo().assertIsDisplayed().performClick()
        org.junit.Assert.assertEquals(LocalDate.now(), result)
    }

    @Test fun alarmPreviewRequiresConfirmationAndKeepsDraftOnFailure() {
        val alarm = BandAlarm(0, 7, 30, 31)
        val writes = mutableListOf<Pair<BandAlarm, Boolean>>()
        compose.setContent {
            BandTheme {
                BandAlarmsScreen(BandStatus(Connection.READY, source = DEMO_SOURCE, alarms = listOf(alarm),
                    alarmSlots = 2), true, null, {}) { value, delete ->
                    writes += value to delete
                    delete
                }
            }
        }
        compose.onNodeWithText(l(R.string.daytess_alarm_preview)).assertExists()
        compose.onNodeWithText("07:30").performClick()
        compose.onNodeWithContentDescription(l(R.string.daytess_delete_alarm)).performClick()
        compose.onNodeWithText(l(R.string.daytess_cancel)).performClick()
        org.junit.Assert.assertTrue(writes.isEmpty())
        compose.onNodeWithText(l(R.string.daytess_mon)).performClick()
        compose.onNodeWithText(l(R.string.daytess_save)).performClick()
        compose.onNodeWithText(l(R.string.daytess_could_not_save_alarm)).assertExists()
        compose.onNodeWithText(l(R.string.daytess_mon)).assertIsOff()
        org.junit.Assert.assertEquals(alarm.copy(days = 30) to false, writes.single())
        compose.onNodeWithContentDescription(l(R.string.daytess_delete_alarm)).performClick()
        compose.onNodeWithText(l(R.string.daytess_delete)).performClick()
        org.junit.Assert.assertEquals(alarm to true, writes.last())
        compose.onNodeWithText(l(R.string.daytess_save)).assertDoesNotExist()
    }

    private fun revealMetric(title: String) {
        compose.onNodeWithText(title).performScrollTo()
        compose.onNodeWithText(title).assertIsDisplayed()
    }

    private fun snapshot(name: String) {
        val file = File("build/reports/openband-ui/$name.png")
        requireNotNull(file.parentFile).mkdirs()
        compose.runOnIdle {
            val view = compose.activity.findViewById<View>(android.R.id.content)
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
