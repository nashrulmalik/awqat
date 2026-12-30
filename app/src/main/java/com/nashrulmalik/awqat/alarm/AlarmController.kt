package com.nashrulmalik.awqat.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.nashrulmalik.awqat.EventReceiver
import com.nashrulmalik.awqat.MainActivity
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.canScheduleExact
import com.nashrulmalik.awqat.core.AlarmTime
import com.nashrulmalik.awqat.core.PrayerAlarm
import com.nashrulmalik.awqat.core.nextRing
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.preferences
import com.nashrulmalik.awqat.silence.nameRes
import com.nashrulmalik.awqat.ui.Formats
import java.time.Duration
import java.time.Instant

/** @param missedAt when it first rang, if this is the second try after nobody answered. */
data class Ring(val at: Instant, val alarm: PrayerAlarm, val missedAt: Instant? = null)

/** Decides which alarm rings when. Only one system alarm is set at a time, for the nearest [Ring]. */
class AlarmController(private val context: Context) {
    private val prefs = context.preferences("alarms")
    private val settings: Settings get() = SettingsStore.get(context).flow.value

    /** The snoozed ring still to come, or null. */
    val snoozed: Ring?
        get() = settings.alarms.firstOrNull { it.enabled && it.id == prefs.getInt(SNOOZE_ID, -1) }
            ?.let {
                val missed = prefs.getLong(MISSED_AT, 0)
                Ring(Instant.ofEpochMilli(prefs.getLong(SNOOZE_AT, 0)), it, if (missed > 0) Instant.ofEpochMilli(missed) else null)
            }

    /**
     * The nearest ring. One that is due but has not been handled yet still counts for a moment: another event
     * in the same minute, such as the auto silence, may reschedule before the system delivers the alarm.
     */
    fun next(now: Instant): Ring? {
        val handled = Instant.ofEpochMilli(prefs.getLong(HANDLED, 0))
        val from = if (handled > now) now else maxOf(handled, now - GRACE)
        val schedule = settings.schedule
        val rings = settings.alarms.filter { it.enabled }.mapNotNull { a ->
            val at = schedule.nextRing(a, from)
            // Only that very time is skipped, so an alarm that the user moves rings.
            (if (at != null && at == skipped(a)) schedule.nextRing(a, at) else at)?.let { Ring(it, a) }
        }
        return (rings + listOfNotNull(snoozed)).minByOrNull { it.at }
    }

    /** The one time at which [alarm] will not ring, if the user chose so. */
    fun skipped(alarm: PrayerAlarm): Instant? = prefs.getLong(SKIPPED + alarm.id, 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)

    /** Leaves out [ring] alone; the alarm stays on. */
    fun skip(ring: Ring) {
        if (ring == snoozed) cancelSnooze() else prefs.edit { putLong(SKIPPED + ring.alarm.id, ring.at.toEpochMilli()) }
    }

    fun unskip(alarm: PrayerAlarm) = prefs.edit { remove(SKIPPED + alarm.id) }

    /** An alarm that was turned off, or deleted, rings as usual once it is back. */
    private fun forgetSkipped(now: Instant) {
        val valid = settings.alarms.filter { a -> a.enabled && skipped(a)?.let { it > now - GRACE } == true }.map { SKIPPED + it.id }
        val old = prefs.all.keys.filter { it.startsWith(SKIPPED) && it !in valid }
        if (old.isNotEmpty()) prefs.edit { old.forEach(::remove) }
    }

    /** After the user edits alarms or times, nothing in the past may ring. */
    fun skipPast(now: Instant) = prefs.edit { putLong(HANDLED, now.toEpochMilli()) }

    /** The ring to sound now, if there is one; marks it as handled. */
    fun takeDue(now: Instant): Ring? {
        val ring = next(now)?.takeIf { it.at <= now } ?: return null
        val snooze = snoozed
        skipPast(now)
        if (snooze != null && snooze.at <= now) cancelSnooze()
        // A snooze can be long overdue when the phone was off.
        return ring.takeIf { Duration.between(it.at, now) <= GRACE }
    }

    /** [missedAt] is set when the alarm snoozes itself because nobody answered. */
    fun snooze(alarm: PrayerAlarm, now: Instant, missedAt: Instant? = null) = prefs.edit {
        putLong(MISSED_AT, missedAt?.toEpochMilli() ?: 0)
        putInt(SNOOZE_ID, alarm.id)
        putLong(SNOOZE_AT, now.plusSeconds(SNOOZE_MINUTES * 60L).toEpochMilli())
    }

    fun cancelSnooze() = prefs.edit { remove(SNOOZE_ID); remove(SNOOZE_AT); remove(MISSED_AT) }

    fun schedule(now: Instant) {
        forgetSkipped(now)
        val alarms = context.getSystemService(AlarmManager::class.java)
        val fire = EventReceiver.intent(context, EventReceiver.ACTION_ALARM)
        val at = next(now)?.at?.toEpochMilli() ?: return alarms.cancel(fire)
        if (canScheduleExact(context)) {
            val show = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            // Shows the alarm icon in the status bar and is never delayed to save battery.
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), fire)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
        }
    }

    companion object {
        const val SNOOZE_MINUTES = 10
        private val GRACE = Duration.ofMinutes(5)
        private const val HANDLED = "handled"
        private const val SKIPPED = "skipped_"
        private const val SNOOZE_ID = "snoozeId"
        private const val SNOOZE_AT = "snoozeAt"
        private const val MISSED_AT = "missedAt"

        /** "30 min before Fajr", or just the prayer's name. [context] must have the app's language. */
        fun describe(context: Context, formats: Formats, alarm: PrayerAlarm): String {
            val name = context.getString(alarm.time.nameRes())
            val offset = alarm.offset
            return when {
                offset < 0 -> context.getString(R.string.alarm_before, formats.duration(-offset), name)
                offset > 0 -> context.getString(R.string.alarm_after, formats.duration(offset), name)
                else -> name
            }
        }

        /** The user's label, or the description without one. */
        fun title(context: Context, formats: Formats, alarm: PrayerAlarm) =
            alarm.label.ifEmpty { describe(context, formats, alarm) }
    }
}

fun AlarmTime.nameRes(): Int = prayer?.nameRes() ?: when (this) {
    AlarmTime.IMSAK -> R.string.imsak
    AlarmTime.DHUHA -> R.string.dhuha
    AlarmTime.NIGHT_MIDDLE -> R.string.night_middle
    else -> R.string.night_last_third
}
