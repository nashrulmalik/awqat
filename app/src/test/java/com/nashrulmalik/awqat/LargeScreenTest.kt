package com.nashrulmalik.awqat

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.nashrulmalik.awqat.alarm.RingingScreen
import com.nashrulmalik.awqat.core.AlarmTime
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.core.PrayerAlarm
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.ui.AwqatRoot
import com.nashrulmalik.awqat.ui.AwqatTheme
import com.nashrulmalik.awqat.ui.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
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

/** The pages on tablets and foldables, with the navigation at the side and two panes where they fit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "in-w1280dp-h800dp-land-mdpi")
class LargeScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val context: Application = RuntimeEnvironment.getApplication()

    @Before
    fun settings() = SettingsStore.get(context).update {
        Settings(
            Places.all.first { p -> p.name == "Yogyakarta" }, placeIsGuess = false,
            pins = mapOf(Prayer.DHUHR to 12 * 60), autoSilent = true, notice = true,
            alarms = listOf(PrayerAlarm(1, AlarmTime.FAJR, -30), PrayerAlarm(2, AlarmTime.DHUHR, -10)),
        )
    }

    /** 45 minutes before Asr. */
    private fun moment(): Instant = SettingsStore.get(context).flow.value.schedule
        .day(LocalDate.of(2027, 1, 7)).instant(Prayer.ASR).minusSeconds(45 * 60)

    private fun settle() {
        compose.waitForIdle()
        Thread.sleep(500) // the year is computed on a background thread
        compose.waitForIdle()
    }

    private fun save(name: String) {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tabs() = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    private fun window() = compose.onAllNodes(isRoot()).onFirst().getBoundsInRoot()

    /** Every tab in the window, with its navigation where it belongs and all of it in sight. */
    private fun pages(device: String, atSide: Boolean) {
        compose.runOnUiThread { compose.activity.setContent { AwqatTheme { AwqatRoot(clock = ::moment) } } }
        for (tab in Tab.entries) {
            tabs()[tab.ordinal].performClick()
            settle()
            save("large_${device}_${tab.name.lowercase()}")
            val bounds = List(Tab.entries.size) { tabs()[it].getBoundsInRoot() }
            for ((a, b) in bounds.zipWithNext()) assertTrue("$device: $a, $b", if (atSide) b.top >= a.bottom else b.left >= a.right)
            assertTrue("$device: $bounds", bounds.first().top >= 0.dp && bounds.last().bottom <= window().bottom)
        }
    }

    @Test fun tablet() = pages("tablet", true)
    @Test @Config(qualifiers = "in-w800dp-h1280dp-port-mdpi") fun tabletUpright() = pages("tablet_port", true)
    @Test @Config(qualifiers = "in-w841dp-h701dp-land-mdpi") fun foldable() = pages("fold", true)
    @Test @Config(qualifiers = "in-w701dp-h841dp-port-mdpi") fun foldableUpright() = pages("fold_port", true)
    @Test @Config(qualifiers = "in-w800dp-h360dp-land-mdpi") fun phoneOnItsSide() = pages("phone_land", false)
    @Test @Config(qualifiers = "in-w392dp-h850dp-port-mdpi") fun phone() = pages("phone", false)
    @Test @Config(qualifiers = "ar-ldrtl-w1280dp-h800dp-land-mdpi") fun tabletInArabic() = pages("tablet_ar", true)
    @Test @Config(qualifiers = "ru-w841dp-h701dp-land-mdpi") fun foldableInRussian() = pages("fold_ru", true)
    @Test @Config(qualifiers = "in-w1280dp-h800dp-land-night-mdpi") fun tabletAtNight() = pages("tablet_dark", true)

    @Test
    fun alarmEditorIsNoWiderThanAPage() {
        settle()
        tabs()[Tab.ALARM.ordinal].performClick()
        compose.onNode(hasText("Tambah alarm")).performScrollTo().performClick()
        settle()
        save("large_tablet_editor")
        val button = compose.onNode(hasText("Simpan")).getBoundsInRoot()
        assertTrue("$button", button.width in 500.dp..640.dp)
        assertEquals(window().width, button.left + button.right) // centred
    }

    @Test
    fun ringingAlarm() {
        compose.runOnUiThread {
            compose.activity.setContent { AwqatTheme { RingingScreen(PrayerAlarm(1, AlarmTime.FAJR, -30), moment(), {}, {}) } }
        }
        settle()
        save("large_tablet_ringing")
        val time = compose.onNode(hasText("14.28")).getBoundsInRoot()
        assertEquals(window().width.value, (time.left + time.right).value, 2f)
    }

    /** Opened in the middle of something, the foldable goes on where it was. */
    @Test
    @Config(qualifiers = "in-w392dp-h850dp-port-mdpi")
    fun unfoldingKeepsThePageAndWhatWasChosen() {
        settle()
        compose.onNode(hasText("Setahun")).performClick()
        settle()
        compose.onNode(hasText("Ashar") and SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)).performScrollTo().performClick()
        settle()
        for (qualifiers in listOf("w841dp-h701dp-land", "w392dp-h850dp-port")) {
            RuntimeEnvironment.setQualifiers("+$qualifiers")
            compose.activityRule.scenario.recreate()
            settle()
            tabs()[Tab.YEAR.ordinal].assertIsSelected()
            compose.onNode(hasText("untuk Ashar", substring = true)).assertExists()
        }
        assertEquals(392.dp, window().width)
    }
}
