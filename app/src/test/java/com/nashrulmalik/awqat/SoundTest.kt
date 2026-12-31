package com.nashrulmalik.awqat

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Vibrator
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings as PhoneSettings
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.nashrulmalik.awqat.alarm.AlarmService
import com.nashrulmalik.awqat.alarm.Sound
import com.nashrulmalik.awqat.alarm.Sounds
import com.nashrulmalik.awqat.core.AlarmTime
import com.nashrulmalik.awqat.core.PrayerAlarm
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.ui.AwqatRoot
import com.nashrulmalik.awqat.ui.AwqatTheme
import com.nashrulmalik.awqat.ui.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

private val TITLES = listOf("Argon", "BeeBeep Alarm", "Buzzer Alarm", "Carbon", "Helium", "Neon", "Oxygen", "Platinum")
private val HELIUM: Uri = ContentUris.withAppendedId(MediaStore.Audio.Media.INTERNAL_CONTENT_URI, 5)

/** The phone's alarm sounds, and a file with a name. */
class FakeMedia : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor {
        val cursor = MatrixCursor(projection ?: arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE))
        val id = uri.lastPathSegment?.toIntOrNull()
        TITLES.forEachIndexed { i, title ->
            if ("internal" in uri.pathSegments && (id == null || id == i + 1)) {
                cursor.addRow(cursor.columnNames.map { if (it == MediaStore.Audio.Media._ID) i + 1 else if (it == MediaStore.Audio.Media.TITLE) title else uri.toString() })
            }
        }
        return cursor
    }
    override fun getType(uri: Uri) = "audio/ogg"
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}

class FakeFiles : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?) =
        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(uri.lastPathSegment)) }
    override fun getType(uri: Uri) = "audio/mpeg"
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}

