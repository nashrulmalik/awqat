package com.nashrulmalik.awqat.core

import com.batoulapps.adhan2.CalculationParameters
import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.HighLatitudeRule
import com.batoulapps.adhan2.PrayerTimes
import com.batoulapps.adhan2.data.DateComponents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

private val jakarta = ZoneId.of("Asia/Jakarta")
private val yogyakarta = CalcParams(-7.7956, 110.3695, jakarta, Method.KEMENAG)

class PrayerCalculatorTest {
    /** Compares a whole year against the independent adhan2 library. */
    @Test
    fun matchesAdhanLibraryAllYear() {
        val places = listOf(
            yogyakarta.copy(method = Method.MWL),
            CalcParams(21.4225, 39.8262, ZoneId.of("Asia/Riyadh"), Method.MWL),
            CalcParams(41.0082, 28.9784, ZoneId.of("Europe/Istanbul"), Method.MWL),
            CalcParams(40.7128, -74.006, ZoneId.of("America/New_York"), Method.ISNA),
            CalcParams(-36.8485, 174.7633, ZoneId.of("Pacific/Auckland"), Method.MWL),
        )
        for (p in places) for (i in 0L until 365L) {
            val date = LocalDate.of(2027, 1, 1).plusDays(i)
            val ours = PrayerCalculator.compute(date, p)
            val ref = PrayerTimes(
                Coordinates(p.latitude, p.longitude),
                DateComponents(date.year, date.monthValue, date.dayOfMonth),
                CalculationParameters(
                    fajrAngle = p.method.fajrAngle,
                    ishaAngle = p.method.ishaAngle,
                    highLatitudeRule = HighLatitudeRule.TWILIGHT_ANGLE,
                ),
            )
            val expected = mapOf(
                Prayer.FAJR to ref.fajr, Prayer.SUNRISE to ref.sunrise, Prayer.DHUHR to ref.dhuhr,
                Prayer.ASR to ref.asr, Prayer.MAGHRIB to ref.maghrib, Prayer.ISHA to ref.isha,
            )
            for ((prayer, instant) in expected) {
                val diff = ours.instant(prayer).epochSecond - instant.toEpochMilliseconds() / 1000
                // adhan2 takes the Asr shadow from the declination at 0h UT, we take it at Asr itself.
                val tolerance = if (prayer == Prayer.ASR) 120 else 60
                assertTrue("${p.zone} $date $prayer differs by ${diff}s", abs(diff) <= tolerance)
            }
        }
    }

    /** The sun is 4.5° high when it is as far from noon as adhan2 has it for a twilight angle of -4.5°. */
    @Test
    fun dhuhaBeginsWhenTheSunIsASpearHigh() {
        val plain = yogyakarta.copy(method = Method.MWL)
        for (i in 0L until 365L) {
            val date = LocalDate.of(2027, 1, 1).plusDays(i)
            val day = PrayerCalculator.compute(date, plain)
            val ref = PrayerTimes(
                Coordinates(plain.latitude, plain.longitude), DateComponents(date.year, date.monthValue, date.dayOfMonth),
                CalculationParameters(fajrAngle = -4.5, ishaAngle = 17.0, highLatitudeRule = HighLatitudeRule.MIDDLE_OF_THE_NIGHT),
            )
            val diff = day.dhuha!!.epochSecond - ref.fajr.toEpochMilliseconds() / 1000
            assertTrue("$date differs by ${diff}s", abs(diff) <= 60)
        }
        val date = LocalDate.of(2027, 1, 7)
        val kemenag = PrayerCalculator.compute(date, yogyakarta)
        assertTrue(kemenag.dhuha!! > PrayerCalculator.compute(date, plain).dhuha!!)
        // It moves with a correction of sunrise.
        val moved = PrayerCalculator.compute(date, yogyakarta.copy(offsets = mapOf(Prayer.SUNRISE to 3)))
        assertEquals(kemenag.dhuha!!.plusSeconds(180), moved.dhuha)
        // In Reykjavik's midwinter the sun rises but never gets that high.
        val north = CalcParams(64.15, -21.94, ZoneId.of("Atlantic/Reykjavik"), Method.MWL)
        assertEquals(null, PrayerCalculator.compute(LocalDate.of(2027, 12, 21), north).dhuha)
    }

