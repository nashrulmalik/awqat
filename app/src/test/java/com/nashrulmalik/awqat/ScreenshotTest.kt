package com.nashrulmalik.awqat

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.WallpaperColors
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import com.nashrulmalik.awqat.alarm.RingingScreen
import com.nashrulmalik.awqat.core.AlarmTime
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.core.PrayerAlarm
import com.nashrulmalik.awqat.data.CompassReading
import com.nashrulmalik.awqat.data.Place
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.SilentMode
import com.nashrulmalik.awqat.data.WidgetOptions
import com.nashrulmalik.awqat.data.WidgetOptionsStore
import com.nashrulmalik.awqat.data.WidgetStyle
import com.nashrulmalik.awqat.data.WidgetTheme
import com.nashrulmalik.awqat.data.nameIn
import com.nashrulmalik.awqat.ui.AwqatRoot
import com.nashrulmalik.awqat.ui.AwqatTheme
import com.nashrulmalik.awqat.ui.LANGUAGES
import com.nashrulmalik.awqat.ui.LabelInput
import com.nashrulmalik.awqat.ui.PlacePicker
import com.nashrulmalik.awqat.ui.QiblaContent
import com.nashrulmalik.awqat.ui.Tab
import com.nashrulmalik.awqat.ui.TodayScreen
import com.nashrulmalik.awqat.ui.languagesByName
import com.nashrulmalik.awqat.widget.CardWidget
import com.nashrulmalik.awqat.widget.DialWidget
import com.nashrulmalik.awqat.widget.PrayerWidget
import com.nashrulmalik.awqat.widget.RingWidget
import com.nashrulmalik.awqat.widget.SunWidget
import com.nashrulmalik.awqat.widget.WidgetEditActivity
import com.nashrulmalik.awqat.widget.WidgetKind
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowDialog

