package app.daytess.ui

import android.os.Bundle

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import app.daytess.api.*
import java.text.NumberFormat
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

internal enum class Page(private val titleRes: Int, val icon: Int) {
    TODAY(R.string.daytess_today_0120, R.drawable.band_dashboard), HISTORY(R.string.daytess_statistics, R.drawable.band_bar_chart),
    SPORT(R.string.daytess_workouts, R.drawable.band_activity_running), BAND(R.string.daytess_band, R.drawable.band_watch);
    val title: String get() = l(titleRes)
}
internal enum class Metric(private val titleRes: Int) {
    STEPS(R.string.daytess_steps_0290), ENERGY(R.string.daytess_calories_0334), STANDING(R.string.daytess_move_hours_0335),
    SLEEP(R.string.daytess_sleep), PULSE(R.string.daytess_heart_rate), OXYGEN(R.string.daytess_oxygen_symbol), STRESS(R.string.daytess_stress);
    val title: String get() = l(titleRes)
}
internal val appLocale: Locale get() = DaytessStrings.locale
internal val dateText: DateTimeFormatter get() = if (appLocale.language == "ru") java.time.format.DateTimeFormatterBuilder()
    .appendPattern("d ")
    .appendText(java.time.temporal.ChronoField.MONTH_OF_YEAR,
        listOf("января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа", "сентября", "октября", "ноября", "декабря")
            .mapIndexed { i, month -> i + 1L to month }.toMap())
    .toFormatter(appLocale) else DateTimeFormatter.ofPattern("d MMMM", appLocale)
private val clockText = DateTimeFormatter.ofPattern("HH:mm")
internal fun time(seconds: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val local = Instant.ofEpochSecond(seconds).atZone(zone)
    val clock = local.format(clockText)
    return if (zone.rules.getValidOffsets(local.toLocalDateTime()).size > 1) "$clock (${local.offset})" else clock
}
internal fun number(value: Long) = NumberFormat.getIntegerInstance(appLocale).format(value)
internal fun duration(minutes: Long) = when {
    minutes < 60 -> l(R.string.daytess_text_1_min, minutes)
    minutes % 60 == 0L -> l(R.string.daytess_text_1_h, minutes / 60)
    else -> l(R.string.daytess_text_1_h_2_min, minutes / 60, minutes % 60)
}

@Preview(name = "Сегодня", locale = "ru", showBackground = true)
@Composable
private fun TodayPreview() {
    DaytessStrings.initialize(androidx.compose.ui.platform.LocalContext.current)
    val day = BandDay(LocalDate.now(), 6432, emptyList(), listOf(Night(0, 0, 436)),
        listOf(Pulse(1_796_264_400, 68)))
    BandTheme {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Today(BandScreenState(BandStatus(Connection.READY, battery = 76), listOf(day),
                goals = DailyGoals(8000, 350, 12), loading = false), {}, {}, {}, {}, {})
        }
    }
}
internal fun Connection.label() = when (this) {
    Connection.READY -> l(R.string.daytess_connected)
    Connection.CONNECTING -> l(R.string.daytess_connecting)
    Connection.OFFLINE -> l(R.string.daytess_band_disconnected)
    Connection.UNPAIRED -> l(R.string.daytess_no_band_added)
}

