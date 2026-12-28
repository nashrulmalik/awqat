package com.nashrulmalik.awqat

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.SilentMode
import com.nashrulmalik.awqat.data.preferences
import com.nashrulmalik.awqat.notice.Greeting
import com.nashrulmalik.awqat.notice.PinNotice
import com.nashrulmalik.awqat.notice.PrayerNotice
import com.nashrulmalik.awqat.silence.SilenceController
import com.nashrulmalik.awqat.ui.Formats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36])
class NoticeTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val store = SettingsStore.get(context)
    private val notice = PrayerNotice(context)
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val shown: Notification? get() = shadowOf(manager).getNotification(PrayerNotice.ID)
    private val title get() = shown?.extras?.getString(Notification.EXTRA_TITLE)

    /** The start of [p] in Yogyakarta on a day of January 2027; the 7th is a Thursday. */
    private fun start(p: Prayer, day: Int = 7): Instant =
        store.flow.value.schedule.day(LocalDate.of(2027, 1, day)).instant(p)

    private fun set(change: (Settings) -> Settings = { it }) = store.update {
        change(Settings(Places.all.first { p -> p.name == "Yogyakarta" }, placeIsGuess = false, notice = true, greeting = false))
    }

    @Before
    fun setUp() {
        for (name in listOf("alarms", "silence")) {
            context.preferences(name).edit().clear().commit()
        }
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        set()
    }

    @Test
    fun showsOnceWhenAPrayerBegins() {
        val asr = start(Prayer.ASR)
        notice.sync(asr.minusSeconds(1))
        assertNull(shown)
        notice.sync(asr)
        assertEquals("It is time for Asr", title)
        assertTrue(shown!!.extras.getString(Notification.EXTRA_TEXT)!!.endsWith("Yogyakarta"))
        assertEquals(Duration.between(asr, start(Prayer.MAGHRIB)).toMillis(), shown!!.timeoutAfter)

        manager.cancel(PrayerNotice.ID) // swiped away
        notice.sync(asr.plusSeconds(60))
        notice.sync(asr.minusSeconds(1)) // the clock was corrected by a second
        notice.sync(asr)
        assertNull(shown)
        notice.sync(start(Prayer.MAGHRIB))
        assertEquals("It is time for Maghrib", title)
    }

    @Test
    fun appearsOnScreenUnlessTheUserHadMadeItQuiet() {
        val manager = context.getSystemService(NotificationManager::class.java)
        fun importanceAfter(old: Int?): Int {
            manager.deleteNotificationChannel("prayerStart")
            if (old != null) manager.createNotificationChannel(NotificationChannel("prayer", "x", old))
            context.preferences("alarms").edit().clear().commit()
            PrayerNotice(context).sync(start(Prayer.ASR))
            assertNull(manager.getNotificationChannel("prayer"))
            return manager.getNotificationChannel("prayerStart").importance
        }
        assertEquals(NotificationManager.IMPORTANCE_HIGH, importanceAfter(null))
        assertEquals(NotificationManager.IMPORTANCE_HIGH, importanceAfter(NotificationManager.IMPORTANCE_DEFAULT))
        assertEquals(NotificationManager.IMPORTANCE_LOW, importanceAfter(NotificationManager.IMPORTANCE_LOW))
        assertEquals(NotificationManager.IMPORTANCE_NONE, importanceAfter(NotificationManager.IMPORTANCE_NONE))
    }

    @Test
    fun tellsOnceThatThePinsChangedWithTheClocks() {
        val pins = PinNotice(context)
        val zone = ZoneId.of("Australia/Melbourne")
        fun at(day: Int, hour: Int) = LocalDate.of(2027, 4, day).atTime(hour, 0).atZone(zone).toInstant()
        fun body() = shadowOf(manager).getNotification(PinNotice.ID)?.extras?.getString(Notification.EXTRA_TEXT)
        fun pin(change: (Settings) -> Settings = { it }) = set {
            change(
                it.copy(
                    place = Places.all.first { p -> p.name == "Melbourne" },
                    pins = mapOf(Prayer.ASR to 15 * 60 + 45, Prayer.DHUHR to 13 * 60 + 35),
                    summerPins = mapOf(Prayer.ASR to 17 * 60 + 30),
                ),
            )
        }
        pin()
        // The clocks go back in the night to Sunday 4 April, and forward on 3 October.
        assertEquals(at(4, 8), pins.next(at(1, 12)))
        assertEquals(at(4, 8), pins.next(at(4, 5)))
        assertEquals(LocalDate.of(2027, 10, 3).atTime(8, 0).atZone(zone).toInstant(), pins.next(at(4, 8)))
        pins.sync(at(3, 12))
        pins.sync(at(4, 7))
        assertNull(body())
        refresh(context, at(4, 9))
        val time = Formats(context).time(15 * 60 + 45)
        assertEquals("From today: Asr $time", body()) // Dhuhr has one pin for the whole year

        manager.cancel(PinNotice.ID)
        pins.sync(at(4, 12))
        pins.sync(at(5, 9))
        assertNull(body())

        // Not when it is off, just edited, or the same all year.
        fun quiet(change: (Settings) -> Settings) {
            context.preferences("alarms").edit().clear().commit()
            pin(change)
            assertNull(pins.next(at(1, 12)))
            pins.sync(at(4, 9))
            assertNull(body())
        }
        quiet { it.copy(notice = false) }
        quiet { it.copy(summerPins = emptyMap()) }
        quiet { it.copy(place = Places.all.first { p -> p.name == "Yogyakarta" }) }
        context.preferences("alarms").edit().clear().commit()
        pin()
        pins.skipPast(at(4, 9))
        pins.sync(at(4, 10))
        assertNull(body())
    }

    @Test
    fun fajrEndsAtSunrise() {
        notice.sync(start(Prayer.FAJR))
        assertEquals(Duration.between(start(Prayer.FAJR), start(Prayer.SUNRISE)).toMillis(), shown!!.timeoutAfter)
    }

    @Test
    fun onlyTheChosenPrayers() {
        set { it.copy(noticeChoice = setOf(Prayer.FAJR, Prayer.MAGHRIB)) }
        notice.sync(start(Prayer.ASR))
        assertNull(shown)
        assertEquals(start(Prayer.MAGHRIB), notice.next(start(Prayer.ASR)))
        assertEquals(start(Prayer.FAJR, 8), notice.next(start(Prayer.MAGHRIB)))
        notice.sync(start(Prayer.MAGHRIB))
        assertNotNull(shown)
        set { it.copy(notice = false) }
        notice.sync(start(Prayer.MAGHRIB).plusSeconds(60))
        assertNull(shown)
        assertNull(notice.next(start(Prayer.ASR)))
    }

    @Test
    fun isOnUntilTurnedOff() {
        val prefs = context.preferences("settings")
        // Versions 2.3 and 2.4 saved their old default, off, without the user having chosen it.
        prefs.edit().clear().putBoolean("notice", false).commit()
        val create = SettingsStore::class.java.getDeclaredConstructor(Context::class.java).apply { isAccessible = true }
        assertEquals(Prayer.obligatory.toSet(), create.newInstance(context).flow.value.noticePrayers)
        create.newInstance(context).update { it.copy(notice = false) }
        assertEquals(emptySet<Prayer>(), create.newInstance(context).flow.value.noticePrayers)
        create.newInstance(context).update { it.copy(notice = true, noticeChoice = emptySet()) }
        assertEquals(emptySet<Prayer>(), create.newInstance(context).flow.value.noticePrayers)
    }

    @Test
    fun ignoresThePinAndNamesJumuah() {
        set { it.copy(pins = mapOf(Prayer.DHUHR to 12 * 60)) }
        assertEquals(start(Prayer.DHUHR), notice.next(start(Prayer.SUNRISE)))
        notice.sync(start(Prayer.DHUHR, 8))
        assertEquals("It is time for Jumu'ah", title)
    }

    @Test
    fun staysQuietAboutThePast() {
        notice.sync(start(Prayer.ASR).plusSeconds(20 * 60)) // the phone was off
        assertNull(shown)
        val now = start(Prayer.ASR, 8).plusSeconds(60)
        notice.skipPast(now) // turned on a minute after the prayer began
        notice.sync(now)
        assertNull(shown)
        notice.sync(start(Prayer.MAGHRIB, 8))
        assertNotNull(shown)
    }

    @Test
    fun soundsBeforeTheSilence() {
        set { it.copy(autoSilent = true) }
        val audio = context.getSystemService(AudioManager::class.java)
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        val asr = start(Prayer.ASR)
        refresh(context, asr, foreground = true)
        assertNotNull(shown)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        assertEquals(asr + PrayerNotice.CHIME, SilenceController(context).nextChange(asr))
        refresh(context, asr + PrayerNotice.CHIME, foreground = true)
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audio.ringerMode)

        // Restored by the user: the silence must not come back for this prayer.
        SilenceController(context).dismiss(asr.plusSeconds(60))
        refresh(context, asr.plusSeconds(60), foreground = true)
        refresh(context, asr.plusSeconds(120), foreground = true)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
    }

    private val body get() = shown?.extras?.getString(Notification.EXTRA_TEXT)

    private fun greet(change: (Settings) -> Settings = { it }) = set { change(it.copy(greeting = true, nickname = "Malik")) }

    @Test
    fun greetsWithSentencesInTurn() {
        greet()
        val asr = (1..28).map { day ->
            notice.sync(start(Prayer.ASR, day))
            assertTrue(title!!.startsWith("Asr · "))
            body!!
        }
        assertEquals(14 + 6, asr.toSet().size) // every other day one of the 6 reasons
        assertTrue(asr[1], asr[1].endsWith("(Bukhari and Muslim)."))
        assertTrue(asr[0], asr[0].startsWith("Hello Malik, it's time for Asr."))
        val sunset = start(Prayer.MAGHRIB, 3).atZone(store.flow.value.place.zone).toLocalTime()
        assertTrue(asr[2], asr[2].endsWith("There is time until ${Formats(context).time(sunset)}."))
        context.preferences("alarms").edit().clear().commit()
        repeat(14) { day ->
            notice.sync(start(Prayer.ISHA, day + 1))
            assertFalse(body, "until" in body!!)
        }
        notice.sync(start(Prayer.DHUHR, 8))
        assertTrue(title!!.startsWith("Jumu'ah · "))
        assertTrue(body, body!!.contains("Friday"))
    }

    @Test
    fun theSilenceSentenceAlsoTakesTurns() {
        context.getSystemService(AudioManager::class.java).ringerMode = AudioManager.RINGER_MODE_NORMAL
        greet { it.copy(autoSilent = true) }
        val said = (10..14).flatMap { day -> // Sunday to Thursday
            Prayer.obligatory.map { p ->
                notice.sync(start(p, day))
                p to body!!
            }
        }
        val variants = context.resources.getStringArray(R.array.greet_vibrate).map { it.format("20 minutes") }
        for (p in Prayer.obligatory) {
            val used = said.filter { it.first == p }.map { (_, text) -> variants.single { text.endsWith(it) } }
            assertEquals(5, used.toSet().size)
        }
    }

    @Test
    fun announcesOnlyARealSilence() {
        val audio = context.getSystemService(AudioManager::class.java)
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        greet { it.copy(autoSilent = true, silentMinutes = 35) }
        notice.sync(start(Prayer.ASR, 1))
        assertTrue(body, body!!.contains("vibrate for 35 minutes"))
        assertFalse(body, "[" in body!!)
        notice.sync(start(Prayer.DHUHR, 8))
        assertTrue(body, body!!.contains("vibrate for 1 hour"))
        fun silent(p: Prayer, day: Int): Boolean {
            notice.sync(start(p, day))
            return "vibrate" in body!!
        }
        audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE // already quiet
        assertFalse(silent(Prayer.ASR, 9))
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        assertTrue(silent(Prayer.ASR, 10))
        greet { it.copy(autoSilent = true, silentPrayers = setOf(Prayer.FAJR)) }
        assertFalse(silent(Prayer.ASR, 11))
        greet { it.copy(autoSilent = true, pins = mapOf(Prayer.DHUHR to 12 * 60 + 30)) } // silenced later
        assertFalse(silent(Prayer.DHUHR, 12))
        greet()
        assertFalse(silent(Prayer.ASR, 13))
        shadowOf(manager).setNotificationPolicyAccessGranted(true)
        greet { it.copy(autoSilent = true, silentMode = SilentMode.SILENT) }
        notice.sync(start(Prayer.ASR, 14))
        assertTrue(body, body!!.endsWith("Your phone is on silent for 20 minutes, so you're all set 👌"))
    }

    @Test
    @Config(qualifiers = "in")
    fun greetsInIndonesian() {
        context.getSystemService(AudioManager::class.java).ringerMode = AudioManager.RINGER_MODE_NORMAL
        shadowOf(manager).setNotificationPolicyAccessGranted(true)
        greet { it.copy(autoSilent = true, silentMode = SilentMode.SILENT, silentMinutes = 35) }
        notice.sync(start(Prayer.DHUHR))
        assertEquals(
            "Ayo sholat Dzuhur, Malik. Di awal siang ini pintu-pintu langit dibuka (HR Tirmidzi). " +
                "Saya bantu senyapkan HP-mu selama 35 menit, yaa 😊",
            body,
        )
        notice.sync(start(Prayer.DHUHR, 9))
        assertEquals("Halo Malik, ayo kita sholat dulu 😊 Soal HP, biar saya senyapkan 35 menit 👍", body)
        // Ramadan 1448 began on 8 February 2027.
        notice.sync(store.flow.value.schedule.day(LocalDate.of(2027, 2, 15)).instant(Prayer.MAGHRIB))
        assertTrue(body, Regex("berbuka").containsMatchIn(body!!))
    }

    @Test
    @Config(qualifiers = "de")
    fun otherLanguagesStayPlain() {
        greet()
        notice.sync(start(Prayer.ASR))
        assertTrue(body, body!!.endsWith("Yogyakarta"))
    }

    @Test
    fun everySentenceWorksWithAndWithoutAName() {
        for (tag in listOf("en", "id")) {
            val text = context.createConfigurationContext(
                Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) },
            )
            for (id in R.array::class.java.fields.filter { it.name.startsWith("greet_") }.map { it.getInt(null) }) {
                for (sentence in text.resources.getStringArray(id)) {
                    val named = Greeting.withName(sentence, "Malik")
                    val plain = Greeting.withName(sentence, "")
                    assertTrue(named, '[' !in named && ("Malik" in named) == ('[' in sentence))
                    assertTrue(plain, '[' !in plain && "  " !in plain && " ," !in plain && " ." !in plain)
                }
            }
        }
        assertEquals("Nashrul Malik", Greeting.cleanName("  Nashrul \n Malik "))
        assertEquals(Greeting.MAX_NAME, Greeting.cleanName("x".repeat(50)).length)
    }

    @Test
    fun setsASystemAlarmForTheNextPrayer() {
        refresh(context, start(Prayer.DHUHR).plusSeconds(3600), foreground = true)
        val times = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.map { it.triggerAtMs }
        assertEquals(listOf(start(Prayer.ASR).toEpochMilli()), times)
    }
}
