package com.nashrulmalik.awqat.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** A stretch of time during which the phone is silenced for a prayer. */
data class SilenceWindow(val prayer: Prayer, val jumuah: Boolean, val start: Instant, val end: Instant)

data class Upcoming(val prayer: Prayer, val at: Instant, val day: PrayerDay)

/** The stretch of time that a countdown covers. [prayer] is null when it leads to Dhuha. */
data class Countdown(val from: Instant, val until: Instant, val prayer: Prayer?, val day: PrayerDay)

class Schedule(
    private val params: CalcParams,
    private val pins: Map<Prayer, Int> = emptyMap(),
    private val summerPins: Map<Prayer, Int> = emptyMap(),
) {
    fun day(date: LocalDate): PrayerDay = PrayerCalculator.compute(date, params)

    fun today(now: Instant): LocalDate = now.atZone(params.zone).toLocalDate()

    /** What to count down to: the next prayer after [now] or, during Fajr, the sunrise that ends it. */
    fun next(now: Instant): Upcoming = around(now).first { it.at > now }

    /** Where that countdown started: the latest prayer or sunrise that is not after [now]. */
    fun previous(now: Instant): Upcoming = around(now).last { it.at <= now }

    /** From [previous] to [next], with a stop at Dhuha if [dhuha] is shown. */
    fun countdown(now: Instant, dhuha: Boolean): Countdown {
        val from = previous(now).at
        val next = next(now)
        val stop = next.day.dhuha.takeIf { dhuha && next.prayer == Prayer.DHUHR }
        return when {
            stop == null -> Countdown(from, next.at, next.prayer, next.day)
            now < stop -> Countdown(from, stop, null, next.day)
            else -> Countdown(stop, next.at, next.prayer, next.day)
        }
    }

    private fun around(now: Instant): List<Upcoming> = (-1L..1L).flatMap { offset ->
        val day = day(today(now).plusDays(offset))
        Prayer.entries.map { Upcoming(it, day.instant(it), day) }
    }

    fun isJumuah(p: Prayer, date: LocalDate) = p == Prayer.DHUHR && date.dayOfWeek == DayOfWeek.FRIDAY

    /** The pinned clock time on [date]. During daylight saving time a prayer can have a pin of its own. */
    fun pin(p: Prayer, date: LocalDate): Int? = summerPins[p]?.takeIf { params.isSummerTime(date) } ?: pins[p]

    /**
     * When the user prays: the pinned clock time if it lies inside that day's prayer window,
     * otherwise the prayer's own start. Jumu'ah follows the mosque, so it is never pinned.
     */
    fun effectiveStart(p: Prayer, day: PrayerDay): Instant {
        val start = day.instant(p)
        val pin = pin(p, day.date) ?: return start
        if (isJumuah(p, day.date)) return start
        val end = when (p) {
            Prayer.ISHA -> day(day.date.plusDays(1)).instant(Prayer.FAJR)
            else -> day.instant(Prayer.entries[p.ordinal + 1])
        }
        val pinned = day.date.atStartOfDay().plusMinutes(pin.toLong()).atZone(day.zone).toInstant()
        return if (pinned >= start && pinned < end) pinned else start
    }

    /** Windows from yesterday to the day after tomorrow, sorted by start. */
    fun silenceWindows(now: Instant, minutes: Map<Prayer, Int>, jumuahMinutes: Int): List<SilenceWindow> =
        (-1L..2L).flatMap { offset ->
            val day = day(today(now).plusDays(offset))
            minutes.map { (p, duration) ->
                val jumuah = isJumuah(p, day.date)
                val start = effectiveStart(p, day)
                val length = if (jumuah) jumuahMinutes else duration
                SilenceWindow(p, jumuah, start, start.plusSeconds(length * 60L))
            }
        }.sortedBy { it.start }
}
