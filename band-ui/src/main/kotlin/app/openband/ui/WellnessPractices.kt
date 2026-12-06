package app.openband.ui

import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openband.api.*
import java.time.LocalDate
import kotlin.math.*
import kotlinx.coroutines.delay

@Composable
internal fun VitalityCard(days: List<BandDay>, end: LocalDate) {
    val colors = categoryColors(Category.ACTIVITY)
    val week = (0L..6L).map { offset -> days.find { it.date == end.minusDays(6 - offset) } }
    val score = week.lastOrNull()?.vitality?.score
    var explained by remember { mutableStateOf(false) }
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(end, score) { appeared = true }
    val progress by animateFloatAsState(if (appeared) ((score ?: 0) / 100f).coerceIn(0f, 1f) else 0f,
        tween(1000, easing = FastOutSlowInEasing), label = "Vitality ring")
    val uri = LocalUriHandler.current
    if (score == null && week.none { it?.vitality?.gained != null }) Surface(onClick = { explained = true },
        shape = DaytessSpace.metric, color = colors.surface) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.band_activity_running), null, Modifier.size(22.dp), tint = colors.text)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(l(R.string.daytess_vitality), style = MaterialTheme.typography.titleSmall, color = colors.text)
                Text(l(R.string.daytess_no_data_yet), style = MaterialTheme.typography.bodySmall, color = colors.text)
            }
            WellnessInfoGlyph(l(R.string.daytess_about_vitality))
        }
    } else HistoryCard(colors) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(l(R.string.daytess_vitality), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = colors.text)
            IconButton(onClick = { explained = true }, modifier = Modifier.size(44.dp)) {
                WellnessInfoGlyph(l(R.string.daytess_about_vitality))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(112.dp).semantics { contentDescription = score?.let { l(R.string.daytess_vitality_1_points_over_7_days_goal_100, it) } ?: l(R.string.daytess_vitality_no_data_yet) }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 8.dp.toPx()
                    val inset = stroke / 2
                    val bounds = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                    drawArc(colors.medium.copy(alpha = .22f), -90f, 360f, false, Offset(inset, inset), bounds, style = Stroke(stroke, cap = StrokeCap.Round))
                    drawArc(Brush.sweepGradient(listOf(colors.medium, colors.accent, colors.medium)), -90f, 360f * progress,
                        false, Offset(inset, inset), bounds, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(score?.toString() ?: "—", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp, letterSpacing = (-1).sp), color = colors.text)
                    Text(l(R.string.daytess_out_of_100), style = MaterialTheme.typography.labelSmall, color = colors.text)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(l(R.string.daytess_points_by_day), style = MaterialTheme.typography.labelSmall, color = colors.text)
                val largest = week.mapNotNull { it?.vitality?.gained }.maxOrNull()?.coerceAtLeast(1) ?: 1
                Row(Modifier.fillMaxWidth().height(40.dp).semantics {
                    contentDescription = week.mapIndexed { index, day -> "${end.minusDays(6L - index).format(dateText)}: ${day?.vitality?.gained?.let { l(R.string.daytess_text_1_points, it) } ?: l(R.string.daytess_no_record)}" }.joinToString()
                }, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                    week.forEach { day ->
                        val earned = day?.vitality?.gained
                        Box(Modifier.weight(1f).height(if (earned == null) 3.dp else max(3f, earned.toFloat() / largest * 40).dp)
                            .clip(CircleShape).background(if (earned == null) colors.medium.copy(alpha = .25f) else colors.accent.copy(alpha = .75f)))
                    }
                }
                Text(when { score == null -> l(R.string.daytess_sync_your_band_this_feature_is_not_available_on_all_models)
                    score >= 100 -> l(R.string.daytess_weekly_goal_reached)
                    else -> l(R.string.daytess_points_for_movement_nand_workouts) }, style = MaterialTheme.typography.bodySmall, color = colors.text)
            }
        }
    }
    if (explained) HomeSheet(l(R.string.daytess_vitality), { explained = false }) {
        Text(l(R.string.daytess_points_for_movement), style = MaterialTheme.typography.titleLarge)
        Text(l(R.string.daytess_your_band_uses_heart_rate_and_activity_intensity_xiaomi_s_target), style = MaterialTheme.typography.bodyMedium)
        if (week.any { it?.travelId != null }) Text(l(R.string.daytess_the_band_s_score_also_includes_travel_days), style = MaterialTheme.typography.bodySmall)
        Text(l(R.string.daytess_who_guidance_for_adults_150_300_minutes_of_moderate_activity_or_7),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = { uri.openUri("https://www.mi.com/uk/support/faq/details/KA-231464/") }) { Text(l(R.string.daytess_more_on_xiaomi_s_website)) }
    }
}