fun ComponentActivity.showOpenBand(
    state: StateFlow<BandScreenState>, read: (LocalDate) -> Unit, connect: () -> Unit,
    sync: () -> Unit, find: (Boolean) -> Unit, pair: () -> Unit, notifications: () -> Unit,
    saveGoals: (DailyGoals) -> Unit, setSetting: (BandSetting, Boolean) -> Unit,
    loadHistory: suspend (LocalDate) -> List<BandDay>,
    saveAlarm: (BandAlarm, Boolean) -> Boolean = { _, _ -> false }, configureBand: (BandConfig) -> Unit = {},
    selectDevice: (String) -> Unit = {}, yearPreview: Int? = null,
    language: String = "default", changeLanguage: (String) -> Unit = {}, setAutoSync: (Boolean) -> Unit = {}, setSyncPeriod: (Int) -> Unit = {},
    loadWorkoutPulse: suspend (Workout) -> List<Pulse> = { emptyList() },
) = setContent {
    val data by state.collectAsState()
    CompositionLocalProvider(LocalLanguageControl provides LanguageControl(language, changeLanguage)) {
        BandApp(data, read, connect, sync, find, pair, notifications, saveGoals, setSetting, loadHistory, saveAlarm, configureBand, selectDevice, yearPreview, setAutoSync, setSyncPeriod, loadWorkoutPulse)
    }
}

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
internal fun BandApp(rawData: BandScreenState, read: (LocalDate) -> Unit, connect: () -> Unit,
                     sync: () -> Unit, find: (Boolean) -> Unit, pair: () -> Unit, notifications: () -> Unit,
                     saveGoals: (DailyGoals) -> Unit, setSetting: (BandSetting, Boolean) -> Unit,
                     rawLoadHistory: suspend (LocalDate) -> List<BandDay> = { emptyList() },
                     saveAlarm: (BandAlarm, Boolean) -> Boolean = { _, _ -> false }, configureBand: (BandConfig) -> Unit = {},
                     selectDevice: (String) -> Unit = {}, yearPreview: Int? = null, setAutoSync: (Boolean) -> Unit = {}, setSyncPeriod: (Int) -> Unit = {},
                     loadWorkoutPulse: suspend (Workout) -> List<Pulse> = { emptyList() }) {
    val appContext = androidx.compose.ui.platform.LocalContext.current
    var shownFeedback by remember { mutableLongStateOf(rawData.settingsFeedbackId) }
    LaunchedEffect(rawData.settingsFeedbackId) {
        if (rawData.settingsFeedbackId > shownFeedback) {
            rawData.settingsFeedback?.let { showSettingsFeedback(appContext, it) }
            shownFeedback = rawData.settingsFeedbackId
        }
    }
    val travel = remember(appContext) { TravelStore(appContext) }
    val source = rawData.status.source
    LaunchedEffect(source) {
        if (source == DEMO_SOURCE) {
            try {
                rawLoadHistory(LocalDate.now()) // Initializes the repository's stable mock date anchor.
                val anchor = appContext.getSharedPreferences("daytess_demo_band", 0).getLong("travel_fixture_end", LocalDate.now().minusDays(1).toEpochDay())
                val end = LocalDate.ofEpochDay(anchor)
                val reference = rawLoadHistory(end.minusDays(5))
                val baseline = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { travelBaseline(reference) }
                travel.ensureDemoTravel(end, baseline)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { /* Optional fixtures never block the real app. */ }
        }
    }
    val travelRevision = travel.journeys.filter { it.source == source }.map { it.id to Triple(it.started, it.ended, it.endDate) }
    val data = rawData.copy(days = travel.annotate(source, rawData.days))
    val loadHistory: suspend (LocalDate) -> List<BandDay> = remember(source, travelRevision, rawLoadHistory) {
        { date -> travel.annotate(source, rawLoadHistory(date)) }
    }
    var page by rememberSaveable { mutableStateOf(Page.TODAY) }
    var metric by rememberSaveable { mutableStateOf(Metric.STEPS) }
    var historyPeriod by rememberSaveable { mutableStateOf(HistoryPeriod.DAY) }
    // A current period follows midnight. Explicit past dates stay selected across tabs.
    var historyDate by rememberSaveable { mutableStateOf<Long?>(null) }
    var trainingDate by rememberSaveable { mutableStateOf<Long?>(null) }
    var workoutRecord by rememberSaveable(source) { mutableStateOf<Bundle?>(null) }
    val pageStates = rememberSaveableStateHolder()
    val historyWindows = remember(source, travelRevision) { HistoryWindowCache() }
    var editingGoals by rememberSaveable { mutableStateOf(false) }
    var recommendationsOpen by rememberSaveable(source) { mutableStateOf(false) }
    var weeklyRecapDate by rememberSaveable(source) { mutableStateOf<Long?>(null) }
    var weeklyRecapVisible by rememberSaveable(source) { mutableStateOf(false) }
    fun openWeeklyRecap(date: LocalDate) { weeklyRecapDate = date.toEpochDay(); weeklyRecapVisible = true }
    var yearReviewYear by rememberSaveable(source) { mutableStateOf<Int?>(null) }
    var yearReviewVisible by rememberSaveable(source) { mutableStateOf(false) }
    fun openYearReview(year: Int) { yearReviewYear = year; yearReviewVisible = true }
    var startingTravel by rememberSaveable(source) { mutableStateOf(false) }
    var travelDetail by rememberSaveable(source) { mutableStateOf<String?>(null) }
    var travelRecapPreview by rememberSaveable(source) { mutableStateOf(false) }
    var travelArchive by rememberSaveable(source) { mutableStateOf(false) }
    var travelRetry by remember { mutableIntStateOf(0) }
    var travelActionError by remember { mutableStateOf<String?>(null) }
    var finishingJourney by remember(source) { mutableStateOf<Journey?>(null) }
    var finishCovered by remember(source) { mutableStateOf(false) }
    var finishOrigin by remember(source) { mutableStateOf(Offset.Unspecified) }
    val trips = travel.journeys.filter { it.source == source }
    val activeJourney = trips.lastOrNull { it.ended == null }
    val now = sceneClock()
    val today = now.atZone(ZoneId.systemDefault()).toLocalDate()
    val yearBanner = app.daytess.analytics.yearReviewBannerYear(now.atZone(ZoneId.systemDefault()))
        ?: yearPreview?.takeIf { source == DEMO_SOURCE && it in 1970 until today.year }
    val yearCache = remember(source, data.status.lastTransferMillis, data.goals.steps,
        trips.map { listOf(it.id, it.name, it.startDate.toString(), it.endDate.toString()) }) { YearReviewCache() }
    val recapEnd = app.daytess.analytics.latestRecapEnd(now.atZone(ZoneId.systemDefault()))
    val weeklyBanner = app.daytess.analytics.weeklyBannerEnd(now.atZone(ZoneId.systemDefault()))
    fun analyticsTrip(date: LocalDate): String? = activeJourney?.takeIf { date in it.startDate..it.endDate }?.id
        ?: trips.lastOrNull { date < today && date in it.startDate..it.endDate }?.id
    val selectedDate = when (page) {
        Page.TODAY -> today
        Page.HISTORY -> historyDate?.let { minOf(today, LocalDate.ofEpochDay(it)) } ?: today
        Page.SPORT -> trainingDate?.let { minOf(today, LocalDate.ofEpochDay(it)) } ?: today
        Page.BAND -> null
    }
    LaunchedEffect(page, selectedDate, data.through) {
        if (selectedDate != null && selectedDate != data.through) read(selectedDate)
    }
    // Keep an old window from appearing under the new date while its records load.
    val pageData = if (selectedDate == null || selectedDate == data.through) data else data.copy(
        through = selectedDate, days = data.days.filter { it.date <= selectedDate }, loading = true, error = null)
    fun selectHistoryDate(date: LocalDate) {
        historyDate = date.takeIf { it < today }?.toEpochDay()
        if (date == data.through) read(date)
    }
    fun selectTrainingDate(date: LocalDate) {
        trainingDate = date.takeIf { it < today }?.toEpochDay()
        if (date == data.through) read(date)
    }
    fun navigate(next: Page) {
        page = next
    }
    fun openMetricHistory(selected: Metric, period: HistoryPeriod, date: LocalDate = today) {
        pageStates.removeState(Page.HISTORY)
        metric = selected
        historyPeriod = period
        historyDate = date.takeIf { it < today }?.toEpochDay()
        navigate(Page.HISTORY)
    }
    fun openWorkout(workout: Workout) {
        workoutRecord = saveWorkout(workout, source)
    }

    BandTheme {
        val (travelLoading, travelError) = travelRecorder(travel, data, loadHistory, travelDetail, travelRetry)
        val workout = workoutRecord?.let { restoreWorkout(it, source) }
        if (workout != null) {
            WorkoutDetails(workout, data.days, loadHistory, loadWorkoutPulse, data.status.lastTransferMillis) { workoutRecord = null }
            return@BandTheme
        }
        BackHandler(page != Page.TODAY) { navigate(Page.TODAY) }
        // Keep focused rows and chart labels above both navigation bars, even mid-scroll.
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            var lastJourney by rememberSaveable(source) { mutableStateOf(activeJourney?.id) }
            var scrollToTop by remember { mutableStateOf(false) }
            pageStates.SaveableStateProvider(page) {
                val pageScroll = rememberScrollState()
                LaunchedEffect(scrollToTop) {
                    if (scrollToTop) {
                        try { pageScroll.animateScrollTo(0) } finally { scrollToTop = false }
                    }
                }
                LaunchedEffect(activeJourney?.id, page) {
                    if (page == Page.TODAY && lastJourney != activeJourney?.id) {
                        pageScroll.scrollTo(0)
                        lastJourney = activeJourney?.id
                    }
                }
                Column(Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(bottom = navigationHeight)
                    .verticalScroll(pageScroll)
                    .padding(if (page == Page.TODAY) 0.dp else DaytessSpace.page),
                    verticalArrangement = Arrangement.spacedBy(DaytessSpace.gap)) {
                    when (page) {
                        Page.TODAY -> {
                            val context = key(historyWindows) { analysisContext(pageData,
                                if (travelRevision.isEmpty()) 15 else 91, loadHistory, historyWindows) }
                            Today(pageData.copy(days = context.days), onMetric = { openMetricHistory(it, HistoryPeriod.DAY) },
                                pair = pair, editGoals = { editingGoals = true }, openDevice = { navigate(Page.BAND) }, read = read,
                                connect = connect, sync = sync,
                                openHistory = { selected, weekly, date -> openMetricHistory(selected, if (weekly) HistoryPeriod.WEEK else HistoryPeriod.DAY, date) },
                                now = now, journey = activeJourney,
                                travelTile = { activeJourney?.let { trip -> TravelMainSummary(trip) { travelRecapPreview = false; travelDetail = trip.id } } },
                                travelBlocks = { activeJourney?.let { trip -> TravelMainInsights(trip, now) { travelRecapPreview = false; travelDetail = trip.id } } },
                                weeklyTile = { AnimatedVisibility(weeklyBanner != null,
                                    enter = expandVertically(tween(420)) + fadeIn(tween(300)),
                                    exit = shrinkVertically(tween(300)) + fadeOut(tween(200))) {
                                    WeeklyBanner(recapEnd, Modifier.padding(horizontal = DaytessSpace.page)) { openWeeklyRecap(recapEnd) }
                                } }, yearlyTile = { AnimatedVisibility(yearBanner != null,
                                    enter = expandVertically(tween(600)) + fadeIn(tween(450)),
                                    exit = shrinkVertically(tween(300)) + fadeOut(tween(200))) {
                                    YearBanner(yearBanner ?: (today.year - 1), Modifier.padding(horizontal = DaytessSpace.page)) { openYearReview(yearBanner ?: (today.year - 1)) }
                                } })
                        }
                        Page.HISTORY -> key(historyWindows) { HistoryScreen(pageData, metric, historyPeriod, { metric = it }, { historyPeriod = it }, ::selectHistoryDate, loadHistory, historyWindows,
                            recommendations = { recommendationsOpen = true }, weekly = { openWeeklyRecap(recapEnd) }, tripId = analyticsTrip(pageData.through)) }
                        Page.SPORT -> {
                            key(historyWindows) { TrainingScreen(pageData, ::selectTrainingDate, loadHistory, ::openWorkout, historyWindows, tripId = analyticsTrip(pageData.through)) { navigate(Page.BAND) } }
                        }
                        Page.BAND -> {
                            DeviceScreen(data, connect, sync, find, pair, notifications, setSetting,
                                retry = { read(data.through) }, saveAlarm = saveAlarm, configure = configureBand, selectDevice = selectDevice, setAutoSync = setAutoSync, setSyncPeriod = setSyncPeriod,
                                travel = { DeviceTravelEntry(activeJourney, trips.any { it.ended != null }, open = {
                                    startingTravel = true
                                }, archive = { travelArchive = true }) })
                        }
                    }
                }
            }
            DaytessNavigation(page, metric, { next ->
                if (next == page) scrollToTop = true else navigate(next)
            }, Modifier.align(Alignment.BottomCenter))
            AnimatedVisibility(recommendationsOpen, modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(280)) + slideInVertically(tween(500, easing = LinearOutSlowInEasing)) { it / 12 },
                exit = fadeOut(tween(200)) + slideOutVertically(tween(320)) { it / 16 }) {
                key(historyWindows) { WellnessScreen(pageData, loadHistory, historyWindows, back = { recommendationsOpen = false }, openMetric = { selected, date ->
                    recommendationsOpen = false
                    openMetricHistory(selected, HistoryPeriod.WEEK, date)
                }, goals = { editingGoals = true }, device = { recommendationsOpen = false; navigate(Page.BAND) }, setSetting = setSetting,
                    tripId = analyticsTrip(pageData.through)) }
            }
            AnimatedVisibility(weeklyRecapVisible, modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(300)) + slideInVertically(tween(500, easing = LinearOutSlowInEasing)) { it / 12 },
                exit = fadeOut(tween(200)) + slideOutVertically(tween(300)) { it / 16 }) {
                weeklyRecapDate?.let { stamp -> key(historyWindows) {
                    WeeklyRecapScreen(data, LocalDate.ofEpochDay(stamp), now, activeJourney, loadHistory, historyWindows,
                        back = { weeklyRecapVisible = false }, changeWeek = { weeklyRecapDate = it.toEpochDay() },
                        openMetric = { selected, end -> weeklyRecapVisible = false; openMetricHistory(selected, HistoryPeriod.WEEK, end) })
                } }
            }
            AnimatedVisibility(yearReviewVisible, modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(450)) + scaleIn(tween(700, easing = LinearOutSlowInEasing), initialScale = .94f),
                exit = fadeOut(tween(300)) + scaleOut(tween(400), targetScale = .97f)) {
                yearReviewYear?.let { year ->
                    val actualTrips = trips.map { app.daytess.analytics.YearTrip(it.id, it.name, it.startDate, it.endDate) }
                    val yearlyTrips = actualTrips + if (source == DEMO_SOURCE && year >= today.year - 2) demoYearJourneys(year) else emptyList()
                    key(yearCache) { YearStoryScreen(year, data, yearlyTrips, yearCache, loadHistory) { yearReviewVisible = false } }
                }
            }
            key(source) {
            AnimatedVisibility(visible = travelDetail != null, enter = fadeIn(tween(420)) + scaleIn(tween(500), initialScale = .96f),
                exit = fadeOut(tween(240)), modifier = Modifier.fillMaxSize()) {
                val trip = trips.find { it.id == travelDetail }
                if (trip != null) {
                    fun closeTravel() { travelDetail = null; travelRecapPreview = false; navigate(Page.TODAY) }
                    fun backRecap() { if (trip.ended == null) travelRecapPreview = false else closeTravel() }
                    BackHandler { if (travelRecapPreview && trip.ended == null) backRecap() else closeTravel() }
                    SharedTransitionLayout(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                        .windowInsetsPadding(WindowInsets.safeDrawing)) {
                        AnimatedContent(targetState = (trip.ended != null && (finishingJourney == null || finishCovered)) || travelRecapPreview, label = "Travel to recap",
                            transitionSpec = {
                                (fadeIn(tween(420, delayMillis = 180)) + slideInVertically(tween(650)) { it / 14 })
                                    .togetherWith(fadeOut(tween(220)) + slideOutVertically(tween(500)) { -it / 24 })
                            }, modifier = Modifier.fillMaxSize()) { recap ->
                            CompositionLocalProvider(LocalTravelSharedMotion provides TravelSharedMotion(this@SharedTransitionLayout, this@AnimatedContent)) {
                                BoxWithConstraints(Modifier.fillMaxSize()) {
                                val firstPageHeight = maxHeight - 24.dp
                                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
                                    if (recap) TravelRecapScreen(trip, travelActionError, firstPageHeight, back = ::backRecap, resume = {
                                        runCatching { travel.resume(trip.id) }.onSuccess { closeTravel(); travelActionError = null }
                                            .onFailure { travelActionError = l(R.string.daytess_could_not_resume_the_trip) }
                                    }, openDay = { date, selected -> travelDetail = null; travelRecapPreview = false; openMetricHistory(selected, HistoryPeriod.DAY, date) })
                                    else TravelScreen(trip, now, travelLoading, travelActionError ?: travelError,
                                        stepLengthCm = data.status.stepLengthCm,
                                        saveWalk = { date, walk -> travel.setManualWalk(trip.id, date, walk) },
                                        back = ::closeTravel,
                                        finish = { origin ->
                                            try {
                                                travel.finish(trip.id)
                                                travelActionError = null; finishCovered = false; finishOrigin = origin; finishingJourney = trip
                                                true
                                            } catch (_: Exception) { travelActionError = l(R.string.daytess_could_not_save_the_recap); false }
                                        }, finishCovered = finishCovered,
                                        recap = { travelRecapPreview = true }, retry = { travelActionError = null; travelRetry++ },
                                        openDay = { date, selected -> travelDetail = null; openMetricHistory(selected, HistoryPeriod.DAY, date) })
                                }
                                }
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(visible = startingTravel, modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(350)) + scaleIn(tween(500), initialScale = .96f),
                exit = fadeOut(tween(650)) + scaleOut(tween(800), targetScale = 1.12f)) {
                TravelLaunch(travel, source, loadHistory, dismiss = { startingTravel = false }, started = {
                    navigate(Page.TODAY); startingTravel = false
                })
            }
            }
        }
        if (travelArchive) TravelArchive(trips.filter { it.ended != null }, { travelArchive = false }) {
            travelArchive = false; travelRecapPreview = false; travelDetail = it
        }
        if (editingGoals) {
            GoalsEditor(data.goals, { editingGoals = false }) { saveGoals(it); editingGoals = false }
        }
        finishingJourney?.let { trip -> TravelFinishTransition(trip, finishOrigin,
            covered = { finishCovered = true }, finished = { finishingJourney = null; finishCovered = false }) }
    }
}

