package com.nashrulmalik.awqat.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.core.content.edit
import com.nashrulmalik.awqat.core.AlarmTime
import com.nashrulmalik.awqat.core.CalcParams
import com.nashrulmalik.awqat.core.Method
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.core.PrayerAlarm
import com.nashrulmalik.awqat.core.Schedule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.util.TimeZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class SilentMode { VIBRATE, SILENT }

/** [SUN] is light from sunrise until Maghrib, and dark in the night. */
enum class ThemeChoice { SYSTEM, SUN, LIGHT, DARK }

/** The background of the widgets. */
/** Of a widget with a background. [AUTO] is the phone's theme, or the app's for a widget that looks like the app. */
enum class WidgetTheme {
    AUTO, LIGHT, DARK;

    companion object {
        /** Before Android 12 a widget cannot have other colours than the phone's theme gives it. */
        val isAvailable get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }
}

/** [APP] has the colours of our own pages, sky and theme included. Widgets can be coloured like that since Android 12. */
enum class WidgetStyle {
    SOLID, APP, SEMI, CLEAR;

    companion object {
        val available get() = entries.filter { it != APP || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }
    }
}

data class Settings(
    val place: Place,
    /** True until the user picks a place; the current one is only a time zone guess. */
    val placeIsGuess: Boolean = true,
    /** Null means the usual method of the place's country. */
    val method: Method? = null,
    val hanafi: Boolean = false,
    val offsets: Map<Prayer, Int> = emptyMap(),
    /** Pinned clock times, in minutes after midnight. */
    val pins: Map<Prayer, Int> = emptyMap(),
    /** Pins that replace [pins] during daylight saving time. */
    val summerPins: Map<Prayer, Int> = emptyMap(),
    val autoSilent: Boolean = false,
    val silentMode: SilentMode = SilentMode.VIBRATE,
    val silentPrayers: Set<Prayer> = Prayer.obligatory.toSet(),
    val silentMinutes: Int = 20,
    val jumuahMinutes: Int = 60,
    val alarms: List<PrayerAlarm> = emptyList(),
    /** Whether to notify at the start of [noticeChoice]. */
    val notice: Boolean = true,
    val noticeChoice: Set<Prayer> = Prayer.obligatory.toSet(),
    /** Whether the notification greets the user, in the languages that have greetings. */
    val greeting: Boolean = true,
    /** What the greeting calls the user; may be empty. Used only on the phone. */
    val nickname: String = "",
    /** Days added to the Umm al-Qura calendar, to follow the local sighting. */
    val hijriShift: Int = 0,
    /** Whether the first page still explains its icons. */
    val legend: Boolean = true,
    /** The phone's time zone when the place was chosen; another one now means the user has travelled. */
    val phoneZone: String? = null,
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    /** Whether the first page shows Dhuha. */
    val showDhuha: Boolean = true,
    /** Whether the icons for each prayer are on the Today page. Otherwise they are in the settings. */
    val homeToggles: Boolean = true,
    /** A sky behind the pages, which changes with the prayer times. */
    val sky: Boolean = true,
    /** Which times the widget shows besides the five prayers. */
    val widgetSunrise: Boolean = false,
    val widgetDhuha: Boolean = false,
    val widgetStyle: WidgetStyle = WidgetStyle.SOLID,
    val widgetTheme: WidgetTheme = WidgetTheme.AUTO,
    /** Around widgets without a background. */
    val widgetOutline: Boolean = true,
) {
    /** Elsewhere the word is unknown or, as in Turkey, means the start of Fajr itself. */
    val hasImsak get() = place.country in IMSAK_COUNTRIES

    fun isRamadan(date: LocalDate) =
        HijrahDate.from(date.plusDays(hijriShift.toLong())).get(ChronoField.MONTH_OF_YEAR) == 9

    fun hasTravelled(zone: String = TimeZone.getDefault().id) = !placeIsGuess && phoneZone != null && phoneZone != zone

    val autoMethod get() = Method.forCountry(place.country)
    val params get() = CalcParams(place.latitude, place.longitude, place.zone, method ?: autoMethod, hanafi, offsets)
    val schedule get() = Schedule(params, pins, summerPins)
    val noticePrayers get() = if (notice) noticeChoice else emptySet()
}

private val IMSAK_COUNTRIES = setOf("ID", "MY", "SG", "BN")

class SettingsStore private constructor(context: Context) {
    private val prefs = context.preferences("settings").also {
        // Places chosen before version 2.9 lack it.
        if (it.contains("lat") && !it.contains("phoneZone")) it.edit { putString("phoneZone", TimeZone.getDefault().id) }
    }
    private val state = MutableStateFlow(read(prefs))
    val flow: StateFlow<Settings> = state.asStateFlow()

    @Synchronized
    fun update(change: (Settings) -> Settings) {
        val new = change(state.value)
        write(prefs, new)
        state.value = new
    }

