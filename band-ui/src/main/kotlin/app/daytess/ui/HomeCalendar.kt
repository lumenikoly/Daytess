package app.daytess.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

@Composable
internal fun HomeDatePicker(date: LocalDate, dismiss: () -> Unit, read: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val latest = YearMonth.from(today)
    val earliest = YearMonth.of(1900, 1)
    var monthIndex by rememberSaveable { mutableIntStateOf(date.year * 12 + date.monthValue - 1) }
    val month = YearMonth.of(monthIndex / 12, monthIndex % 12 + 1)
    var years by rememberSaveable { mutableStateOf(false) }
    var yearStart by rememberSaveable { mutableIntStateOf(date.year / 12 * 12) }
    val scheme = MaterialTheme.colorScheme
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.widthIn(max = 352.dp).fillMaxWidth(.94f),
            shape = DaytessSpace.metric, color = scheme.surface, shadowElevation = 8.dp) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp).animateContentSize(tween(200)),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (years) yearStart -= 12 else monthIndex-- },
                        enabled = if (years) yearStart > 1900 else month > earliest) {
                        Icon(painterResource(R.drawable.band_chevron_left),
                            if (years) l(R.string.daytess_previous_years) else l(R.string.daytess_previous_month), Modifier.size(20.dp))
                    }
                    TextButton(onClick = { years = !years }, shape = CircleShape, modifier = Modifier.weight(1f)) {
                        Text(if (years) yearStart.coerceAtLeast(1900).toString() + " — " + minOf(yearStart + 11, today.year)
                            else month.month.getDisplayName(TextStyle.FULL_STANDALONE, appLocale)
                                .replaceFirstChar { it.uppercase() } + " " + month.year,
                            style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                    }
                    IconButton(onClick = { if (years) yearStart += 12 else monthIndex++ },
                        enabled = if (years) yearStart + 12 <= today.year else month < latest) {
                        Icon(painterResource(R.drawable.band_arrow_forward),
                            if (years) l(R.string.daytess_next_years) else l(R.string.daytess_next_month), Modifier.size(20.dp))
                    }
                }
                if (years) {
                    repeat(4) { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(3) { column ->
                                val year = yearStart + row * 3 + column
                                val allowed = year in 1900..today.year
                                val current = year == month.year
                                Box(Modifier.weight(1f).clip(CircleShape)
                                    .background(if (current) scheme.primaryContainer else Color.Transparent)
                                    .clickable(enabled = allowed, role = Role.Button) {
                                        val next = minOf(YearMonth.of(year, month.monthValue), latest)
                                        monthIndex = next.year * 12 + next.monthValue - 1
                                        years = false
                                    }.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                                    Text(year.toString(), style = MaterialTheme.typography.labelLarge,
                                        color = if (!allowed) scheme.onSurface.copy(alpha = .3f)
                                        else if (current) scheme.onPrimaryContainer else scheme.onSurface)
                                }
                            }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth()) {
                        listOf(l(R.string.daytess_mon), l(R.string.daytess_tue), l(R.string.daytess_wed), l(R.string.daytess_thu), l(R.string.daytess_fri), l(R.string.daytess_sat), l(R.string.daytess_sun)).forEach { label ->
                            Box(Modifier.weight(1f).height(25.dp), contentAlignment = Alignment.Center) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                            }
                        }
                    }
                    AnimatedContent(targetState = month, label = "Calendar month",
                        transitionSpec = { fadeIn(tween(160)).togetherWith(fadeOut(tween(120))) }) { shown ->
                        val offset = shown.atDay(1).dayOfWeek.value - 1
                        val rows = (offset + shown.lengthOfMonth() + 6) / 7
                        Column(Modifier.fillMaxWidth()) {
                            repeat(rows) { row ->
                                Row(Modifier.fillMaxWidth()) {
                                    repeat(7) { column ->
                                        val number = row * 7 + column - offset + 1
                                        if (number !in 1..shown.lengthOfMonth()) {
                                            Spacer(Modifier.weight(1f).height(40.dp))
                                        } else {
                                            val value = shown.atDay(number)
                                            val chosen = value == date
                                            val allowed = value <= today
                                            Box(Modifier.weight(1f).heightIn(min = 40.dp).clip(CircleShape)
                                                .clickable(enabled = allowed, role = Role.Button) { read(value) }
                                                .semantics {
                                                    selected = chosen
                                                    contentDescription = value.format(dateText) + " " + value.year
                                                }, contentAlignment = Alignment.Center) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Box(Modifier.size(34.dp).background(
                                                        if (chosen) scheme.primary else Color.Transparent, CircleShape),
                                                        contentAlignment = Alignment.Center) {
                                                        Text(number.toString(), style = MaterialTheme.typography.labelLarge,
                                                            color = when {
                                                                chosen -> scheme.onPrimary
                                                                !allowed -> scheme.onSurface.copy(alpha = .28f)
                                                                else -> scheme.onSurface
                                                            })
                                                    }
                                                    Box(Modifier.size(3.dp).background(
                                                        if (value == today && !chosen) scheme.primary else Color.Transparent, CircleShape))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ActionIcon(R.drawable.band_close, l(R.string.daytess_close_calendar), dismiss)
                    TextButton(onClick = { read(today) }, shape = CircleShape) { Text(l(R.string.daytess_today_0120)) }
                }
            }
        }
    }
}