private val navigationHeight = 84.dp

@Composable
private fun DaytessNavigation(page: Page, metric: Metric, navigate: (Page) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val palettes = listOf(
        scheme.primaryContainer to scheme.primary,
        categoryColors(metric.category()).let { it.surface to it.accent },
        categoryColors(Category.ACTIVITY).let { it.surface to it.accent },
        categoryColors(Category.DEVICE).let { it.surface to it.accent })
    val indicatorPosition = animateFloatAsState(
        targetValue = page.ordinal.toFloat(),
        animationSpec = tween(240, easing = LinearOutSlowInEasing),
        label = "Navigation indicator position")
    Box(modifier.fillMaxWidth().navigationBarsPadding().height(navigationHeight).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center) {
        Surface(modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(),
            shape = CircleShape, color = scheme.surface.copy(alpha = .90f),
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = .65f)), shadowElevation = 8.dp) {
            Row(Modifier.padding(6.dp).selectableGroup().drawBehind {
                val spacing = 6.dp.toPx()
                val tabWidth = (size.width - spacing * (Page.entries.size - 1)) / Page.entries.size
                val position = indicatorPosition.value.coerceIn(0f, palettes.lastIndex.toFloat())
                val from = position.toInt()
                val to = minOf(from + 1, palettes.lastIndex)
                val indicatorColor = lerp(palettes[from].first, palettes[to].first, position - from)
                val offset = (tabWidth + spacing) * position
                val left = if (layoutDirection == LayoutDirection.Rtl) size.width - tabWidth - offset else offset
                drawRoundRect(color = indicatorColor, topLeft = Offset(left, 0f),
                    size = Size(tabWidth, size.height), cornerRadius = CornerRadius(size.height / 2))
            },
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Page.entries.forEach { item ->
                    val selected = item == page
                    // The moving indicator drives all visual selection, so icons never light up ahead of it.
                    val emphasis = remember(item) {
                        derivedStateOf { (1f - abs(indicatorPosition.value - item.ordinal)).coerceIn(0f, 1f) }
                    }
                    Box(Modifier.weight(1f).height(48.dp).clip(CircleShape)
                        .selectable(selected = selected, interactionSource = null, indication = null,
                            role = Role.Tab) { navigate(item) },
                        contentAlignment = Alignment.Center) {
                        Icon(painterResource(item.icon), item.title, Modifier.size(22.dp).graphicsLayer {
                            scaleX = 1f + .1f * emphasis.value
                            scaleY = scaleX
                            translationY = -1.5.dp.toPx() * emphasis.value
                        }, tint = lerp(scheme.onSurfaceVariant, palettes[item.ordinal].second, emphasis.value))
                    }
                }
            }
        }
    }
}
