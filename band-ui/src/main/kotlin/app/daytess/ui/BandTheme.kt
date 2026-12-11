package app.daytess.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.core.view.WindowCompat
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object DaytessSpace {
    val page = 20.dp
    val gap = 12.dp
    val section = 24.dp
    val card = RoundedCornerShape(8.dp)
    val hero = RoundedCornerShape(topStart = 8.dp, topEnd = 26.dp, bottomEnd = 8.dp, bottomStart = 8.dp)
    val control = RoundedCornerShape(5.dp)
    val summary = RoundedCornerShape(28.dp)
    val metric = RoundedCornerShape(24.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val softControl = RoundedCornerShape(16.dp)
    val summaryValue = 44.sp
    val metricValue = 28.sp
}

internal data class MetricColors(val surface: Color, val medium: Color, val accent: Color, val text: Color)
internal enum class Category { ACTIVITY, SLEEP, PULSE, OXYGEN, STRESS, DEVICE }
private val LocalDark = staticCompositionLocalOf { false }
internal val LocalSheetContent = staticCompositionLocalOf { false }
internal class ThemeControl(val dark: Boolean, val toggle: () -> Unit, val followSystem: () -> Unit)
internal val LocalThemeControl = staticCompositionLocalOf { ThemeControl(false, {}, {}) }

@Composable
internal fun categoryColors(category: Category): MetricColors = if (LocalDark.current) when (category) {
    Category.ACTIVITY -> MetricColors(Color(0xFF4A5C40), Color(0xFF9EB68A), Color(0xFFC2DEA8), Color(0xFFEDF5E6))
    Category.SLEEP -> MetricColors(Color(0xFF57506E), Color(0xFFB5A1D5), Color(0xFFD9C7F4), Color(0xFFF4EDFF))
    Category.PULSE -> MetricColors(Color(0xFF6B4C50), Color(0xFFD1A2A2), Color(0xFFF5C4BB), Color(0xFFFFE6E2))
    Category.OXYGEN -> MetricColors(Color(0xFF3D596B), Color(0xFF8DB9D4), Color(0xFFB8DBF4), Color(0xFFE0F2FF))
    Category.STRESS -> MetricColors(Color(0xFF66593C), Color(0xFFC6AE79), Color(0xFFF0D8A5), Color(0xFFFFF0D0))
    Category.DEVICE -> MetricColors(Color(0xFF4C586B), Color(0xFFA6B8D0), Color(0xFFD0DEF1), Color(0xFFF0F5FF))
} else when (category) {
    Category.ACTIVITY -> MetricColors(Color(0xFFE1EED4), Color(0xFFA8C491), Color(0xFF557340), Color(0xFF3D552E))
    Category.SLEEP -> MetricColors(Color(0xFFE3E1F5), Color(0xFFB8AEDF), Color(0xFF7465A2), Color(0xFF514575))
    Category.PULSE -> MetricColors(Color(0xFFF6DFDB), Color(0xFFDCA29A), Color(0xFFA66C66), Color(0xFF784741))
    Category.OXYGEN -> MetricColors(Color(0xFFDDEBF5), Color(0xFFA4C7E0), Color(0xFF577D9A), Color(0xFF3B5C74))
    Category.STRESS -> MetricColors(Color(0xFFF6E8C9), Color(0xFFD7BF85), Color(0xFF9B824B), Color(0xFF69532D))
    Category.DEVICE -> MetricColors(Color(0xFFE8EBF0), Color(0xFFB9C2CF), Color(0xFF64748B), Color(0xFF475569))
}

internal fun Metric.category() = when (this) {
    Metric.STEPS, Metric.ENERGY, Metric.STANDING -> Category.ACTIVITY
    Metric.SLEEP -> Category.SLEEP
    Metric.PULSE -> Category.PULSE
    Metric.OXYGEN -> Category.OXYGEN
    Metric.STRESS -> Category.STRESS
}

@Composable
internal fun insightGradientColors(): List<Color> = if (LocalDark.current) listOf(
    Color(0xFF594C75), Color(0xFF405E78), Color(0xFF72505E), Color(0xFF765A4A)
) else listOf(Color(0xFFE1DDF9), Color(0xFFD8E9FC), Color(0xFFF4DDEA), Color(0xFFFCE4D5))

@Composable
internal fun insightGradient(): Brush = Brush.linearGradient(insightGradientColors())

@Composable
internal fun categoryGradient(category: Category): Brush {
    val colors = categoryColors(category)
    return Brush.linearGradient(listOf(colors.surface, lerp(colors.surface, MaterialTheme.colorScheme.surface, .65f)))
}

@OptIn(ExperimentalTextApi::class)
private val manrope = FontFamily(listOf(400, 500, 600, 700).map { weight ->
    Font(R.font.manrope, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
})

@Composable
internal fun BandTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val preview = LocalInspectionMode.current
    val prefs = remember(context, preview) { if (preview) null else context.getSharedPreferences("daytess_appearance", 0) }
    var mode by remember(prefs) { mutableStateOf(prefs?.getString("theme", "system") ?: "system") }
    val systemDark = isSystemInDarkTheme()
    val dark = when (mode) { "dark" -> true; "light" -> false; else -> systemDark }
    fun setMode(value: String) {
        if (mode == value) return
        prefs?.edit()?.putString("theme", value)?.apply()
        mode = value
        if (!preview) showSettingsFeedback(context)
    }
    val controls = ThemeControl(dark, { setMode(if (dark) "light" else "dark") }, { setMode("system") })
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (context as? android.app.Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFFD2BDEE), onPrimary = Color(0xFF38244E), primaryContainer = Color(0xFF453457),
        onPrimaryContainer = Color(0xFFEBDDFB), secondaryContainer = Color(0xFF393043),
        onSecondaryContainer = Color(0xFFE7DCF2), background = Color(0xFF1E1B25),
        surface = Color(0xFF383342), surfaceContainer = Color(0xFF383342),
        surfaceContainerHigh = Color(0xFF494152), surfaceVariant = Color(0xFF494152),
        onSurface = Color(0xFFF1ECF5), onSurfaceVariant = Color(0xFFD8D0E1),
        outline = Color(0xFF93899F), outlineVariant = Color(0xFF423A4D),
        error = Color(0xFFF3B5B1), errorContainer = Color(0xFF542B30), onErrorContainer = Color(0xFFFFDAD6)
    ) else lightColorScheme(
        primary = Color(0xFF6A518F), onPrimary = Color.White, primaryContainer = Color(0xFFE9E1F7),
        onPrimaryContainer = Color(0xFF4C3D67), secondaryContainer = Color(0xFFF1ECFA),
        onSecondaryContainer = Color(0xFF4C3D67), background = Color(0xFFFAF9FC),
        surface = Color.White, surfaceContainer = Color(0xFFF7F5FA), surfaceContainerHigh = Color(0xFFF3F1F7),
        surfaceVariant = Color(0xFFF3F1F7), onSurface = Color(0xFF272431),
        onSurfaceVariant = Color(0xFF625D6B), outline = Color(0xFF746E7C), outlineVariant = Color(0xFFE8E4EE),
        error = Color(0xFF9B343A), errorContainer = Color(0xFFFBE4E4), onErrorContainer = Color(0xFF79262B)
    )
    val base = Typography()
    fun TextStyle.brand(size: Int? = null, weight: FontWeight? = null) = copy(
        fontFamily = manrope, fontSize = size?.sp ?: fontSize, fontWeight = weight ?: fontWeight,
        fontFeatureSettings = "tnum", letterSpacing = 0.sp
    )
    val typography = Typography(
        displaySmall = base.displaySmall.brand(36, FontWeight.Bold),
        headlineLarge = base.headlineLarge.brand(32, FontWeight.Bold),
        headlineMedium = base.headlineMedium.brand(28, FontWeight.Bold),
        headlineSmall = base.headlineSmall.brand(24, FontWeight.SemiBold),
        titleLarge = base.titleLarge.brand(21, FontWeight.Bold),
        titleMedium = base.titleMedium.brand(16, FontWeight.SemiBold),
        titleSmall = base.titleSmall.brand(14, FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.brand(16), bodyMedium = base.bodyMedium.brand(14), bodySmall = base.bodySmall.brand(12),
        labelLarge = base.labelLarge.brand(14, FontWeight.SemiBold),
        labelMedium = base.labelMedium.brand(12, FontWeight.Medium), labelSmall = base.labelSmall.brand(11, FontWeight.Medium)
    )
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = scheme, typography = typography,
            shapes = Shapes(extraSmall = DaytessSpace.control, small = DaytessSpace.control,
                medium = DaytessSpace.control, large = DaytessSpace.card, extraLarge = DaytessSpace.hero),
        ) {
            CompositionLocalProvider(LocalContentColor provides scheme.onSurface, LocalThemeControl provides controls, content = content)
        }
    }
}

@Composable
internal fun Panel(title: String, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val body: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(DaytessSpace.gap)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
    HorizontalDivider()
    if (onClick == null) body()
    else Surface(onClick = onClick, color = Color.Transparent, content = body)
}

@Composable
internal fun DetailScreen(title: String, backLabel: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = back)
    Scaffold { insets ->
        Column(Modifier.fillMaxSize().padding(insets).imePadding().verticalScroll(rememberScrollState())
            .padding(DaytessSpace.page), verticalArrangement = Arrangement.spacedBy(DaytessSpace.gap)) {
            LinkAction(backLabel, onClick = back)
            Text(title, style = MaterialTheme.typography.headlineLarge)
            content()
        }
    }
}
