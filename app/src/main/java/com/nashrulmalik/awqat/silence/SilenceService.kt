package com.nashrulmalik.awqat.silence

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nashrulmalik.awqat.EventReceiver
import com.nashrulmalik.awqat.MainActivity
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.SilenceWindow
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.ui.Formats
import java.time.Instant

/** Lives only long enough to change the ringer mode; see [SilenceController]. */
class SilenceService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(
                this, SilenceNotification.SERVICE_ID, SilenceNotification.builder(this).build(), type,
            )
        }
        SilenceController(this).sync(Instant.now())
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
        return START_NOT_STICKY
    }

    companion object {
        /** False when the system refuses, which happens without the exact alarm permission. */
        fun start(context: Context): Boolean = runCatching {
            ContextCompat.startForegroundService(context, Intent(context, SilenceService::class.java))
        }.isSuccess
    }
}

object SilenceNotification {
    const val SERVICE_ID = 2
    private const val STATUS_ID = 1
    private const val CHANNEL = "silence"

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    fun builder(context: Context): NotificationCompat.Builder {
        val text = ContextCompat.getContextForLanguage(context)
        manager(context).createNotificationChannel(
            NotificationChannel(CHANNEL, text.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW),
        )
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_dnd)
            .setContentTitle(text.getString(R.string.auto_silent))
            .setContentIntent(
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .setSilent(true)
    }

    fun show(context: Context, window: SilenceWindow) {
        val text = ContextCompat.getContextForLanguage(context)
        val zone = SettingsStore.get(context).flow.value.place.zone
        val until = Formats(text).time(window.end.atZone(zone).toLocalTime())
        val notification: Notification = builder(context)
            .setContentTitle(text.getString(R.string.silenced_title, text.getString(window.nameRes())))
            .setContentText(text.getString(R.string.silenced_until, until))
            .setOngoing(true)
            .addAction(
                R.drawable.ic_sound, text.getString(R.string.restore_sound),
                EventReceiver.intent(context, EventReceiver.ACTION_RESTORE),
            )
            .build()
        // Without the notification permission this does nothing; silencing still works.
        manager(context).notify(STATUS_ID, notification)
    }

    fun cancel(context: Context) = manager(context).cancel(STATUS_ID)
}
