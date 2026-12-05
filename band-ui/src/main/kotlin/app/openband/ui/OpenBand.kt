package app.openband.ui

import android.os.Bundle

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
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
import app.openband.api.*
import java.text.NumberFormat
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

internal enum class Page(val title: String, val icon: Int) {
    TODAY("Сегодня", R.drawable.band_dashboard), HISTORY("История", R.drawable.band_bar_chart),
    SPORT("Тренировки", R.drawable.band_activity_running), BAND("Браслет", R.drawable.band_watch)
}
internal enum class Metric(val title: String) {
    STEPS("Шаги"), ENERGY("Калории"), STANDING("Разминка"), SLEEP("Сон"), PULSE("Пульс"), OXYGEN("SpO₂"), STRESS("Стресс")
}
internal val russian = Locale.forLanguageTag("ru")
// Some Android date providers use the standalone (nominative) month for MMMM.
internal val dateText: DateTimeFormatter = java.time.format.DateTimeFormatterBuilder()
    .appendPattern("d ")
    .appendText(java.time.temporal.ChronoField.MONTH_OF_YEAR,
        listOf("января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа",
            "сентября", "октября", "ноября", "декабря").mapIndexed { i, month -> i + 1L to month }.toMap())
    .toFormatter(russian)
private val clockText = DateTimeFormatter.ofPattern("HH:mm")
internal fun time(seconds: Long) = Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()).format(clockText)
internal fun number(value: Long) = NumberFormat.getIntegerInstance(russian).format(value)
internal fun duration(minutes: Long) = when {
    minutes < 60 -> "$minutes мин"
    minutes % 60 == 0L -> "${minutes / 60} ч"
    else -> "${minutes / 60} ч ${minutes % 60} мин"
}

@Preview(name = "Сегодня", locale = "ru", showBackground = true)
@Composable
private fun TodayPreview() {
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
    Connection.READY -> "На связи"
    Connection.CONNECTING -> "Подключение…"
    Connection.OFFLINE -> "Браслет отключён"
    Connection.UNPAIRED -> "Браслет не добавлен"
}

