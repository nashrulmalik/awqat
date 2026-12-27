package com.nashrulmalik.awqat.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nashrulmalik.awqat.EventReceiver
import com.nashrulmalik.awqat.MainActivity
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.PrayerAlarm
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.refresh
import com.nashrulmalik.awqat.ui.Formats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant

/**
 * Rings until the user stops or snoozes it. After [TIMEOUT_MINUTES] without an answer it snoozes itself once;
 * after the second time it leaves a notification.
 */
class AlarmService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { unanswered() }
    private var ringtone: Ringtone? = null
    private var startedAt = Instant.EPOCH
    private var missedAt: Instant? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val vibrator by lazy { getSystemService(Vibrator::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val alarm = SettingsStore.get(this).flow.value.alarms.firstOrNull { it.id == intent?.getIntExtra(ID, -1) }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED // meant for alarms, with the exact alarm permission
        } else {
            0
        }
        // Android requires this call even when there turns out to be nothing to ring.
        val foreground = runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(this, alarm), type)
        }.isSuccess
        if (alarm == null || !foreground) {
            stopSelf()
            return START_NOT_STICKY
        }
        startedAt = Instant.now()
        missedAt = intent?.getLongExtra(MISSED_AT, 0)?.takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        getSystemService(NotificationManager::class.java).cancel(MISSED_ID)
        silence() // a second alarm replaces the first
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "awqat:alarm")
            .apply { acquire(TIMEOUT_MINUTES * 60_000L + 10_000) }
        handler.postDelayed(timeout, TIMEOUT_MINUTES * 60_000L)
        ringtone = play(alarm.sound)
        vibrate()
        state.value = alarm
        return START_NOT_STICKY
    }

    private fun unanswered() {
        val alarm = state.value
        val first = missedAt
        when {
            alarm == null -> Unit
            first == null -> {
                AlarmController(this).snooze(alarm, Instant.now(), startedAt)
                refresh(this)
            }
            else -> showMissed(this, alarm, first)
        }
        stopSelf()
    }

    private fun play(sound: String?): Ringtone? {
        if (sound == PrayerAlarm.VIBRATE_ONLY) return null
        // The chosen sound may be gone, for example after moving to another phone.
        val candidates = listOfNotNull(sound?.let(Uri::parse), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
        return candidates.firstNotNullOfOrNull { uri ->
            runCatching {
                RingtoneManager.getRingtone(this, uri)?.apply {
                    audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                    isLooping = true
                    play()
                }?.takeIf { it.isPlaying }
            }.getOrNull()
        }
    }

    private fun vibrate() {
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 600, 900), 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator?.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private fun silence() {
        handler.removeCallbacks(timeout)
        ringtone?.stop()
        ringtone = null
        vibrator?.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onDestroy() {
        silence()
        state.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        const val TIMEOUT_MINUTES = 5
        const val NOTIFICATION_ID = 3
        private const val CHANNEL = "alarm"
        const val MISSED_ID = 5
        private const val ID = "id"
        private const val MISSED_AT = "missedAt"
        private val state = MutableStateFlow<PrayerAlarm?>(null)

        /** The alarm ringing now, or null. */
        val ringing: StateFlow<PrayerAlarm?> = state.asStateFlow()

        fun start(context: Context, ring: Ring) {
            val alarm = ring.alarm
            val intent = Intent(context, AlarmService::class.java).putExtra(ID, alarm.id)
                .putExtra(MISSED_AT, ring.missedAt?.toEpochMilli() ?: 0L)
            runCatching { ContextCompat.startForegroundService(context, intent) }.onFailure {
                // Without the exact alarm permission Android refuses. A plain notification is all that is left.
                context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(context, alarm))
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AlarmService::class.java))
            context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        }

        private fun showMissed(context: Context, alarm: PrayerAlarm, at: Instant) {
            val text = ContextCompat.getContextForLanguage(context)
            val formats = Formats(text)
            val time = formats.time(at.atZone(SettingsStore.get(context).flow.value.place.zone).toLocalTime())
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, createChannel(context, text))
                .setSmallIcon(R.drawable.ic_alarm)
                .setContentTitle(text.getString(R.string.alarm_missed))
                .setContentText(time + " · " + AlarmController.title(text, formats, alarm))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            context.getSystemService(NotificationManager::class.java).notify(MISSED_ID, notification)
        }

        private fun createChannel(context: Context, text: Context): String {
            val channel = NotificationChannel(CHANNEL, text.getString(R.string.alarm), NotificationManager.IMPORTANCE_HIGH)
            channel.setSound(null, null) // the service plays it
            channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
            return CHANNEL
        }

        private fun notification(context: Context, alarm: PrayerAlarm?): Notification {
            val text = ContextCompat.getContextForLanguage(context)
            val builder = NotificationCompat.Builder(context, createChannel(context, text))
                .setSmallIcon(R.drawable.ic_alarm)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setOngoing(true)
                .setContentTitle(text.getString(R.string.alarm))
            if (alarm == null) return builder.build()
            val zone = SettingsStore.get(context).flow.value.place.zone
            val screen = PendingIntent.getActivity(
                context, 0, Intent(context, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE,
            )
            val stop = EventReceiver.intent(context, EventReceiver.ACTION_ALARM_STOP)
            val formats = Formats(text)
            val time = formats.time(Instant.now().atZone(zone).toLocalTime())
            return builder
                .setContentTitle(AlarmController.title(text, formats, alarm))
                .setContentText(
                    if (alarm.label.isEmpty()) time else time + " · " + AlarmController.describe(text, formats, alarm),
                )
                .setContentIntent(screen)
                .setFullScreenIntent(screen, true)
                .setDeleteIntent(stop) // Android 14 lets the user swipe it away
                .addAction(
                    R.drawable.ic_alarm, text.getString(R.string.alarm_snooze),
                    EventReceiver.intent(context, EventReceiver.ACTION_ALARM_SNOOZE),
                )
                .addAction(R.drawable.ic_close, text.getString(R.string.alarm_stop), stop)
                .build()
        }
    }
}