    companion object {
        @Volatile
        private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore = instance ?: synchronized(this) {
            instance ?: SettingsStore(context.applicationContext).also { instance = it }
        }

        private fun read(p: SharedPreferences): Settings {
            val saved = p.contains("lat")
            val place = if (saved) {
                Place(
                    name = p.getString("name", null).orEmpty(),
                    country = p.getString("country", null).orEmpty(),
                    latitude = Double.fromBits(p.getLong("lat", 0)),
                    longitude = Double.fromBits(p.getLong("lon", 0)),
                    zoneId = p.getString("zone", null),
                )
            } else {
                Places.guess()
            }
            val defaults = Settings(place)
            return Settings(
                place = place,
                placeIsGuess = !saved,
                method = p.enum<Method>("method"),
                hanafi = p.getBoolean("hanafi", false),
                offsets = p.minutes("offset", Prayer.entries),
                pins = p.minutes("pin", Prayer.obligatory),
                summerPins = p.minutes("summerPin", Prayer.obligatory),
                autoSilent = p.getBoolean("autoSilent", false),
                silentMode = p.enum<SilentMode>("silentMode") ?: defaults.silentMode,
                silentPrayers = Prayer.obligatory.filter { p.getBoolean("silent_$it", true) }.toSet(),
                silentMinutes = p.getInt("silentMinutes", defaults.silentMinutes),
                jumuahMinutes = p.getInt("jumuahMinutes", defaults.jumuahMinutes),
                alarms = readAlarms(p.getString("alarms", null)),
                notice = p.getBoolean("noticeOn", true),
                noticeChoice = Prayer.obligatory.filter { p.getBoolean("notice_$it", true) }.toSet(),
                greeting = p.getBoolean("greeting", true),
                nickname = p.getString("nickname", null).orEmpty(),
                hijriShift = p.getInt("hijriShift", 0),
                legend = p.getBoolean("legend", true),
                phoneZone = p.getString("phoneZone", null),
                theme = p.enum<ThemeChoice>("theme") ?: ThemeChoice.SYSTEM,
                showDhuha = p.getBoolean("showDhuha", true),
                homeToggles = p.getBoolean("homeToggles", true),
                // 2.38 saved "sky", which was off until turned on.
                sky = p.getBoolean("skyOn", true),
                widgetSunrise = p.getBoolean("widgetSunrise", false),
                widgetDhuha = p.getBoolean("widgetDhuha", false),
                // 2.20 saved a percentage.
                widgetOutline = p.getBoolean("widgetOutline", true),
                widgetTheme = p.enum<WidgetTheme>("widgetTheme") ?: WidgetTheme.AUTO,
                widgetStyle = p.enum<WidgetStyle>("widgetStyle")
                    ?: if (p.getInt("widgetOpacity", 100) < 100) WidgetStyle.SEMI else WidgetStyle.SOLID,
            )
        }

        private fun write(p: SharedPreferences, s: Settings) = p.edit {
            if (!s.placeIsGuess) {
                putString("name", s.place.name)
                putString("country", s.place.country)
                putLong("lat", s.place.latitude.toBits())
                putLong("lon", s.place.longitude.toBits())
                putString("zone", s.place.zoneId)
            }
            putString("method", s.method?.name)
            putBoolean("hanafi", s.hanafi)
            for (prayer in Prayer.entries) {
                putMinutes("offset_$prayer", s.offsets[prayer])
                putMinutes("pin_$prayer", s.pins[prayer])
                putMinutes("summerPin_$prayer", s.summerPins[prayer])
                putBoolean("silent_$prayer", prayer in s.silentPrayers)
                putBoolean("notice_$prayer", prayer in s.noticeChoice)
            }
            putBoolean("greeting", s.greeting)
            putString("nickname", s.nickname)
            putInt("hijriShift", s.hijriShift)
            putBoolean("legend", s.legend)
            putString("phoneZone", s.phoneZone)
            putString("theme", s.theme.name)
            putBoolean("showDhuha", s.showDhuha)
            putBoolean("homeToggles", s.homeToggles)
            putBoolean("skyOn", s.sky)
            putBoolean("widgetSunrise", s.widgetSunrise)
            putBoolean("widgetDhuha", s.widgetDhuha)
            putString("widgetStyle", s.widgetStyle.name)
            putString("widgetTheme", s.widgetTheme.name)
            putBoolean("widgetOutline", s.widgetOutline)
            putBoolean("autoSilent", s.autoSilent)
            putString("silentMode", s.silentMode.name)
            putInt("silentMinutes", s.silentMinutes)
            putInt("jumuahMinutes", s.jumuahMinutes)
            putString("alarms", writeAlarms(s.alarms))
            putBoolean("noticeOn", s.notice)
        }

        private fun writeAlarms(alarms: List<PrayerAlarm>): String = JSONArray(
            alarms.map {
                JSONObject().put("id", it.id).put("prayer", it.time.name).put("offset", it.offset)
                    .put("days", JSONArray(it.days.map(DayOfWeek::getValue))).put("enabled", it.enabled)
                    .put("label", it.label).put("vibrate", it.vibrate)
                    .put("sound", it.sound) // null leaves the key out
            },
        ).toString()

        private fun readAlarms(text: String?): List<PrayerAlarm> = runCatching {
            val array = JSONArray(text ?: return emptyList())
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                val days = o.getJSONArray("days")
                PrayerAlarm(
                    id = o.getInt("id"),
                    time = AlarmTime.valueOf(o.getString("prayer")),
                    offset = o.getInt("offset"),
                    days = List(days.length()) { DayOfWeek.of(days.getInt(it)) }.toSet(),
                    enabled = o.getBoolean("enabled"),
                    sound = if (o.has("sound")) o.getString("sound") else null,
                    label = o.optString("label"), // missing before version 2.2
                    vibrate = o.optBoolean("vibrate", true), // missing before version 2.48
                )
            }
        }.getOrDefault(emptyList())

        private fun SharedPreferences.Editor.putMinutes(key: String, value: Int?) {
            if (value == null) remove(key) else putInt(key, value)
        }

        private fun SharedPreferences.minutes(prefix: String, prayers: List<Prayer>) =
            prayers.filter { contains("${prefix}_$it") }.associateWith { getInt("${prefix}_$it", 0) }

        private inline fun <reified E : Enum<E>> SharedPreferences.enum(key: String): E? =
            getString(key, null)?.let { name -> enumValues<E>().firstOrNull { it.name == name } }
    }
}