@Composable
internal fun WellnessTools(state: BandScreenState, goals: () -> Unit, device: () -> Unit,
                           setSetting: (BandSetting, Boolean) -> Unit, breathe: () -> Unit) {
    val colors = categoryColors(Category.DEVICE)
    Text(l(R.string.daytess_everyday_settings), style = MaterialTheme.typography.titleLarge)
    Surface(shape = DaytessSpace.metric, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            WellnessToolRow(R.drawable.band_stress, l(R.string.daytess_take_a_breath), l(R.string.daytess_breathing_5_minutes), colors, breathe)
            WellnessToolRow(R.drawable.band_dashboard, l(R.string.daytess_daily_goals_0654), l(R.string.daytess_text_1_steps_2_kcal_3_h, number(state.goals.steps.toLong()), state.goals.kcal, state.goals.standing), colors, goals)
            listOf(BandSetting.MOVE_REMINDERS to l(R.string.daytess_move_hours_0335), BandSetting.STRESS_REMINDERS to l(R.string.daytess_stress_break)).forEach { (setting, title) ->
                val checked = state.status.settings[setting]
                val enabled = (state.status.connection == Connection.READY || state.status.source == DEMO_SOURCE) && state.status.busy == null && !state.awaitingSync
                if (checked != null) Row(Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .toggleable(checked, enabled = enabled, role = Role.Switch) { setSetting(setting, it) }, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(if (setting == BandSetting.MOVE_REMINDERS) R.drawable.band_activity_running else R.drawable.band_stress), null,
                        Modifier.size(21.dp), tint = colors.accent)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(title, style = MaterialTheme.typography.bodyMedium)
                        Text(if (enabled) l(R.string.daytess_your_band_will_remind_you) else l(R.string.daytess_connect_your_band), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SoftToggle(checked, null, enabled)
                } else WellnessToolRow(R.drawable.band_watch, title, l(R.string.daytess_band_settings), colors, device)
            }
        }
    }
}

@Composable
private fun WellnessToolRow(icon: Int, title: String, subtitle: String, colors: MetricColors, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(DaytessSpace.softControl).clickable(role = Role.Button, onClick = action)
        .heightIn(min = 66.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(icon), null, Modifier.size(21.dp), tint = colors.accent)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.size(16.dp), tint = colors.text)
    }
}

@Composable
internal fun BreathingPractice(dismiss: () -> Unit) {
    val colors = categoryColors(Category.STRESS)
    var running by rememberSaveable { mutableStateOf(false) }
    var elapsed by rememberSaveable { mutableLongStateOf(0L) }
    val complete = elapsed >= 300_000
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        val origin = SystemClock.elapsedRealtime() - elapsed
        while (elapsed < 300_000) {
            elapsed = (SystemClock.elapsedRealtime() - origin).coerceAtMost(300_000)
            delay(100)
        }
        running = false
    }
    val phase = elapsed % 10_000 / 10_000f
    val swell = if (complete) 0f else ((1 - cos(phase * 2 * PI)) / 2).toFloat()
    val scale by animateFloatAsState(.68f + swell * .32f, tween(110, easing = LinearEasing), label = "Gentle breath")
    HomeSheet(l(R.string.daytess_calm_breathing), dismiss) {
        Box(Modifier.fillMaxWidth().height(215.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(200.dp)) {
                val radius = size.minDimension * .43f
                drawCircle(Brush.radialGradient(listOf(colors.medium.copy(alpha = .4f), Color.Transparent)), radius)
                drawCircle(colors.medium.copy(alpha = .15f), radius * .95f, style = Stroke(1.dp.toPx()))
                drawCircle(Brush.radialGradient(listOf(colors.surface, colors.medium), center - Offset(radius * .2f, radius * .25f), radius * 1.8f), radius * scale)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(when { complete -> l(R.string.daytess_done); !running -> l(R.string.daytess_take_your_time); phase < .5f -> l(R.string.daytess_breathe_in); else -> l(R.string.daytess_breathe_out) },
                    style = MaterialTheme.typography.headlineSmall, color = colors.text)
                val left = (300_000 - elapsed + 999) / 1000
                Text("${left / 60}:${(left % 60).toString().padStart(2, '0')}", style = MaterialTheme.typography.labelMedium, color = colors.text)
            }
        }
        Text(l(R.string.daytess_breathe_gently_if_this_pace_feels_uncomfortable_follow_your_own_r),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = { if (complete) elapsed = 0; running = !running }, shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.surface), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(when { complete -> l(R.string.daytess_try_again); running -> l(R.string.daytess_pause); elapsed > 0 -> l(R.string.daytess_resume); else -> l(R.string.daytess_start_0665) })
        }
    }
}
