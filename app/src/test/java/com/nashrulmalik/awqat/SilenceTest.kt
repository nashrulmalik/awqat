package com.nashrulmalik.awqat

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.preferences
import com.nashrulmalik.awqat.data.SilentMode
import com.nashrulmalik.awqat.silence.SilenceController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36])
class SilenceTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val audio = context.getSystemService(AudioManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val controller = SilenceController(context)

    /** A Thursday in Yogyakarta, with Dhuhr pinned at noon. */
    private fun at(hour: Int, minute: Int): Instant =
        LocalDate.of(2027, 1, 7).atTime(hour, minute).atZone(ZoneId.of("Asia/Jakarta")).toInstant()

    private fun set(change: (Settings) -> Settings) = SettingsStore.get(context).update(change)

    @Before
    fun setUp() {
        context.preferences("silence").edit().clear().commit()
        set {
            Settings(
                Places.all.first { p -> p.name == "Yogyakarta" }, placeIsGuess = false,
                pins = mapOf(Prayer.DHUHR to 12 * 60), autoSilent = true, silentMinutes = 20,
                notice = false, // its sound delays the silence, see NoticeTest
            )
        }
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        shadowOf(notifications).setNotificationPolicyAccessGranted(false)
        notifications.cancelAll()
    }

    @Test
    fun vibratesFromThePinnedTimeAndRestoresAfterwards() {
        controller.sync(at(11, 59))
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        assertEquals(at(12, 0), controller.nextChange(at(11, 59)))

        assertTrue(controller.needsService(at(12, 0)))
        controller.sync(at(12, 0))
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audio.ringerMode)
        assertEquals(1, shadowOf(notifications).size())
        assertEquals(at(12, 20), controller.nextChange(at(12, 0)))

        controller.sync(at(12, 20))
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        assertEquals(0, shadowOf(notifications).size())
        assertNull(controller.activeUntil)
    }

    @Test
    fun fullSilenceUsesOurDoNotDisturbRuleNotTheRinger() {
        shadowOf(notifications).setNotificationPolicyAccessGranted(true)
        set { it.copy(silentMode = SilentMode.SILENT) }
        assertFalse(controller.needsService(at(12, 0)))
        controller.sync(at(12, 0))
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        val (id, rule) = notifications.automaticZenRules.entries.single()
        assertTrue(rule.isEnabled)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, rule.interruptionFilter)
        assertEquals(at(12, 20), controller.activeUntil)
        controller.sync(at(12, 20))
        assertNull(controller.activeUntil)
        // The rule is reused for the next prayer.
        controller.sync(at(15, 30))
        assertEquals(id, notifications.automaticZenRules.keys.single())
    }

    @Test
    fun withoutPolicyAccessSilentFallsBackToVibrate() {
        set { it.copy(silentMode = SilentMode.SILENT) }
        controller.sync(at(12, 0))
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audio.ringerMode)
    }

    @Test
    fun leavesAPhoneThatIsAlreadyQuietAlone() {
        audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        controller.sync(at(12, 0))
        controller.sync(at(12, 20))
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audio.ringerMode)
    }

    @Test
    fun respectsAChangeMadeByTheUserMeanwhile() {
        controller.sync(at(12, 0))
        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        controller.sync(at(12, 20))
        assertEquals(AudioManager.RINGER_MODE_SILENT, audio.ringerMode)
    }

    @Test
    fun restoringEarlyLastsUntilTheNextPrayer() {
        controller.sync(at(12, 0))
        controller.dismiss(at(12, 5))
        controller.sync(at(12, 5))
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        controller.sync(at(12, 10))
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        val asr = SettingsStore.get(context).flow.value.schedule.next(at(12, 10)).at
        controller.sync(asr)
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audio.ringerMode)
    }

    @Test
    fun recoversWhenThePhoneWasOffAtTheEnd() {
        controller.sync(at(12, 0))
        controller.sync(at(13, 30))
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
    }

    @Test
    fun turningTheFeatureOffRestoresAndSchedulesNothing() {
        controller.sync(at(12, 0))
        set { it.copy(autoSilent = false) }
        refresh(context, at(12, 5), foreground = true)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    @Test
    fun backgroundRefreshStartsTheServiceAndSetsTheNextAlarm() {
        refresh(context, at(12, 0))
        assertEquals(
            "com.nashrulmalik.awqat.silence.SilenceService",
            shadowOf(context).nextStartedService.component?.className,
        )
        val alarm = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.single()
        assertEquals(at(12, 20).toEpochMilli(), alarm.triggerAtMs)
    }
}
