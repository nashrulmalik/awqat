package com.nashrulmalik.awqat.notice

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.core.Upcoming
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SilentMode
import com.nashrulmalik.awqat.silence.SilenceController
import com.nashrulmalik.awqat.ui.Formats
import java.time.Instant
import java.util.Locale

/** Friendly wording for the notification, written beforehand and chosen on the phone. */
object Greeting {
    const val MAX_NAME = 20

    /** Other languages keep the plain notification until someone who speaks them has written greetings. */
    fun speaks(locale: Locale) = locale.language == "en" || locale.language == Locale.forLanguageTag("id").language

    fun cleanName(typed: String) = typed.trim().replace(Regex("\\s+"), " ").take(MAX_NAME).trim()

    /** Takes the sentences in turn, so that none returns before all the others have been shown. */
    fun next(context: Context, text: Context, settings: Settings, prayer: Upcoming, now: Instant, prefs: SharedPreferences): String {
        val ramadan = settings.isRamadan(prayer.day.date)
        val (key, sentences) = when {
            settings.schedule.isJumuah(prayer.prayer, prayer.day.date) -> "JUMUAH" to R.array.greet_jumuah
            ramadan && prayer.prayer == Prayer.FAJR -> "RAMADAN_FAJR" to R.array.greet_ramadan_fajr
            ramadan && prayer.prayer == Prayer.MAGHRIB -> "RAMADAN_MAGHRIB" to R.array.greet_ramadan_maghrib
            else -> prayer.prayer.name to when (prayer.prayer) {
                Prayer.FAJR, Prayer.SUNRISE -> R.array.greet_fajr
                Prayer.DHUHR -> R.array.greet_dhuhr
                Prayer.ASR -> R.array.greet_asr
                Prayer.MAGHRIB -> R.array.greet_maghrib
                Prayer.ISHA -> R.array.greet_isha
            }
        }
        fun turn(name: String, array: Int, first: Int = 0, fits: (String) -> Boolean = { true }): String {
            val all = text.resources.getStringArray(array).filter(fits)
            val index = prefs.getInt("greeting_$name", first) % all.size
            prefs.edit { putInt("greeting_$name", index + 1) }
            return all[index]
        }
        val formats = Formats(text)
        val silence = SilenceController(context).announce(prayer, now)
        // Each prayer has its own turn: five sentences shared by five prayers would come back every day.
        val first = prayer.prayer.ordinal
        val second = if (silence != null) {
            val (mode, minutes) = silence
            val full = mode == SilentMode.SILENT
            turn("SILENCE_$key", if (full) R.array.greet_silent else R.array.greet_vibrate, first)
                .format(formats.duration(minutes, wide = true))
        } else {
            // The end of Isha is a matter of opinion, and Jumu'ah follows the mosque's own time.
            val ends = prayer.prayer != Prayer.ISHA && key != "JUMUAH"
            val end = settings.schedule.next(prayer.at).at.atZone(settings.place.zone).toLocalTime()
            turn("CLOSING_$key", R.array.greet_closing, first) { ends || "%s" !in it }.format(formats.time(end))
        }
        return withName(turn(key, sentences), settings.nickname) + " " + second
    }

    fun withName(sentence: String, name: String) =
        sentence.replace("[ name]", if (name.isEmpty()) "" else " $name")
            .replace("[, name]", if (name.isEmpty()) "" else ", $name")
}
