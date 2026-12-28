package com.nashrulmalik.awqat

import androidx.compose.ui.text.font.FontFamily
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.nameIn
import com.nashrulmalik.awqat.ui.typographyFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.awt.Font
import java.io.File
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FontTest {
    private val fonts = listOf("regular", "medium", "semibold").map {
        Font.createFont(Font.TRUETYPE_FONT, File("src/main/res/font/google_sans_$it.ttf"))
    }

    /** Otherwise a single letter of a title would be in another font. */
    @Test fun everyTitleIsInTheFont() {
        for (language in listOf("ar", "de", "en", "es", "fa", "fr", "id", "it", "ms", "pt", "ru", "sw", "tr", "yo")) {
            val locale = Locale.forLanguageTag(language)
            assertNotEquals(language, typographyFor("ja").displayMedium, typographyFor(language).displayMedium)
            val context = RuntimeEnvironment.getApplication().run {
                createConfigurationContext(android.content.res.Configuration(resources.configuration).apply { setLocale(locale) })
            }
            val texts = Places.all.map { it.nameIn(locale) } + R.string::class.java.fields.map { context.getString(it.getInt(null)) }
                .filter { it.length < 40 }
            for (font in fonts) {
                val missing = texts.flatMap { it.toList() }.filter { !it.isWhitespace() && !it.isSurrogate() && !font.canDisplay(it) }
                assertEquals(language, emptySet<Char>(), missing.toSet())
            }
        }
    }

    @Test fun otherScriptsKeepTheSystemFont() {
        for (language in listOf("bn", "hi", "ja", "ko", "ur", "zh")) {
            assertEquals(FontFamily.SansSerif, typographyFor(language).displayMedium.fontFamily)
        }
    }
}
