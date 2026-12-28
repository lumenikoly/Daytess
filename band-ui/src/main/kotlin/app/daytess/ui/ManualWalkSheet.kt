package app.daytess.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.time.LocalDate

private fun walkKm(value: Double) = NumberFormat.getNumberInstance(appLocale).apply {
    isGroupingUsed = false
    maximumFractionDigits = 3
}.format(value)

internal fun walkingSummary(steps: Long, km: Double) =
    l(R.string.daytess_text_1_steps, number(steps)) + " · " + l(R.string.daytess_text_1_km, walkKm(km))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ManualWalkSheet(
    trip: Journey, initialDate: LocalDate, stepLengthCm: Int,
    dismiss: () -> Unit, save: (LocalDate, ManualWalk?) -> Unit,
) {
    var stamp by rememberSaveable(trip.id, initialDate) { mutableLongStateOf(initialDate.toEpochDay()) }
    val date = LocalDate.ofEpochDay(stamp)
    val day = trip.days.find { it.date == date }
    val existing = day?.manual
    val stride = existing?.stepLengthCm ?: stepLengthCm
    var byDistance by rememberSaveable(date) { mutableStateOf(existing?.byDistance ?: true) }
    var text by rememberSaveable(date, byDistance) {
        mutableStateOf(when {
            existing == null || existing.byDistance != byDistance -> ""
            byDistance -> walkKm(existing.km)
            else -> existing.steps.toString()
        })
    }
    var failed by rememberSaveable(date) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(date) { mutableStateOf(false) }
    val walk = ManualWalk.parse(text, byDistance, stride)
    val invalid = text.isNotBlank() && walk == null
    fun submit(value: ManualWalk?) {
        try {
            save(date, value)
            dismiss()
        } catch (_: Exception) {
            failed = true
        }
    }

    ModalBottomSheet(onDismissRequest = dismiss, shape = DaytessSpace.sheet,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(l(if (existing == null) R.string.daytess_add_walk else R.string.daytess_edit_walk),
                    Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                ActionIcon(R.drawable.band_close, l(R.string.daytess_close), dismiss)
            }
            Text(l(R.string.daytess_walk_hint), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                ActionIcon(R.drawable.band_chevron_left, l(R.string.daytess_previous_day), { stamp-- }, enabled = date > trip.startDate)
                Text(date.format(dateText), style = MaterialTheme.typography.titleMedium)
                ActionIcon(R.drawable.band_chevron_left, l(R.string.daytess_next_day), { stamp++ },
                    Modifier.rotate(180f), enabled = date < trip.endDate)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(selected = byDistance, onClick = { byDistance = true }, label = { Text(l(R.string.daytess_kilometres)) })
                FilterChip(selected = !byDistance, onClick = { byDistance = false }, label = { Text(l(R.string.daytess_steps_0290)) })
            }
            OutlinedTextField(text, { text = it; failed = false }, Modifier.fillMaxWidth(),
                label = { Text(l(if (byDistance) R.string.daytess_kilometres else R.string.daytess_steps_0290)) },
                singleLine = true, isError = invalid,
                keyboardOptions = KeyboardOptions(keyboardType = if (byDistance) KeyboardType.Decimal else KeyboardType.Number),
                supportingText = {
                    Text(when {
                        invalid -> l(if (byDistance) R.string.daytess_invalid_walk_km else R.string.daytess_invalid_walk_steps)
                        walk == null -> l(R.string.daytess_step_length_cm, stride)
                        else -> {
                            val estimate = if (byDistance) l(R.string.daytess_text_1_steps, number(walk.steps))
                                else l(R.string.daytess_text_1_km, walkKm(walk.km))
                            "≈ $estimate · " + l(R.string.daytess_step_length_cm, stride)
                        }
                    })
                })
            if (walk != null) {
                val total = walkingSummary((day?.bandSteps ?: 0L) + walk.steps, (day?.bandKm ?: 0.0) + walk.km)
                Text(l(R.string.daytess_walk_day_total, total), style = MaterialTheme.typography.titleSmall)
            }
            if (failed) Text(l(R.string.daytess_could_not_save_the_trip), color = MaterialTheme.colorScheme.error)
            Button(onClick = { walk?.let { submit(it) } }, enabled = walk != null, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(l(R.string.daytess_save))
            }
            if (existing != null) TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Text(l(R.string.daytess_delete_walk), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text(l(R.string.daytess_confirm_delete_walk, date.format(dateText))) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; submit(null) }) { Text(l(R.string.daytess_delete)) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(l(R.string.daytess_cancel)) } })
}
