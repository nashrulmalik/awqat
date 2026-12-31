package com.nashrulmalik.awqat

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.UserManager
import android.content.pm.PackageManager
import android.os.Looper
import android.os.Vibrator
import com.nashrulmalik.awqat.alarm.AlarmController
import com.nashrulmalik.awqat.alarm.AlarmService
import com.nashrulmalik.awqat.core.Schedule
import com.nashrulmalik.awqat.core.Method
import com.nashrulmalik.awqat.core.CalcParams
import com.nashrulmalik.awqat.core.AlarmTime
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.core.PrayerAlarm
import com.nashrulmalik.awqat.core.nextRing
import com.nashrulmalik.awqat.core.start
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.WidgetStyle
import com.nashrulmalik.awqat.data.preferences
import com.nashrulmalik.awqat.data.storageReady
import com.nashrulmalik.awqat.ui.Formats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36])
class AlarmTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val controller = AlarmController(context)
    private val store = SettingsStore.get(context)
    private val zone = ZoneId.of("Asia/Jakarta")

    /** Thursday 7 January 2027 in Yogyakarta: Fajr 04:05, sunrise 05:25, Dhuhr 11:47 but pinned at noon. */
    private fun at(hour: Int, minute: Int, day: Int = 7): Instant =
        LocalDate.of(2027, 1, day).atTime(hour, minute).atZone(zone).toInstant()

    private val sahur = PrayerAlarm(1, AlarmTime.FAJR, -30)

    private fun set(vararg alarms: PrayerAlarm) = store.update {
        Settings(
            Places.all.first { p -> p.name == "Yogyakarta" }, placeIsGuess = false,
            pins = mapOf(Prayer.DHUHR to 12 * 60), alarms = alarms.toList(),
        )
    }

    private fun ring(alarm: PrayerAlarm, after: Instant) = store.flow.value.schedule.nextRing(alarm, after)

    @Before
    fun setUp() {
        context.preferences("alarms").edit().clear().commit()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        set(sahur)
    }

    @Test
    fun followsThePrayer() {
        assertEquals(at(3, 35), ring(sahur, at(0, 0)))
        // Strictly after, so the next one is a day later; Fajr has moved to 04:06 by then.
        assertEquals(at(3, 36, 8), ring(sahur, at(3, 35)))
        assertEquals(at(5, 25), ring(PrayerAlarm(2, AlarmTime.SUNRISE, 0), at(0, 0)))
        // The pin is when the user prays, as for the auto silence.
        assertEquals(at(11, 50), ring(PrayerAlarm(2, AlarmTime.DHUHR, -10), at(0, 0)))
        // On Friday the 8th Dhuhr is Jumu'ah, which is never pinned.
        val friday = ring(PrayerAlarm(2, AlarmTime.DHUHR, -10, setOf(DayOfWeek.FRIDAY)), at(0, 0))!!
        assertTrue(friday < at(11, 50, 8))
    }

    @Test
    fun dividesTheNightFromMaghribToFajr() {
        // Maghrib 18:04 and Fajr 04:06: 602 minutes, so 301 and 401.3 after Maghrib.
        assertEquals(at(23, 5), ring(PrayerAlarm(2, AlarmTime.NIGHT_MIDDLE, 0), at(12, 0)))
        val third = PrayerAlarm(2, AlarmTime.NIGHT_LAST_THIRD, 0)
        assertEquals(at(0, 46, 8), ring(third, at(12, 0)))
        // After midnight the night still belongs to the evening before.
        assertEquals(at(0, 46, 8), ring(third, at(0, 10, 8)))
        assertEquals(at(1, 16, 8), ring(third.copy(offset = 30), at(1, 0, 8)))
        // The day is the date on which it rings: the night of Friday rings on Friday the 8th.
        assertEquals(at(0, 46, 8), ring(third.copy(days = setOf(DayOfWeek.FRIDAY)), at(12, 0)))
        // Every night of the year, everywhere: Maghrib, middle, last third, Fajr.
        for (place in Places.all) {
            val schedule = Settings(place).schedule
            for (n in 0L until 365 step 7) {
                val day = schedule.day(LocalDate.of(2027, 1, 1).plusDays(n))
                val middle = schedule.start(AlarmTime.NIGHT_MIDDLE, day)!!
                val last = schedule.start(AlarmTime.NIGHT_LAST_THIRD, day)!!
                val fajr = schedule.day(day.date.plusDays(1)).instant(Prayer.FAJR)
                assertTrue(place.name + day.date, day.instant(Prayer.MAGHRIB) < middle && middle < last && last < fajr)
            }
        }
    }

    @Test
    fun imsakIsTenMinutesBeforeFajr() {
        assertEquals(at(3, 55), ring(PrayerAlarm(2, AlarmTime.IMSAK, 0), at(0, 0)))
        assertEquals(at(3, 25), ring(PrayerAlarm(2, AlarmTime.IMSAK, -30), at(0, 0)))
    }

    @Test
    fun dhuhaCanRingToo() {
        assertEquals(at(5, 54), ring(PrayerAlarm(2, AlarmTime.DHUHA, 0), at(0, 0)))
        assertEquals(at(6, 24), ring(PrayerAlarm(2, AlarmTime.DHUHA, 30), at(5, 54)))
        // Where the sun stays too low there is nothing to ring for.
        val north = CalcParams(64.15, -21.94, ZoneId.of("Atlantic/Reykjavik"), Method.MWL)
        val winter = LocalDate.of(2027, 12, 15).atStartOfDay(north.zone).toInstant()
        assertEquals(null, Schedule(north).nextRing(PrayerAlarm(2, AlarmTime.DHUHA, 0), winter))
        val s = store.flow.value
        assertTrue(s.hasImsak)
        assertFalse(s.copy(place = Places.all.first { it.country == "TR" }).hasImsak)
        // Umm al-Qura has Ramadan from 8 February to 8 March 2027.
        val first = LocalDate.of(2027, 2, 8)
        assertFalse(s.isRamadan(first.minusDays(1)))
        assertTrue(s.isRamadan(first) && s.isRamadan(LocalDate.of(2027, 3, 8)))
        assertFalse(s.isRamadan(LocalDate.of(2027, 3, 9)))
        assertFalse(s.copy(hijriShift = -1).isRamadan(first))
        assertTrue(s.copy(hijriShift = -1).isRamadan(LocalDate.of(2027, 3, 9)))
    }

    @Test
    fun noticesAChangedTimeZone() {
        val s = store.flow.value
        assertFalse(s.hasTravelled("Asia/Makassar")) // not known where it was chosen
        assertFalse(s.copy(phoneZone = "Asia/Jakarta").hasTravelled("Asia/Jakarta"))
        assertTrue(s.copy(phoneZone = "Asia/Jakarta").hasTravelled("Asia/Makassar"))
        assertFalse(s.copy(phoneZone = "Asia/Jakarta", placeIsGuess = true).hasTravelled("Asia/Makassar"))

        // An older version's settings take the zone at the first start and keep it.
        val create = SettingsStore::class.java.getDeclaredConstructor(Context::class.java).apply { isAccessible = true }
        create.newInstance(context).update { s }
        context.preferences("settings").edit().remove("phoneZone").commit()
        val usual = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jakarta"))
            assertFalse(create.newInstance(context).flow.value.hasTravelled())
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Makassar"))
            assertTrue(create.newInstance(context).flow.value.hasTravelled())
        } finally {
            TimeZone.setDefault(usual)
        }
    }

    @Test
    fun ringsOnTheChosenDays() {
        assertEquals(DayOfWeek.MONDAY, ring(sahur.copy(days = setOf(DayOfWeek.MONDAY)), at(12, 0))!!.atZone(zone).dayOfWeek)
        // A single day that has just passed comes back in a week.
        val thursday = sahur.copy(days = setOf(DayOfWeek.THURSDAY))
        assertEquals(LocalDate.of(2027, 1, 14), ring(thursday, at(3, 35))!!.atZone(zone).toLocalDate())
        // The day is the one on which it rings, also when that is before midnight.
        val evening = PrayerAlarm(3, AlarmTime.FAJR, -300, setOf(DayOfWeek.THURSDAY))
        assertEquals(LocalDate.of(2027, 1, 7), ring(evening, at(0, 0))!!.atZone(zone).toLocalDate())
    }

    @Test
    fun setsOneSystemAlarmForTheNearest() {
        set(PrayerAlarm(2, AlarmTime.ASR, 0), sahur, PrayerAlarm(3, AlarmTime.FAJR, -60, enabled = false))
        controller.schedule(at(0, 0))
        val system = shadowOf(context.getSystemService(AlarmManager::class.java))
        assertEquals(1, system.scheduledAlarms.size)
        assertEquals(at(3, 35).toEpochMilli(), system.scheduledAlarms.single().alarmClockInfo!!.triggerTime)
        set()
        controller.schedule(at(0, 0))
        assertEquals(0, system.scheduledAlarms.size)
    }

    @Test
    fun ringsOnceAlthoughOtherEventsRescheduleInTheSameMinute() {
        val due = at(3, 35)
        // The auto silence or the widget may run first; the alarm must not be moved to tomorrow.
        assertEquals(due, controller.next(due.plusSeconds(1))!!.at)
        assertEquals(sahur, controller.takeDue(due.plusSeconds(1))!!.alarm)
        assertNull(controller.takeDue(due.plusSeconds(2)))
        assertEquals(at(3, 36, 8), controller.next(due.plusSeconds(2))!!.at)
    }

    @Test
    fun doesNotRingForThePast() {
        // Saved a minute too late for today.
        controller.skipPast(at(3, 36))
        assertNull(controller.takeDue(at(3, 36)))
        assertEquals(at(3, 36, 8), controller.next(at(3, 36))!!.at)
        // The phone was off at the time.
        controller.skipPast(at(0, 0))
        assertNull(controller.takeDue(at(9, 0)))
        // The clock was set back: what was handled later does not block the alarm.
        controller.skipPast(at(12, 0, 9))
        assertEquals(at(3, 35), controller.next(at(0, 0))!!.at)
    }

    @Test
    fun snoozes() {
        val now = at(3, 35).plusSeconds(20)
        controller.takeDue(now)
        controller.snooze(sahur, now)
        val again = now.plus(Duration.ofMinutes(10))
        assertEquals(again, controller.next(now)!!.at)
        assertNull(controller.takeDue(again.minusSeconds(1)))
        assertEquals(sahur, controller.takeDue(again)!!.alarm)
        assertNull(controller.snoozed)

        controller.snooze(sahur, again)
        set(sahur.copy(enabled = false)) // turning the alarm off also ends the snooze
        assertNull(controller.next(again))
    }

    @Test
    fun survivesARestart() {
        val alarms = listOf(
            PrayerAlarm(1, AlarmTime.FAJR, -30, setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), false, "content://media/1", "Sahur"),
            PrayerAlarm(2, AlarmTime.ISHA, 15, sound = PrayerAlarm.SILENT),
            PrayerAlarm(3, AlarmTime.SUNRISE, 0, vibrate = false),
            PrayerAlarm(4, AlarmTime.NIGHT_LAST_THIRD, 0),
            PrayerAlarm(5, AlarmTime.IMSAK, 0),
            PrayerAlarm(6, AlarmTime.DHUHA, 0),
        )
        // New instances, because the shared one keeps the files of an earlier test.
        val create = SettingsStore::class.java.getDeclaredConstructor(Context::class.java).apply { isAccessible = true }
        create.newInstance(context).update { it.copy(alarms = alarms) }
        assertEquals(alarms, create.newInstance(context).flow.value.alarms)
    }

    @Test
    fun serviceRingsAndStops() {
        val vibrator = shadowOf(context.getSystemService(Vibrator::class.java))
        val service = Robolectric.buildService(
            AlarmService::class.java, Intent(context, AlarmService::class.java).putExtra("id", 1),
        ).create().startCommand(0, 1)
        assertEquals(sahur, AlarmService.ringing.value)
        assertTrue(vibrator.isVibrating)
        val notification = shadowOf(service.get()).lastForegroundNotification
        assertNotNull(notification.fullScreenIntent)
        assertEquals(Notification.CATEGORY_ALARM, notification.category)
        assertEquals(2, notification.actions.size)
        assertEquals("30 min before Fajr", notification.extras.getString(Notification.EXTRA_TITLE))

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(AlarmService.TIMEOUT_MINUTES.toLong()))
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
        assertNull(AlarmService.ringing.value)
        assertFalse(vibrator.isVibrating)
    }

    @Test
    fun ringsAgainOnceWhenNobodyAnswersAndThenLeavesANotification() {
        val manager = shadowOf(context.getSystemService(NotificationManager::class.java))
        fun ringOut(missedAt: Long) {
            val service = Robolectric.buildService(
                AlarmService::class.java,
                Intent(context, AlarmService::class.java).putExtra("id", 1).putExtra("missedAt", missedAt),
            ).create().startCommand(0, 1)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(AlarmService.TIMEOUT_MINUTES.toLong()))
            service.destroy()
        }
        val before = Instant.now()
        ringOut(0)
        val again = controller.snoozed!!
        assertEquals(sahur, again.alarm)
        assertNotNull(again.missedAt)
        assertTrue(again.at >= before.plusSeconds(600))
        assertNull(manager.getNotification(AlarmService.MISSED_ID))

        assertEquals(again, controller.takeDue(again.at))
        assertNull(controller.snoozed)
        ringOut(at(3, 35).toEpochMilli())
        assertNull(controller.snoozed) // not for ever
        val extras = manager.getNotification(AlarmService.MISSED_ID).extras
        assertEquals("Missed alarm", extras.getString(Notification.EXTRA_TITLE))
        val first = Formats(context).time(java.time.LocalTime.of(3, 35)) // not when it rang again
        assertEquals("$first · 30 min before Fajr", extras.getString(Notification.EXTRA_TEXT))

        controller.snooze(sahur, again.at) // the user's own snooze starts afresh
        assertNull(controller.snoozed!!.missedAt)
    }

    @Test
    fun unlockingThePhoneKeepsTheSecondRing() {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val user = shadowOf(context.getSystemService(UserManager::class.java))
        user.setUserUnlocked(false)
        val service = Robolectric.buildService(
            AlarmService::class.java, Intent(context, AlarmService::class.java).putExtra("id", 1),
        ).create().startCommand(0, 1)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(AlarmService.TIMEOUT_MINUTES.toLong()))
        service.destroy()
        val again = controller.snoozed!!
        user.setUserUnlocked(true)
        EventReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        refresh(context, foreground = true) // opening the app
        assertEquals(again, controller.snoozed)
        // The daily alarm may happen to come first, as this uses the real clock.
        assertEquals(controller.next(Instant.now())!!.at.toEpochMilli(), alarms.nextAlarmClock.triggerTime)
        assertTrue(alarms.nextAlarmClock.triggerTime <= again.at.toEpochMilli())
    }

    @Test
    fun isSetAfterARestartBeforeThePhoneIsUnlocked() {
        val alarms = context.getSystemService(AlarmManager::class.java)
        alarms.cancel(EventReceiver.intent(context, EventReceiver.ACTION_ALARM))
        shadowOf(context.getSystemService(UserManager::class.java)).setUserUnlocked(false)
        EventReceiver().onReceive(context, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertNotNull(alarms.nextAlarmClock)
        val receivers = context.packageManager.queryBroadcastReceivers(
            Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED).setPackage(context.packageName), PackageManager.MATCH_DIRECT_BOOT_UNAWARE or PackageManager.MATCH_DIRECT_BOOT_AWARE,
        )
        assertTrue(receivers.single().activityInfo.directBootAware)
    }

    @Test
    fun movesTheFilesOfOlderVersionsOnceUnlocked() {
        val open = context.createDeviceProtectedStorageContext()
        for (name in listOf("storage", "settings")) open.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putInt("silentMinutes", 35).commit()
        val user = shadowOf(context.getSystemService(UserManager::class.java))
        user.setUserUnlocked(false)
        assertFalse(storageReady(context))
        user.setUserUnlocked(true)
        assertTrue(storageReady(context))
        assertEquals(35, context.preferences("settings").getInt("silentMinutes", 0))
        user.setUserUnlocked(false)
        assertTrue(storageReady(context))
    }

    /** Version 2.20 had percentages. */
    @Test
    fun readsTheOldOpacityOfWidgetsAsAStyle() {
        val create = SettingsStore::class.java.getDeclaredConstructor(Context::class.java).apply { isAccessible = true }
        for ((percent, style) in listOf(100 to WidgetStyle.SOLID, 80 to WidgetStyle.SEMI, 60 to WidgetStyle.SEMI)) {
            context.preferences("settings").edit().remove("widgetStyle").putInt("widgetOpacity", percent).commit()
            val store = create.newInstance(context)
            assertEquals(style, store.flow.value.widgetStyle)
            store.update { it.copy(widgetStyle = WidgetStyle.CLEAR) }
            assertEquals(WidgetStyle.CLEAR, create.newInstance(context).flow.value.widgetStyle)
        }
    }

    @Test
    fun readsAlarmsSavedWithoutALabel() {
        val old = """[{"id":1,"prayer":"FAJR","offset":-30,"days":[1,2,3,4,5,6,7],"enabled":true}]"""
        context.preferences("settings").edit().putString("alarms", old).commit()
        val create = SettingsStore::class.java.getDeclaredConstructor(Context::class.java).apply { isAccessible = true }
        assertEquals(listOf(sahur), create.newInstance(context).flow.value.alarms)
    }

    @Test
    fun theLabelIsTheTitle() {
        set(sahur.copy(label = "Suhoor"))
        val service = Robolectric.buildService(
            AlarmService::class.java, Intent(context, AlarmService::class.java).putExtra("id", 1),
        ).create().startCommand(0, 1)
        val extras = shadowOf(service.get()).lastForegroundNotification.extras
        assertEquals("Suhoor", extras.getString(Notification.EXTRA_TITLE))
        assertTrue(extras.getString(Notification.EXTRA_TEXT)!!.endsWith("30 min before Fajr"))
        service.destroy()
    }

    @Test
    fun serviceStopsWhenTheAlarmIsGone() {
        val service = Robolectric.buildService(
            AlarmService::class.java, Intent(context, AlarmService::class.java).putExtra("id", 99),
        ).create().startCommand(0, 1)
        assertNull(AlarmService.ringing.value)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
    }

    @Test
    fun theSystemAlarmStartsTheService() {
        // Real time here, because the receiver uses the clock.
        val now = Instant.now()
        val schedule = store.flow.value.schedule
        val upcoming = schedule.next(now)
        val seconds = Duration.between(schedule.effectiveStart(upcoming.prayer, upcoming.day), now).seconds
        val since = Math.floorDiv(seconds, 60L).toInt()
        set(PrayerAlarm(7, AlarmTime.valueOf(upcoming.prayer.name), since))
        store.update { it.copy(notice = false) } // a prayer may have begun minutes ago
        EventReceiver().onReceive(context, Intent(EventReceiver.ACTION_ALARM))
        val started = shadowOf(context).nextStartedService
        assertEquals(AlarmService::class.java.name, started.component!!.className)
        assertEquals(7, started.getIntExtra("id", 0))
        assertEquals(0, shadowOf(context.getSystemService(NotificationManager::class.java)).size())
    }
}
