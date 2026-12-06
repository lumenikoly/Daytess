package app.openband.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import java.util.Locale

/** Resource access shared by Compose, analytics copy and background operations. */
object DaytessStrings {
    @Volatile private var context: Context? = null
    @Volatile private var cached: Pair<Locale, Resources>? = null

    fun initialize(context: Context) {
        this.context = context.applicationContext ?: context
        cached = null
    }

    val locale: Locale get() = if (Locale.getDefault().language == "ru") Locale.forLanguageTag("ru") else Locale.ENGLISH

    internal fun resources(): Resources {
        val selected = locale
        cached?.takeIf { it.first == selected }?.let { return it.second }
        val app = checkNotNull(context) { "DaytessStrings must be initialized before reading app text" }
        val config = Configuration(app.resources.configuration).apply { setLocale(selected) }
        return app.createConfigurationContext(config).resources.also { cached = selected to it }
    }
}

fun l(@StringRes id: Int, vararg args: Any?): String =
    if (args.isEmpty()) DaytessStrings.resources().getString(id) else DaytessStrings.resources().getString(id, *args)

internal class LanguageControl(val selected: String, val select: (String) -> Unit)
internal val LocalLanguageControl = androidx.compose.runtime.staticCompositionLocalOf { LanguageControl("default", {}) }
