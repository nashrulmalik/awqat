package com.nashrulmalik.awqat.silence

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.service.notification.Condition
import android.service.notification.ZenPolicy
import androidx.core.content.edit
import com.nashrulmalik.awqat.MainActivity
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.canScheduleExact
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.core.SilenceWindow
import com.nashrulmalik.awqat.core.Upcoming
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.preferences
import com.nashrulmalik.awqat.data.SilentMode
import com.nashrulmalik.awqat.notice.PrayerNotice
import java.time.Duration
import java.time.Instant

/**
 * Silences the phone during prayer windows.
 *
 * Full silence uses our own Do Not Disturb rule, because Android 17 ignores ringer changes made in the
 * background. Vibrate has no such rule, so it changes the ringer mode, from [SilenceService].
 *
 * [sync] compares the clock with the stored state, so it is safe to call at any time.
 */
class SilenceController(private val context: Context) {
    private val prefs = context.preferences("silence")
    private val audio = context.getSystemService(AudioManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val settings get() = SettingsStore.get(context).flow.value

    /** End of the silence now in effect, or null. */
    val activeUntil: Instant?
        get() = if (active == NONE) null else Instant.ofEpochMilli(prefs.getLong(END, 0))

    val canSilenceFully get() = notifications.isNotificationPolicyAccessGranted

    private val active get() = prefs.getString(ACTIVE, NONE)

    private fun windows(now: Instant): List<SilenceWindow> {
        val s = settings
        if (!s.autoSilent) return emptyList()
        return s.schedule.silenceWindows(now, s.silentPrayers.associateWith { s.silentMinutes }, s.jumuahMinutes)
    }

    /** Lets the notification that the prayer has begun sound first. */
    private fun silenceAt(window: SilenceWindow): Instant =
        if (window.prayer in settings.noticePrayers) window.start + PrayerNotice.CHIME else window.start

    private fun currentWindow(now: Instant): SilenceWindow? {
        val dismissed = prefs.getLong(DISMISSED, 0)
        return windows(now).lastOrNull { silenceAt(it) <= now && now < it.end }
            ?.takeIf { it.start.toEpochMilli() != dismissed }
    }

    fun nextChange(now: Instant): Instant? {
        val boundaries = windows(now).flatMap { listOf(silenceAt(it), it.end) } + listOfNotNull(activeUntil)
        return boundaries.filter { it > now }.minOrNull()
    }

    /** Whether [sync] would change the ringer mode, which Android 17 only allows from a service. */
    fun needsService(now: Instant): Boolean {
        val window = currentWindow(now)
        return if (window == null) active == RINGER else active == NONE && wantedMode() == SilentMode.VIBRATE
    }

    private fun wantedMode() = if (canSilenceFully) settings.silentMode else SilentMode.VIBRATE

    /**
     * How and for how many minutes the phone is about to be silenced for a prayer that has just begun.
     * Null if it will not be, or if that is not certain.
     */
    fun announce(prayer: Upcoming, now: Instant): Pair<SilentMode, Int>? {
        val window = windows(now).firstOrNull { it.prayer == prayer.prayer && it.start == prayer.at } ?: return null
        val quiet = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
            notifications.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
        if (quiet || active != NONE || !canScheduleExact(context)) return null
        if (window.start.toEpochMilli() == prefs.getLong(DISMISSED, 0)) return null
        val minutes = (Duration.between(now, window.end).seconds + 59) / 60
        return if (minutes > 0) wantedMode() to minutes.toInt() else null
    }

    /** Ends the current silence at the user's request; it does not come back for this prayer. */
    fun dismiss(now: Instant) {
        currentWindow(now)?.let { w -> prefs.edit { putLong(DISMISSED, w.start.toEpochMilli()) } }
    }

    fun sync(now: Instant) {
        val window = currentWindow(now)
        when {
            window == null -> if (active != NONE) end()
            active == NONE -> begin(window)
            window.end.toEpochMilli() != prefs.getLong(END, 0) -> {
                prefs.edit { putLong(END, window.end.toEpochMilli()) }
                if (active != UNTOUCHED) SilenceNotification.show(context, window)
            }
        }
    }

    private fun begin(window: SilenceWindow) {
        val before = audio.ringerMode
        val dnd = notifications.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
        val state = when {
            // Already quiet: leave the user's own choice alone, now and afterwards.
            dnd || before == AudioManager.RINGER_MODE_SILENT -> UNTOUCHED
            wantedMode() == SilentMode.SILENT -> if (setRule(true)) RULE else return
            before == AudioManager.RINGER_MODE_VIBRATE -> UNTOUCHED
            else -> {
                runCatching { audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE }
                if (audio.ringerMode == before) return // refused by the system: do not claim otherwise
                RINGER
            }
        }
        prefs.edit {
            putString(ACTIVE, state)
            putLong(END, window.end.toEpochMilli())
            putInt(BEFORE, before)
            putInt(SET, audio.ringerMode)
        }
        if (state != UNTOUCHED) SilenceNotification.show(context, window)
    }

    private fun end() {
        when (active) {
            RULE -> setRule(false)
            RINGER -> if (audio.ringerMode == prefs.getInt(SET, -1)) { // else the user changed it meanwhile
                runCatching { audio.ringerMode = prefs.getInt(BEFORE, AudioManager.RINGER_MODE_NORMAL) }
            }
        }
        prefs.edit { putString(ACTIVE, NONE) }
        SilenceNotification.cancel(context)
    }

    private fun setRule(on: Boolean): Boolean = runCatching {
        val uri = Uri.parse("condition://${context.packageName}/prayer")
        val name = context.getString(R.string.app_name)
        val id = prefs.getString(RULE_ID, null)?.takeIf { notifications.getAutomaticZenRule(it) != null }
            ?: if (!on) return@runCatching true else notifications.addAutomaticZenRule(
                AutomaticZenRule(
                    name, null, ComponentName(context, MainActivity::class.java), uri,
                    ZenPolicy.Builder().disallowAllSounds().allowAlarms(true).allowMedia(true).build(),
                    NotificationManager.INTERRUPTION_FILTER_PRIORITY, true,
                ),
            ).also { new -> prefs.edit { putString(RULE_ID, new) } }
        val state = if (on) Condition.STATE_TRUE else Condition.STATE_FALSE
        notifications.setAutomaticZenRuleState(id, Condition(uri, name, state))
        true
    }.getOrDefault(false)

    private companion object {
        const val ACTIVE = "active"
        const val END = "end"
        const val BEFORE = "before"
        const val SET = "set"
        const val DISMISSED = "dismissed"
        const val RULE_ID = "rule"

        const val NONE = "none"
        const val UNTOUCHED = "untouched"
        const val RULE = "rule"
        const val RINGER = "ringer"
    }
}

/** The localised name shown for a window; Friday's Dhuhr is Jumu'ah. */
fun SilenceWindow.nameRes(): Int = if (jumuah) R.string.jumuah else prayer.nameRes()

fun Prayer.nameRes(): Int = when (this) {
    Prayer.FAJR -> R.string.fajr
    Prayer.SUNRISE -> R.string.sunrise
    Prayer.DHUHR -> R.string.dhuhr
    Prayer.ASR -> R.string.asr
    Prayer.MAGHRIB -> R.string.maghrib
    Prayer.ISHA -> R.string.isha
}
