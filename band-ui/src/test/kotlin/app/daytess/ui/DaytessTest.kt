package app.daytess.ui

import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Use the same localized resources as the app, independent of the build machine. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ru")
abstract class DaytessTest {
    private lateinit var previousLocale: Locale

    @Before fun initializeStrings() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("ru"))
        DaytessStrings.initialize(RuntimeEnvironment.getApplication())
    }

    @After fun restoreLocale() {
        Locale.setDefault(previousLocale)
    }
}
