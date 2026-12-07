package app.daytess.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.daytess.api.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun WellnessHeading(title: String, action: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge.copy(
            fontFamily = dayGreetingFont, fontStyle = FontStyle.Normal, fontWeight = FontWeight.SemiBold,
            fontSize = 32.sp, lineHeight = 40.sp, letterSpacing = (-.8).sp))
        action()
    }
}

internal fun workoutSeconds(workout: Workout) = ((workout.endMillis - workout.startMillis) / 1000).coerceAtLeast(0)
internal fun trainingDuration(seconds: Long) = if (seconds < 60) l(R.string.daytess_text_1_s, seconds) else duration(seconds / 60)

@Composable
internal fun TrainingScreen(state: BandScreenState, read: (LocalDate) -> Unit, load: suspend (LocalDate) -> List<BandDay>,
                            open: (Workout) -> Unit, windows: HistoryWindowCache, tripId: String? = null, openBand: () -> Unit) {
    var period by rememberSaveable { mutableStateOf(HistoryPeriod.WEEK) }
    var choosingDate by rememberSaveable { mutableStateOf(false) }
    var selectedDay by rememberSaveable(state.through, period) { mutableStateOf<LocalDate?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val window = historyWindow(state, period, retry, load, includePrevious = false, cache = windows)
    val start = state.through.minusDays(period.days - 1L)
    LaunchedEffect(start, state.through) { if (selectedDay?.let { it !in start..state.through } == true) selectedDay = null }
    val records = window.days.filter { it.date in start..state.through && it.travelId == tripId }
    val sessions = records.flatMap { day -> day.workouts.map { it.copy(zoneId = it.zoneId ?: day.zoneId) } }
        .filter { it.endMillis > it.startMillis &&
        Instant.ofEpochMilli(it.startMillis).atZone(ZoneId.of(it.zoneId!!)).toLocalDate() in start..state.through }
        .distinctBy { Triple(it.startMillis, it.endMillis, it.sport) }
    val grouped = sessions.groupBy { Instant.ofEpochMilli(it.startMillis).atZone(ZoneId.of(it.zoneId!!)).toLocalDate() }
        .filterKeys { it in start..state.through }
    val visible = if (selectedDay == null) grouped else grouped.filterKeys { it == selectedDay }
    val colors = categoryColors(Category.ACTIVITY)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        WellnessHeading(l(R.string.daytess_workouts)) {
            Surface(onClick = { choosingDate = true }, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Box(Modifier.size(44.dp).semantics { contentDescription = l(R.string.daytess_choose_a_workout_period) }, contentAlignment = Alignment.Center) { CalendarGlyph() }
            }
        }
        HistorySegments(listOf(HistoryPeriod.WEEK, HistoryPeriod.MONTH), period, HistoryPeriod::title, colors) { period = it }
        HistoryDates(state.through, period, { choosingDate = true }, read)
        if (tripId != null) Text(l(R.string.daytess_travelling), style = MaterialTheme.typography.labelSmall, color = colors.accent)
        if (state.through != LocalDate.now()) TextButton(onClick = { read(LocalDate.now()) }, shape = CircleShape) { Text(l(R.string.daytess_back_to_current_period)) }
        if (state.error != null || window.failed) TextButton(onClick = { if (state.error != null) read(state.through) else retry++ }) { Text(l(R.string.daytess_refresh_records)) }
        HistoryCard(colors, spacing = 10.dp, loading = window.loading) {
            Text(l(R.string.daytess_time_in_motion), style = MaterialTheme.typography.titleSmall, color = colors.text)
            Text(trainingDuration(sessions.sumOf(::workoutSeconds)), style = MaterialTheme.typography.headlineLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HistoryFact(l(R.string.daytess_sessions_0478), sessions.size.toString(), Modifier.weight(1f))
                val distances = sessions.mapNotNull { it.meters?.takeIf { value -> value.isFinite() && value >= 0 } }
                HistoryFact(l(R.string.daytess_distance_0479), distances.takeIf { it.isNotEmpty() }?.sum()?.let { kilometers(it / 1000) } ?: "—", Modifier.weight(1f))
                val kcal = sessions.mapNotNull { it.kcal?.takeIf { value -> value >= 0 } }
                HistoryFact(l(R.string.daytess_calories_0334), kcal.takeIf { it.isNotEmpty() }?.sum()?.let { l(R.string.daytess_text_1_kcal, it) } ?: "—", Modifier.weight(1f))
            }
            if (sessions.isNotEmpty()) {
                TrainingDayBars(start, period, grouped, selectedDay) { selectedDay = if (selectedDay == it) null else it }
                if (period == HistoryPeriod.MONTH) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(start.format(dateText), style = MaterialTheme.typography.labelSmall, color = colors.text)
                    Text(state.through.format(dateText), style = MaterialTheme.typography.labelSmall, color = colors.text)
                }
                selectedDay?.let { date ->
                    Text(date.format(dateText) + " · " + trainingDuration(grouped[date].orEmpty().sumOf(::workoutSeconds)),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (sessions.any { it.meters == null || it.kcal == null }) Text(l(R.string.daytess_distance_and_calories_are_not_recorded_for_every_workout),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SportBalance(sessions)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(l(R.string.daytess_workout_journal), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (selectedDay != null) TextButton(onClick = { selectedDay = null }, shape = CircleShape) { Text(l(R.string.daytess_all_sessions)) }
        }
        if (visible.isEmpty() && !window.loading) {
            Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (selectedDay != null) l(R.string.daytess_no_workouts_on_this_day) else l(R.string.daytess_no_workouts_yet),
                    style = MaterialTheme.typography.titleMedium)
                Text(l(R.string.daytess_start_a_workout_on_your_band_then_sync_your_data),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = openBand, shape = CircleShape) { Text(l(R.string.daytess_go_to_band)) }
            }
        }
        visible.toSortedMap(compareByDescending { it }).forEach { (date, workouts) ->
            Text(if (date == LocalDate.now()) l(R.string.daytess_today_0120) else date.format(dateText), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            workouts.sortedByDescending { it.startMillis }.forEach { workout -> TrainingTile(workout) { open(workout) } }
        }
    }
    if (choosingDate) HomeDatePicker(state.through, { choosingDate = false }) { choosingDate = false; read(it) }
}

@Composable
private fun TrainingDayBars(start: LocalDate, period: HistoryPeriod, sessions: Map<LocalDate, List<Workout>>,
                            selected: LocalDate?, select: (LocalDate) -> Unit) {
    val colors = categoryColors(Category.ACTIVITY)
    val maximum = sessions.values.maxOfOrNull { day -> day.sumOf(::workoutSeconds) }?.coerceAtLeast(1) ?: 1L
    var appeared by remember(start, period) { mutableStateOf(false) }
    LaunchedEffect(start, period) { appeared = true }
    val reveal by animateFloatAsState(if (appeared) 1f else 0f, tween(460), label = "Training bars")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        repeat(period.days) { index ->
            val date = start.plusDays(index.toLong())
            val seconds = sessions[date].orEmpty().sumOf(::workoutSeconds)
            Column(Modifier.weight(1f).clip(DaytessSpace.softControl).clickable(enabled = seconds > 0, role = Role.Button) { select(date) }
                .semantics { contentDescription = date.format(dateText) + ": " + if (seconds > 0) trainingDuration(seconds) else l(R.string.daytess_no_recorded_sessions) }
                .padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.BottomCenter) {
                    Canvas(Modifier.widthIn(max = 16.dp).fillMaxWidth(.56f).height(maxOf(3f, seconds.toFloat() / maximum * 44 * reveal).dp)) {
                        if (seconds == 0L) drawRoundRect(colors.medium.copy(alpha = .2f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
                        else drawSoftBar(Rect(0f, 0f, size.width, size.height), colors, if (selected == null || selected == date) 1f else .3f)
                    }
                }
                if (period == HistoryPeriod.WEEK) Text(date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, appLocale),
                    style = MaterialTheme.typography.labelSmall, color = colors.text)
            }
        }
    }
}

@Composable
private fun TrainingTile(workout: Workout, open: () -> Unit) {
    val colors = categoryColors(Category.ACTIVITY)
    Surface(onClick = open, shape = DaytessSpace.metric, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(42.dp).background(colors.surface, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.band_activity_running), null, Modifier.size(21.dp), tint = colors.text)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(workout.sport, style = MaterialTheme.typography.titleMedium)
                    Text(time(workout.startMillis / 1000, workout.zoneId?.let(ZoneId::of) ?: ZoneId.systemDefault()) + " · " + trainingDuration(workoutSeconds(workout)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(painterResource(R.drawable.band_arrow_forward), l(R.string.daytess_open_workout), Modifier.size(18.dp), tint = colors.accent)
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                workout.meters?.let { Text(kilometers(it / 1000), style = MaterialTheme.typography.labelLarge, color = colors.text) }
                workout.averagePulse?.let { pulse -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(painterResource(R.drawable.band_heart), null, Modifier.size(13.dp), tint = categoryColors(Category.PULSE).text)
                    Text(l(R.string.daytess_text_1_bpm, pulse), style = MaterialTheme.typography.labelMedium, color = categoryColors(Category.PULSE).text)
                } }
                workout.kcal?.let { Text(l(R.string.daytess_text_1_kcal, it), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
