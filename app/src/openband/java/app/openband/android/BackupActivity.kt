package app.openband.android

import app.openband.ui.l
import app.openband.ui.R as UiR

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import app.openband.ui.DeviceSettingsTheme
import java.io.File
import java.time.LocalDateTime
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class BackupActivity : AbstractGBActivity() {
    private val model: BackupModel by viewModels()
    private val save = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let(model::export) }
    private val open = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(model::inspect) }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(ComposeView(this).apply { setContent { DeviceSettingsTheme {
            BackupScreen(model, back = { leave() }, export = {
                save.launch("daytess_${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm"))}.zip")
            }, select = { open.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) })
            DisposableEffect(model.busy) {
                if (model.busy) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }
        } } })
        supportActionBar?.hide()
        model.resumeRecovery()
    }
    private fun leave() {
        if (model.busy || DaytessBackup.pending(this)) return
        if (model.restartRequired) { finishAffinity(); GBApplication.restart() }
        else finish()
    }
}

internal class BackupModel(application: Application) : AndroidViewModel(application) {
    var busy by mutableStateOf(false); private set
    var phase by mutableStateOf(""); private set
    var error by mutableStateOf<String?>(null); private set
    var success by mutableStateOf<String?>(null); private set
    var prepared by mutableStateOf<DaytessBackup.Prepared?>(null); private set
    var filename by mutableStateOf(""); private set
    var restartRequired by mutableStateOf(false); private set
    private val context get() = getApplication<Application>()
    private fun progress(message: String) { phase = message }
    private fun failed(failure: Exception, fallback: String) {
        android.util.Log.e("DaytessBackup", fallback, failure)
        error = failure.message?.takeIf { it in context.resources.getStringArray(UiR.array.daytess_backup_errors) } ?: fallback
    }
    fun export(uri: Uri) {
        if (busy) return
        busy = true; error = null; success = null; phase = l(UiR.string.daytess_preparing_backup)
        viewModelScope.launch {
            var file: File? = null
            val recoveryOnly = DaytessBackup.pending(context)
            try {
                withContext(Dispatchers.IO) {
                    if (recoveryOnly) file = DaytessBackup.recoveryFile(context)
                    else {
                        file = File.createTempFile("daytess-export-", ".zip", context.cacheDir)
                        DaytessBackup.export(context, file!!, ::progress)
                    }
                    progress(l(UiR.string.daytess_saving_file))
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { out -> file!!.inputStream().use { it.copyTo(out) } }
                }
                success = l(UiR.string.daytess_backup_saved)
            } catch (failure: Exception) {
                withContext(NonCancellable + Dispatchers.IO) { runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) } }
                if (failure is CancellationException) throw failure
                failed(failure, l(UiR.string.daytess_could_not_save_backup_try_another_folder))
            } finally { if (!recoveryOnly) file?.delete(); busy = false }
        }
    }
    fun inspect(uri: Uri) {
        if (busy || DaytessBackup.pending(context)) return
        busy = true; error = null; success = null; phase = l(UiR.string.daytess_opening_file)
        prepared?.let(DaytessBackup::discard); prepared = null
        viewModelScope.launch {
            var staged: DaytessBackup.Prepared? = null
            try {
                val result = withContext(Dispatchers.IO) {
                    filename = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    } ?: l(UiR.string.daytess_backup)
                    DaytessBackup.prepare(context, uri, ::progress).also { staged = it }
                }
                prepared = result
            } catch (failure: Exception) {
                staged?.let(DaytessBackup::discard)
                if (failure is CancellationException) throw failure
                failed(failure, l(UiR.string.daytess_could_not_open_backup_check_the_file_and_available_storage))
            } finally { busy = false }
        }
    }
    fun cancelImport() { if (!busy) { prepared?.let(DaytessBackup::discard); prepared = null } }
    fun restore() {
        val backup = prepared ?: return
        if (busy) return
        busy = true; error = null; success = null; phase = l(UiR.string.daytess_preparing_to_restore)
        viewModelScope.launch {
            try {
                DaytessBackup.disconnect(context)
                restartRequired = true
                withContext(NonCancellable + Dispatchers.IO) { DaytessBackup.restore(context, backup, ::progress) }
                success = l(UiR.string.daytess_data_restored)
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                failed(failure, l(UiR.string.daytess_could_not_restore_backup))
            } finally { DaytessBackup.discard(backup); prepared = null; busy = false }
        }
    }
    fun resumeRecovery() {
        if (busy || !DaytessBackup.pending(context)) return
        busy = true; error = null; restartRequired = true; phase = l(UiR.string.daytess_restoring_previous_data)
        viewModelScope.launch {
            try {
                DaytessBackup.disconnect(context)
                withContext(NonCancellable + Dispatchers.IO) { DaytessBackup.recover(context, ::progress) }
                success = l(UiR.string.daytess_restore_complete)
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                failed(failure, l(UiR.string.daytess_could_not_recover_previous_data_free_up_space_and_try_again))
            } finally { busy = false }
        }
    }
    override fun onCleared() { if (!busy) prepared?.let(DaytessBackup::discard); super.onCleared() }
}

