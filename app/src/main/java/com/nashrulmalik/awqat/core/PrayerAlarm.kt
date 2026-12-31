package com.nashrulmalik.awqat.core

import java.io.Serializable
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import kotlin.math.ceil

/** What an alarm can be tied to. The names are stored, so they must stay. */
enum class AlarmTime(val prayer: Prayer? = null) {
    IMSAK, FAJR(Prayer.FAJR), SUNRISE(Prayer.SUNRISE), DHUHA, DHUHR(Prayer.DHUHR), ASR(Prayer.ASR),
    MAGHRIB(Prayer.MAGHRIB), ISHA(Prayer.ISHA), NIGHT_MIDDLE, NIGHT_LAST_THIRD
}

/** How long before Fajr the timetables of South-East Asia tell those who fast to finish eating. */
const val IMSAK_MINUTES = 10

fun PrayerDay.imsak(): Instant = instant(Prayer.FAJR).minusSeconds(IMSAK_MINUTES * 60L)

/** An alarm that moves through the year with a prayer. */
data class PrayerAlarm(
    val id: Int,
    val time: AlarmTime,
    /** Minutes after the start of [time]; negative is before. */
    val offset: Int,
    /** The days on which it rings, which near midnight can differ from the prayer's own day. */
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val enabled: Boolean = true,
    /** A sound's URI, null for the phone's default alarm sound, or [SILENT]. */
    val sound: String? = null,
    /** What the alarm is for, in the user's words; may be empty. */
    val label: String = "",
    val vibrate: Boolean = true,
) : Serializable { // so that an unsaved edit survives turning the screen
    companion object {
        const val SILENT = ""
        const val MAX_OFFSET = 180
        const val MAX_LABEL = 40
    }
}

/**
 * The start of [time] for [day]; its night is the one that follows, from Maghrib to the next Fajr.
 * Null if there is no Dhuha that day.
 */
fun Schedule.start(time: AlarmTime, day: PrayerDay): Instant? {
    time.prayer?.let { return effectiveStart(it, day) }
    if (time == AlarmTime.IMSAK) return day.imsak()
    if (time == AlarmTime.DHUHA) return day.dhuha
    val maghrib = day.instant(Prayer.MAGHRIB)
    val night = Duration.between(maghrib, day(day.date.plusDays(1)).instant(Prayer.FAJR)).seconds
    val passed = if (time == AlarmTime.NIGHT_MIDDLE) night / 2.0 else night * 2 / 3.0
    // Whole minutes like the prayers, rounded up so that the time has really begun.
    return maghrib.plusSeconds(ceil(passed / 60).toLong() * 60)
}

/** When [alarm] first rings strictly after [after], whether or not it is enabled. It follows a pinned time too. */
fun Schedule.nextRing(alarm: PrayerAlarm, after: Instant): Instant? = (-1L..8L).firstNotNullOfOrNull { offset ->
    val day = day(today(after).plusDays(offset))
    start(alarm.time, day)?.plusSeconds(alarm.offset * 60L)
        ?.takeIf { it > after && it.atZone(day.zone).dayOfWeek in alarm.days }
}