/** Renders the screens and the widget to app/build/screenshots, and checks they survive every language. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "in-w392dp-h1500dp-xhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Application = RuntimeEnvironment.getApplication()

    private fun settings(change: (Settings) -> Settings = { it }) = SettingsStore.get(context).update {
        change(
            Settings(
                Places.all.first { p -> p.name == "Yogyakarta" }, placeIsGuess = false,
                pins = mapOf(Prayer.DHUHR to 12 * 60), autoSilent = true,
            ),
        )
    }

    private fun save(name: String, bitmap: Bitmap) {
        val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun draw(view: View) = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        .also { view.draw(Canvas(it)) }

    private fun shoot(name: String, tab: Tab, prayer: Prayer? = Prayer.DHUHR, city: String = "Yogyakarta") {
        settings { it.copy(place = Places.all.first { p -> p.name == city }) }
        compose.setContent { AwqatTheme { AwqatRoot(tab, prayer) } }
        compose.waitUntil(20_000) { compose.waitForIdle(); true }
        Thread.sleep(500) // the year is computed on a background thread
        compose.waitForIdle()
        compose.onRoot().assertExists()
        save(name, draw(compose.activity.window.decorView))
    }

    @Test fun today() = shoot("today", Tab.TODAY)
    @Test
    fun indonesianIsTheFirstLanguage() {
        assertEquals("Bahasa Indonesia", languagesByName().first().second)
        assertEquals(LANGUAGES.size, languagesByName().map { it.second }.toSet().size)
        shoot("settings_language", Tab.SETTINGS)
        compose.onNodeWithText("Bahasa Indonesia", substring = true).assertDoesNotExist() // follows the system
        compose.onAllNodes(hasText("Ikuti sistem")).onFirst().performScrollTo().performClick()
        compose.onNodeWithText("Bahasa Indonesia").assertExists()
    }

    @Test fun yearFajr() = shoot("year_fajr", Tab.YEAR, Prayer.FAJR)
    @Test fun yearAll() = shoot("year_all", Tab.YEAR, null)

    @Test fun yearExplainsDaylightSaving() {
        shoot("year_melbourne", Tab.YEAR, Prayer.ASR, "Melbourne")
        compose.onNodeWithText("Jam berubah", substring = true).assertExists()
    }

    @Test @Config(qualifiers = "de-w360dp-h1700dp-xhdpi")
    fun yearSeasonsGerman() = shoot("year_seasons_de", Tab.YEAR, Prayer.ASR, "London")

    @Test @Config(qualifiers = "ar-ldrtl-w392dp-h1700dp-night-xhdpi")
    fun yearSeasonsArabic() = shoot("year_seasons_ar", Tab.YEAR, Prayer.ASR, "London")

    @Test @Config(qualifiers = "in-w392dp-h1700dp-xhdpi")
    fun eachSeasonIsPinnedAndUnpinned() {
        fun saved() = SettingsStore.get(context).flow.value.run { pins[Prayer.ASR] to summerPins[Prayer.ASR] }
        shoot("year_seasons", Tab.YEAR, Prayer.ASR, "Melbourne")
        compose.onNodeWithText("Masuk waktu sholat setiap hari sepanjang tahun").assertExists()
        compose.onNodeWithText("Jam biasa").performClick()
        compose.onNodeWithContentDescription("Tambah").performClick()
        compose.onNodeWithText("Sematkan kedua jam").performClick()
        val (standard, summer) = saved()
        assertTrue(summer!! - standard!! > 60)
        compose.onNodeWithText("Disematkan pukul", substring = true).assertExists()
        SettingsStore.get(context).update { it.copy(place = Places.all.first { p -> p.name == "Yogyakarta" }) }
        compose.waitUntil(20_000) { compose.onAllNodes(hasText("Satu jam, sepanjang tahun")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Jam biasa").assertDoesNotExist()
        compose.onNodeWithText("Lepas sematan").performClick()
        assertEquals(null to null, saved())
    }

    @Test fun yearSaysNothingWithoutDaylightSaving() {
        shoot("year_dhuhr", Tab.YEAR)
        compose.onNodeWithText("Jam berubah", substring = true).assertDoesNotExist()
    }
    @Test fun settingsScreen() = shoot("settings", Tab.SETTINGS)

    @Test @Config(qualifiers = "ar-ldrtl-w392dp-h1500dp-night-xhdpi")
    fun yearArabicDark() = shoot("year_ar_dark", Tab.YEAR)

    @Test @Config(qualifiers = "de-w360dp-h1500dp-night-xhdpi")
    fun todayGermanDark() = shoot("today_de_dark", Tab.TODAY)

    @Test @Config(qualifiers = "ur-ldrtl-w392dp-h1500dp-xhdpi", sdk = [29])
    fun settingsOnOldAndroid() = shoot("settings_sdk29", Tab.SETTINGS)

    private val alarms = listOf(
        PrayerAlarm(1, AlarmTime.FAJR, -30, label = "Sahur"),
        PrayerAlarm(2, AlarmTime.DHUHR, -10, DayOfWeek.entries.take(5).toSet()),
        PrayerAlarm(3, AlarmTime.MAGHRIB, 0, enabled = false),
    )
    private val evening = LocalDate.of(2027, 1, 7).atTime(20, 0).atZone(ZoneId.of("Asia/Jakarta")).toInstant()

    private fun alarmTab(name: String, list: List<PrayerAlarm> = alarms) {
        settings { it.copy(alarms = list) }
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        compose.setContent { AwqatTheme { AwqatRoot(Tab.ALARM, clock = { evening }) } }
        compose.waitForIdle()
        save(name, draw(compose.activity.window.decorView))
    }

    private fun editor(name: String) {
        alarmTab(name)
        compose.onAllNodes(hasText("10", substring = true) and hasClickAction()).onFirst().performClick()
        compose.waitForIdle()
        save(name, draw(compose.activity.window.decorView))
    }

    @Test @Config(qualifiers = "in-w392dp-h750dp-xhdpi")
    fun alarmList() = alarmTab("alarm")

    @Test @Config(qualifiers = "ru-w360dp-h750dp-night-xhdpi")
    fun alarmListRussian() = alarmTab("alarm_ru")

    @Test @Config(qualifiers = "in-w392dp-h750dp-xhdpi")
    fun alarmEmpty() = alarmTab("alarm_empty", emptyList())

    @Test @Config(qualifiers = "in-w392dp-h750dp-xhdpi")
    fun alarmEditor() = editor("alarm_editor")

    /** Also on a narrow phone. The short name is read aloud in full. */
    @Test @Config(qualifiers = "in-w360dp-h750dp-xhdpi")
    fun alarmNightTimesShareALine() {
        editor("alarm_editor_narrow")
        val (middle, last) = listOf(compose.onNodeWithText("Pertengahan malam"), compose.onNodeWithContentDescription("Sepertiga malam terakhir"))
            .map { it.fetchSemanticsNode().boundsInRoot }
        assertEquals(middle.top, last.top, 1f)
        assertTrue(last.left > middle.right)
    }

    @Test @Config(qualifiers = "in-w430dp-h900dp-xhdpi")
    fun alarmTimesAreInThreeLines() {
        editor("alarm_editor_wide")
        fun line(vararg names: String) = names.map { compose.onNode(hasText(it) and hasClickAction()).fetchSemanticsNode().boundsInRoot.top }.distinct().single()
        val lines = listOf(line("Imsak", "Subuh", "Terbit", "Dhuha"), line("Dzuhur", "Ashar", "Maghrib", "Isya"), line("Pertengahan malam"))
        assertEquals(lines.sorted().distinct(), lines)
    }

    @Test @Config(qualifiers = "de-w360dp-h640dp-xhdpi")
    fun alarmEditorGerman() = editor("alarm_editor_de")

    @Test @Config(qualifiers = "ar-ldrtl-w360dp-h750dp-night-xhdpi")
    fun alarmEditorArabic() = editor("alarm_editor_ar")

    @Test @Config(qualifiers = "in-w392dp-h750dp-xhdpi")
    fun alarmRinging() {
        settings()
        compose.setContent { AwqatTheme { RingingScreen(alarms[0], evening, {}, {}) } }
        compose.waitForIdle()
        save("alarm_ringing", draw(compose.activity.window.decorView))
    }

    @Test @Config(qualifiers = "de-w360dp-h640dp-xhdpi")
    fun alarmStopsOnlyWhenSlidToTheEnd() = slide("Stopp", 1)

    @Test @Config(qualifiers = "ar-ldrtl-w360dp-h750dp-night-xhdpi")
    fun alarmSlidesTheOtherWayInArabic() = slide("إيقاف", -1)

    private fun slide(name: String, direction: Int) {
        settings()
        var stopped = 0
        compose.setContent { AwqatTheme { RingingScreen(alarms[0], evening, {}, { stopped++ }) } }
        val slider = compose.onNodeWithContentDescription(name)
        fun drag(part: Float) {
            slider.performTouchInput {
                val start = if (direction > 0) height / 2f else width - height / 2f
                swipe(Offset(start, centerY), Offset(start + direction * (width - height) * part, centerY), 400)
            }
            compose.waitForIdle()
        }
        slider.performTouchInput { click() }
        slider.performTouchInput { click(Offset(if (direction > 0) height / 2f else width - height / 2f, centerY)) }
        drag(0.6f)
        drag(0.6f) // starts again from the beginning
        drag(-0.3f)
        assertEquals(0, stopped)
        save("alarm_slide_$direction", draw(compose.activity.window.decorView))
        drag(1f)
        assertEquals(1, stopped)
        slider.performSemanticsAction(SemanticsActions.OnClick) // what a screen reader does
        assertEquals(2, stopped)
    }

    @Test @Config(qualifiers = "in-w392dp-h750dp-xhdpi")
    fun alarmIsAddedAndDeleted() {
        alarmTab("alarm_add", emptyList())
        compose.onNodeWithText("Tambah alarm").performClick()
        compose.onNodeWithText("Setahun").assertDoesNotExist() // the editor has the whole screen
        fun saved() = SettingsStore.get(context).flow.value.alarms.single()
        compose.onNodeWithText("Simpan").performClick()
        assertEquals(PrayerAlarm(1, AlarmTime.FAJR, -30), saved())

        compose.onNodeWithText("30 mnt sebelum Subuh").performClick()
        val length = compose.onNodeWithContentDescription("Berapa lama")
        fun top(node: SemanticsNodeInteraction) = node.fetchSemanticsNode().positionInRoot.y
        assertTrue(top(compose.onNodeWithText("Sebelum")) < top(compose.onNodeWithText("Subuh")))
        assertTrue(top(compose.onNodeWithText("Subuh")) < top(length))
        compose.onNodeWithText("Sesudah").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Tambah").performScrollTo().performClick()
        compose.onNodeWithText("Simpan").performClick()
        assertEquals(31, saved().offset)

        compose.onNodeWithText("31 mnt setelah Subuh").performClick()
        compose.onNodeWithText("Sebelum").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Tutup").performClick() // without saving
        assertEquals(31, saved().offset)

        compose.onNodeWithText("31 mnt setelah Subuh").performClick()
        compose.onNodeWithText("Saat").performScrollTo().performClick()
        length.assertDoesNotExist()
        compose.onNodeWithText("Simpan").performClick()
        assertEquals(0, saved().offset)

        compose.onNodeWithText("Subuh").performClick()
        compose.onNodeWithText("Sebelum").performScrollTo().performClick() // a length must come from somewhere
        compose.onNodeWithText("30 mnt sebelum Subuh").assertExists()
        repeat(2) { compose.onNodeWithContentDescription("Tambah").performScrollTo().performClick() }
        compose.onNodeWithText("Saat").performScrollTo().performClick()
        compose.onNodeWithText("Sesudah").performScrollTo().performClick()
        compose.onNodeWithText("Simpan").performClick()
        assertEquals(32, saved().offset) // kept while visiting "at"

        compose.onNodeWithText("32 mnt setelah Subuh").performClick()
        compose.onNodeWithText("Hapus").performClick()
        compose.waitForIdle()
        assertTrue(SettingsStore.get(context).flow.value.alarms.isEmpty())
    }

    @Test @Config(qualifiers = "in-w392dp-h750dp-xhdpi")
    fun alarmEveryDaySwitch() {
        editor("alarm_every_day") // Monday to Friday
        fun saved() = SettingsStore.get(context).flow.value.alarms.first { it.id == 2 }.days
        fun open() = compose.onAllNodes(hasText("10", substring = true) and hasClickAction()).onFirst().performClick()
        val switch = compose.onNodeWithText("Setiap hari")
        fun day(name: String) = compose.onNodeWithContentDescription(name)
        day("Minggu").assertExists()
        switch.performScrollTo().assertIsOff().performClick().assertIsOn()
        day("Minggu").assertDoesNotExist()
        compose.waitForIdle()
        save("alarm_every_day", draw(compose.activity.window.decorView))
        switch.performClick().assertIsOff() // back to Monday to Friday
        day("Sabtu").performScrollTo().performClick()
        compose.onNodeWithText("Simpan").performClick()
        assertEquals(DayOfWeek.entries.toSet() - DayOfWeek.SUNDAY, saved())

        open()
        day("Minggu").performScrollTo().performClick()
        day("Minggu").assertExists() // the buttons stay while in use, though all seven are chosen
        compose.onNodeWithText("Simpan").performClick()
        assertEquals(DayOfWeek.entries.toSet(), saved())

        open()
        switch.performScrollTo().assertIsOn()
        day("Minggu").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "in-w392dp-h850dp-xhdpi")
    fun alarmAtNight() {
        editor("alarm_night_before")
        compose.onNodeWithContentDescription("Sepertiga malam terakhir").performScrollTo().performClick()
        compose.waitForIdle()
        save("alarm_night", draw(compose.activity.window.decorView))
        compose.onNodeWithText("Simpan").performClick()
        val saved = SettingsStore.get(context).flow.value.alarms.first { it.id == 2 }
        assertEquals(AlarmTime.NIGHT_LAST_THIRD to 0, saved.time to saved.offset)
        compose.waitForIdle()
        save("alarm_night_list", draw(compose.activity.window.decorView))
    }

    @Test @Config(qualifiers = "in-w392dp-h750dp-xhdpi")
    fun alarmLabelInput() { // outside its dialog, where a text field never lets the test rest
        var label by mutableStateOf("Sahur")
        compose.setContent { AwqatTheme { Surface { LabelInput(label) { label = it } } } }
        compose.onNode(hasText("Sahur") and !hasSetTextAction()).assertIsSelected().performClick()
        assertEquals("", label)
        compose.onNode(hasSetTextAction()).performTextInput("  Kajian " + "x".repeat(60))
        assertEquals("  Kajian " + "x".repeat(31), label)
        save("alarm_label_input", draw(compose.activity.window.decorView))
    }

    /** On a phone of a usual size everything can be seen at once. */
    @Test @Config(qualifiers = "in-w392dp-h773dp-xhdpi")
    fun alarmEditorNeedsNoScrolling() {
        editor("alarm_compact") // with the buttons for the days, the longest it gets
        compose.waitForIdle()
        save("alarm_compact", draw(compose.activity.window.decorView))
        val last = compose.onNodeWithText("Getar").fetchSemanticsNode()
        assertEquals(last.size.height.toFloat(), last.boundsInRoot.height, 1f) // not cut off
    }

    @Test @Config(qualifiers = "in-w392dp-h1300dp-xhdpi")
    fun hijriCorrectionAndLegend() {
        settings()
        compose.setContent { AwqatTheme { AwqatRoot(Tab.SETTINGS, clock = { evening }) } }
        compose.onNodeWithText("29 Rajab 1448").assertExists()
        compose.onNodeWithText("-1").assertDoesNotExist()
        SettingsStore.get(context).update { it.copy(hijriShift = -1) }
        compose.waitForIdle()
        compose.onNodeWithText("28 Rajab 1448").assertExists()
        save("settings_full", draw(compose.activity.window.decorView))
        compose.onNodeWithText("Hari ini").performClick()
        compose.onNodeWithText("28 Rajab 1448", substring = true).assertExists()
        compose.onNodeWithText("Ketuk ikon untuk mengatur tiap waktu sholat.").assertExists()
        compose.onNodeWithContentDescription("Tutup").performClick()
        compose.onNodeWithText("Ketuk ikon untuk mengatur tiap waktu sholat.").assertDoesNotExist()
        save("today_no_legend", draw(compose.activity.window.decorView))
    }

    @Test @Config(qualifiers = "in-w392dp-h1000dp-xhdpi")
    fun ramadanAfterAJourney() {
        settings { it.copy(phoneZone = "Asia/Makassar") }
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val fasting = LocalDate.of(2027, 2, 10).atTime(16, 0).atZone(ZoneId.of("Asia/Jakarta")).toInstant()
        compose.setContent { AwqatTheme { AwqatRoot(Tab.TODAY, clock = { fasting }) } }
        compose.onNodeWithText("Imsak").assertExists()
        save("today_ramadan", draw(compose.activity.window.decorView))
        compose.onAllNodes(hasText("Tutup")).onFirst().performClick()
        compose.onNodeWithText("Zona waktu ponsel berubah", substring = true).assertDoesNotExist()
        assertEquals(java.util.TimeZone.getDefault().id, SettingsStore.get(context).flow.value.phoneZone)
    }

    @Test @Config(qualifiers = "in-w392dp-h1000dp-xhdpi")
    fun noImsakOutsideRamadan() {
        settings()
        compose.setContent { AwqatTheme { AwqatRoot(Tab.TODAY, clock = { evening }) } }
        compose.onNodeWithText("Imsak").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "ar-ldrtl-w392dp-h1300dp-xhdpi")
    fun citiesInArabic() {
        val arabic = java.util.Locale.forLanguageTag("ar")
        for (place in Places.all) {
            assertEquals(place.name, place.nameIn(java.util.Locale.ENGLISH))
            assertTrue(place.name, place.nameIn(arabic).any { it in '\u0600'..'\u06ff' })
            assertEquals(place.name, place.copy(zoneId = null).nameIn(arabic)) // found by the phone
        }
        settings()
        var picked: Place? = null
        compose.setContent { AwqatTheme { Surface { PlacePicker { picked = it } } } }
        compose.waitForIdle()
        save("places_ar", draw(compose.activity.window.decorView))
        // Without the hamza, and by the Latin name.
        for ((typed, shown) in listOf("ابو ظبي" to "أبو ظبي", "مكه" to "مكة المكرمة", "madinah" to "المدينة المنورة")) {
            compose.onNode(hasSetTextAction()).performTextReplacement(typed)
            compose.onNodeWithText(shown).assertExists()
        }
        compose.onNodeWithText("المدينة المنورة").performClick()
        assertEquals("Madinah", picked?.name)
    }

    @Test @Config(qualifiers = "in-w392dp-h750dp-xhdpi")
    fun thePlaceOnTheFirstPageOpensThePicker() {
        settings()
        compose.setContent { AwqatTheme { AwqatRoot(Tab.TODAY, clock = { evening }) } }
        assertNull(ShadowDialog.getLatestDialog())
        compose.onNodeWithText("Yogyakarta").performClick()
        // Robolectric never comes to rest with a text field in a dialog, so look at the window only.
        compose.mainClock.autoAdvance = false
        repeat(5) { compose.mainClock.advanceTimeByFrame() }
        assertTrue(ShadowDialog.getLatestDialog()!!.isShowing)
    }

    @Test @Config(qualifiers = "in-w392dp-h1300dp-xhdpi")
    fun greetingSettings() {
        settings { it.copy(nickname = "Malik") }
        compose.setContent { AwqatTheme { AwqatRoot(Tab.SETTINGS, clock = { evening }) } }
        compose.onNodeWithText("Malik").assertExists()
        save("settings_greeting", draw(compose.activity.window.decorView))
        compose.onNodeWithText("Asisten pengingat").performClick()
        compose.onNodeWithText("Saya panggil kamu siapa?").assertDoesNotExist()
        assertEquals(false, SettingsStore.get(context).flow.value.greeting)
        compose.onNodeWithText("Notifikasi waktu sholat").performClick()
        compose.onNodeWithText("Asisten pengingat").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "in-w392dp-h750dp-xhdpi")
    fun noticeSettings() = notice("notice")

    @Test @Config(qualifiers = "de-w360dp-h750dp-night-xhdpi")
    fun noticeSettingsGerman() = notice("notice_de")

    @Test @Config(qualifiers = "in-w392dp-h850dp-night-xhdpi")
    fun todayBells() {
        settings()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        compose.setContent { AwqatTheme { AwqatRoot(Tab.TODAY, clock = { evening }) } }
        compose.onNodeWithText("Tiba dalam").assertExists()
        for (name in listOf("Dzuhur", "Ashar", "Isya")) {
            compose.onNodeWithContentDescription("Notifikasi waktu sholat · $name").performScrollTo().performClick()
        }
        compose.waitForIdle()
        assertEquals(setOf(Prayer.FAJR, Prayer.MAGHRIB), SettingsStore.get(context).flow.value.noticePrayers)
        compose.onNodeWithContentDescription(context.getString(R.string.silence_during, "Isya")).performClick()
        compose.waitForIdle()
        assertEquals(Prayer.obligatory.toSet() - Prayer.ISHA, SettingsStore.get(context).flow.value.silentPrayers)
        save("today_bells", draw(compose.activity.window.decorView))
    }

    private fun notice(name: String) {
        settings()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        compose.setContent { AwqatTheme { AwqatRoot(Tab.SETTINGS, clock = { evening }) } }
        compose.waitForIdle()
        save(name, draw(compose.activity.window.decorView))
    }

    private fun qibla(name: String, reading: CompassReading) {
        settings()
        val current = SettingsStore.get(context).flow.value
        val state = mutableStateOf(reading)
        compose.setContent {
            AwqatTheme {
                Surface { QiblaContent(current, true, state) {} }
            }
        }
        compose.waitForIdle()
        save(name, draw(compose.activity.window.decorView))
    }

    // Yogyakarta's qibla is at 294.7 degrees.
    @Test @Config(qualifiers = "in-w392dp-h700dp-xhdpi")
    fun qiblaTurnLeft() {
        qibla("qibla_left", CompassReading(330f, flat = true, accurate = false))
        compose.onNodeWithText("Putar ke kiri").assertExists()
        compose.onNodeWithText("Kompas sedang", substring = true).assertExists()
    }

    @Test @Config(qualifiers = "in-w392dp-h700dp-night-xhdpi")
    fun qiblaFacing() {
        qibla("qibla_facing", CompassReading(296f, flat = true, accurate = true))
        compose.onNodeWithText("Anda sudah menghadap kiblat").assertExists()
        compose.onNodeWithText("Kompas sedang", substring = true).assertDoesNotExist()
    }

    @Test @Config(qualifiers = "ar-ldrtl-w392dp-h700dp-xhdpi")
    fun qiblaArabicTurnRight() = qibla("qibla_ar", CompassReading(200f, flat = true, accurate = true))

    @Test @Config(qualifiers = "in-w392dp-h750dp-xhdpi")
    fun qiblaWithoutCompass() = shoot("qibla_none", Tab.QIBLA)

    private fun widget(name: String, wDp: Int, hDp: Int, bar: Boolean = true, hour: Int = 10, extras: Boolean = false, check: (View) -> Unit = {}) {
        settings { it.copy(widgetSunrise = extras, widgetDhuha = extras) }
        val now = LocalDate.of(2027, 1, 7).atTime(hour, 0).atZone(ZoneId.of("Asia/Jakarta")).toInstant()
        val density = context.resources.displayMetrics.density
        val parent = FrameLayout(compose.activity)
        val view = PrayerWidget.build(context, now, bar, SizeF(wDp.toFloat(), hDp.toFloat())).apply(compose.activity, parent) as ViewGroup
        assertEquals(if (extras) 7 else 5, view.findViewById<ViewGroup>(android.R.id.background).childCount)
        val countdown = view.findViewById<Chronometer>(R.id.countdown)
        countdown.base = countdown.base // what the first tick does once the view is on screen
        assertTrue(countdown.isCountDown)
        assertEquals(!bar, countdown.text.contains(" · "))
        assertEquals(bar, view.findViewById<ProgressBar>(R.id.remaining) != null)
        val w = (wDp * density).toInt()
        val h = (hDp * density).toInt()
        repeat(2) { // autosize settles on the second pass
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, w, h)
        }
        val colons = view.findViewById<TextView>(R.id.colons)
        assertEquals('.' in countdown.text, colons.isVisible)
        if (colons.isVisible) {
            fun middles(t: TextView, c: Char) = t.text.indices.filter { t.text[it] == c }
                .map { (t.layout.getPrimaryHorizontal(it) + t.layout.getPrimaryHorizontal(it + 1)) / 2 + t.left }
            val (points, over) = middles(countdown, '.') to middles(colons, ':')
            assertEquals(points.size, over.size)
            points.zip(over).forEach { (a, b) -> assertEquals(a, b, 0.6f) }
        }
        // On a wallpaper, since the header has no background of its own.
        parent.setBackgroundColor(0xFF5B7F95.toInt())
        parent.addView(view)
        parent.layout(0, 0, w, h)
        save(name, draw(parent))
        check(view)
    }

    @Test
    fun widgetBarRunsOutTowardsTheNextPrayer() {
        settings()
        val s = SettingsStore.get(context).flow.value
        val dhuhr = s.schedule.day(LocalDate.of(2027, 1, 7)).instant(Prayer.DHUHR)
        val asr = s.schedule.next(dhuhr).at
        fun left(now: Instant) = PrayerWidget.build(context, now, bar = true).apply(compose.activity, null)
            .findViewById<ProgressBar>(R.id.remaining).progress
        assertEquals(1000, left(dhuhr))
        assertEquals(500, left(dhuhr.plus(Duration.between(dhuhr, asr).dividedBy(2))))
        assertEquals(0, left(asr.minusSeconds(1)))
    }

    @Test
    fun widgetCountsDownToSunriseDuringFajr() {
        settings()
        val s = SettingsStore.get(context).flow.value
        val day = s.schedule.day(LocalDate.of(2027, 1, 7))
        val fajr = day.instant(Prayer.FAJR)
        val sunrise = day.instant(Prayer.SUNRISE)
        fun view(now: Instant) = PrayerWidget.build(context, now, bar = true).apply(compose.activity, null)
        fun left(now: Instant) = view(now).findViewById<ProgressBar>(R.id.remaining).progress
        // The box keeps showing Fajr: it is the day's timetable.
        fun box(now: Instant) = view(now).findViewById<ViewGroup>(android.R.id.background)
        fun highlighted(now: Instant) = (0 until 5).single { box(now).getChildAt(it).background != null }
        for (now in listOf(fajr, sunrise)) {
            assertEquals("Subuh", box(now).getChildAt(0).findViewById<TextView>(R.id.name).text.toString())
            assertEquals("04.05", box(now).getChildAt(0).findViewById<TextView>(R.id.time).text.toString())
        }
        assertEquals(0, highlighted(fajr))
        assertEquals(1, highlighted(sunrise))
        assertEquals(1000, left(fajr))
        assertEquals("Menuju Terbit", view(fajr).findViewById<TextView>(R.id.target).text.toString())
        assertEquals("Menuju Dzuhur", view(sunrise).findViewById<TextView>(R.id.target).text.toString())
        assertEquals(0, left(sunrise.minusSeconds(1)))
        assertEquals(sunrise, PrayerWidget.nextChange(s, sunrise.minusSeconds(20)))
        assertEquals(1000, left(sunrise))
    }

    @Test @Config(qualifiers = "in-w392dp-h1000dp-xhdpi")
    fun todayAsksForThePermissionThatFullSilenceNeeds() {
        val manager = shadowOf(context.getSystemService(android.app.NotificationManager::class.java))
        val card = "Izinkan akses Jangan Ganggu"
        manager.setNotificationPolicyAccessGranted(false)
        settings()
        compose.setContent { AwqatTheme { AwqatRoot(Tab.TODAY, null) } }
        fun shown(change: (Settings) -> Settings): Boolean {
            settings(change)
            compose.waitForIdle()
            return compose.onAllNodes(hasText(card, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        assertFalse(shown { it.copy(silentMode = SilentMode.VIBRATE) })
        assertFalse(shown { it.copy(silentMode = SilentMode.SILENT, autoSilent = false) })
        assertFalse(shown { it.copy(silentMode = SilentMode.SILENT, silentPrayers = emptySet()) })
        assertTrue(shown { it.copy(silentMode = SilentMode.SILENT) })
        save("today_perm_dnd", draw(compose.activity.window.decorView))
        // Below the card for exact alarms, which the test may not set either.
        compose.onAllNodes(hasText("Izinkan")).run { get(fetchSemanticsNodes().size - 1) }.performClick()
        val opened = shadowOf(context).nextStartedActivity ?: shadowOf(compose.activity).nextStartedActivity
        assertEquals(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, opened.action)

        // Granted there; the card is gone on return.
        manager.setNotificationPolicyAccessGranted(true)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        assertFalse(shown { it.copy(silentMode = SilentMode.SILENT) })
    }

    @Test @Config(qualifiers = "in-w392dp-h800dp-xhdpi")
    fun todayDuringFajr() {
        settings()
        val current = SettingsStore.get(context).flow.value
        val now = LocalDate.of(2027, 1, 7).atTime(5, 0).atZone(ZoneId.of("Asia/Jakarta")).toInstant()
        compose.setContent { AwqatTheme { Surface { TodayScreen(current, now, {}, {}, {}) } } }
        compose.waitForIdle()
        compose.onNodeWithText("Menuju Terbit").assertExists()
        compose.onNodeWithText("Tiba dalam").assertDoesNotExist()
        save("today_fajr", draw(compose.activity.window.decorView))
    }

    @Test fun widgetDuringFajr() = widget("widget_fajr", 340, 80, hour = 5)
    @Test fun widgetSmallDuringFajr() = widget("widget_fajr_small", 250, 48, bar = false, hour = 5)

    @Test
    fun widgetCornersShareACentre() {
        settings()
        val now = LocalDate.of(2027, 1, 7).atTime(5, 0).atZone(ZoneId.of("Asia/Jakarta")).toInstant()
        val box = PrayerWidget.build(context, now, bar = true).apply(compose.activity, null)
            .findViewById<ViewGroup>(android.R.id.background)
        val outer = (box.background as GradientDrawable).cornerRadius
        val inner = (box.getChildAt(0).background as GradientDrawable).cornerRadius
        assertEquals(24 * context.resources.displayMetrics.density, outer, 0.01f)
        assertEquals(box.paddingLeft.toFloat(), outer - inner, 0.01f)
        assertEquals(box.paddingTop, box.paddingLeft)
    }

    @Test
    fun allBoxesAreEquallyRound() {
        settings()
        val (size, now) = SizeF(340f, 290f) to LocalDate.of(2027, 1, 7).atTime(10, 0).atZone(ZoneId.of("Asia/Jakarta")).toInstant()
        for (kind in WidgetKind.entries - WidgetKind.RING) for (style in WidgetStyle.entries) {
            val view = kind.preview(context, now, size, WidgetOptions(style, sunrise = false, dhuha = false)).apply(context, FrameLayout(context))
            val box = view.findViewById<View>(android.R.id.background).background as GradientDrawable
            assertEquals("$kind $style", 24 * context.resources.displayMetrics.density, box.cornerRadius, 0.01f)
        }
    }

    @Test @Config(qualifiers = "in-night-xhdpi")
    fun widgetTallDark() = widget("widget_tall_dark", 360, 115, hour = 5)

    @Test
    fun widgetHeaderIsDarkOnALightWallpaper() {
        val white = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        assertTrue(WallpaperColors.fromBitmap(white).colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0)
        val dark = View.inflate(compose.activity, R.layout.widget_header_dark, null)
        val light = View.inflate(compose.activity, R.layout.widget_header, null)
        assertTrue(Color.luminance(dark.findViewById<TextView>(R.id.date).currentTextColor) < 0.1f)
        assertTrue(Color.luminance(light.findViewById<TextView>(R.id.date).currentTextColor) > 0.9f)
    }

    @Test
    fun widgetIsRedrawnAtEachPrayerAndAtMidnight() {
        settings()
        val s = SettingsStore.get(context).flow.value
        val zone = ZoneId.of("Asia/Jakarta")
        val day = LocalDate.of(2027, 1, 7)
        val morning = day.atTime(10, 0).atZone(zone).toInstant()
        // From sunrise at 05:25 to Dhuhr at 11:47 a step is 191 seconds.
        val step = Duration.between(morning, PrayerWidget.nextChange(s, morning)).seconds
        assertTrue("$step", step in 1..195)
        val last = s.schedule.next(morning).at
        assertEquals(last, PrayerWidget.nextChange(s, last.minusSeconds(20)))
        val evening = day.atTime(23, 59).atZone(zone).toInstant()
        assertEquals(day.plusDays(1).atStartOfDay(zone).toInstant(), PrayerWidget.nextChange(s, evening))
    }

    @Test @Config(fontScale = 1.3f)
    fun widgetLargeFont() = widget("widget_font", 340, 70)

    /** The text of a taller widget is larger, equally in each cell, and nothing is cut off. */
    private fun grown(name: String, w: Int, h: Int, times: Float, info: Float = times, extras: Boolean = false) = widget(name, w, h, extras = extras) { view ->
        val density = context.resources.displayMetrics.density
        val cells = view.findViewById<ViewGroup>(android.R.id.background).let { box -> (0 until box.childCount).map { i -> box.getChildAt(i) } }
        val sizes = cells.map { it.findViewById<TextView>(R.id.time).textSize / density }.distinct()
        assertEquals(1, sizes.size)
        assertTrue("$sizes", sizes.single() >= 20 * times)
        val place = view.findViewById<TextView>(R.id.place)
        assertTrue("${place.textSize / density}", place.textSize / density >= 12 * info)
        val texts = cells.flatMap { listOf<TextView>(it.findViewById(R.id.name), it.findViewById(R.id.time)) } +
            listOf(R.id.place, R.id.date, R.id.target, R.id.countdown).map { view.findViewById<TextView>(it) }
        for (t in texts) {
            assertEquals("${t.text}", 0, t.layout.getEllipsisCount(0))
            assertTrue("${t.text}", t.layout.getLineWidth(0) <= t.width && t.layout.height <= t.height)
        }
    }

    /** What the launcher reports after the widget is resized, as a list of sizes or only as limits. */
    private fun resized(options: Bundle) {
        settings()
        val manager = AppWidgetManager.getInstance(context)
        val shadow = shadowOf(manager)
        val id = shadow.createWidget(PrayerWidget::class.java, R.layout.widget)
        fun size() = shadow.getViewFor(id).findViewById<TextView>(R.id.place).textSize / context.resources.displayMetrics.density
        assertEquals(12f, size(), 0.1f)
        manager.updateAppWidgetOptions(id, options)
        PrayerWidget().onAppWidgetOptionsChanged(context, manager, id, options)
        assertTrue("${size()}", size() > 20f)
    }

    @Test
    fun widgetGrowsWhenResized() = resized(
        Bundle().apply {
            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(700f, 240f), SizeF(600f, 240f)))
        },
    )

    @Test
    fun widgetGrowsWhenOnlyLimitsAreKnown() = resized(
        Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 600)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 700)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 240)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 300)
        },
    )

    @Test fun widgetExtrasInOneRow() = widget("widget_extra_row", 360, 100, extras = true)
    @Test fun widgetExtrasLow() = widget("widget_extra_low", 340, 50, bar = false, extras = true)
    @Test fun widgetExtrasTwoRows() = widget("widget_extra_two", 360, 200, extras = true)
    @Test fun widgetExtrasTablet() = grown("widget_extra_tablet", 700, 240, 1.5f, extras = true)
    @Test @Config(qualifiers = "de-xhdpi") fun widgetExtrasGerman() = widget("widget_extra_de", 360, 100, extras = true) {
        val box = it.findViewById<ViewGroup>(android.R.id.background)
        val sizes = (0 until box.childCount).map { i -> box.getChildAt(i).findViewById<TextView>(R.id.name).textSize }
        assertTrue("$sizes", sizes.min() > 0.7f * sizes.max())
    }


    @Test @Config(qualifiers = "in-w392dp-h1000dp-xhdpi")
    fun todayShowsDhuhaUntilItIsHidden() {
        settings()
        val risen = LocalDate.of(2027, 1, 7).atTime(5, 40).atZone(ZoneId.of("Asia/Jakarta")).toInstant()
        val tab = mutableStateOf(Tab.TODAY)
        compose.setContent { AwqatTheme { key(tab.value) { AwqatRoot(tab.value, clock = { risen }) } } }
        val dhuha = hasText("Dhuha")
        assertEquals(2, compose.onAllNodes(dhuha).fetchSemanticsNodes().size) // the card and the list
        compose.onNodeWithText("14 mnt").assertExists()
        save("today_dhuha", draw(compose.activity.window.decorView))
        tab.value = Tab.SETTINGS
        compose.waitForIdle()
        compose.onAllNodes(dhuha).onFirst().performScrollTo()
        compose.waitForIdle()
        save("settings_dhuha", draw(compose.activity.window.decorView))
        compose.onAllNodes(dhuha).onFirst().performClick()
        tab.value = Tab.TODAY
        compose.waitForIdle()
        compose.onNodeWithText("Dhuha").assertDoesNotExist()
        assertEquals(2, compose.onAllNodes(hasText("Dzuhur")).fetchSemanticsNodes().size)
    }

    /** The bar and the highlight stop at each time that the widget shows. */
    @Test
    fun widgetCountsDownToTheExtrasItShows() {
        settings()
        val store = SettingsStore.get(context)
        val day = store.flow.value.schedule.day(LocalDate.of(2027, 1, 7))
        fun at(p: Prayer) = day.instant(p)
        val dhuha = day.dhuha!!
        fun check(now: Instant, sunrise: Boolean, dhuhaShown: Boolean, highlighted: Int, target: Int, end: Instant) {
            store.update { it.copy(widgetSunrise = sunrise, widgetDhuha = dhuhaShown) }
            val view = PrayerWidget.build(context, now, bar = true).apply(compose.activity, null)
            val box = view.findViewById<ViewGroup>(android.R.id.background)
            val marked = (0 until box.childCount).map { i -> box.getChildAt(i) }.single { it.background != null }
            assertEquals(context.getString(highlighted), marked.findViewById<TextView>(R.id.name).text.toString())
            val name = context.getString(R.string.countdown_to, context.getString(target))
            assertEquals(name, view.findViewById<TextView>(R.id.target).text.toString())
            assertEquals(end, PrayerWidget.nextChange(store.flow.value, end.minusSeconds(20)))
        }
        val fajr = at(Prayer.FAJR).plusSeconds(600)
        val risen = at(Prayer.SUNRISE).plusSeconds(60)
        val later = dhuha.plusSeconds(60)
        check(fajr, true, true, R.string.sunrise, R.string.sunrise, at(Prayer.SUNRISE))
        check(fajr, false, true, R.string.fajr, R.string.sunrise, at(Prayer.SUNRISE))
        check(risen, true, true, R.string.dhuha, R.string.dhuha, dhuha)
        check(risen, true, false, R.string.dhuhr, R.string.dhuhr, at(Prayer.DHUHR))
        check(later, true, true, R.string.dhuhr, R.string.dhuhr, at(Prayer.DHUHR))
        // The bar is full again right after each of them.
        val bar = PrayerWidget.build(context, dhuha, bar = true).apply(compose.activity, null)
            .findViewById<ProgressBar>(R.id.remaining)
        assertEquals(1000, bar.progress)
    }

    @Test
    fun widgetExtrasAreSwitchedOnInSettings() {
        settings()
        compose.setContent { AwqatTheme { AwqatRoot(Tab.SETTINGS) } }
        compose.onNodeWithText(context.getString(R.string.sunrise)).performScrollTo().performClick()
        compose.onAllNodes(hasText(context.getString(R.string.dhuha))).onLast().performScrollTo().performClick()
        compose.waitForIdle()
        val s = SettingsStore.get(context).flow.value
        assertTrue(s.widgetSunrise && s.widgetDhuha)
        save("settings_widget", draw(compose.activity.window.decorView))
    }

    private fun ring(name: String, wDp: Int, hDp: Int, hour: Int = 10, minute: Int = 0, place: Place? = null): View {
        settings { it.copy(place = place ?: it.place) }
        val zone = SettingsStore.get(context).flow.value.place.zone
        val now = LocalDate.of(2027, 1, 7).atTime(hour, minute).atZone(zone).toInstant()
        val density = context.resources.displayMetrics.density
        val parent = FrameLayout(compose.activity)
        val view = RingWidget.build(context, now, SizeF(wDp.toFloat(), hDp.toFloat())).apply(compose.activity, parent)
        val w = (wDp * density).toInt()
        val h = (hDp * density).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        parent.setBackgroundColor(0xFF5B7F95.toInt())
        parent.addView(view)
        parent.layout(0, 0, w, h)
        save(name, draw(parent))
        for (id in listOf(R.id.name, R.id.time, R.id.left, R.id.date, R.id.left_unit)) {
            val t = view.findViewById<TextView>(id)
            if (!t.isVisible) continue
            assertEquals("${t.text}", 0, t.layout.getEllipsisCount(0))
            assertTrue("${t.text}", t.layout.getLineWidth(0) <= t.width && t.layout.height <= t.height)
            assertTrue("${t.text} ${t.textSize / density}", t.textSize / density >= if (id == R.id.left_unit) 5.5f else 9f)
        }
        // The ring is round and its text stays inside it.
        val ring = view.findViewById<View>(R.id.ring_left)
        assertTrue("${ring.width} ${ring.height}", ring.width >= 0.3f * h)
        val below = view.findViewById<View>(R.id.left_unit)
        for (id in listOf(R.id.left, R.id.left_unit)) {
            val t = view.findViewById<TextView>(id)
            assertTrue("${t.text}", !t.isVisible || t.layout.getLineWidth(0) < (if (below.isVisible) 0.68f else 0.75f) * ring.width)
        }
        return view
    }

    /** Like a clock's minute hand: whole until the last hour, a half at 30 minutes. */
    @Test
    fun ringRunsOutInTheLastHour() {
        settings()
        val schedule = SettingsStore.get(context).flow.value.schedule
        val asr = schedule.day(LocalDate.of(2027, 1, 7)).instant(Prayer.ASR)
        val views = listOf<(Instant) -> View>(
            { RingWidget.build(context, it, SizeF(372f, 100f)).apply(context, FrameLayout(context)) },
            { DialWidget.build(context, it, SizeF(340f, 190f)).apply(context, FrameLayout(context)) },
        )
        for (view in views) {
            fun part(minutes: Long, id: Int = R.id.ring_left): Float {
                val image = view(asr.minusSeconds(minutes * 60)).findViewById<ImageView>(id)
                val ring = (image.drawable as BitmapDrawable).bitmap.copy(Bitmap.Config.ARGB_8888, false)
                val radius = ring.width * 11 / 24f
                return (0 until 360).count {
                    val angle = Math.toRadians(it.toDouble())
                    ring.getPixel((ring.width / 2 + radius * sin(angle)).toInt(), (ring.width / 2 - radius * cos(angle)).toInt()) ushr 24 > 127
                } / 360f
            }
            for (minutes in listOf(180L, 61L, 60L)) assertEquals(1f, part(minutes), 0f)
            for (minutes in listOf(60L, 30L, 1L)) assertEquals(1f, part(minutes, R.id.ring_track), 0f)
            for (minutes in listOf(59L, 45L, 30L, 15L, 7L)) assertEquals(minutes / 60f, part(minutes), 0.01f)
            assertTrue("${part(1)}", part(1) in 0.01f..0.05f)
        }
        for ((name, minute) in listOf("ring_59" to 14, "ring_30" to 43, "ring_7" to 66, "ring_1" to 72)) ring(name, 372, 100, 14 + minute / 60, minute % 60)
        large("dial_59", false, 340, 190, 14, 14)
        val last = large("dial_15", false, 340, 190, 14, 58).findViewById<TextView>(R.id.left).text
        assertEquals("1500", last.filter { it.isLetterOrDigit() }.toString())
    }

    @Test
    fun ringShowsOnlyTheNextTime() {
        val view = ring("ring", 372, 100)
        fun text(id: Int, v: View = view) = v.findViewById<TextView>(id).text.toString()
        assertEquals(
            listOf("Dzuhur", "11.47", "Yogyakarta", "Kam, 7 Jan"),
            listOf(R.id.name, R.id.time, R.id.place, R.id.date).map { text(it) },
        )
        assertEquals("1 jam" to "47 menit", text(R.id.left) to text(R.id.left_unit))
        // The minutes and seconds tick by themselves. Hours are not shown without minutes, and neither are the zeros.
        val last = ring("ring_almost", 372, 100, 11, 40)
        assertEquals("0700", text(R.id.left, last).filter(Char::isDigit))
        assertFalse(last.findViewById<View>(R.id.left_unit).isVisible)
        // The colon lies on the point that Indonesian has there.
        val (ticking, colons) = listOf(R.id.left, R.id.colons).map { last.findViewById<TextView>(it) }
        assertTrue(ticking.text.contains('.') && colons.isVisible)
        fun middle(t: TextView) = t.left + t.layout.getPrimaryHorizontal(2) + t.paint.measureText(t.text, 2, 3) / 2
        assertEquals(middle(ticking), middle(colons), 0.6f)
        assertEquals(ticking.top + ticking.baseline, colons.top + colons.baseline)
        val whole = ring("ring_hours", 372, 100, 9, 47)
        assertEquals("2 jam", text(R.id.left, whole))
        assertFalse(whole.findViewById<View>(R.id.left_unit).isVisible)
        val now = LocalDate.of(2027, 1, 7).atTime(10, 0, 20).atZone(ZoneId.of("Asia/Jakarta")).toInstant()
        assertEquals(now.plusSeconds(40), RingWidget.nextChange(now))
    }

    @Test fun ringJustStarted() { ring("ring_full", 372, 100, 15, 14) }
    @Test fun ringLow() { ring("ring_low", 340, 56) }
    @Test fun ringNarrow() { ring("ring_narrow", 250, 70) }
    @Test fun ringNarrowest() { ring("ring_narrowest", 180, 90) }
    @Test fun ringHighCell() { ring("ring_high", 360, 150) }
    @Test fun ringTablet() { ring("ring_tablet", 700, 130) }
    @Test @Config(qualifiers = "en-rUS-xhdpi") fun ringLongPlace() { ring("ring_en", 340, 90, place = Places.all.maxBy { it.name.length }) }
    @Test @Config(qualifiers = "ar-ldrtl-night-xhdpi") fun ringArabicDark() { ring("ring_ar", 372, 100) }
    @Test @Config(qualifiers = "in-night-xhdpi") fun ringDark() { ring("ring_dark", 372, 100) }
    @Test @Config(sdk = [29]) fun ringAndroid10() { ring("ring_29", 372, 100) }

    /** The night can be long far from the equator: then there are two digits before the first colon. */
    @Test
    fun colonsInALongNight() {
        val zone = ZoneId.of("Europe/Oslo")
        settings { it.copy(place = Place("Oslo", "NO", 59.91, 10.75, zone.id)) }
        val schedule = SettingsStore.get(context).flow.value.schedule
        val now = LocalDate.of(2026, 12, 21).atTime(18, 0).atZone(zone).toInstant()
        val hours = Duration.between(now, schedule.countdown(now, false).until).toHours()
        val view = PrayerWidget.build(context, now, true, SizeF(360f, 100f)).apply(compose.activity, FrameLayout(compose.activity))
        assertTrue("$hours", hours >= 10)
        assertEquals("00:00:00", view.findViewById<TextView>(R.id.colons).text.toString())
    }

    /** Digits of other widths would not stand below the colon, and have one already. */
    @Test
    @Config(qualifiers = "fa-ldrtl-xhdpi")
    fun noColonOverOtherDigits() {
        for (id in listOf(R.id.left, R.id.colons)) assertEquals(id == R.id.left, ring("ring_fa_last", 372, 100, 11, 40).findViewById<View>(id).isVisible)
    }

    @Test
    fun ringFitsInAllLanguages() {
        for (tag in LANGUAGES) {
            RuntimeEnvironment.setQualifiers("+" + "b+" + tag.replace("-", "+"))
            ring("ring_lang_$tag", 340, 90, 15, 20)
            ring("ring_last_$tag", 340, 90, 17, 30)
            large("dial_last_$tag", false, 316, 191, 17, 30, least = 7f)
        }
    }

    private fun styled(style: WidgetStyle, ring: Boolean, name: String, height: Int = 100, light: Boolean = false): Bitmap {
        SettingsStore.get(context).update { it.copy(widgetStyle = style) }
        val now = LocalDate.of(2027, 1, 7).atTime(10, 0).atZone(ZoneId.of("Asia/Jakarta")).toInstant()
        val size = SizeF(360f, height.toFloat())
        val views = if (ring) RingWidget.build(context, now, size, light) else PrayerWidget.build(context, now, true, size, light)
        val view = views.apply(compose.activity, FrameLayout(compose.activity))
        repeat(2) {
            view.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height * 2, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, 720, height * 2)
        }
        return draw(view).also { save("style_${if (ring) "ring" else "five"}_${style}_$name", it) }
    }

    /** How opaque the background is, between the texts. */
    private fun opacity(bitmap: Bitmap, ring: Boolean) = (bitmap.getPixel(if (ring) 480 else 12, 100) ushr 24) / 255f

    @Test
    fun widgetStyleIsChosenInTheSettings() {
        settings()
        compose.setContent { AwqatTheme { AwqatRoot(Tab.SETTINGS) } }
        for ((label, style, opacity) in listOf(
            Triple("Semi transparan", WidgetStyle.SEMI, 0.8f), Triple("Transparan", WidgetStyle.CLEAR, 0f),
            Triple("Ikuti aplikasi", WidgetStyle.APP, 1f), Triple("Solid", WidgetStyle.SOLID, 1f),
        )) {
            compose.onNodeWithText(label).performScrollTo().performClick()
            compose.waitForIdle()
            assertEquals(style, SettingsStore.get(context).flow.value.widgetStyle)
            compose.onAllNodesWithText("Tema widget").assertCountEquals(if (style == WidgetStyle.CLEAR) 0 else 1)
            if (style == WidgetStyle.SEMI) save("settings_style", draw(compose.activity.window.decorView))
            for (ring in listOf(true, false)) assertEquals(opacity, opacity(styled(style, ring, "light"), ring), 0.01f)
        }
    }

    @Test
    @Config(qualifiers = "in-night-xhdpi")
    fun widgetStylesInTheDark() {
        settings()
        compose.setContent { AwqatTheme { AwqatRoot(Tab.SETTINGS) } }
        compose.onNodeWithText("Semi transparan").performScrollTo()
        save("settings_style_dark", draw(compose.activity.window.decorView))
        for ((style, opacity) in listOf(WidgetStyle.SEMI to 0.8f, WidgetStyle.CLEAR to 0f, WidgetStyle.SOLID to 1f)) {
            for (ring in listOf(true, false)) assertEquals(opacity, opacity(styled(style, ring, "dark"), ring), 0.01f)
        }
        styled(WidgetStyle.CLEAR, false, "tall", 220)
    }

    /** Without a background the text must stand out from the wallpaper, whatever the theme. */
    @Test
    @Config(qualifiers = "in-night-xhdpi")
    fun clearWidgetsAreDarkOnALightWallpaper() {
        settings()
        fun darkest(b: Bitmap) = (0 until 720).minOf { x ->
            (0 until 200).minOf { y -> b.getPixel(x, y).let { if (it ushr 24 == 255) (it shr 8) and 255 else 255 } }
        }
        fun texts(ring: Boolean, light: Boolean) = styled(WidgetStyle.CLEAR, ring, if (light) "black" else "white", light = light).let { if (ring) it else Bitmap.createBitmap(it, 0, 45, 130, 100).let { c -> Bitmap.createScaledBitmap(c, 720, 200, false) } }
        assertTrue(darkest(texts(true, false)) > 200 && darkest(texts(false, false)) > 200)
        assertTrue(darkest(texts(true, true)) < 60 && darkest(texts(false, true)) < 60)
    }

    @Test
    fun ringPreview() {
        val view = compose.activity.layoutInflater.inflate(R.layout.ring_preview, FrameLayout(compose.activity), false)
        view.measure(View.MeasureSpec.makeMeasureSpec(744, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 744, 200)
        save("ring_preview", draw(view))
    }

    /** Placed on its own it is redrawn too, as the clock moves on. */
    @Test
    fun ringIsKeptUpToDate() {
        settings()
        val shadow = shadowOf(AppWidgetManager.getInstance(context))
        val id = shadow.createWidget(RingWidget::class.java, R.layout.ring)
        assertTrue(RingWidget.isPlaced(context) && !PrayerWidget.isPlaced(context))
        val s = SettingsStore.get(context).flow.value
        val dhuhr = s.schedule.day(LocalDate.of(2027, 1, 7)).instant(Prayer.DHUHR)
        fun text(id2: Int) = shadow.getViewFor(id).findViewById<TextView>(id2).text.toString()
        refresh(context, dhuhr.minusSeconds(130))
        assertEquals("Dzuhur" to "0210", text(R.id.name) to text(R.id.left).filter(Char::isDigit))
        refresh(context, dhuhr.minusSeconds(120))
        assertEquals("0200", text(R.id.left).filter(Char::isDigit))
        refresh(context, dhuhr)
        assertEquals("Ashar", text(R.id.name))
        assertEquals("3 jam", text(R.id.left)) // and no longer ticks
    }

    /** Draws a large widget and checks that all its text fits. */
    private fun large(
        name: String, sun: Boolean, wDp: Int, hDp: Int, hour: Int = 10, minute: Int = 0, place: Place? = null,
        style: WidgetStyle = WidgetStyle.SOLID, extras: Boolean = false, light: Boolean = false, least: Float = 9f,
    ): View {
        settings { it.copy(place = place ?: it.place, widgetStyle = style, widgetSunrise = extras, widgetDhuha = extras) }
        val zone = SettingsStore.get(context).flow.value.place.zone
        val now = LocalDate.of(2027, 1, 7).atTime(hour, minute).atZone(zone).toInstant()
        val density = context.resources.displayMetrics.density
        val size = SizeF(wDp.toFloat(), hDp.toFloat())
        val parent = FrameLayout(compose.activity)
        val views = if (sun) SunWidget.build(context, now, size, light) else DialWidget.build(context, now, size, light)
        val view = views.apply(compose.activity, parent)
        val w = (wDp * density).toInt()
        val h = (hDp * density).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        parent.setBackgroundColor(if (light) 0xFFEBEBE6.toInt() else 0xFF5B7F95.toInt())
        parent.addView(view)
        parent.layout(0, 0, w, h)
        save(name, draw(parent))
        val texts = view.texts()
        assertEquals((if (sun) 6 else 4) + 2 * if (extras) 7 else 5, texts.size)
        for (t in texts) {
            if (!t.isVisible) continue
            if (t.id != R.id.place) assertEquals("$name ${t.text}", 0, t.layout.getEllipsisCount(0))
            assertEquals("$name ${t.text}", 1, t.layout.lineCount)
            assertTrue("$name ${t.text} ${t.layout.height} ${t.height}", t.layout.height <= t.height)
            assertTrue("$name ${t.text} ${t.textSize / density}", t.textSize / density >= least)
            if (t.id != R.id.place) assertTrue("$name ${t.text}", t.layout.getLineWidth(0) <= t.width - t.paddingLeft - t.paddingRight + 1)
        }
        return view
    }

    private fun View.texts(): List<TextView> = when (this) {
        is TextView -> listOf(this)
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        else -> emptyList()
    }

    private fun both(name: String, hour: Int = 10, minute: Int = 0, style: WidgetStyle = WidgetStyle.SOLID, light: Boolean = false, extras: Boolean = false) {
        large("sun_$name", true, 340, 290, hour, minute, style = style, light = light, extras = extras, least = if (extras) 7f else 9f)
        large("dial_$name", false, 340, 190, hour, minute, style = style, light = light, extras = extras)
    }

    @Test
    fun largeWidgetsShowTheNextTime() {
        both("day")
        val dial = large("dial_day", false, 340, 190)
        assertEquals(listOf("Dzuhur", "11.47"), dial.texts().take(2).map { it.text.toString() })
        assertEquals("147", dial.findViewById<TextView>(R.id.left).text.filter(Char::isDigit).toString())
    }

    /** Minutes and seconds in the last hour, which the launcher counts. */
    @Test
    fun largeSunCountsSecondsInTheLastHour() {
        for ((minute, digits) in listOf(3 to "310", 14 to "5900", 58 to "1500")) {
            val view = large("sun_left_$minute", true, 340, 290, if (minute == 3) 12 else 14, minute)
            val left = view.findViewById<Chronometer>(R.id.left)
            val colons = view.findViewById<TextView>(R.id.colons)
            assertEquals(digits, left.text.filter(Char::isDigit).toString())
            assertEquals(minute != 3, colons.isVisible)
            assertTrue(left.isVisible && left.isCountDown)
            if (minute != 3) assertEquals(listOf(left.left, left.baseline, left.width), listOf(colons.left, colons.baseline, colons.width))
        }
    }

    @Test fun largeWidgetsAfterIsha() = both("night", 22)
    @Test fun largeWidgetsDuringFajr() = both("fajr", 4, 30)
    @Test fun largeWidgetsBeforeAsr() = both("noon", 12, 3)
    @Test fun largeWidgetsAlmost() = both("almost", 17, 58)
    @Test fun largeWidgetsWithExtras() = both("extras", extras = true)
    @Test fun largeWidgetsSemi() = both("semi", 13, style = WidgetStyle.SEMI)
    @Test @Config(qualifiers = "in-night-xhdpi") fun largeWidgetsDark() = both("dark", 13, style = WidgetStyle.SEMI)
    @Test fun largeWidgetsClear() = both("clear", 13, style = WidgetStyle.CLEAR)
    @Test fun largeWidgetsClearOnLight() = both("clear_light", 13, style = WidgetStyle.CLEAR, light = true)
    @Test @Config(qualifiers = "ar-ldrtl-night-xhdpi") fun largeWidgetsArabic() = both("ar", 13)
    @Test @Config(sdk = [29]) fun largeWidgetsAndroid10() = both("29", 13)

    @Test
    fun largeWidgetsInOtherSizes() {
        large("sun_two_rows", true, 316, 191)
        large("sun_small", true, 220, 150, least = 7f)
        large("sun_tablet", true, 700, 340)
        large("dial_small", false, 220, 130, least = 7f)
        large("dial_high", false, 316, 240)
        large("dial_tablet", false, 700, 260)
        val north = Place("Tromsø", "Norway", 69.65, 18.96, "Europe/Oslo")
        large("sun_north", true, 340, 290, 12, place = north)
    }

    /** Where there is much room the curve gets it. */
    @Test @Config(qualifiers = "in-night-xhdpi")
    fun largeSunKeepsItsTimesLow() {
        val density = context.resources.displayMetrics.density
        for (height in listOf(329, 420)) {
            val view = large("sun_high_$height", true, 356, height, 16, 54, style = WidgetStyle.SEMI)
            val cells = view.findViewById<ViewGroup>(R.id.cells)
            assertTrue((0 until cells.childCount).all { cells.getChildAt(it).height <= 57 * density })
            assertTrue(view.findViewById<TextView>(R.id.left).textSize <= 15.1f * density)
            assertTrue(view.findViewById<View>(R.id.chart).let { it.height - it.paddingBottom } > 0.5f * height * density)
        }
    }

    @Test
    fun largeWidgetsFitInAllLanguages() {
        for (tag in LANGUAGES) {
            RuntimeEnvironment.setQualifiers("+b+" + tag.replace('-', '+'))
            large("sun_lang_$tag", true, 316, 290, 15, 20, least = 8f)
            large("dial_lang_$tag", false, 316, 191, 15, 20, least = 8f)
        }
    }

    @Test
    fun largePreviews() {
        for ((name, layout, height) in listOf(Triple("sun", R.layout.sun_preview, 290), Triple("dial", R.layout.dial_preview, 190))) {
            val view = compose.activity.layoutInflater.inflate(layout, FrameLayout(compose.activity), false)
            view.measure(View.MeasureSpec.makeMeasureSpec(680, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height * 2, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, 680, height * 2)
            save("${name}_preview", draw(view))
        }
    }

    /** Draws the card and checks that all its text fits. Only the place's name may be cut off. */
    private fun card(
        name: String, w: Float = 340f, h: Float = 90f, hour: Int = 10, minute: Int = 0, style: WidgetStyle = WidgetStyle.SOLID,
        light: Boolean = false, extras: Boolean = false, least: Float = 9f, date: LocalDate = LocalDate.of(2027, 1, 8),
    ): View {
        settings()
        val now = date.atTime(hour, minute).atZone(SettingsStore.get(context).flow.value.place.zone).toInstant()
        val density = context.resources.displayMetrics.density
        val parent = FrameLayout(compose.activity)
        val view = CardWidget.build(context, now, SizeF(w, h), light, WidgetOptions(style, extras, extras)).apply(context, parent)
        parent.addView(view)
        parent.setBackgroundColor(if (light) 0xFFEBEBE6.toInt() else 0xFF5B7F95.toInt())
        parent.measure(View.MeasureSpec.makeMeasureSpec((w * density).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((h * density).toInt(), View.MeasureSpec.EXACTLY))
        parent.layout(0, 0, parent.measuredWidth, parent.measuredHeight)
        save("card_$name", draw(parent))
        val cells = view.findViewById<ViewGroup>(R.id.cells)
        for (t in view.texts().filter { it.isShownIn() }) {
            val about = "$name ${t.text} ${t.textSize / density} ${t.layout.height} ${t.height}"
            assertTrue(about, t.layout.height <= t.height && t.textSize / density >= least)
            if (t.id != R.id.place) assertTrue(about, t.layout.getEllipsisCount(0) == 0 && t.layout.getLineWidth(0) <= t.width + 1)
        }
        for (i in 0 until cells.childCount) {
            val cell = cells.getChildAt(i) as ViewGroup
            assertTrue("$name $i", cell.getChildAt(0).top >= 0 && cell.getChildAt(1).bottom <= cell.height)
        }
        val footer = view.findViewById<ViewGroup>(R.id.footer)
        val last = footer.getChildAt(footer.childCount - 1)
        assertTrue(name, last.left >= footer.paddingLeft && last.right <= footer.width - footer.paddingRight)
        assertEquals(name, view.height, footer.bottom)
        for (i in 0 until footer.childCount) footer.getChildAt(i).takeIf { it.isVisible && it.id != R.id.space }?.let {
            assertEquals("$name $i", footer.height / 2f, (it.top + it.bottom) / 2f, 1f)
        }
        return view
    }

    @Test
    fun cardShowsAllInOneBox() {
        val view = card("day")
        fun text(id: Int) = view.findViewById<TextView>(id).text.toString()
        assertEquals(listOf("Yogyakarta", "• Jum, 8 Jan", "Menuju Jumat"), listOf(R.id.place, R.id.date, R.id.target).map(::text))
        assertEquals("14800", text(R.id.countdown).filter(Char::isDigit))
        assertFalse(view.findViewById<View>(R.id.ring).isShownIn())
        assertEquals("Menuju Terbit", card("fajr", hour = 4, minute = 30).findViewById<TextView>(R.id.target).text.toString())
        card("night", hour = 22)
        card("noon", hour = 12, minute = 30)
        card("extras", extras = true)
        card("semi", style = WidgetStyle.SEMI)
        card("clear", style = WidgetStyle.CLEAR)
        card("clear_light", style = WidgetStyle.CLEAR, light = true)
    }

    @Test
    fun cardInOtherSizes() {
        card("low", h = 55f, least = 8f)
        card("low_hour", h = 55f, hour = 11, minute = 20, least = 8f)
        card("lowest", h = 48f, least = 7f)
        card("smallest", w = 180f, h = 48f, least = 5f)
        card("smallest_fajr", w = 180f, h = 48f, hour = 4, minute = 30, least = 5f)
        card("narrow", w = 250f)
        card("high", w = 391f, h = 111f)
        card("tablet", w = 700f, h = 200f)
    }

    /** The ring comes with the last hour and then tells the minutes, like the part of a clock's face before the twelve. */
    @Test
    fun cardShowsARingInTheLastHour() {
        fun ring(name: String, hour: Int, minute: Int) = card(name, hour = hour, minute = minute).findViewById<View>(R.id.ring)
        assertFalse(ring("hour_61", 10, 47).isShownIn())
        assertTrue(ring("hour_60", 10, 48).isShownIn())
        for (left in listOf(45, 30, 15, 5)) {
            val image = ring("hour_$left", 11, 48 - left).findViewById<ImageView>(R.id.ring_left)
            assertEquals(image.width, image.height)
            val picture = createBitmap(image.width, image.height).also { image.draw(Canvas(it)) }
            val middle = image.width / 2
            val edge = image.width / 10
            // At a quarter past, half past and a quarter to, but only where some of the time is left.
            val right = Color.alpha(picture[image.width - 1 - edge, middle - edge * 2]) > 100
            val leftSide = Color.alpha(picture[edge, middle - edge * 2]) > 100
            assertEquals("$left", listOf(left > 45, left >= 15), listOf(right, leftSide))
        }
        card("hour_semi", hour = 11, minute = 20, style = WidgetStyle.SEMI)
        card("hour_clear", hour = 11, minute = 20, style = WidgetStyle.CLEAR)
        card("hour_clear_light", hour = 11, minute = 20, style = WidgetStyle.CLEAR, light = true)
    }

    /** The launcher keeps its views, so the outline has to go from them and come back, and nothing else may change. */
    @Test
    fun outlineOfClearWidgetsCanBeHidden() {
        settings()
        val density = context.resources.displayMetrics.density
        val now = LocalDate.of(2027, 1, 8).atTime(11, 20).atZone(ZoneId.of("Asia/Jakarta")).toInstant()
        val sheets = listOf(false, true).map { light ->
            WidgetKind.entries.map { kind ->
                val size = SizeF(340f, when (kind) { WidgetKind.SUN -> 290f; WidgetKind.DIAL -> 190f; else -> 90f })
                val (w, h) = listOf(size.width, size.height).map { (it * density).toInt() }
                fun drawing(style: WidgetStyle, outline: Boolean): RemoteViews {
                    val options = WidgetOptions(style, sunrise = false, dhuha = false, outline = outline)
                    return when (kind) {
                        WidgetKind.TIMES -> PrayerWidget.build(context, now, true, size, light, options)
                        WidgetKind.RING -> RingWidget.build(context, now, size, light, options)
                        WidgetKind.SUN -> SunWidget.build(context, now, size, light, options)
                        WidgetKind.DIAL -> DialWidget.build(context, now, size, light, options)
                        WidgetKind.CARD -> CardWidget.build(context, now, size, light, options)
                    }
                }
                fun picture(view: View): Bitmap {
                    view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                    view.layout(0, 0, w, h)
                    return draw(view)
                }
                fun View.box() = findViewById<View>(android.R.id.background)
                val view = drawing(WidgetStyle.CLEAR, true).apply(context, FrameLayout(context))
                val with = picture(view)
                val padding = view.box().paddingLeft
                assertNotNull("$kind", view.box().background)
                drawing(WidgetStyle.CLEAR, false).reapply(context, view)
                val without = picture(view)
                assertNull("$kind", view.box().background)
                assertEquals("$kind", padding, view.box().paddingLeft)
                // At the middle of the left edge of the box there is nothing any more.
                val y = (view.box().parent as View).let { if (kind == WidgetKind.TIMES) view.box().top + view.box().height / 2 else h / 2 }
                assertTrue("$kind", with.getPixel(1, y) ushr 24 > 0 && (kind == WidgetKind.CARD || without.getPixel(1, y) ushr 24 == 0))
                drawing(WidgetStyle.CLEAR, true).reapply(context, view)
                assertTrue("$kind", picture(view).sameAs(with))
                // Other styles keep their background.
                assertNotNull("$kind", drawing(WidgetStyle.SOLID, false).apply(context, FrameLayout(context)).box().background)
                without
            }
        }
        val gap = 16
        val sheet = Bitmap.createBitmap(sheets[0][0].width * 2 + 4 * gap, sheets[0].sumOf { it.height + gap } + gap, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(0xFF5B7F95.toInt()) }
        canvas.drawRect(sheet.width / 2f, 0f, sheet.width.toFloat(), sheet.height.toFloat(), android.graphics.Paint().apply { color = 0xFFEBEBE6.toInt() })
        for ((x, sheetColumn) in sheets.withIndex()) {
            var y = gap
            for (b in sheetColumn) { canvas.drawBitmap(b, (gap + x * (b.width + 2 * gap)).toFloat(), y.toFloat(), null); y += b.height + gap }
        }
        save("no_outline", sheet)
    }

    /** With the colon on the point that Indonesian has there. */
    @Test
    fun allWidgetsCountDownInBold() {
        settings()
        val density = context.resources.displayMetrics.density
        for (kind in WidgetKind.entries) for (style in listOf(WidgetStyle.SOLID, WidgetStyle.CLEAR)) for (hour in listOf(9, 11)) {
            val now = LocalDate.of(2027, 1, 8).atTime(hour, 20).atZone(ZoneId.of("Asia/Jakarta")).toInstant()
            val size = SizeF(340f, when (kind) { WidgetKind.SUN -> 290f; WidgetKind.DIAL -> 190f; else -> 90f })
            val view = kind.preview(context, now, size, WidgetOptions(style, sunrise = false, dhuha = false)).apply(context, FrameLayout(context))
            val (w, h) = listOf(size.width, size.height).map { View.MeasureSpec.makeMeasureSpec((it * density).toInt(), View.MeasureSpec.EXACTLY) }
            view.measure(w, h)
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            save("bold_${kind}_${style}_$hour", draw(view))
            val about = "$kind $style $hour"
            val ticking = view.findViewById<TextView>(R.id.countdown) ?: view.findViewById(R.id.left)
            val colons = view.findViewById<TextView>(R.id.colons)
            assertTrue(about, ticking.typeface.isBold && colons.typeface.isBold)
            for (id in listOf(R.id.target, R.id.left_unit)) view.findViewById<TextView>(id)?.let { assertFalse(about, it.typeface.isBold) }
            assertEquals(about, ticking.text.contains('.'), colons.isVisible)
            if (!colons.isVisible) continue
            val at = ticking.text.indexOf('.')
            fun middle(t: TextView) = t.left + t.layout.getPrimaryHorizontal(at) + t.paint.measureText(t.text, at, at + 1) / 2
            assertEquals(about, middle(ticking), middle(colons), 0.6f)
            assertEquals(about, ticking.top + ticking.baseline, colons.top + colons.baseline)
        }
    }

    @Test @Config(qualifiers = "in-night-xhdpi") fun cardAtNight() { card("dark"); card("hour_dark", hour = 11, minute = 20) }
    @Test @Config(qualifiers = "ar-ldrtl-night-xhdpi") fun cardInArabic() { card("ar"); card("ar_fajr", hour = 4, minute = 30) }
    @Test @Config(sdk = [29]) fun cardOnAndroid10() { card("29"); card("29_clear", style = WidgetStyle.CLEAR) }

    @Test
    fun cardFitsInAllLanguages() {
        for (tag in LANGUAGES) {
            RuntimeEnvironment.setQualifiers("+b+" + tag.replace('-', '+'))
            card("lang_$tag", w = 316f, least = 7f)
            card("lang_fajr_$tag", w = 316f, hour = 4, minute = 30, least = 7f)
        }
    }

    @Test
    fun cardPreviewInPicker() {
        val view = compose.activity.layoutInflater.inflate(R.layout.card_preview, FrameLayout(compose.activity), false)
        view.measure(View.MeasureSpec.makeMeasureSpec(680, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(180, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 680, 180)
        save("card_preview", draw(view))
    }

    @Test
    fun cardIsKeptUpToDate() {
        settings()
        val s = SettingsStore.get(context).flow.value
        val dhuhr = s.schedule.day(LocalDate.of(2027, 1, 7)).instant(Prayer.DHUHR)
        val shadow = shadowOf(AppWidgetManager.getInstance(context))
        val id = shadow.createWidget(CardWidget::class.java, R.layout.card)
        fun next(before: Long) = Duration.between(CardWidget.nextChange(context, s, dhuhr.minusSeconds(before)), dhuhr).seconds
        assertEquals(listOf(3600L, 3540L, 60L, 0L), listOf(3 * 3600L, 3600L, 100L, 1L).map(::next))
        fun target() = shadow.getViewFor(id).findViewById<TextView>(R.id.target).text.toString()
        refresh(context, dhuhr.minusSeconds(130))
        assertEquals("Menuju Dzuhur", target())
        refresh(context, dhuhr)
        assertEquals("Menuju Ashar", target())
    }

    /** Placed on their own they are redrawn too, as the clock moves on. */
    @Test
    fun largeWidgetsAreKeptUpToDate() {
        settings()
        val shadow = shadowOf(AppWidgetManager.getInstance(context))
        val ids = listOf(shadow.createWidget(SunWidget::class.java, R.layout.sun), shadow.createWidget(DialWidget::class.java, R.layout.dial))
        val dhuhr = SettingsStore.get(context).flow.value.schedule.day(LocalDate.of(2027, 1, 7)).instant(Prayer.DHUHR)
        fun texts(view: Int) = ids.map { shadow.getViewFor(it).findViewById<TextView>(view).text.toString() }
        refresh(context, dhuhr.minusSeconds(130))
        assertEquals(listOf("Dzuhur", "Dzuhur"), texts(R.id.name))
        assertEquals(listOf("0210", "0210"), texts(R.id.left).map { it.filter(Char::isDigit) })
        refresh(context, dhuhr)
        assertEquals(listOf("Ashar", "Ashar"), texts(R.id.name))
    }

    /** Each kind in its editor, where a change reaches that widget only. */
    private fun edit(name: String, all: Boolean = false) {
        settings()
        val shadow = shadowOf(AppWidgetManager.getInstance(context))
        val store = WidgetOptionsStore(context)
        val text = ContextCompat.getContextForLanguage(context)
        for (kind in WidgetKind.entries) {
            val (id, other) = List(2) { shadow.createWidget(kind.provider, R.layout.widget) }
            ActivityScenario.launchActivityForResult<WidgetEditActivity>(WidgetEditActivity.intent(context, id)).use { scenario ->
                fun save(state: String) {
                    compose.waitForIdle()
                    scenario.onActivity { save("${name}_${kind.name.lowercase()}_$state", draw(it.window.decorView)) }
                }
                fun tap(label: Int) = compose.onNodeWithText(text.getString(label)).performScrollTo().performClick()
                save("usual")
                if (all) return@use
                compose.onNodeWithText(text.getString(R.string.widget_reset)).assertIsNotEnabled()
                tap(R.string.style_semi)
                tap(R.string.theme_dark)
                tap(R.string.dhuha)
                if (kind.canShowSunrise) tap(R.string.sunrise)
                if (kind.canShowPlace) tap(R.string.widget_place) else compose.onNodeWithText(text.getString(R.string.widget_place)).assertDoesNotExist()
                tap(R.string.widget_countdown)
                save("own")
                assertEquals(WidgetOptions(WidgetStyle.SEMI, kind.canShowSunrise, true, !kind.canShowPlace, false, WidgetTheme.DARK), store[id])
                assertNull(store[other])
                val times = { widget: Int -> shadow.getViewFor(widget).texts().map { it.text.toString() } }
                if (kind.canShowSunrise) assertTrue("Dhuha" in times(id) && "Dhuha" !in times(other))
                if (kind.canShowPlace) {
                    // The date, since at the smallest size the place itself gives way to a long name, such as Maghrib.
                    fun date(widget: Int) = shadow.getViewFor(widget).findViewById<View>(R.id.date)
                    // Shortly before sunrise the smallest card says what it counts down to instead.
                    val target = if (kind == WidgetKind.CARD) shadow.getViewFor(other).findViewById<View>(R.id.target) else null
                    assertTrue("$kind", date(other).isShownIn() || target?.isShownIn() == true)
                    assertFalse("$kind", date(id)?.isShownIn() == true)
                }
                tap(R.string.widget_reset)
                compose.waitForIdle()
                assertNull(store[id])
                tap(R.string.style_clear)
                compose.onNodeWithText(text.getString(R.string.widget_theme)).assertDoesNotExist()
                fun box() = shadow.getViewFor(id).findViewById<View>(android.R.id.background).background
                assertNotNull("$kind", box())
                tap(R.string.widget_outline)
                save("no_outline")
                assertNull("$kind", box())
                compose.onNodeWithText(text.getString(R.string.close)).performClick()
                assertEquals(Activity.RESULT_OK, scenario.result.resultCode)
                assertEquals(id, scenario.result.resultData.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))
            }
            if (all) continue
            assertEquals(WidgetStyle.CLEAR to false, store[id]?.run { style to outline })
            kind.provider.getDeclaredConstructor().newInstance().onDeleted(context, intArrayOf(id))
            assertNull(store[id])
        }
    }

    private fun View.isShownIn(): Boolean = isVisible && ((parent as? View)?.isShownIn() ?: true)

    @Test @Config(qualifiers = "in-w392dp-h850dp-xhdpi") fun widgetIsEdited() = edit("edit")
    @Test @Config(qualifiers = "ar-ldrtl-w392dp-h850dp-night-xhdpi") fun widgetIsEditedInArabic() = edit("edit_ar", all = true)
    @Test @Config(qualifiers = "de-w360dp-h740dp-xhdpi", sdk = [29]) fun widgetIsEditedInGerman() = edit("edit_de", all = true)

    @Test
    fun editingAWidgetThatIsNotOursDoesNothing() {
        ActivityScenario.launchActivityForResult<WidgetEditActivity>(WidgetEditActivity.intent(context, 4711)).use {
            assertEquals(Activity.RESULT_CANCELED, it.result.resultCode)
        }
    }

    /** All kinds without place and date, also where that makes room for the bar. */
    @Test
    fun widgetsWithoutPlaceAndDate() {
        settings()
        val now = LocalDate.of(2027, 1, 7).atTime(10, 0).atZone(SettingsStore.get(context).flow.value.place.zone).toInstant()
        val options = WidgetOptions(WidgetStyle.SOLID, sunrise = false, dhuha = false, place = false)
        for ((name, kind, size) in listOf(
            Triple("times", WidgetKind.TIMES, SizeF(340f, 90f)), Triple("times_low", WidgetKind.TIMES, SizeF(340f, 55f)),
            Triple("times_tall", WidgetKind.TIMES, SizeF(340f, 200f)), Triple("ring", WidgetKind.RING, SizeF(340f, 90f)),
            Triple("ring_low", WidgetKind.RING, SizeF(250f, 50f)), Triple("sun", WidgetKind.SUN, SizeF(340f, 290f)),
            Triple("card", WidgetKind.CARD, SizeF(340f, 90f)), Triple("card_low", WidgetKind.CARD, SizeF(250f, 50f)),
        )) {
            val view = kind.preview(context, now, size, options).apply(context, FrameLayout(context))
            view.measure(View.MeasureSpec.makeMeasureSpec((size.width * 2).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((size.height * 2).toInt(), View.MeasureSpec.EXACTLY))
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            save("noplace_$name", draw(view))
            val texts = view.texts().filter { it.isShownIn() && it.text.isNotEmpty() }
            assertTrue(name, texts.none { it.id == R.id.place || it.id == R.id.date })
            for (t in texts) assertTrue("$name ${t.text}", t.layout.height <= t.height && t.layout.getEllipsisCount(0) == 0)
            if (kind == WidgetKind.TIMES) assertTrue(name, view.findViewById<ProgressBar>(R.id.remaining) != null)
        }
    }

    /** Nothing tells the time left, in any kind, whether hours or minutes remain. */
    @Test
    fun widgetsWithoutCountdown() {
        settings()
        val zone = SettingsStore.get(context).flow.value.place.zone
        val countdown = setOf(R.id.left, R.id.left_unit, R.id.colons, R.id.countdown, R.id.target, R.id.remaining, R.id.ring_left, R.id.ring_track)
        fun all(view: View): List<View> =
            listOf(view) + ((view as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())
        for ((name, kind, size) in listOf(
            Triple("times", WidgetKind.TIMES, SizeF(340f, 90f)), Triple("times_low", WidgetKind.TIMES, SizeF(340f, 55f)),
            Triple("times_high", WidgetKind.TIMES, SizeF(391f, 111f)), Triple("times_tall", WidgetKind.TIMES, SizeF(391f, 222f)),
            Triple("times_tablet", WidgetKind.TIMES, SizeF(700f, 240f)),
            Triple("ring", WidgetKind.RING, SizeF(340f, 90f)), Triple("ring_low", WidgetKind.RING, SizeF(250f, 50f)),
            Triple("sun", WidgetKind.SUN, SizeF(340f, 290f)), Triple("dial", WidgetKind.DIAL, SizeF(340f, 190f)),
            Triple("dial_small", WidgetKind.DIAL, SizeF(220f, 130f)),
            Triple("card", WidgetKind.CARD, SizeF(340f, 90f)), Triple("card_low", WidgetKind.CARD, SizeF(250f, 50f)),
        )) for (place in listOf(true, false)) for (hour in listOf(10, 11)) {
            val now = LocalDate.of(2027, 1, 7).atTime(hour, 20).atZone(zone).toInstant()
            val options = WidgetOptions(WidgetStyle.SOLID, sunrise = false, dhuha = false, place = place, countdown = false)
            val view = kind.preview(context, now, size, options).apply(context, FrameLayout(context))
            repeat(2) { // autosize settles on the second pass
                view.measure(View.MeasureSpec.makeMeasureSpec((size.width * 2).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((size.height * 2).toInt(), View.MeasureSpec.EXACTLY))
                view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            }
            if (hour == 10) save("nocount_${name}_$place", draw(view))
            assertEquals(name, emptyList<View>(), all(view).filter { it.id in countdown && it.isShownIn() })
            fun left(v: View): Int = if (v === view) 0 else v.left + left(v.parent as View)
            if (kind == WidgetKind.DIAL) {
                assertFalse(view.findViewById<View>(R.id.ring).isShownIn())
                val cells = view.findViewById<View>(R.id.cells)
                assertEquals(left(cells), view.width - left(cells) - cells.width)
            }
            if (kind == WidgetKind.SUN) {
                val (first, last) = listOf(R.id.name, R.id.time).map { view.findViewById<View>(it) }
                assertEquals(left(first).toFloat(), (view.width - left(last) - last.width).toFloat(), 13f) // the name's margin
            }
            for (t in view.texts().filter { it.isShownIn() && it.text.isNotEmpty() && it.id != R.id.place }) {
                assertTrue("$name ${t.text}", t.layout.height <= t.height && t.layout.getEllipsisCount(0) == 0)
                assertTrue("$name ${t.text}", t.layout.getLineWidth(0) <= t.width)
            }
        }
    }

    /** A widget with Dhuha must be redrawn when that begins, though the settings leave it out. */
    @Test
    fun editedWidgetIsRedrawnInTime() {
        settings()
        val s = SettingsStore.get(context).flow.value
        val day = s.schedule.day(LocalDate.of(2027, 1, 7))
        val now = day.dhuha!!.minusSeconds(20)
        val shadow = shadowOf(AppWidgetManager.getInstance(context))
        assertNull(PrayerWidget.nextChange(context, s, now))
        val id = shadow.createWidget(PrayerWidget::class.java, R.layout.widget)
        WidgetOptionsStore(context)[id] = WidgetOptions(WidgetStyle.SOLID, sunrise = false, dhuha = true)
        assertEquals(day.dhuha, PrayerWidget.nextChange(context, s, now))
        WidgetOptionsStore(context)[id] = null
        assertEquals(PrayerWidget.nextChange(s, now), PrayerWidget.nextChange(context, s, now))
    }

    @Test
    fun placedWidgetsAreListedInTheSettings() {
        settings()
        val id = shadowOf(AppWidgetManager.getInstance(context)).createWidget(SunWidget::class.java, R.layout.sun)
        compose.setContent { AwqatTheme { AwqatRoot(Tab.SETTINGS) } }
        compose.onNodeWithText("Edit widget").performScrollTo().performClick()
        save("settings_edit", draw(compose.activity.window.decorView))
        val started = shadowOf(compose.activity).nextStartedActivity
        assertEquals(WidgetEditActivity::class.java.name, started.component?.className)
        assertEquals(id, started.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))
    }

    /** On a phone, a taller widget looks as in one row and stays in the middle. */
    @Test
    fun widgetMadeTallerIsNotStretched() {
        fun box(view: View) = view.findViewById<ViewGroup>(android.R.id.background)
        fun texts(view: View) = view.texts().map { it.textSize }
        var row = 0 to emptyList<Float>()
        widget("widget_row", 360, 100) { row = box(it).height to texts(it) }
        for (height in listOf(140, 200)) widget("widget_tall_$height", 360, height) {
            assertEquals(row, box(it).height to texts(it))
            val above = it.findViewById<View>(R.id.header).top
            assertTrue("$above", above > 0)
            assertEquals(above, it.height - it.findViewById<View>(R.id.footer).bottom)
        }
        // All of a high row is used, with larger text, and two such rows look nearly the same.
        fun time(view: View) = box(view).getChildAt(0).findViewById<TextView>(R.id.time).textSize
        var high = 0f
        for (height in listOf(111, 125)) widget("widget_high_$height", 391, height) {
            assertEquals(0, it.findViewById<View>(R.id.header).top)
            assertEquals(it.height, it.findViewById<View>(R.id.footer).bottom)
            assertTrue("${time(it)}", time(it) > 20.5f * context.resources.displayMetrics.density)
            assertEquals(1, (0 until 5).map { i -> box(it).getChildAt(i).findViewById<TextView>(R.id.time).textSize }.distinct().size)
            if (height == 111) high = time(it)
        }
        widget("widget_high_two", 391, 222) {
            assertEquals(high, time(it), 0.1f)
            assertTrue(it.findViewById<View>(R.id.header).top > 0)
        }
        val info = context.resources.getXml(R.xml.prayer_widget)
        while (info.name != "appwidget-provider") info.next()
        val resizable = info.getAttributeIntValue("http://schemas.android.com/apk/res/android", "resizeMode", 0)
        assertEquals(android.appwidget.AppWidgetProviderInfo.RESIZE_BOTH, resizable)
    }

    /** The launcher first resizes what it has, and gets the drawing for the new size after that. */
    @Test
    fun widgetResizedLooksAsPlacedAtThatSize() {
        settings()
        val now = LocalDate.of(2027, 1, 7).atTime(10, 0).atZone(ZoneId.of("Asia/Jakarta")).toInstant()
        val density = context.resources.displayMetrics.density
        val wrong = mutableListOf<String>()
        for (kind in WidgetKind.entries) {
            fun drawing(size: SizeF, place: Boolean = true) = kind.preview(context, now, size, WidgetOptions(WidgetStyle.SEMI, true, false, place))
            fun lay(view: View, size: SizeF) = repeat(2) {
                val (w, h) = listOf(size.width, size.height).map { (it * density).toInt() }
                view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, w, h)
            }
            fun bounds(view: View): List<String> = listOf("${view.javaClass.simpleName} ${view.left} ${view.top} ${view.right} ${view.bottom}") +
                ((view as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { bounds(g.getChildAt(it)) } } ?: emptyList())
            val height = when (kind) { WidgetKind.DIAL -> 214f; WidgetKind.SUN -> 300f; else -> 90f }
            val sizes = listOf(SizeF(356f, height), SizeF(240f, height), SizeF(356f, height), SizeF(356f, height * 0.8f), SizeF(356f, height))
            val placed = drawing(sizes[0]).apply(context, FrameLayout(context))
            lay(placed, sizes[0])
            for ((step, size) in sizes.withIndex().drop(1)) {
                lay(placed, size)
                drawing(size).reapply(context, placed)
                lay(placed, size)
                val fresh = drawing(size).apply(context, FrameLayout(context)).also { lay(it, size) }
                val differences = bounds(fresh).zip(bounds(placed)).filter { (a, b) -> a != b }
                if (differences.isNotEmpty()) wrong += "$kind $step $size: ${differences.take(3)}"
                if (kind == WidgetKind.DIAL && step == sizes.lastIndex) save("dial_resized", draw(placed))
            }
            // The same for what the user edits.
            for (place in listOf(false, true)) drawing(sizes[0], place).reapply(context, placed)
            lay(placed, sizes[0])
            val fresh = drawing(sizes[0]).apply(context, FrameLayout(context)).also { lay(it, sizes[0]) }
            if (bounds(fresh) != bounds(placed)) wrong += "$kind edited"
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    fun widgetTwoRowsKeepsThePrayersSideBySide() = widget("widget_two_rows", 360, 200) {
        val box = it.findViewById<ViewGroup>(android.R.id.background)
        val cells = (0 until box.childCount).map(box::getChildAt)
        assertTrue(cells.zipWithNext().all { (a, b) -> a.right <= b.left && a.top == b.top })
    }

    @Test fun widgetNarrowest() = widget("widget_narrowest", 180, 200)
    @Test fun widgetTablet() = grown("widget_grown_tablet", 700, 240, 1.9f)
    @Test @Config(qualifiers = "ar-ldrtl-night-xhdpi") fun widgetGrownArabic() = grown("widget_grown_ar", 600, 240, 1.5f)
    @Test @Config(sdk = [29]) fun widgetTabletOnAndroid10() = grown("widget_grown_29", 700, 240, 1.9f, 1f)

    @Test
    fun widgetInOneRowKeepsItsSize() = widget("widget_one_row", 360, 118) {
        assertEquals(12f, it.findViewById<TextView>(R.id.place).textSize / context.resources.displayMetrics.density, 0.1f)
    }

    @Test fun widgetLight() = widget("widget", 340, 70)
    @Test fun widgetSmall() = widget("widget_small", 250, 48, bar = false)
    @Test fun widgetTall() = widget("widget_tall", 340, 96)
    @Test fun widgetLowest() = widget("widget_lowest", 250, 70)
    @Test fun widgetAlmostOver() = widget("widget_almost", 340, 80, hour = 11)

    @Test @Config(qualifiers = "ar-ldrtl-night-xhdpi")
    fun widgetArabicDark() = widget("widget_ar_dark", 340, 70)

    @Test
    fun widgetBuildsInEveryLanguage() {
        for (tag in LANGUAGES) {
            RuntimeEnvironment.setQualifiers("+b+" + tag.replace('-', '+'))
            widget("widget_$tag", 300, 76)
            widget("widget_low_$tag", 300, 56, bar = false)
            widget("widget_fajr_$tag", 250, 76, hour = 5)
        }
    }
}
