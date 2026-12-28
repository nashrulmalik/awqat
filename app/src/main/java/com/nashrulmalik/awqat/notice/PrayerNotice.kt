package com.nashrulmalik.awqat.notice

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.nashrulmalik.awqat.MainActivity
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.Upcoming
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.nameIn
import com.nashrulmalik.awqat.data.preferences
import com.nashrulmalik.awqat.silence.nameRes
import com.nashrulmalik.awqat.ui.Formats
import java.time.Duration
import java.time.Instant

/**
 * A notification when a prayer begins, at its real start and not at a pinned time.
 *
 * [sync] compares the clock with what was last shown, so any event may call it.
 */
class PrayerNotice(private val context: Context) {
    private val prefs = context.preferences("alarms")
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val settings get() = SettingsStore.get(context).flow.value

    private fun starts(now: Instant): List<Upcoming> {
        val schedule = settings.schedule
        return (-1L..2L).flatMap { offset ->
            val day = schedule.day(schedule.today(now).plusDays(offset))
            settings.noticePrayers.map { Upcoming(it, day.instant(it), day) }
        }.sortedBy { it.at }
    }

    fun next(now: Instant): Instant? = starts(now).firstOrNull { it.at > now }?.at

    fun sync(now: Instant) {
        if (!settings.notice) return manager.cancel(ID)
        val begun = starts(now).lastOrNull { it.at <= now } ?: return
        val handled = Instant.ofEpochMilli(prefs.getLong(HANDLED, 0))
        // A later "handled" means the clock was set back; the prayer itself is still shown only once.
        val new = begun.at != handled && (begun.at > handled || handled > now)
        if (!new || Duration.between(begun.at, now) > GRACE) return
        skipPast(begun.at)
        show(begun, now)
    }

    /** After the user edits the settings, a prayer that has already begun is no news. */
    fun skipPast(now: Instant) = prefs.edit { putLong(HANDLED, now.toEpochMilli()) }

    /** High importance lets it appear briefly at the top of the screen. */
    internal fun createChannel(): String {
        val text = ContextCompat.getContextForLanguage(context)
        // Android does not let an app raise a channel, so version 2.9.2 replaced it. Keep what the user changed.
        val old = manager.getNotificationChannel(OLD_CHANNEL)
        val importance = old?.importance?.takeIf { it < NotificationManager.IMPORTANCE_DEFAULT }
            ?: NotificationManager.IMPORTANCE_HIGH
        val channel = NotificationChannel(CHANNEL, text.getString(R.string.notice), importance)
        if (old != null) {
            channel.setSound(old.sound, old.audioAttributes)
            channel.enableVibration(old.shouldVibrate())
        }
        manager.createNotificationChannel(channel)
        if (old != null) manager.deleteNotificationChannel(OLD_CHANNEL)
        return CHANNEL
    }

    private fun show(prayer: Upcoming, now: Instant) {
        val text = ContextCompat.getContextForLanguage(context)
        val schedule = settings.schedule
        val name = if (schedule.isJumuah(prayer.prayer, prayer.day.date)) R.string.jumuah else prayer.prayer.nameRes()
        val formats = Formats(text)
        val time = formats.time(prayer.at.atZone(settings.place.zone).toLocalTime())
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val greeting = if (settings.greeting && Greeting.speaks(formats.locale)) {
            Greeting.next(context, text, settings, prayer, now, prefs)
        } else {
            null
        }
        val title = if (greeting == null) text.getString(R.string.notice_now, text.getString(name)) else "${text.getString(name)} · $time"
        val body = greeting
            ?: listOf(time, settings.place.nameIn(formats.locale)).filter { it.isNotEmpty() }.joinToString(" · ")
        val notification = NotificationCompat.Builder(context, createChannel())
            .setSmallIcon(R.drawable.ic_mosque)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setAutoCancel(true)
            // Gone once the next prayer begins, or the sun rises after Fajr.
            .setTimeoutAfter(Duration.between(now, schedule.next(now).at).toMillis())
            .build()
        manager.notify(ID, notification)
    }

    companion object {
        /** How long the silence waits, so that it does not cut off the notification's sound. */
        val CHIME: Duration = Duration.ofSeconds(5)
        const val ID = 4
        private val GRACE = Duration.ofMinutes(15)
        private const val CHANNEL = "prayerStart"
        private const val OLD_CHANNEL = "prayer"
        private const val HANDLED = "noticeHandled"
    }
}
