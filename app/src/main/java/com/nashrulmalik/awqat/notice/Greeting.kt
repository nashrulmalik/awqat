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
        val all = text.resources.getStringArray(sentences)
        val index = prefs.getInt("greeting_$key", 0) % all.size
        prefs.edit { putInt("greeting_$key", index + 1) }
        val silence = SilenceController(context).announce(prayer, now)?.let { (mode, minutes) ->
            val sentence = if (mode == SilentMode.SILENT) R.string.greeting_silent else R.string.greeting_vibrate
            text.getString(sentence, Formats(text).duration(minutes, wide = true))
        }
        return listOfNotNull(withName(all[index], settings.nickname), silence).joinToString(" ")
    }

    fun withName(sentence: String, name: String) =
        sentence.replace("[ name]", if (name.isEmpty()) "" else " $name")
            .replace("[, name]", if (name.isEmpty()) "" else ", $name")
}
