package app.daytess.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import java.util.Locale

/** Resource access shared by Compose, analytics copy and background operations. */
object DaytessStrings {
    private val russian = Locale.forLanguageTag("ru")
    @Volatile private var localized: Map<Locale, Resources> = emptyMap()

    fun initialize(context: Context) {
        val app = context.applicationContext ?: context
        localized = listOf(russian, Locale.ENGLISH).associateWith { language ->
            val config = Configuration(app.resources.configuration).apply { setLocale(language) }
            app.createConfigurationContext(config).resources
        }
    }

    val locale: Locale get() = if (Locale.getDefault().language == "ru") russian else Locale.ENGLISH

    internal fun resources(): Resources = checkNotNull(localized[locale]) {
        "DaytessStrings must be initialized before reading app text"
    }
}

fun l(@StringRes id: Int, vararg args: Any?): String =
    if (args.isEmpty()) DaytessStrings.resources().getString(id) else DaytessStrings.resources().getString(id, *args)

internal class LanguageControl(val selected: String, val select: (String) -> Unit)
internal val LocalLanguageControl = androidx.compose.runtime.staticCompositionLocalOf { LanguageControl("default", {}) }
