package app.openband.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.openband.analytics.*
import app.openband.api.*

@Composable
internal fun TrainingDetails(workout: Workout, days: List<BandDay>) {
    val readings = remember(days, workout) {
        seriesQuality(days.flatMap { it.pulse }.filter { it.epochSeconds * 1000 in workout.startMillis until workout.endMillis && it.bpm in 1..249 }
            .map { Measurement(it.epochSeconds, it.bpm) }).clean
    }
    val recovery = remember(workout, days) { pulseRecovery(workout, days.flatMap { it.pulse }) }
    if (readings.isEmpty() && recovery.finish == null && recovery.after == null) return
    val colors = categoryColors(Category.PULSE)
    var zones by rememberSaveable { mutableStateOf(false) }
    if (readings.size >= 2) HistoryCard(colors) {
        Text(l(R.string.daytess_heart_rate_during_the_session), style = MaterialTheme.typography.titleMedium, color = colors.text)
        SamplePlot(readings, Category.PULSE, interactive = true, height = 120.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            HistoryFact(l(R.string.daytess_minimum), l(R.string.daytess_text_1_bpm, readings.minOf { it.value }), Modifier.weight(1f))
            HistoryFact(l(R.string.daytess_maximum), l(R.string.daytess_text_1_bpm, readings.maxOf { it.value }), Modifier.weight(1f))
        }
    }
    RecoveryCard(recovery)
    if (readings.size >= 2) HistoryAction(l(R.string.daytess_heart_rate_zones), l(R.string.daytess_time_in_each_zone), R.drawable.band_heart, colors) { zones = true }
    if (zones) HistoryDetailsSheet(l(R.string.daytess_heart_rate_zones), { zones = false }) { TrainingZones(workout, days) }
}

@Composable
private fun TrainingZones(workout: Workout, days: List<BandDay>) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("daytess_training", 0) }
    var stored by remember { mutableStateOf(prefs.getString("zones", "").orEmpty()) }
    var editing by rememberSaveable { mutableStateOf(stored.isEmpty()) }
    val colors = categoryColors(Category.PULSE)
    if (editing) {
        var first by rememberSaveable { mutableStateOf(stored.split(',').getOrNull(0).orEmpty()) }
        var second by rememberSaveable { mutableStateOf(stored.split(',').getOrNull(1).orEmpty()) }
        var third by rememberSaveable { mutableStateOf(stored.split(',').getOrNull(2).orEmpty()) }
        var fourth by rememberSaveable { mutableStateOf(stored.split(',').getOrNull(3).orEmpty()) }
        val fields = listOf(first, second, third, fourth)
        val limits = fields.map { it.toIntOrNull() }
        val valid = limits.all { it != null && it in 1..249 } && limits.filterNotNull().zipWithNext().all { it.first < it.second }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(l(R.string.daytess_four_zone_boundaries_bpm), style = MaterialTheme.typography.titleMedium)
            Text(l(R.string.daytess_enter_your_thresholds_in_increasing_order_you_can_use_those_from),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fields.forEachIndexed { index, value ->
                    Column(Modifier.weight(1f).clip(DaytessSpace.softControl).background(colors.surface).padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${index + 1}", style = MaterialTheme.typography.labelSmall, color = colors.text)
                        BasicTextField(value, { next ->
                            if (next.length <= 3 && next.all(Char::isDigit)) when (index) {
                                0 -> first = next; 1 -> second = next; 2 -> third = next; else -> fourth = next
                            }
                        }, Modifier.fillMaxWidth().heightIn(min = 40.dp).semantics { contentDescription = l(R.string.daytess_zone_1_boundary_bpm, index + 1) },
                            textStyle = MaterialTheme.typography.titleLarge.copy(color = colors.text, textAlign = TextAlign.Center),
                            cursorBrush = SolidColor(colors.accent), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            decorationBox = { field -> Box(contentAlignment = Alignment.Center) { if (value.isEmpty()) Text("—", color = colors.medium); field() } })
                    }
                }
            }
            Button(enabled = valid, onClick = {
                stored = limits.joinToString(",")
                prefs.edit().putString("zones", stored).apply()
                editing = false
            }, shape = CircleShape, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text(l(R.string.daytess_save_boundaries)) }
            if (stored.isNotEmpty()) ActionIcon(R.drawable.band_chevron_left, l(R.string.daytess_discard_changes), { editing = false })
        }
    } else {
        val limits = stored.split(',').mapNotNull { it.toIntOrNull() }
        val analysis = remember(days, workout, stored) { trainingPulse(workout, days.flatMap { it.pulse }, limits) }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (analysis != null && analysis.covered > 0) {
                analysis.zoneSeconds.forEachIndexed { index, seconds -> if (seconds > 0) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(l(R.string.daytess_zone_1, index + 1), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(trainingDuration(seconds), style = MaterialTheme.typography.labelLarge)
                    }
                    LinearProgressIndicator(progress = { seconds.toFloat() / analysis.covered },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = colors.accent,
                        trackColor = colors.surface, drawStopIndicator = {})
                } }
                Text(l(R.string.daytess_heart_rate_recorded_for_1_of_the_workout, analysis.covered * 100 / analysis.duration),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                analysis.load?.let { Text(String.format(appLocale, l(R.string.daytess_zone_based_load_0f), it), style = MaterialTheme.typography.titleMedium) }
            } else Text(l(R.string.daytess_more_frequent_heart_rate_readings_during_the_session_are_needed_t), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { editing = true }, shape = CircleShape) { Text(l(R.string.daytess_edit_zone_boundaries)) }
        }
    }
}
