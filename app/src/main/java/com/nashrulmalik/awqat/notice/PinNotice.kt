package com.nashrulmalik.awqat.notice

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.nashrulmalik.awqat.MainActivity
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.preferences
import com.nashrulmalik.awqat.silence.nameRes
import com.nashrulmalik.awqat.ui.Formats
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Tells the user, on the morning the clocks change, which pinned times are different from today.
 *
 * [sync] remembers the day it last told of, so any event may call it.
 */
class PinNotice(private val context: Context) {
    private val prefs = context.preferences("alarms")
    private val settings get() = SettingsStore.get(context).flow.value

    private fun changed(date: LocalDate): List<Prayer> {
        val settings = settings
        if (!settings.notice) return emptyList()
        val schedule = settings.schedule
        return Prayer.obligatory.filter { schedule.pin(it, date) != schedule.pin(it, date.minusDays(1)) }
    }

    private fun due(date: LocalDate): Instant = date.atTime(HOUR, 0).atZone(settings.place.zone).toInstant()

    fun next(now: Instant): Instant? {
        val rules = settings.place.zone.rules
        // The change itself is in the night before the notification.
        return generateSequence(rules.nextTransition(now.minus(Duration.ofDays(1)))) { rules.nextTransition(it.instant) }
            .take(4).map { it.dateTimeBefore.toLocalDate() }
            .firstOrNull { due(it) > now && changed(it).isNotEmpty() }
            ?.let(::due)
    }

    fun sync(now: Instant) {
        val today = settings.schedule.today(now)
        if (now < due(today) || prefs.getLong(HANDLED, 0) == today.toEpochDay()) return
        val prayers = changed(today)
        if (prayers.isEmpty()) return
        skipPast(now)
        show(prayers, today)
    }

    /** After the user edits the settings, today's pins are no news. */
    fun skipPast(now: Instant) {
        val today = settings.schedule.today(now)
        if (now >= due(today)) prefs.edit { putLong(HANDLED, today.toEpochDay()) }
    }

    private fun show(prayers: List<Prayer>, today: LocalDate) {
        val text = ContextCompat.getContextForLanguage(context)
        val formats = Formats(text)
        val schedule = settings.schedule
        val times = prayers.mapNotNull { p -> schedule.pin(p, today)?.let { text.getString(p.nameRes()) + " " + formats.time(it) } }
        val body = text.getString(R.string.pin_changed_desc, formats.list(times))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, PrayerNotice(context).createChannel())
            .setSmallIcon(R.drawable.ic_pin)
            .setContentTitle(text.getString(R.string.pin_changed))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(ID, notification)
    }

    companion object {
        const val ID = 6 // 5 is the missed alarm
        private const val HOUR = 8
        private const val HANDLED = "pinNoticeHandled"
    }
}
