package com.nashrulmalik.awqat.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.nashrulmalik.awqat.EventReceiver
import com.nashrulmalik.awqat.MainActivity
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.preferences
import com.nashrulmalik.awqat.ui.Formats
import java.time.Duration
import java.time.Instant

/**
 * Tells without a sound that an alarm will ring soon, so that someone who is already awake can skip it.
 *
 * [sync] remembers what it last showed, so any event may call it, and a notification swiped away does not come back.
 */
class AlarmNotice(private val context: Context) {
    private val prefs = context.preferences("alarms")
    private val controller = AlarmController(context)
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun next(now: Instant): Instant? = controller.next(now)?.at?.minus(AHEAD)?.takeIf { it > now }

    fun sync(now: Instant) {
        val ring = controller.next(now)?.takeIf { it.at > now && it.at <= now + AHEAD }
        if (ring == null) {
            manager.cancel(ID)
            return forget()
        }
        val text = ContextCompat.getContextForLanguage(context)
        val formats = Formats(text)
        val body = formats.time(ring.at.atZone(SettingsStore.get(context).flow.value.place.zone).toLocalTime()) +
            " · " + AlarmController.title(text, formats, ring.alarm)
        val key = "${ring.at} $body"
        if (prefs.getString(SHOWN, null) == key || !manager.areNotificationsEnabled()) return
        prefs.edit { putString(SHOWN, key) }
        manager.notify(ID, notification(text, ring, body, now))
    }

    /** After the phone has restarted no notification is left. */
    fun forget() = prefs.edit { remove(SHOWN) }

    private fun notification(text: Context, ring: Ring, body: String, now: Instant): Notification {
        val channel = NotificationChannel(CHANNEL, text.getString(R.string.alarm_upcoming), NotificationManager.IMPORTANCE_LOW)
        channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        manager.createNotificationChannel(channel)
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val skip = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, EventReceiver::class.java).setAction(EventReceiver.ACTION_ALARM_SKIP).putExtra(AT, ring.at.toEpochMilli()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(text.getString(R.string.alarm_upcoming))
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setTimeoutAfter(Duration.between(now, ring.at).toMillis())
            .addAction(R.drawable.ic_close, text.getString(R.string.alarm_skip), skip)
            .build()
    }

    companion object {
        const val ID = 7
        const val AT = "at"
        private const val CHANNEL = "alarm_upcoming"
        private const val SHOWN = "upcomingShown"

        /** As long before as the clock app of Android tells it. */
        val AHEAD: Duration = Duration.ofHours(2)
    }
}