fun ComponentActivity.showOpenBand(
    state: StateFlow<BandScreenState>, read: (LocalDate) -> Unit, connect: () -> Unit,
    sync: () -> Unit, find: (Boolean) -> Unit, pair: () -> Unit, notifications: () -> Unit,
    saveGoals: (DailyGoals) -> Unit, setSetting: (BandSetting, Boolean) -> Unit,
    loadHistory: suspend (LocalDate) -> List<BandDay>,
    saveAlarm: (BandAlarm, Boolean) -> Unit = { _, _ -> }, configureBand: (BandConfig) -> Unit = {},
) = setContent {
    val data by state.collectAsState()
    BandApp(data, read, connect, sync, find, pair, notifications, saveGoals, setSetting, loadHistory, saveAlarm, configureBand)
}

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
internal fun BandApp(rawData: BandScreenState, read: (LocalDate) -> Unit, connect: () -> Unit,
                     sync: () -> Unit, find: (Boolean) -> Unit, pair: () -> Unit, notifications: () -> Unit,
                     saveGoals: (DailyGoals) -> Unit, setSetting: (BandSetting, Boolean) -> Unit,
                     rawLoadHistory: suspend (LocalDate) -> List<BandDay> = { emptyList() },
                     saveAlarm: (BandAlarm, Boolean) -> Unit = { _, _ -> }, configureBand: (BandConfig) -> Unit = {}) {
    val appContext = androidx.compose.ui.platform.LocalContext.current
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
    var historyDate by rememberSaveable { mutableLongStateOf(data.through.toEpochDay()) }
    var trainingDate by rememberSaveable { mutableLongStateOf(data.through.toEpochDay()) }
    var workoutRecord by rememberSaveable { mutableStateOf<Bundle?>(null) }
    val pageStates = rememberSaveableStateHolder()
    val historyWindows = remember(source, travelRevision) { HistoryWindowCache() }
    var editingGoals by rememberSaveable { mutableStateOf(false) }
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
    val selectedDate = when (page) {
        Page.TODAY -> today
        Page.HISTORY -> LocalDate.ofEpochDay(historyDate)
        Page.SPORT -> LocalDate.ofEpochDay(trainingDate)
        Page.BAND -> null
    }
    LaunchedEffect(page, selectedDate, data.through) {
        if (selectedDate != null && selectedDate != data.through) read(selectedDate)
    }
    // Keep an old window from appearing under the new date while its records load.
    val pageData = if (selectedDate == null || selectedDate == data.through) data else data.copy(
        through = selectedDate, days = data.days.filter { it.date <= selectedDate }, loading = true, error = null)
    fun selectHistoryDate(date: LocalDate) {
        historyDate = date.toEpochDay()
        if (date == data.through) read(date)
    }
    fun selectTrainingDate(date: LocalDate) {
        trainingDate = date.toEpochDay()
        if (date == data.through) read(date)
    }
    fun navigate(next: Page) {
        page = next
    }
    fun openMetricHistory(selected: Metric, period: HistoryPeriod, date: LocalDate = today) {
        pageStates.removeState(Page.HISTORY)
        metric = selected
        historyPeriod = period
        historyDate = date.toEpochDay()
        navigate(Page.HISTORY)
    }
    fun openWorkout(workout: Workout) {
        workoutRecord = Bundle().apply {
            putLong("start", workout.startMillis); putLong("end", workout.endMillis); putString("sport", workout.sport)
            workout.meters?.let { putDouble("meters", it) }; workout.kcal?.let { putInt("kcal", it) }
            workout.averagePulse?.let { putInt("pulse", it) }
        }
    }

    BandTheme {
        val (travelLoading, travelError) = TravelRecorder(travel, data, loadHistory, travelDetail, travelRetry)
        val workout = workoutRecord?.let { saved -> Workout(saved.getLong("start"), saved.getLong("end"), saved.getString("sport").orEmpty(),
            if (saved.containsKey("meters")) saved.getDouble("meters") else null,
            if (saved.containsKey("kcal")) saved.getInt("kcal") else null,
            if (saved.containsKey("pulse")) saved.getInt("pulse") else null) }
        if (workout != null) {
            WorkoutDetails(workout, data.days, loadHistory) { workoutRecord = null }
            return@BandTheme
        }
        BackHandler(page != Page.TODAY) { navigate(Page.TODAY) }
        // The island overlays the full-height viewport. Its clearance belongs to the
        // scrolling content, so only the end of the page stops above the controls.
        val navigationClearance = 84.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            pageStates.SaveableStateProvider(page) {
                val pageScroll = rememberScrollState()
                LaunchedEffect(activeJourney?.id, startingTravel, travelDetail) {
                    if (page == Page.TODAY && !startingTravel && travelDetail == null) pageScroll.scrollTo(0)
                }
                Column(Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .verticalScroll(pageScroll)
                    .padding(if (page == Page.TODAY) 0.dp else DaytessSpace.page)
                    .padding(bottom = navigationClearance),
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
                                travelBlocks = { activeJourney?.let { trip -> TravelMainInsights(trip, now) { travelRecapPreview = false; travelDetail = trip.id } } })
                        }
                        Page.HISTORY -> key(historyWindows) { HistoryScreen(pageData, metric, historyPeriod, { metric = it }, { historyPeriod = it }, ::selectHistoryDate, loadHistory, historyWindows) }
                        Page.SPORT -> {
                            key(historyWindows) { TrainingScreen(pageData, ::selectTrainingDate, loadHistory, ::openWorkout, historyWindows) { navigate(Page.BAND) } }
                        }
                        Page.BAND -> {
                            DeviceScreen(data, connect, sync, find, pair, notifications, setSetting,
                                retry = { read(data.through) }, saveAlarm = saveAlarm, configure = configureBand,
                                travel = { DeviceTravelEntry(activeJourney, trips.any { it.ended != null }, open = {
                                    startingTravel = true
                                }, archive = { travelArchive = true }) })
                        }
                    }
                }
            }
            DaytessNavigation(page, metric, ::navigate, Modifier.align(Alignment.BottomCenter))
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
                                            .onFailure { travelActionError = "Не удалось продолжить поездку" }
                                    }, openDay = { date, selected -> travelDetail = null; travelRecapPreview = false; openMetricHistory(selected, HistoryPeriod.DAY, date) })
                                    else TravelScreen(trip, now, travelLoading, travelActionError ?: travelError,
                                        back = ::closeTravel,
                                        finish = { origin ->
                                            try {
                                                travel.finish(trip.id)
                                                travelActionError = null; finishCovered = false; finishOrigin = origin; finishingJourney = trip
                                                true
                                            } catch (_: Exception) { travelActionError = "Не удалось сохранить итоги"; false }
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
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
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