    @Test
    fun timesStayOrderedAndOnTheirDateEverywhere() {
        val zones = mapOf(
            ZoneId.of("Pacific/Apia") to (-13.83 to -171.76),
            ZoneId.of("Pacific/Honolulu") to (21.3 to -157.86),
            ZoneId.of("Pacific/Auckland") to (-36.85 to 174.76),
            ZoneId.of("Europe/Oslo") to (69.65 to 18.96),
            ZoneId.of("Europe/London") to (55.95 to -3.19),
        )
        for ((zone, place) in zones) for (i in 0L until 366L) {
            val date = LocalDate.of(2028, 1, 1).plusDays(i)
            val day = PrayerCalculator.compute(date, CalcParams(place.first, place.second, zone, Method.MWL))
            assertEquals("$zone", date, day.instant(Prayer.DHUHR).atZone(zone).toLocalDate())
            Prayer.entries.zipWithNext { a, b ->
                assertTrue("$zone $date $a<$b", day.instant(a) < day.instant(b))
            }
            day.dhuha?.let { assertTrue(it > day.instant(Prayer.SUNRISE) && it < day.instant(Prayer.DHUHR)) }
        }
    }

    @Test
    fun dhuhrInYogyakartaCanBePinnedAtNoonAllYear() {
        val series = YearSeries(2027, yogyakarta)
        assertEquals(12 * 60, series.suggest(Prayer.DHUHR))
        val a = series.analyse(Prayer.DHUHR, 12 * 60)
        assertTrue(a.fitsAllYear)
        assertEquals(365, a.totalDays)
        // 11:30 is before Dhuhr for part of the year.
        assertTrue(series.analyse(Prayer.DHUHR, 11 * 60 + 30).daysBeforeStart > 0)
        // 16:00 is already Asr.
        assertEquals(365, series.analyse(Prayer.DHUHR, 16 * 60).daysAfterEnd)
    }

    @Test
    fun pinIsIgnoredWhenOutsideTheWindowAndOnFridays() {
        val thursday = LocalDate.of(2027, 1, 7)
        val s = Schedule(yogyakarta, mapOf(Prayer.DHUHR to 12 * 60))
        assertEquals(noon(thursday), s.effectiveStart(Prayer.DHUHR, s.day(thursday)))
        val friday = s.day(thursday.plusDays(1))
        assertEquals(friday.instant(Prayer.DHUHR), s.effectiveStart(Prayer.DHUHR, friday))
        val bad = Schedule(yogyakarta, mapOf(Prayer.DHUHR to 9 * 60))
        assertEquals(bad.day(thursday).instant(Prayer.DHUHR), bad.effectiveStart(Prayer.DHUHR, bad.day(thursday)))
    }

    @Test
    fun nextAndPreviousCrossMidnight() {
        val s = Schedule(yogyakarta)
        val late = LocalDate.of(2027, 3, 3).atTime(23, 30).atZone(jakarta).toInstant()
        assertEquals(Prayer.FAJR, s.next(late).prayer)
        assertEquals(LocalDate.of(2027, 3, 4), s.next(late).day.date)
        val early = LocalDate.of(2027, 3, 4).atTime(1, 0).atZone(jakarta).toInstant()
        assertEquals(Prayer.ISHA, s.previous(early).prayer)

        // Fajr ends at sunrise, and only then does the wait for Dhuhr begin.
        val day = s.day(LocalDate.of(2027, 3, 4))
        val sunrise = day.instant(Prayer.SUNRISE)
        assertEquals(Prayer.SUNRISE, s.next(day.instant(Prayer.FAJR)).prayer)
        assertEquals(Prayer.FAJR, s.previous(sunrise.minusSeconds(1)).prayer)
        assertEquals(Prayer.DHUHR, s.next(sunrise).prayer)
        assertEquals(sunrise, s.previous(sunrise).at)
    }

