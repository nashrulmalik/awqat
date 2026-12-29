package com.nashrulmalik.awqat

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorManager
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.nashrulmalik.awqat.core.AlarmTime
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.core.PrayerAlarm
import com.nashrulmalik.awqat.core.YearSeries
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.ui.AwqatRoot
import com.nashrulmalik.awqat.ui.AwqatTheme
import com.nashrulmalik.awqat.ui.Tab
import com.nashrulmalik.awqat.widget.PrayerWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowNotificationManager
import org.robolectric.shadows.ShadowSensor
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin

/** Robolectric otherwise always reports the full-screen permission as missing. */
@Implements(NotificationManager::class)
class FullScreenAllowed : ShadowNotificationManager() {
    @Implementation
    @Suppress("unused")
    fun canUseFullScreenIntent() = true
}

/** Checks the texts for Google Play, and renders its screenshots, 1080x1920 and for tablets 1920x1080, to app/build/store. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], shadows = [FullScreenAllowed::class], qualifiers = "in-w432dp-h768dp-400dpi")
class StoreListingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Application = RuntimeEnvironment.getApplication()

    @Test
    fun listingTextsFitTheLimits() {
        for (dir in File("../play/listing").listFiles()!!.filter { it.isDirectory }) {
            for ((name, limit) in listOf("title" to 30, "short-description" to 80, "full-description" to 4000)) {
                val length = File(dir, "$name.txt").readText().trim().length
                assertTrue("${dir.name}/$name has $length", length in 1..limit)
            }
        }
    }

    @Test
    fun privacyPageMatchesTheTextInTheApp() {
        val page = File("../docs/privacy/index.html").readText().replace("&amp;", "&")
        for (dir in listOf("raw", "raw-in")) {
            File("src/main/res/$dir/privacy.txt").readLines().filter { it.isNotBlank() }
                .forEach { assertTrue("$dir: $it", page.contains(">$it<")) }
        }
    }

    private fun prepare(city: String) = SettingsStore.get(context).update {
        val settings = Settings(Places.all.first { p -> p.name == city }, placeIsGuess = false, autoSilent = true)
        val noon = YearSeries(2027, settings.params).suggest(Prayer.DHUHR)
        settings.copy(
            pins = mapOf(Prayer.DHUHR to noon),
            notice = true,
            alarms = listOf(
                PrayerAlarm(1, AlarmTime.FAJR, -30, label = context.getString(R.string.alarm_label_suhoor)),
                PrayerAlarm(2, AlarmTime.DHUHR, -10, DayOfWeek.entries.take(5).toSet()),
                PrayerAlarm(3, AlarmTime.MAGHRIB, 0),
            ),
        )
    }

    /** The same moment on every run: 45 minutes before Asr. */
    private fun moment(): Instant = SettingsStore.get(context).flow.value.schedule
        .day(LocalDate.of(2027, 1, 7)).instant(Prayer.ASR).minusSeconds(45 * 60)

    private fun save(language: String, name: String, bitmap: Bitmap) {
        assertEquals(if (name.startsWith("tablet")) 1920 to 1080 else 1080 to 1920, bitmap.width to bitmap.height)
        bitmap.setHasAlpha(false) // Play refuses transparency
        val file = File("build/store/$language/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun screen(language: String, city: String, name: String, tab: Tab, heading: Double = 292.0) {
        prepare(city)
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val sensors = shadowOf(context.getSystemService(SensorManager::class.java))
        val vector = ShadowSensor.newInstance(Sensor.TYPE_ROTATION_VECTOR)
        sensors.addSensor(vector)
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_MAGNETIC_FIELD))
        compose.setContent { AwqatTheme { AwqatRoot(tab, clock = ::moment) } }
        compose.waitForIdle()
        val half = Math.toRadians(-heading) / 2
        sensors.sendSensorEventToListeners(
            SensorEventBuilder.newBuilder().setSensor(vector)
                .setValues(floatArrayOf(0f, 0f, sin(half).toFloat(), cos(half).toFloat())).build(),
        )
        Thread.sleep(500) // the year is computed on a background thread
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        save(language, name, bitmap)
    }

    private fun widget(language: String, city: String) {
        prepare(city)
        val density = context.resources.displayMetrics.density
        val parent = FrameLayout(compose.activity)
        val direction = context.resources.configuration.layoutDirection
        val view = PrayerWidget.build(context, moment(), bar = true).apply(compose.activity, parent)
        view.layoutDirection = direction
        val w = (400 * density).toInt()
        val h = (100 * density).toInt()
        repeat(2) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, w, h)
        }
        val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val wallpaper = LinearGradient(
            0f, 0f, 600f, 1920f, intArrayOf(0xFF12324A.toInt(), 0xFF2F6F73.toInt(), 0xFFC98B5B.toInt()), null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawPaint(Paint().apply { shader = wallpaper })
        canvas.translate((1080 - w) / 2f, 420f)
        view.draw(canvas)
        save(language, "3-widget", bitmap)
    }

    @Test fun idYear() = screen("id", "Yogyakarta", "1-year", Tab.YEAR)
    @Test fun idToday() = screen("id", "Yogyakarta", "2-today", Tab.TODAY)
    @Test fun idWidget() = widget("id", "Yogyakarta")
    @Test fun idQibla() = screen("id", "Yogyakarta", "4-qibla", Tab.QIBLA)
    @Test fun idAlarm() = screen("id", "Yogyakarta", "6-alarm", Tab.ALARM)
    @Test fun idSettings() = screen("id", "Yogyakarta", "5-settings", Tab.SETTINGS)

    @Test @Config(qualifiers = EN) fun enYear() = screen("en-US", "Singapore", "1-year", Tab.YEAR)
    @Test @Config(qualifiers = EN) fun enToday() = screen("en-US", "Singapore", "2-today", Tab.TODAY)
    @Test @Config(qualifiers = EN) fun enWidget() = widget("en-US", "Singapore")
    @Test @Config(qualifiers = EN) fun enQibla() = screen("en-US", "Singapore", "4-qibla", Tab.QIBLA)
    @Test @Config(qualifiers = EN) fun enAlarm() = screen("en-US", "Singapore", "6-alarm", Tab.ALARM)
    @Test @Config(qualifiers = EN) fun enSettings() = screen("en-US", "Singapore", "5-settings", Tab.SETTINGS)

    // Only for README.ar.md; the store listing has no Arabic texts.
    @Test @Config(qualifiers = AR) fun arYear() = screen("ar", "Riyadh", "1-year", Tab.YEAR)
    @Test @Config(qualifiers = AR) fun arToday() = screen("ar", "Riyadh", "2-today", Tab.TODAY)
    @Test @Config(qualifiers = AR) fun arWidget() = widget("ar", "Riyadh")
    @Test @Config(qualifiers = AR) fun arQibla() = screen("ar", "Riyadh", "4-qibla", Tab.QIBLA, heading = 241.0)
    @Test @Config(qualifiers = AR) fun arSettings() = screen("ar", "Riyadh", "5-settings", Tab.SETTINGS)

    @Test @Config(qualifiers = MS) fun msYear() = screen("ms", "Kuala Lumpur", "1-year", Tab.YEAR)
    @Test @Config(qualifiers = MS) fun msToday() = screen("ms", "Kuala Lumpur", "2-today", Tab.TODAY)
    @Test @Config(qualifiers = MS) fun msWidget() = widget("ms", "Kuala Lumpur")
    @Test @Config(qualifiers = MS) fun msQibla() = screen("ms", "Kuala Lumpur", "4-qibla", Tab.QIBLA)
    @Test @Config(qualifiers = MS) fun msAlarm() = screen("ms", "Kuala Lumpur", "6-alarm", Tab.ALARM)
    @Test @Config(qualifiers = MS) fun msSettings() = screen("ms", "Kuala Lumpur", "5-settings", Tab.SETTINGS)

    @Test @Config(qualifiers = "in-$TABLET") fun idTabletToday() = screen("id", "Yogyakarta", "tablet-1-today", Tab.TODAY)
    @Test @Config(qualifiers = "in-$TABLET") fun idTabletYear() = screen("id", "Yogyakarta", "tablet-2-year", Tab.YEAR)
    @Test @Config(qualifiers = "in-$TABLET") fun idTabletQibla() = screen("id", "Yogyakarta", "tablet-3-qibla", Tab.QIBLA)
    @Test @Config(qualifiers = "en-$TABLET") fun enTabletToday() = screen("en-US", "Singapore", "tablet-1-today", Tab.TODAY)
    @Test @Config(qualifiers = "en-$TABLET") fun enTabletYear() = screen("en-US", "Singapore", "tablet-2-year", Tab.YEAR)
    @Test @Config(qualifiers = "en-$TABLET") fun enTabletQibla() = screen("en-US", "Singapore", "tablet-3-qibla", Tab.QIBLA)
    @Test @Config(qualifiers = "ms-$TABLET") fun msTabletToday() = screen("ms", "Kuala Lumpur", "tablet-1-today", Tab.TODAY)
    @Test @Config(qualifiers = "ms-$TABLET") fun msTabletYear() = screen("ms", "Kuala Lumpur", "tablet-2-year", Tab.YEAR)
    @Test @Config(qualifiers = "ms-$TABLET") fun msTabletQibla() = screen("ms", "Kuala Lumpur", "tablet-3-qibla", Tab.QIBLA)

    private companion object {
        const val TABLET = "w1280dp-h720dp-land-hdpi"
        const val EN = "en-w432dp-h768dp-400dpi"
        const val AR = "ar-ldrtl-w432dp-h768dp-400dpi"
        const val MS = "ms-w432dp-h768dp-400dpi"
    }
}
