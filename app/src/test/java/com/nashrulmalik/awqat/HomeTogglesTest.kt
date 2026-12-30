package com.nashrulmalik.awqat

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.runtime.key
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.ui.AwqatRoot
import com.nashrulmalik.awqat.ui.AwqatTheme
import com.nashrulmalik.awqat.ui.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.io.File
import java.time.LocalDate

/** The icons for each prayer, which can be on the Today page or in the settings. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "in-w392dp-h850dp-port-xhdpi")
class HomeTogglesTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val context: Application = RuntimeEnvironment.getApplication()
    private val store get() = SettingsStore.get(context)
    private val plain = Settings(Places.all.first { it.name == "Yogyakarta" }, placeIsGuess = false, notice = true, autoSilent = true)
    private val bells = isToggleable() and hasContentDescription("Notifikasi waktu sholat · ", substring = true)
    private val silences = isToggleable() and hasContentDescription("Senyapkan ponsel saat ", substring = true)

    @Before
    fun allowAlarms() = ShadowAlarmManager.setCanScheduleExactAlarms(true)

    private fun show(tab: Tab) {
        val now = store.flow.value.schedule.day(LocalDate.of(2027, 1, 7)).instant(Prayer.DHUHR).plusSeconds(6000)
        compose.runOnUiThread { compose.activity.setContent { AwqatTheme { key(tab) { AwqatRoot(tab, clock = { now }) } } } }
        compose.waitForIdle()
    }

    private fun draw(name: String) {
        Thread.sleep(300)
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/screenshots/toggles_$name.png").apply { parentFile!!.mkdirs() }.outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun count(matcher: androidx.compose.ui.test.SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes().size

    @Test
    fun onTodayUntilHiddenAndThenInTheSettings() {
        assertTrue(Settings(plain.place, placeIsGuess = false).homeToggles)
        store.update { plain }
        show(Tab.TODAY)
        assertEquals(5 to 5, count(bells) to count(silences))
        draw("today_shown")
        show(Tab.SETTINGS)
        assertEquals(0 to 0, count(bells) to count(silences))

        compose.onNode(hasText("Tombol di halaman Hari ini")).performScrollTo().performClick()
        compose.waitForIdle()
        assertFalse(store.flow.value.homeToggles)
        assertEquals(5 to 5, count(bells) to count(silences))
        compose.onNode(isToggleable() and hasContentDescription("Notifikasi waktu sholat · Subuh")).performScrollTo().performClick()
        compose.onNode(isToggleable() and hasContentDescription("Senyapkan ponsel saat Isya")).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(Prayer.obligatory.toSet() - Prayer.FAJR, store.flow.value.noticePrayers)
        assertEquals(Prayer.obligatory.toSet() - Prayer.ISHA, store.flow.value.silentPrayers)
        draw("settings")

        // Only what is off is still to be seen there, and cannot be tapped.
        show(Tab.TODAY)
        assertEquals(0 to 0, count(bells) to count(silences))
        assertEquals(1, count(hasContentDescription("Notifikasi waktu sholat · ", substring = true)))
        assertEquals(1, count(hasContentDescription("Senyapkan ponsel saat ", substring = true)))
        assertEquals(0, count(hasText("Ketuk ikon", substring = true)))
        draw("today_off")
        store.update { plain.copy(homeToggles = false) }
        compose.waitForIdle()
        draw("today_clean")
    }

    @Test
    fun onlyForWhatIsInUse() {
        store.update { plain.copy(homeToggles = false, autoSilent = false) }
        show(Tab.SETTINGS)
        assertEquals(5 to 0, count(bells) to count(silences))
        store.update { it.copy(notice = false) }
        compose.waitForIdle()
        assertEquals(0 to 0, count(bells) to count(silences))
        assertEquals(0, count(hasText("Tombol di halaman Hari ini")))
    }

    @Test
    @Config(qualifiers = "de-w320dp-h700dp-port-xhdpi")
    fun narrow() {
        store.update { plain.copy(homeToggles = false) }
        show(Tab.SETTINGS)
        compose.onNode(hasText("Tasten auf", substring = true)).performScrollTo()
        draw("de")
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-w392dp-h850dp-port-night-xhdpi")
    fun arabic() {
        store.update { plain.copy(homeToggles = false, noticeChoice = plain.noticeChoice - Prayer.FAJR) }
        show(Tab.TODAY)
        draw("ar")
    }
}
