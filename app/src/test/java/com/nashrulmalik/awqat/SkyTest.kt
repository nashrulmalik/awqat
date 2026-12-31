package com.nashrulmalik.awqat

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.runtime.key
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.preferences
import com.nashrulmalik.awqat.ui.AwqatRoot
import com.nashrulmalik.awqat.ui.AwqatTheme
import com.nashrulmalik.awqat.ui.Sky
import com.nashrulmalik.awqat.ui.SkyColors
import com.nashrulmalik.awqat.ui.Tab
import com.nashrulmalik.awqat.ui.colors
import com.nashrulmalik.awqat.ui.scheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate

/** The sky behind the pages, which the user can turn off. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "in-w392dp-h850dp-port-xhdpi")
class SkyTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val context: Application = RuntimeEnvironment.getApplication()
    private val date = LocalDate.of(2027, 1, 7)

    private fun settings(city: String = "Yogyakarta", sky: Boolean = true) = Settings(
        Places.all.first { it.name == city }, placeIsGuess = false, autoSilent = true, legend = false, sky = sky,
    ).also { s -> SettingsStore.get(context).update { s } }

    private fun at(prayer: Prayer, minutes: Long): Instant =
        SettingsStore.get(context).flow.value.schedule.day(date).instant(prayer).plusSeconds(minutes * 60)

    private fun draw(name: String): Bitmap {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/screenshots/sky_$name.png").apply { parentFile!!.mkdirs() }.outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    private fun show(name: String, now: Instant, tab: Tab = Tab.TODAY): Bitmap {
        compose.runOnUiThread { compose.activity.setContent { AwqatTheme { key(name) { AwqatRoot(tab, clock = { now }) } } } }
        compose.waitForIdle()
        Thread.sleep(300)
        compose.waitForIdle()
        return draw(name)
    }

    @Test
    fun skyFollowsThePrayerTimes() {
        val s = settings().schedule
        val expected = listOf(
            Prayer.FAJR to (Sky.NIGHT to Sky.FAJR), Prayer.SUNRISE to (Sky.FAJR to Sky.MORNING), Prayer.DHUHR to (Sky.MORNING to Sky.DAY),
            Prayer.ASR to (Sky.DAY to Sky.ASR), Prayer.MAGHRIB to (Sky.ASR to Sky.MAGHRIB), Prayer.ISHA to (Sky.MAGHRIB to Sky.NIGHT),
        )
        for ((prayer, skies) in expected) {
            assertEquals("$prayer", skies, Sky.at(at(prayer, 0).minusSeconds(1), s) to Sky.at(at(prayer, 0), s))
        }
        assertEquals(Sky.NIGHT, Sky.at(date.atStartOfDay(s.day(date).zone).toInstant(), s))
    }

    /** Slowly in the last hour of Fajr and of Maghrib, and in the last two of Asr. */
    @Test
    fun nearsTheNextSky() {
        val s = settings().schedule
        fun late(prayer: Prayer, minutes: Long) = Sky.late(at(prayer, minutes), s)
        for ((end, span) in listOf(Prayer.SUNRISE to 60L, Prayer.MAGHRIB to 120L, Prayer.ISHA to 60L)) {
            assertEquals(0f, late(end, -span), 0.01f)
            assertEquals(0.5f, late(end, -span / 2), 0.02f)
            assertEquals(1f, late(end, -1), 0.03f)
            assertEquals(0f, late(end, 0), 0f)
        }
        for (prayer in listOf(Prayer.DHUHR, Prayer.ASR)) assertEquals(0f, late(prayer, -1), 0f)
        // Everywhere and all year, also where Isha is after midnight or the prayers are close together.
        for (place in Places.all) for (n in 0L until 365 step 30) for (hour in 0L until 24 step 3) {
            val schedule = Settings(place).schedule
            val now = date.plusDays(n).atStartOfDay(place.zone).toInstant().plusSeconds(hour * 3600)
            assertTrue(place.name, Sky.late(now, schedule) in 0f..1f)
        }
    }

    @Test
    fun namesTheTimeItIsNow() {
        val s = settings().schedule
        fun name(at: Instant, dhuha: Boolean = true) = Sky.prayerNow(at, s, dhuha)
        assertEquals(R.string.isha, name(at(Prayer.FAJR, -1)))
        assertEquals(R.string.fajr, name(at(Prayer.FAJR, 0)))
        assertEquals(null, name(at(Prayer.SUNRISE, 5))) // no prayer's time
        assertEquals(R.string.dhuha, name(at(Prayer.SUNRISE, 40)))
        assertEquals(null, name(at(Prayer.SUNRISE, 40), dhuha = false))
        assertEquals(R.string.dhuhr, name(at(Prayer.DHUHR, 0)))
        assertEquals(R.string.jumuah, name(at(Prayer.DHUHR, 24 * 60 + 5))) // the 8th is a Friday
        assertEquals(R.string.maghrib, name(at(Prayer.ISHA, -1)))
    }

    @Test
    fun noVoluntaryPrayersJustAfterSunrise() {
        val s = settings().schedule
        fun just(prayer: Prayer, minutes: Long) = Sky.isJustRisen(at(prayer, minutes), s)
        assertEquals(listOf(false, true, true, false), listOf(-1L, 0L, 14L, 15L).map { just(Prayer.SUNRISE, it) })
        for (prayer in Prayer.entries - Prayer.SUNRISE) assertFalse(just(prayer, 0))
        // Never while Dhuha is already on.
        for (place in Places.all) {
            val schedule = Settings(place).schedule
            for (n in 0L until 365 step 30) schedule.day(date.plusDays(n)).dhuha?.let { assertFalse(place.name, Sky.isJustRisen(it, schedule)) }
        }
        show("risen", at(Prayer.SUNRISE, 5))
        compose.onNode(hasText("Waktu larangan sholat sunnah")).assertExists()
        show("risen_later", at(Prayer.SUNRISE, 20))
        compose.onNode(hasText("Waktu larangan sholat sunnah")).assertDoesNotExist()
    }

    @Test @Config(qualifiers = "ru-w320dp-h740dp-port-xhdpi") fun narrowAfterSunrise() { settings(); show("risen_ru", at(Prayer.SUNRISE, 5)) }

    private fun contrast(a: Color, b: Color) = listOf(a.luminance(), b.luminance()).let { (it.max() + 0.05f) / (it.min() + 0.05f) }

    /** All text on the picture, also where the mosque stands behind it. */
    @Test
    fun textsStandOut() {
        for (sky in Sky.entries) for (dark in listOf(false, true)) {
            for (late in 0..10) textsStandOut(sky, dark, sky.colors(dark, late / 10f))
        }
    }

    private fun textsStandOut(sky: Sky, dark: Boolean, c: SkyColors) {
        for (back in c.card) assertTrue("$sky $dark $back ${contrast(c.content, back)}", contrast(c.content, back) >= 4.5f)
        val behind = c.ink.copy(alpha = 0.55f).compositeOver(c.card.last())
        assertTrue("$sky $dark mosque ${contrast(c.content, behind)}", contrast(c.content, behind) >= 3.5f)
        // The darkest and the lightest secondary text of Material's own schemes.
        for (back in c.page) assertTrue("$sky $dark $back", contrast(if (dark) Color(0xFFC4C6D0) else Color(0xFF44474F), back) >= 4.5f)
    }

    @Test
    fun rowsAndButtonsStandOut() {
        for (sky in Sky.entries) for (dark in listOf(false, true)) {
            val plain = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            val c = sky.scheme(plain, dark)
            fun check(name: String, a: Color, b: Color) = assertTrue("$sky $dark $name ${contrast(a, b)}", contrast(a, b) >= 4.5f)
            check("button", c.onPrimary, c.primary)
            check("pin", c.onTertiary, c.tertiary)
            check("pin line", c.tertiary, c.surfaceContainer)
            check("notice", c.onTertiaryContainer, c.tertiaryContainer)
            for (back in listOf(c.surfaceContainer, c.surfaceContainerHighest, c.secondaryContainer, c.background)) {
                check("text", c.onSurface, back)
                check("small text", c.onSurfaceVariant, back)
            }
            for (back in listOf(c.surfaceContainer, c.background) + sky.colors(dark).page + sky.colors(dark, 1f).page) check("accent", c.primary, back)
            assertEquals(plain.background, c.background)
        }
    }

    private fun day(suffix: String) {
        settings()
        for ((name, now) in listOf(
            "1_fajr" to at(Prayer.FAJR, 10), "2_sunrise" to at(Prayer.SUNRISE, -5), "3_dhuha" to at(Prayer.DHUHR, -160),
            "4_dhuhr" to at(Prayer.DHUHR, 100), "5_asr" to at(Prayer.ASR, 15), "6_sunset" to at(Prayer.MAGHRIB, -6),
            "7_maghrib" to at(Prayer.MAGHRIB, 5), "8_dusk" to at(Prayer.ISHA, -5), "9_night" to at(Prayer.ISHA, 60),
        )) show("$name$suffix", now)
    }

    @Test fun wholeDay() = day("")
    @Test @Config(qualifiers = "in-w392dp-h850dp-port-night-xhdpi") fun wholeDayInTheDark() = day("_dark")
    @Test @Config(qualifiers = "ar-ldrtl-w392dp-h850dp-port-xhdpi") fun inArabic() { settings(); show("ar", at(Prayer.ISHA, 90)) }
    @Test @Config(qualifiers = "de-w360dp-h740dp-port-xhdpi") fun narrow() { settings(); show("de", at(Prayer.ISHA, 5)) }
    @Test @Config(qualifiers = "en-rUS-w360dp-h740dp-port-xhdpi") fun narrowWithAmAndPm() { settings(); show("en", at(Prayer.SUNRISE, 60)) }
    @Test @Config(qualifiers = "in-w1280dp-h800dp-land-mdpi") fun tablet() { settings(); show("tablet", at(Prayer.ASR, 45)) }
    @Test fun otherPages() {
        settings()
        for (tab in Tab.entries - Tab.TODAY) show("page_${tab.name.lowercase()}", at(Prayer.MAGHRIB, 15), tab)
    }

    @Test fun withoutTheSky() { settings(sky = false); show("plain", at(Prayer.ASR, 15)) }

    /** No strip of another colour under the navigation. */
    @Test
    fun navigationReachesTheBottom() {
        settings()
        val bitmap = show("bottom", at(Prayer.ASR, 15))
        assertFalse(compose.activity.window.isNavigationBarContrastEnforced)
        assertEquals(Sky.ASR.scheme(dynamicLightColorScheme(context), false).surfaceContainer, Color(bitmap.getPixel(5, bitmap.height - 3)))
    }

    @Test
    fun plainOnceTurnedOff() {
        assertTrue(Settings(Places.all.first(), placeIsGuess = false).sky)
        settings()
        val sky = show("on", at(Prayer.MAGHRIB, 15), Tab.SETTINGS)
        assertTrue(sky.getPixel(5, 5) != sky.getPixel(5, 900))
        compose.onNode(hasText("Latar langit")).performScrollTo().performClick()
        compose.waitForIdle()
        assertFalse(SettingsStore.get(context).flow.value.sky)
        val plain = draw("off")
        assertEquals(plain.getPixel(5, 5), plain.getPixel(5, 900))
    }

    /** Also for those who had 2.38, which saved that it was off with any other setting. */
    @Test
    fun onAfterAnUpdateAndRemembered() {
        fun stored() = SettingsStore::class.java.getDeclaredConstructor(Context::class.java).apply { isAccessible = true }.newInstance(context)
        context.preferences("settings").edit().remove("skyOn").putBoolean("sky", false).commit()
        assertTrue(stored().flow.value.sky)
        stored().update { it.copy(sky = false) }
        assertFalse(stored().flow.value.sky)
    }
}
