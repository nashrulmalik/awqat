package com.nashrulmalik.awqat

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatDelegate
import com.nashrulmalik.awqat.alarm.AlarmController
import com.nashrulmalik.awqat.alarm.AlarmNotice
import com.nashrulmalik.awqat.alarm.AlarmService
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.ThemeChoice
import com.nashrulmalik.awqat.data.storageReady
import com.nashrulmalik.awqat.notice.PinNotice
import com.nashrulmalik.awqat.notice.PrayerNotice
import com.nashrulmalik.awqat.silence.SilenceController
import com.nashrulmalik.awqat.silence.SilenceService
import com.nashrulmalik.awqat.widget.CardWidget
import com.nashrulmalik.awqat.widget.DialWidget
import com.nashrulmalik.awqat.widget.PrayerWidget
import com.nashrulmalik.awqat.widget.RingWidget
import com.nashrulmalik.awqat.widget.SunWidget
import java.time.Duration
import java.time.Instant

class AwqatApp : Application() {
    override fun onCreate() {
        super.onCreate()
        applyTheme()
    }
}

/** The night mode of our activities. The widgets follow the phone, like the rest of the home screen, unless they are to look like the app. */
fun Settings.nightMode(now: Instant): Int = when (theme) {
    ThemeChoice.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    ThemeChoice.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
    ThemeChoice.DARK -> AppCompatDelegate.MODE_NIGHT_YES
    ThemeChoice.SUN -> {
        // In the far north the sun can set after midnight, so yesterday counts too.
        val today = schedule.today(now)
        val isDay = listOf(today, today.minusDays(1)).map(schedule::day)
            .any { now >= it.instant(Prayer.SUNRISE) && now < it.instant(Prayer.MAGHRIB) }
        if (isDay) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES
    }
}

/** For an activity before it is created, so that it need not be made anew at once. */
fun Context.applyTheme() {
    if (storageReady(this)) AppCompatDelegate.setDefaultNightMode(SettingsStore.get(this).flow.value.nightMode(Instant.now()))
}

/** Alarms, boot, clock and locale changes all lead to the same idempotent [refresh]. */
class EventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!storageReady(context)) return // the event after unlocking catches up
        val now = Instant.now()
        when (intent.action) {
            ACTION_RESTORE -> SilenceController(context).dismiss(now)
            ACTION_ALARM -> AlarmController(context).takeDue(now)?.let { AlarmService.start(context, it) }
            ACTION_ALARM_SKIP -> {
                val alarms = AlarmController(context)
                alarms.next(now)?.takeIf { it.at.toEpochMilli() == intent.getLongExtra(AlarmNotice.AT, 0) }?.let(alarms::skip)
            }
            Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> AlarmNotice(context).forget()
            ACTION_ALARM_STOP -> AlarmService.stop(context)
            ACTION_ALARM_SNOOZE -> {
                AlarmService.ringing.value?.let { AlarmController(context).snooze(it, now) }
                AlarmService.stop(context)
            }
        }
        refresh(context)

        // Older phones delay a second alarm by minutes while they doze, so wait here for the silence that
        // follows the notification.
        val wait = SilenceController(context).nextChange(now)?.let { Duration.between(now, it) } ?: return
        if (wait > PrayerNotice.CHIME) return
        val app = context.applicationContext
        val pending = goAsync()
        Handler(Looper.getMainLooper()).postDelayed({
            refresh(app)
            pending?.finish()
        }, wait.toMillis() + 1)
    }

    companion object {
        const val ACTION_SILENCE = "com.nashrulmalik.awqat.SILENCE"
        const val ACTION_NOTICE = "com.nashrulmalik.awqat.NOTICE"
        const val ACTION_WIDGET = "com.nashrulmalik.awqat.WIDGET"
        const val ACTION_RESTORE = "com.nashrulmalik.awqat.RESTORE"
        const val ACTION_ALARM = "com.nashrulmalik.awqat.ALARM"
        const val ACTION_ALARM_STOP = "com.nashrulmalik.awqat.ALARM_STOP"
        const val ACTION_ALARM_SKIP = "com.nashrulmalik.awqat.ALARM_SKIP"
        const val ACTION_ALARM_SNOOZE = "com.nashrulmalik.awqat.ALARM_SNOOZE"

        fun intent(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            context, 0, Intent(context, EventReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

/** Brings the notification, the ringer, the system alarms and the widget in line with the settings and the clock. */
fun refresh(context: Context, now: Instant = Instant.now(), foreground: Boolean = false) {
    val app = context.applicationContext
    val settings = SettingsStore.get(app).flow.value
    val notice = PrayerNotice(app)
    notice.sync(now)
    val pins = PinNotice(app)
    pins.sync(now)
    val silence = SilenceController(app)
    if (foreground || !silence.needsService(now) || !SilenceService.start(app)) silence.sync(now)

    AlarmController(app).schedule(now)
    val upcoming = AlarmNotice(app)
    upcoming.sync(now)
    schedule(app, EventReceiver.ACTION_NOTICE, listOfNotNull(notice.next(now), pins.next(now), upcoming.next(now)).minOrNull(), wake = true)
    schedule(app, EventReceiver.ACTION_SILENCE, silence.nextChange(now), wake = true)
    // The others also tell the minutes in words, which only a new drawing can change.
    val next = when {
        RingWidget.isPlaced(app) || SunWidget.isPlaced(app) || DialWidget.isPlaced(app) -> RingWidget.nextChange(now)
        else -> listOfNotNull(PrayerWidget.nextChange(app, settings, now), CardWidget.nextChange(app, settings, now)).minOrNull()
    }
    schedule(app, EventReceiver.ACTION_WIDGET, next, wake = false)
    PrayerWidget.update(app, now)
    RingWidget.update(app, now)
    SunWidget.update(app, now)
    DialWidget.update(app, now)
    CardWidget.update(app, now)
}

fun canScheduleExact(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
    context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

private fun schedule(context: Context, action: String, at: Instant?, wake: Boolean) {
    val alarms = context.getSystemService(AlarmManager::class.java)
    val intent = EventReceiver.intent(context, action)
    if (at == null) return alarms.cancel(intent)
    val type = if (wake) AlarmManager.RTC_WAKEUP else AlarmManager.RTC
    val millis = at.toEpochMilli()
    when {
        // The widget can wait until the phone is in use, so its frequent alarms never wake it.
        !canScheduleExact(context) && !wake -> alarms.set(type, millis, intent)
        !canScheduleExact(context) -> alarms.setAndAllowWhileIdle(type, millis, intent)
        wake -> alarms.setExactAndAllowWhileIdle(type, millis, intent)
        else -> alarms.setExact(type, millis, intent)
    }
}
