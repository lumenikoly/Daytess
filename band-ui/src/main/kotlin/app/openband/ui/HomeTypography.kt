package app.openband.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontVariation

/** Upright, substantial display weights from the existing bundled Cyrillic family. */
@OptIn(ExperimentalTextApi::class)
internal val dayGreetingFont = FontFamily(listOf(600, 700).map { weight ->
    Font(R.font.manrope, weight = FontWeight(weight), style = FontStyle.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
})