    @Test
    fun silenceWindowsUsePinAndJumuahLength() {
        val s = Schedule(yogyakarta, mapOf(Prayer.DHUHR to 12 * 60))
        val now = noon(LocalDate.of(2027, 1, 7))
        val w = s.silenceWindows(now, mapOf(Prayer.DHUHR to 20), 45).filter { it.end > now }
        assertEquals(now, w[0].start)
        assertEquals(now.plusSeconds(20 * 60), w[0].end)
        assertTrue(w[1].jumuah)
        assertEquals(45 * 60L, w[1].end.epochSecond - w[1].start.epochSecond)
    }

    @Test
    fun clockChangesAreWhereTheTimesJump() {
        fun changes(zone: String) = YearSeries(2026, CalcParams(-37.8136, 144.9631, ZoneId.of(zone), Method.MWL)).clockChanges
        assertEquals(listOf(LocalDate.of(2026, 4, 5), LocalDate.of(2026, 10, 4)), changes("Australia/Melbourne"))
        assertEquals(listOf(LocalDate.of(2026, 3, 29), LocalDate.of(2026, 10, 25)), changes("Europe/London"))
        assertEquals(emptyList<LocalDate>(), changes("Asia/Jakarta"))

        val melbourne = YearSeries(2026, CalcParams(-37.8136, 144.9631, ZoneId.of("Australia/Melbourne"), Method.MWL))
        val dhuhr = melbourne.starts(Prayer.DHUHR)
        val jumps = (1 until melbourne.size).filter { abs(dhuhr[it] - dhuhr[it - 1]) > 30 }.map(melbourne::date)
        assertEquals(melbourne.clockChanges, jumps)
    }

    @Test
    fun aPinForEachSeasonFitsAsrWhereTheClocksChange() {
        val places = mapOf(
            "Australia/Melbourne" to (-37.8136 to 144.9631), "Australia/Sydney" to (-33.8688 to 151.2093),
            "Europe/London" to (51.5074 to -0.1278), "America/New_York" to (40.7128 to -74.006),
        )
        for ((zone, at) in places) {
            val series = YearSeries(2026, CalcParams(at.first, at.second, ZoneId.of(zone), Method.MWL))
            assertTrue(zone, !series.analyse(Prayer.ASR, series.suggest(Prayer.ASR)).fitsAllYear)
            val pins = series.pins(series.suggest(Prayer.ASR, false), series.suggest(Prayer.ASR, true))
            assertTrue(zone, series.analyse(Prayer.ASR, pins).fitsAllYear)
        }
    }

    @Test
    fun theScheduleFollowsThePinOfTheSeason() {
        val melbourne = CalcParams(-37.8136, 144.9631, ZoneId.of("Australia/Melbourne"), Method.MWL)
        fun start(s: Schedule, date: LocalDate) = s.effectiveStart(Prayer.ASR, s.day(date)).atZone(melbourne.zone).toLocalTime().toString()
        val both = Schedule(melbourne, mapOf(Prayer.ASR to 15 * 60 + 45), mapOf(Prayer.ASR to 17 * 60 + 25))
        assertEquals("17:25", start(both, LocalDate.of(2026, 4, 4)))
        assertEquals("15:45", start(both, LocalDate.of(2026, 4, 5))) // the clocks went back in the night
        assertEquals("15:45", start(both, LocalDate.of(2026, 10, 3)))
        assertEquals("17:25", start(both, LocalDate.of(2026, 10, 4)))
        // A pin from before there were two is for the whole year.
        val one = Schedule(melbourne, mapOf(Prayer.ASR to 17 * 60 + 5))
        assertEquals(17 * 60 + 5, one.pin(Prayer.ASR, LocalDate.of(2026, 7, 1)))
        assertEquals(17 * 60 + 5, one.pin(Prayer.ASR, LocalDate.of(2026, 12, 1)))
        // Without daylight saving time the second pin is never used.
        val jakarta = Schedule(yogyakarta, mapOf(Prayer.DHUHR to 720), mapOf(Prayer.DHUHR to 800))
        assertEquals(720, jakarta.pin(Prayer.DHUHR, LocalDate.of(2027, 7, 1)))
    }

    private fun noon(d: LocalDate): Instant = d.atTime(12, 0).atZone(jakarta).toInstant()
}
