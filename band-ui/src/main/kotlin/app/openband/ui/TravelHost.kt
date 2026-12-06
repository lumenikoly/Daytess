package app.openband.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.openband.api.*
import java.time.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Refresh aggregates without changing the app's selected history date. */
@Composable
internal fun TravelRecorder(store: TravelStore, state: BandScreenState, load: suspend (LocalDate) -> List<BandDay>,
                            selected: String?, retry: Int): Pair<Boolean, String?> {
    val source = state.status.source
    val revisions = store.journeys.filter { it.source == source }.map { it.id to (it.started to it.ended) }
    var loading by remember(source) { mutableStateOf(false) }
    var error by remember(source) { mutableStateOf<String?>(null) }
    LaunchedEffect(source, revisions, selected, state.status.lastTransferMillis, state.days, state.loading, retry) {
        if (state.loading) return@LaunchedEffect
        val trips = store.journeys.filter { it.source == source && (it.ended == null || it.id == selected || it.endDate >= LocalDate.now().minusDays(7)) }
        if (trips.isEmpty()) return@LaunchedEffect
        loading = true; error = null
        try {
            for (trip in trips) {
                val records = state.days.associateBy { it.date }.toMutableMap()
                var through = trip.endDate
                while (through >= trip.startDate) {
                    load(through).forEach { records[it.date] = it }
                    through = through.minusDays(7)
                }
                // The first night's pulse can begin on the preceding calendar day.
                load(trip.startDate.minusDays(1)).forEach { records[it.date] = it }
                val aggregates = withContext(Dispatchers.Default) { travelDays(records.values.toList()).filter { it.date in trip.startDate..trip.endDate } }
                store.record(trip.id, aggregates)
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = l(R.string.daytess_some_records_could_not_be_updated) }
        finally { loading = false }
    }
    return loading to error
}
