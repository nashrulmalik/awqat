package com.nashrulmalik.awqat.ui

import android.content.Context
import android.icu.text.DecimalFormatSymbols
import android.icu.text.ListFormatter
import android.icu.text.MeasureFormat
import android.icu.text.NumberFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.TextStyle
import java.time.temporal.TemporalAccessor
import java.time.temporal.WeekFields
import java.util.Locale

/** Locale-aware text for times, dates and durations, following the 12/24-hour setting. */
class Formats(context: Context) {
    val locale: Locale = context.resources.configuration.locales[0]
    private val is24Hour = DateFormat.is24HourFormat(context)
    private val numbers = NumberFormat.getIntegerInstance(locale)

    // One set of digits everywhere: java.time and ICU disagree for some locales, such as Arabic.
    private val digits = DecimalStyle.of(locale).withZeroDigit(DecimalFormatSymbols.getInstance(locale).zeroDigit)

    private val timePattern = DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "hm")
    private val timeFormat = pattern(timePattern)
    private val shortTimeFormat = pattern(timePattern.replace(Regex("[^Hhm:.]"), ""))
    private val dayFormat = formatter("dMMM")
    private val weekdayFormat = formatter("EEEdMMM")
    private val monthFormat = formatter("LLLL")
    private val narrowMonthFormat = formatter("LLLLL")
    private val fullDateFormat = formatter("EEEEdMMMM")
    private val hijriFormat = pattern("d MMMM y")

    fun time(t: LocalTime): String = text(timeFormat, t)
    fun time(minutes: Int): String = time(LocalTime.ofSecondOfDay(minutes.mod(1440) * 60L))

    /** Without AM/PM, for tight spaces. */
    fun shortTime(t: LocalTime): String = text(shortTimeFormat, t)
    fun shortTime(minutes: Int): String = shortTime(LocalTime.ofSecondOfDay(minutes.mod(1440) * 60L))

    fun day(d: LocalDate): String = text(dayFormat, d)
    fun days(dates: List<LocalDate>): String = list(dates.map(::day))
    fun weekday(d: LocalDate): String = text(weekdayFormat, d)
    fun month(d: LocalDate): String = text(monthFormat, d)
    fun narrowMonth(d: LocalDate): String = text(narrowMonthFormat, d)
    fun fullDate(d: LocalDate): String = text(fullDateFormat, d)

    fun dayName(d: DayOfWeek): String = d.getDisplayName(TextStyle.FULL_STANDALONE, locale)
    fun narrowDay(d: DayOfWeek): String = d.getDisplayName(TextStyle.NARROW_STANDALONE, locale)

    /** The chosen days in the order of the local week, or [every] for all of them. */
    fun days(days: Set<DayOfWeek>, every: String): String {
        if (days.size == 7) return every
        val first = WeekFields.of(locale).firstDayOfWeek
        val names = (0L..6L).map { first.plus(it) }.filter { it in days }
            .map { it.getDisplayName(TextStyle.SHORT_STANDALONE, locale) }
        return list(names)
    }

    fun list(items: List<String>): String = ListFormatter.getInstance(locale).format(items)

    /** Umm al-Qura calendar; can differ by a day from local moon sighting, hence [shift]. */
    fun hijri(d: LocalDate, shift: Int): String = text(hijriFormat, HijrahDate.from(d.plusDays(shift.toLong())))

    fun number(n: Int): String = numbers.format(n)
    fun signed(n: Int): String = if (n > 0) "+" + number(n) else number(n)

    fun kilometres(n: Int): String =
        MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT).format(Measure(n, MeasureUnit.KILOMETER))

    fun duration(minutes: Int, wide: Boolean = false): String {
        val width = if (wide) MeasureFormat.FormatWidth.WIDE else MeasureFormat.FormatWidth.SHORT
        val format = MeasureFormat.getInstance(locale, width)
        val h = Measure(minutes / 60, MeasureUnit.HOUR)
        val m = Measure(minutes % 60, MeasureUnit.MINUTE)
        return when {
            minutes < 60 -> format.formatMeasures(m)
            minutes % 60 == 0 -> format.formatMeasures(h)
            else -> format.formatMeasures(h, m)
        }
    }

    /** The word alone, to stand beside minutes and seconds. */
    val minutes: String
        get() = MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.WIDE).getUnitDisplayName(MeasureUnit.MINUTE)

    private fun formatter(skeleton: String) = pattern(DateFormat.getBestDateTimePattern(locale, skeleton))

    // Android's CLDR patterns may hold day periods ("B") that java.time cannot parse on older versions.
    private fun pattern(p: String): DateTimeFormatter =
        runCatching { DateTimeFormatter.ofPattern(p, locale) }
            .getOrElse { DateTimeFormatter.ofPattern(p.replace('B', 'a').replace('b', 'a'), locale) }
            .withDecimalStyle(digits)

    private fun text(f: DateTimeFormatter, t: TemporalAccessor) = f.format(t)
}