@Composable
private fun BackupScreen(model: BackupModel, back: () -> Unit, export: () -> Unit, select: () -> Unit) {
    BackHandler(enabled = model.busy || model.restartRequired, onBack = { if (!model.busy) back() })
    val colors = MaterialTheme.colorScheme
    val pending = DaytessBackup.pending(androidx.compose.ui.platform.LocalContext.current)
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back, enabled = !model.busy && !pending) { Icon(painterResource(UiR.drawable.band_chevron_left), l(UiR.string.daytess_back), Modifier.size(20.dp)) }
                Text(l(UiR.string.daytess_backup), style = MaterialTheme.typography.titleLarge)
            }
            Surface(shape = RoundedCornerShape(28.dp), color = colors.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(painterResource(UiR.drawable.band_sync), null, Modifier.size(32.dp), tint = colors.onPrimaryContainer)
                    Text(l(UiR.string.daytess_keep_your_data_safe), style = MaterialTheme.typography.headlineSmall, color = colors.onPrimaryContainer)
                    Text(l(UiR.string.daytess_history_trips_goals_and_app_settings), style = MaterialTheme.typography.bodyMedium, color = colors.onPrimaryContainer)
                }
            }
            when {
                model.busy -> Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        Text(model.phase.ifBlank { l(UiR.string.daytess_preparing_backup) }, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                model.restartRequired -> {
                    Text(model.error ?: model.success.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                    if (pending) {
                        Button(onClick = model::resumeRecovery) { Text(l(UiR.string.daytess_retry)) }
                        TextButton(onClick = export) { Text(l(UiR.string.daytess_save_previous_backup)) }
                    } else {
                        Text(l(UiR.string.daytess_you_may_need_to_grant_phone_permissions_again), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        Button(onClick = back) { Text(l(UiR.string.daytess_open_app)) }
                    }
                }
                else -> {
                    model.success?.let { Text(it, color = colors.primary, style = MaterialTheme.typography.titleMedium) }
                    model.error?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodyMedium) }
                    BackupAction(l(UiR.string.daytess_save_to_file), l(UiR.string.daytess_choose_a_backup_folder), UiR.drawable.year_download, export)
                    BackupAction(l(UiR.string.daytess_restore_from_file), l(UiR.string.daytess_choose_a_saved_backup), UiR.drawable.band_sync, select)
                    Text(l(UiR.string.daytess_the_backup_contains_personal_data_and_band_connection_keys),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
    model.prepared?.takeIf { !model.busy }?.let { backup ->
        AlertDialog(onDismissRequest = model::cancelImport, shape = RoundedCornerShape(28.dp),
            title = { Text(l(UiR.string.daytess_restore_data), style = MaterialTheme.typography.titleLarge) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(model.filename, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(Instant.parse(backup.date).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", app.openband.ui.DaytessStrings.locale)),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Text(l(UiR.string.daytess_your_current_data_will_be_replaced_we_will_back_it_up_first_your), style = MaterialTheme.typography.bodyMedium)
            } },
            confirmButton = { TextButton(onClick = model::restore) { Text(l(UiR.string.daytess_restore)) } },
            dismissButton = { IconButton(onClick = model::cancelImport) { Icon(painterResource(UiR.drawable.band_close), l(UiR.string.daytess_cancel), Modifier.size(20.dp)) } })
    }
}

@Composable
private fun BackupAction(title: String, subtitle: String, icon: Int, action: () -> Unit) {
    Surface(onClick = action, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(painterResource(icon), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
