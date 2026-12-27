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
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.ThemeChoice
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
        compose.onAllNodes(hasText("Terang")).assertCountEquals(1) // still in the settings, now closed
        choose("Gelap")
        assertEquals(Configuration.UI_MODE_NIGHT_YES, night())

        // The next start of the app applies it again.
        SettingsStore.get(compose.activity).update { it.copy(theme = ThemeChoice.LIGHT) }
        compose.activity.runOnUiThread { AwqatApp::class.java.cast(compose.activity.application)!!.onCreate() }
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.getDefaultNightMode())
    }
}
