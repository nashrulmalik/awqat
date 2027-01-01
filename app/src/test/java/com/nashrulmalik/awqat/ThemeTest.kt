package com.nashrulmalik.awqat

import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.ThemeChoice
import com.nashrulmalik.awqat.data.WidgetTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/** In the real activity, on a phone in dark mode. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36], qualifiers = "in-w392dp-h1300dp-night-xhdpi")
class ThemeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun night() = compose.activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK

    private fun choose(name: String) {
        compose.onNodeWithText("Tema").performScrollTo().performClick()
        compose.onAllNodesWithText(name).onLast().performClick()
        compose.waitForIdle()
    }

    @After
    fun tearDown() {
        SettingsStore.get(compose.activity).update { it.copy(theme = ThemeChoice.SYSTEM) }
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
    }

    @Test
    fun theChoiceOverridesThePhone() {
        assertEquals(Configuration.UI_MODE_NIGHT_YES, night())
        compose.onNodeWithText("Setelan").performClick()
        choose("Terang")
        assertEquals(Configuration.UI_MODE_NIGHT_NO, night())
        assertEquals(ThemeChoice.LIGHT, SettingsStore.get(compose.activity).flow.value.theme)
        // In the row, and for the widgets where they can have a theme. The dialog is closed.
        compose.onAllNodes(hasText("Terang")).assertCountEquals(if (WidgetTheme.isAvailable) 2 else 1)
        choose("Gelap")
        assertEquals(Configuration.UI_MODE_NIGHT_YES, night())

        // The next start of the app applies it again.
        SettingsStore.get(compose.activity).update { it.copy(theme = ThemeChoice.LIGHT) }
        compose.activity.runOnUiThread { AwqatApp::class.java.cast(compose.activity.application)!!.onCreate() }
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.getDefaultNightMode())
    }

    @Test
    fun lightByDayAndDarkByNight() {
        val s = Settings(Places.all.first { it.name == "Yogyakarta" }, placeIsGuess = false, theme = ThemeChoice.SUN)
        val day = s.schedule.day(LocalDate.of(2027, 1, 7))
        for ((prayer, modes) in listOf(
            Prayer.SUNRISE to (AppCompatDelegate.MODE_NIGHT_YES to AppCompatDelegate.MODE_NIGHT_NO),
            Prayer.MAGHRIB to (AppCompatDelegate.MODE_NIGHT_NO to AppCompatDelegate.MODE_NIGHT_YES),
        )) {
            val at = day.instant(prayer)
            assertEquals("$prayer", modes, s.nightMode(at.minusSeconds(1)) to s.nightMode(at))
        }
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, s.nightMode(day.date.atStartOfDay(day.zone).toInstant()))
    }

    /** Where it is day or night at this moment. */
    @Test
    fun followsTheSunOfThePlace() {
        fun placeWith(mode: Int) = Places.all.first { place ->
            val s = Settings(place, placeIsGuess = false, theme = ThemeChoice.SUN)
            listOf(0L, 600L).all { s.nightMode(Instant.now().plusSeconds(it)) == mode }
        }
        val store = SettingsStore.get(compose.activity)
        store.update { it.copy(place = placeWith(AppCompatDelegate.MODE_NIGHT_NO)) }
        compose.onNodeWithText("Setelan").performClick()
        choose("Siang terang, malam gelap")
        assertEquals(ThemeChoice.SUN, store.flow.value.theme)
        assertEquals(Configuration.UI_MODE_NIGHT_NO, night())
        store.update { it.copy(place = placeWith(AppCompatDelegate.MODE_NIGHT_YES)) }
        compose.waitForIdle()
        assertEquals(Configuration.UI_MODE_NIGHT_YES, night())
    }
}
