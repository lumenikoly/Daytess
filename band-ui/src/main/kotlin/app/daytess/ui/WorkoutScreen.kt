package app.daytess.ui

import androidx.activity.compose.BackHandler

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.daytess.api.*
import app.daytess.analytics.mergeWorkoutPulse
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException

@Composable
internal fun WorkoutDetails(workout: Workout, days: List<BandDay>, load: suspend (LocalDate) -> List<BandDay>,
                            loadPulse: suspend (Workout) -> List<Pulse> = { emptyList() },
                            lastTransferMillis: Long? = null, close: () -> Unit) {
    BackHandler(onBack = close)
    var records by remember(workout, days) { mutableStateOf(days) }
    var detailedPulse by remember(workout) { mutableStateOf(emptyList<Pulse>()) }
    var loading by remember(workout) { mutableStateOf(false) }
    var failed by remember(workout) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val zone = workout.zoneId?.let(ZoneId::of) ?: records.firstOrNull { day ->
        workout.startMillis / 1000 in day.date.atStartOfDay(ZoneId.of(day.zoneId)).toEpochSecond() until
            day.date.plusDays(1).atStartOfDay(ZoneId.of(day.zoneId)).toEpochSecond()
    }?.let { ZoneId.of(it.zoneId) } ?: ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(workout.startMillis).atZone(zone).toLocalDate()
    LaunchedEffect(workout, days, retry, lastTransferMillis) {
        loading = true
        failed = false
        try {
            val after = Instant.ofEpochMilli(workout.endMillis + 75_000).atZone(zone).toLocalDate()
            val extra = load(minOf(LocalDate.now(zone), after))
            records = (days + extra).associateBy { it.date }.values.sortedBy { it.date }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { failed = true }
        try {
            detailedPulse = loadPulse(workout)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { failed = true }
        finally { loading = false }
    }
    val pulses = remember(workout, records, detailedPulse) {
        mergeWorkoutPulse(workout, detailedPulse, records.flatMap { it.pulse })
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        .windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionIcon(R.drawable.band_chevron_left, l(R.string.daytess_back), close)
            Box(Modifier.weight(1f)) { WellnessHeading(workout.sport) }
        }
        Text(date.format(dateText) + " · " + time(workout.startMillis / 1000, zone) + " — " + time(workout.endMillis / 1000, zone),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HistoryCard(categoryColors(Category.ACTIVITY)) {
            Text(l(R.string.daytess_time_in_motion), style = MaterialTheme.typography.bodySmall)
            Text(trainingDuration(workoutSeconds(workout)), style = MaterialTheme.typography.headlineLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                HistoryFact(l(R.string.daytess_distance), workout.meters?.let { kilometers(it / 1000) } ?: "—", Modifier.weight(1f))
                HistoryFact(l(R.string.daytess_calories_0334), workout.kcal?.let { l(R.string.daytess_text_1_kcal, it) } ?: "—", Modifier.weight(1f))
            }
            workout.averagePulse?.let { average ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.band_heart), null, Modifier.size(18.dp), tint = categoryColors(Category.PULSE).accent)
                    Text(l(R.string.daytess_average_heart_rate), Modifier.padding(start = 8.dp).weight(1f), style = MaterialTheme.typography.bodySmall)
                    Text(l(R.string.daytess_text_1_bpm, average), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
        if (failed) TextButton(onClick = { retry++ }) { Text(l(R.string.daytess_retry_loading_heart_rate)) }
        TrainingDetails(workout, pulses, zone)
    }
}