/** The sound and the vibration of an alarm, chosen without leaving the app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "in-w392dp-h850dp-port-xhdpi")
class SoundTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val context: Application = RuntimeEnvironment.getApplication()
    private val saved get() = SettingsStore.get(context).flow.value.alarms.single()

    @Before
    fun setUp() {
        Robolectric.buildContentProvider(FakeMedia::class.java).create(MediaStore.AUTHORITY)
        Robolectric.buildContentProvider(FakeFiles::class.java).create("files")
        PhoneSettings.System.putString(context.contentResolver, PhoneSettings.System.ALARM_ALERT, HELIUM.toString())
        Sounds.ofUser(context).forEach { Sounds.remove(context, it) }
    }

    private fun editor(alarm: PrayerAlarm = PrayerAlarm(1, AlarmTime.FAJR, -30, label = "Sahur")) {
        SettingsStore.get(context).update {
            Settings(Places.all.first { p -> p.name == "Yogyakarta" }, placeIsGuess = false, alarms = listOf(alarm))
        }
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val evening = LocalDate.of(2027, 1, 7).atTime(20, 0).atZone(ZoneId.of("Asia/Jakarta")).toInstant()
        compose.runOnUiThread { compose.activity.setContent { AwqatTheme { AwqatRoot(Tab.ALARM, clock = { evening }) } } }
        compose.onNodeWithText("Sahur").performClick()
        compose.onNodeWithText("Getar").performScrollTo()
        compose.waitForIdle()
    }

    private fun draw(name: String) {
        Thread.sleep(300)
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/screenshots/sound_$name.png").apply { parentFile!!.mkdirs() }.outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun file(name: String): Uri {
        val uri = Uri.parse("content://files/" + Uri.encode(name))
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { "la la la".byteInputStream() }
        return uri
    }

    private fun openSounds() {
        compose.onNodeWithText("Suara").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Argon")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun choosesASoundWithinTheApp() {
        editor()
        compose.onNodeWithText("Bawaan (Helium)").assertExists()
        draw("editor")
        openSounds()
        assertNull(shadowOf(context).nextStartedActivity)
        compose.onNodeWithText("Bawaan (Helium)").assertIsSelected()
        draw("list")
        compose.onNodeWithText("Carbon").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Tutup").performClick()
        compose.onNodeWithText("Carbon").performScrollTo().assertExists()
        assertNull(saved.sound) // not until the user saves
        compose.onNodeWithText("Simpan").performClick()
        assertEquals(ContentUris.withAppendedId(MediaStore.Audio.Media.INTERNAL_CONTENT_URI, 4), Uri.parse(saved.sound).buildUpon().clearQuery().build())
    }

    @Test
    fun vibratesOrNotButNeverIsWithoutBoth() {
        editor()
        val switch = compose.onNode(hasText("Getar") and isToggleable())
        switch.assertIsOn().performClick().assertIsOff()
        openSounds()
        compose.onNodeWithText("Tanpa suara").performClick()
        compose.onNodeWithContentDescription("Tutup").performClick()
        switch.performScrollTo().assertIsOn().assertIsNotEnabled()
        openSounds()
        compose.onNodeWithText("Argon").performClick()
        compose.onNodeWithContentDescription("Tutup").performClick()
        switch.performScrollTo().assertIsOff() // as the user left it
        compose.onNodeWithText("Simpan").performClick()
        assertEquals(false, saved.vibrate)
    }

    @Test
    fun keepsTheOtherFieldsWhileChoosing() {
        editor()
        compose.onNodeWithText("Setiap hari").performScrollTo().performClick() // Monday to Friday
        openSounds()
        compose.onNodeWithContentDescription("Tutup").performClick()
        compose.onNodeWithText("Setiap hari").performScrollTo().assertIsOff()
        compose.onNodeWithText("Simpan").performClick()
        assertEquals(5, saved.days.size)
        assertEquals("Sahur", saved.label)
    }

    @Test
    fun silentAlarmsStillVibrate() {
        val vibrator = shadowOf(context.getSystemService(Vibrator::class.java))
        SettingsStore.get(context).update { it.copy(alarms = listOf(PrayerAlarm(1, AlarmTime.FAJR, 0, sound = PrayerAlarm.SILENT, vibrate = false))) }
        val service = Robolectric.buildService(AlarmService::class.java, Intent(context, AlarmService::class.java).putExtra("id", 1))
            .create().startCommand(0, 1)
        assertTrue(vibrator.isVibrating)
        service.destroy()
    }

    @Test
    fun ownSoundsAreKeptAsCopies() {
        assertNull(Sounds.add(context, file("photo.jpg"))) // nothing to hear
        assertEquals(emptyList<Sound>(), Sounds.ofUser(context))
        val own = Sounds.add(context, file("Adzan #1 Makkah.mp3")) { true }!!
        assertEquals(listOf(own), Sounds.ofUser(context))
        val other = Sounds.add(context, file("Adzan #1 Makkah.mp3")) { true }!!
        assertEquals("Adzan #1 Makkah (2)", other.title)
        Sounds.remove(context, other)
        // Nothing gets out of its folder.
        val odd = Sounds.add(context, file("../../x/lagu.mp3")) { true }!!
        assertEquals(2, Sounds.ofUser(context).size)
        Sounds.remove(context, odd)
        assertEquals("Adzan #1 Makkah", own.title)
        assertEquals("Adzan #1 Makkah", Sounds.title(context, own.uri))

        editor(PrayerAlarm(1, AlarmTime.FAJR, -30, label = "Sahur", sound = own.uri))
        openSounds()
        compose.onNodeWithText("Adzan #1 Makkah").assertIsSelected()
        draw("own")
        compose.onNodeWithContentDescription("Hapus · Adzan #1 Makkah").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Adzan #1 Makkah").assertDoesNotExist()
        compose.onNodeWithText("Bawaan (Helium)").assertIsSelected()
        assertNull(Sounds.title(context, own.uri))
        assertNull(Sounds.play(context, own.uri, loop = false))
        assertNotNull(Sounds.title(context, null))
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h740dp-port-night-xhdpi")
    fun inArabicAtNight() {
        SettingsStore.get(context).update { Settings(Places.all.first { p -> p.name == "Yogyakarta" }, placeIsGuess = false, alarms = listOf(PrayerAlarm(1, AlarmTime.FAJR, -30, label = "Sahur"))) }
        val night = LocalDate.of(2027, 1, 7).atTime(20, 0).atZone(ZoneId.of("Asia/Jakarta")).toInstant()
        compose.runOnUiThread { compose.activity.setContent { AwqatTheme { AwqatRoot(Tab.ALARM, clock = { night }) } } }
        compose.onNodeWithText("Sahur").performClick()
        compose.onNodeWithText("اهتزاز").performScrollTo()
        draw("editor_ar")
        compose.onNodeWithText("الصوت").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Argon")).fetchSemanticsNodes().isNotEmpty() }
        draw("list_ar")
    }
}
