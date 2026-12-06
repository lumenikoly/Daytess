package app.openband.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.openband.api.*

internal data class SleepPhaseColors(val deep: Color, val light: Color, val rem: Color, val awake: Color, val unknown: Color) {
    fun color(phase: SleepPhase?) = when (phase) {
        SleepPhase.DEEP -> deep; SleepPhase.LIGHT -> light; SleepPhase.REM -> rem; SleepPhase.AWAKE -> awake; null -> unknown
    }
}

@Composable
internal fun sleepPhaseColors(): SleepPhaseColors = if (LocalThemeControl.current.dark)
    SleepPhaseColors(Color(0xFFCBB8EF), Color(0xFF95D5EB), Color(0xFFF1ADC9), Color(0xFFF2D18B), Color(0xFFB7B1C5))
else SleepPhaseColors(Color(0xFF76629F), Color(0xFF4C87A6), Color(0xFFB46A91), Color(0xFFA97D37), Color(0xFF9690A3))

@Composable
internal fun PhaseLabel(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Spacer(Modifier.size(6.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SleepPhaseLegend(night: Night) {
    val colors = sleepPhaseColors()
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple(l(R.string.daytess_deep), night.deepMinutes, colors.deep), Triple(l(R.string.daytess_light), night.lightMinutes, colors.light),
            Triple("REM", night.remMinutes, colors.rem), Triple(l(R.string.daytess_awake_0359), night.awakeMinutes, colors.awake))
            .filter { it.second > 0 }.forEach { (label, minutes, color) -> PhaseLabel("${label} · ${duration(minutes)}", color) }
        if (night.stages.any { it.phase == null && !it.awake }) PhaseLabel(l(R.string.daytess_sleep_stages_unavailable), colors.unknown)
    }
}
