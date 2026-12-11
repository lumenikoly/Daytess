package app.daytess.android

import android.content.SharedPreferences
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.daytess.ui.DeviceSettingsTheme
import app.daytess.ui.DeviceSettingsTime
import app.daytess.ui.DeviceSettingsToggle
import app.daytess.ui.DeviceSettingsNotice
import app.daytess.ui.l
import app.daytess.ui.R as UiR
import java.time.LocalTime
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.util.DaytessNotificationQuietHours as Quiet

class BandQuietHoursActivity : AbstractGBActivity() {
    private var revision by mutableIntStateOf(0)
    private val demo by lazy { BuildConfig.DEBUG && BuildConfig.DAYTESS_DEMO && intent.getBooleanExtra("demo", false) }
    private val prefs: SharedPreferences by lazy {
        if (demo) getSharedPreferences("daytess_demo_quiet_hours", 0) else GBApplication.getPrefs().preferences
    }
    override fun onResume() { super.onResume(); revision++ }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        supportActionBar?.hide()
        setContentView(ComposeView(this).apply { setContent { DeviceSettingsTheme {
            val version = revision
            var editTime by remember { mutableStateOf<String?>(null) }
            var changed by remember { mutableStateOf(false) }
            val schedule = prefs.getBoolean(Quiet.SCHEDULE, false)
            val start = Quiet.start(prefs)
            val end = Quiet.end(prefs)
            fun toggle(key: String, enabled: Boolean) {
                prefs.edit().putBoolean(key, enabled).apply()
                revision++
                changed = true
                app.daytess.ui.showSettingsFeedback(this@BandQuietHoursActivity)
            }
            val colors = MaterialTheme.colorScheme
            Surface(Modifier.fillMaxSize(), color = colors.background) {
                Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { finish() }) { Icon(painterResource(UiR.drawable.band_chevron_left), l(UiR.string.daytess_back), Modifier.size(20.dp)) }
                        Text(l(UiR.string.daytess_quiet_title), style = MaterialTheme.typography.titleLarge)
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(colors.primaryContainer, colors.secondaryContainer)), RoundedCornerShape(28.dp))
                            .padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(painterResource(UiR.drawable.band_nights_stay), null, Modifier.size(38.dp), tint = colors.onPrimaryContainer)
                            Text(l(UiR.string.daytess_quiet_intro), style = MaterialTheme.typography.titleMedium, color = colors.onPrimaryContainer)
                        }
                        if (demo) DeviceSettingsNotice(l(UiR.string.daytess_settings_preview), l(UiR.string.daytess_settings_demo_detail))
                        else DeviceSettingsNotice(l(UiR.string.daytess_settings_phone), l(if (changed) UiR.string.daytess_settings_phone_saved else UiR.string.daytess_settings_phone_detail))
                        QuietToggle(l(UiR.string.daytess_quiet_now), prefs.getBoolean(Quiet.NOW, false), { toggle(Quiet.NOW, it) })
                        Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceContainer) {
                            Column {
                                QuietToggle(l(UiR.string.daytess_quiet_schedule), schedule, { toggle(Quiet.SCHEDULE, it) })
                                if (schedule) {
                                    Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        listOf(Triple(Quiet.START, start, UiR.string.daytess_quiet_from), Triple(Quiet.END, end, UiR.string.daytess_quiet_until)).forEach { (key, time, label) ->
                                            Surface(onClick = { editTime = key }, shape = RoundedCornerShape(18.dp), color = colors.primaryContainer.copy(alpha = .55f), modifier = Modifier.weight(1f)) {
                                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(l(label), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                                    Text("%02d:%02d".format(time.hour, time.minute), style = MaterialTheme.typography.headlineSmall)
                                                }
                                            }
                                        }
                                    }
                                    if (start == end) Text(l(UiR.string.daytess_quiet_all_day), Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp), style = MaterialTheme.typography.labelMedium, color = colors.primary)
                                }
                            }
                        }
                        QuietToggle(l(UiR.string.daytess_quiet_follow_phone), prefs.getBoolean(Quiet.FOLLOW_PHONE, false), { toggle(Quiet.FOLLOW_PHONE, it) })
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
            editTime?.let { timeKey -> key(timeKey) {
                var time by remember { mutableStateOf(if (timeKey == Quiet.START) start else end) }
                AlertDialog(onDismissRequest = { editTime = null }, shape = RoundedCornerShape(28.dp),
                    title = { Text(l(if (timeKey == Quiet.START) UiR.string.daytess_quiet_from else UiR.string.daytess_quiet_until)) },
                    text = { DeviceSettingsTime(time.hour, time.minute, { time = time.withHour(it) }, { time = time.withMinute(it) }) },
                    confirmButton = { TextButton(onClick = {
                        prefs.edit().putString(timeKey, time.toString()).apply()
                        revision++
                        changed = true
                        app.daytess.ui.showSettingsFeedback(this@BandQuietHoursActivity)
                        editTime = null
                    }) { Text(l(UiR.string.daytess_done)) } },
                    dismissButton = { TextButton(onClick = { editTime = null }) { Text(l(UiR.string.daytess_cancel)) } })
            } }
        } } })
    }
}

@Composable private fun QuietToggle(title: String, checked: Boolean, change: (Boolean) -> Unit) {
    Surface(onClick = { change(!checked) }, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            DeviceSettingsToggle(checked, change, true, title)
        }
    }
}
