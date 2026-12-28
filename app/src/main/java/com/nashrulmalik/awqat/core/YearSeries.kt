package com.nashrulmalik.awqat.core

import java.time.LocalDate
import java.time.Year

/** Wall-clock start times (minutes after midnight) for every day of a year. */
class YearSeries(val year: Int, params: CalcParams) {
    // One extra day, because Isha ends at the next day's Fajr.
    private val days = (0..Year.of(year).length()).map {
        PrayerCalculator.compute(LocalDate.ofYearDay(year, 1).plusDays(it.toLong()), params)
    }
    val size = days.size - 1

    private val starts = Prayer.entries.associateWith { p -> IntArray(size) { days[it].minutes(p) } }
    private val ends = Prayer.obligatory.associateWith { p ->
        IntArray(size) { i ->
            when (p) {
                Prayer.FAJR -> days[i].minutes(Prayer.SUNRISE)
                Prayer.ISHA -> 1440 + days[i + 1].minutes(Prayer.FAJR)
                else -> days[i].minutes(Prayer.entries[p.ordinal + 1])
            }
        }
    }

    /** The days on which daylight saving starts or ends, where the times jump by an hour. */
    val clockChanges: List<LocalDate> = generateSequence(
        params.zone.rules.nextTransition(LocalDate.of(year, 1, 1).atStartOfDay(params.zone).toInstant()),
    ) { params.zone.rules.nextTransition(it.instant) }
        .takeWhile { it.dateTimeBefore.year == year }
        .filter { params.zone.rules.isDaylightSavings(it.instant) != params.zone.rules.isDaylightSavings(it.instant.minusSeconds(1)) }
        .map { it.dateTimeBefore.toLocalDate() }.toList()

    fun date(index: Int): LocalDate = days[index].date
    fun starts(p: Prayer): IntArray = starts.getValue(p)
    fun ends(p: Prayer): IntArray = ends.getValue(p)

    fun analyse(p: Prayer, pin: Int): PinAnalysis {
        val s = starts(p)
        val e = ends(p)
        var early = 0
        var late = 0
        var wait = 0
        for (i in 0 until size) {
            when {
                pin < s[i] -> early++
                pin >= e[i] -> late++
                else -> wait = maxOf(wait, pin - s[i])
            }
        }
        return PinAnalysis(size, early, late, wait)
    }

    /**
     * The earliest convenient clock time inside the prayer's window on every day, preferring round
     * times (:00, :30, then :15) at most ten minutes later. When no time fits all year, the
     * five-minute step that fits the most days.
     */
    fun suggest(p: Prayer): Int {
        val latestStart = starts(p).max()
        val earliestEnd = ends(p).min()
        for (step in intArrayOf(30, 15, 5)) {
            val t = ceilTo(latestStart, step)
            if (t < earliestEnd && (step == 5 || t - latestStart <= 10)) return t
        }
        val from = ceilTo(starts(p).min(), 5)
        return (from..ceilTo(latestStart, 5) step 5).maxBy { analyse(p, it).validDays }
    }

    private fun ceilTo(value: Int, step: Int) = -Math.floorDiv(-value, step) * step
}

data class PinAnalysis(val totalDays: Int, val daysBeforeStart: Int, val daysAfterEnd: Int, val longestWait: Int) {
    val validDays get() = totalDays - daysBeforeStart - daysAfterEnd
    val fitsAllYear get() = validDays == totalDays
}
