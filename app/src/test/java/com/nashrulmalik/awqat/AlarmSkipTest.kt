package com.nashrulmalik.awqat

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.runtime.key
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.nashrulmalik.awqat.alarm.AlarmController
import com.nashrulmalik.awqat.alarm.AlarmNotice
import com.nashrulmalik.awqat.core.AlarmTime
import com.nashrulmalik.awqat.core.PrayerAlarm
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.preferences
import com.nashrulmalik.awqat.ui.AwqatRoot
import com.nashrulmalik.awqat.ui.AwqatTheme
import com.nashrulmalik.awqat.ui.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** An alarm can be left out once, from its notification or from its page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "in-w392dp-h850dp-port-xhdpi")
class AlarmSkipTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val context: Application = RuntimeEnvironment.getApplication()
    private val controller = AlarmController(context)
    private val notice = AlarmNotice(context)
    private val store = SettingsStore.get(context)
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val shown: Notification? get() = shadowOf(manager).getNotification(AlarmNotice.ID)

    private val sahur = PrayerAlarm(1, AlarmTime.FAJR, -30, label = "Sahur")
    private val night = PrayerAlarm(2, AlarmTime.NIGHT_LAST_THIRD, 0)

    /** Thursday 7 January 2027 in Yogyakarta: Fajr is at 04:05, and a day later at 04:06. */
    private fun at(hour: Int, minute: Int, day: Int = 7): Instant =
        LocalDate.of(2027, 1, day).atTime(hour, minute).atZone(ZoneId.of("Asia/Jakarta")).toInstant()

    private fun set(vararg alarms: PrayerAlarm) =
        store.update { Settings(Places.all.first { it.name == "Yogyakarta" }, placeIsGuess = false, alarms = alarms.toList()) }

    @Before
    fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        set(sahur)
        context.preferences("alarms").edit().clear().commit()
        manager.cancelAll()
    }

    @Test
    fun isToldTwoHoursBeforeWithoutASound() {
        assertEquals(at(1, 35), notice.next(at(0, 0)))
        notice.sync(at(1, 34))
        assertNull(shown)
        notice.sync(at(1, 35))
        assertNull(notice.next(at(1, 35)))
        assertEquals("Alarm sebentar lagi", shown!!.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("03.35 · Sahur", shown!!.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(NotificationManager.IMPORTANCE_LOW, manager.getNotificationChannel(shown!!.channelId).importance)
        assertEquals(120 * 60_000L, shown!!.timeoutAfter)

        manager.cancel(AlarmNotice.ID) // swiped away
        notice.sync(at(2, 0))
        assertNull(shown)
        notice.forget() // the phone has restarted
        notice.sync(at(2, 1))
        assertNotNull(shown)
        set(sahur.copy(enabled = false))
        notice.sync(at(2, 2))
        assertNull(shown)
    }

    @Test
    fun skipsOnlyOnce() {
        controller.skip(controller.next(at(2, 0))!!)
        assertEquals(at(3, 36, 8), controller.next(at(2, 0))!!.at)
        assertNull(controller.takeDue(at(3, 35)))
        assertNull(controller.takeDue(at(3, 36)))
        controller.schedule(at(3, 36))
        assertNotNull(controller.skipped(sahur)) // still in the minutes in which it could ring late
        controller.schedule(at(3, 45))
        assertNull(controller.skipped(sahur))
        assertEquals(sahur, controller.takeDue(at(3, 36, 8))!!.alarm)
    }

    @Test
    fun othersRingAndSoDoesAChangedOne() {
        set(sahur, night)
        controller.skip(controller.next(at(0, 0))!!)
        assertEquals(sahur, controller.next(at(0, 0))!!.alarm) // the night's alarm would have been first
        controller.unskip(night)
        assertEquals(night, controller.next(at(0, 0))!!.alarm)

        set(sahur)
        controller.skip(controller.next(at(0, 0))!!)
        set(sahur.copy(offset = -60))
        assertEquals(at(3, 5), controller.next(at(0, 0))!!.at)
        // Off and on again.
        set(sahur.copy(enabled = false))
        controller.schedule(at(0, 0))
        set(sahur)
        assertEquals(at(3, 35), controller.next(at(0, 0))!!.at)
    }

    @Test
    fun aSnoozeCanBeSkippedToo() {
        controller.takeDue(at(3, 35))
        controller.snooze(sahur, at(3, 35))
        notice.sync(at(3, 36))
        assertEquals("03.45 · Sahur", shown!!.extras.getString(Notification.EXTRA_TEXT))
        controller.skip(controller.next(at(3, 36))!!)
        assertNull(controller.snoozed)
        assertEquals(at(3, 36, 8), controller.next(at(3, 36))!!.at)
    }

    /** At the present time, since the receiver has no other: with an alarm that rings within two hours. */
    @Test
    fun theNotificationsButtonSkips() {
        val now = Instant.now()
        val soon = AlarmTime.entries.asSequence().flatMap { time -> (-180..180 step 15).map { PrayerAlarm(1, time, it) } }
            .first { alarm ->
                set(alarm)
                controller.next(now)!!.at.let { it > now.plusSeconds(1800) && it < now.plusSeconds(5400) }
            }
        refresh(context, now)
        val before = controller.next(now)!!.at
        shown!!.actions.single().also { assertEquals("Lewati kali ini", it.title) }.actionIntent.send()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(before, controller.skipped(soon))
        assertNull(shown)
        assertEquals(true, controller.next(now)!!.at > before)
    }

    private fun page(vararg alarms: PrayerAlarm, now: Instant = at(2, 0)) {
        set(*alarms)
        compose.runOnUiThread { compose.activity.setContent { AwqatTheme { key(now) { AwqatRoot(Tab.ALARM, clock = { now }) } } } }
        compose.waitForIdle()
    }

    private fun draw(name: String) {
        Thread.sleep(300)
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/screenshots/skip_$name.png").apply { parentFile!!.mkdirs() }.outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun onItsPage() {
        // Not before the notification comes.
        page(sahur, PrayerAlarm(3, AlarmTime.MAGHRIB, 0), now = at(1, 34))
        compose.onNodeWithText("Lewati kali ini").assertDoesNotExist()
        page(sahur, PrayerAlarm(3, AlarmTime.MAGHRIB, 0))
        compose.onAllNodesWithText("Lewati kali ini").assertCountEquals(1)
        draw("before")
        compose.onNodeWithText("Lewati kali ini").performClick()
        compose.waitForIdle()
        assertEquals(at(3, 35), controller.skipped(sahur))
        compose.onNodeWithText("Dilewati sekali", substring = true).assertExists()
        draw("after")
        compose.onNodeWithText("Batalkan").performClick()
        compose.waitForIdle()
        assertNull(controller.skipped(sahur))
        compose.onNodeWithText("Dilewati sekali", substring = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "ru-w320dp-h700dp-port-night-xhdpi")
    fun narrow() {
        page(sahur)
        controller.skip(controller.next(at(2, 0))!!)
        page(sahur, PrayerAlarm(3, AlarmTime.MAGHRIB, 0))
        draw("ru")
    }
}
