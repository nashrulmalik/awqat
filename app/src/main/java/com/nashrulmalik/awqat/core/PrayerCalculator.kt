package com.nashrulmalik.awqat.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.tan

data class CalcParams(
    val latitude: Double,
    val longitude: Double,
    val zone: ZoneId,
    val method: Method,
    val hanafi: Boolean = false,
    val offsets: Map<Prayer, Int> = emptyMap(),
) {
    /** Whether daylight saving time is on for the prayers of [date]. */
    fun isSummerTime(date: LocalDate) = zone.rules.isDaylightSavings(date.atTime(12, 0).atZone(zone).toInstant())
}

/** Start instants for one local date, always whole minutes. */
data class PrayerDay(
    val date: LocalDate,
    val zone: ZoneId,
    val times: Map<Prayer, Instant>,
    /** Null near the poles on days when the sun stays too low. */
    val dhuha: Instant?,
) {
    fun instant(p: Prayer): Instant = times.getValue(p)

    /** Wall-clock minutes after this date's midnight. Can pass 1440 when Isha falls after midnight. */
    fun minutes(p: Prayer): Int = wallMinutes(date, instant(p), zone)
}

internal fun wallMinutes(date: LocalDate, instant: Instant, zone: ZoneId): Int =
    Duration.between(date.atStartOfDay(), instant.atZone(zone).toLocalDateTime()).toMinutes().toInt()

object PrayerCalculator {
    private const val HORIZON = -0.833 // refraction plus the sun's semi-diameter
    private const val FALLBACK_LATITUDE = 62.0

    /** Dhuha begins once the sun is "a spear's length" up. Timetables differ; this is the usual figure in Indonesia. */
    private const val DHUHA_ALTITUDE = 4.5
    private const val LEAST_DHUHR = 5.0 // minutes

    fun compute(date: LocalDate, p: CalcParams): PrayerDay {
        var utcDate = date
        // Where the zone sits across the date line, solar noon of a UTC date is on another local date.
        val noon = utcDate.atStartOfDay(ZoneOffset.UTC).toInstant()
            .plusSeconds(((720 - 4 * p.longitude) * 60).toLong())
        utcDate = utcDate.plusDays(date.toEpochDay() - noon.atZone(p.zone).toLocalDate().toEpochDay())

        // Without a sunrise (polar day or night) use the nearest latitude that still has one.
        val raw = solve(utcDate, p, p.latitude)
            ?: solve(utcDate, p, p.latitude.coerceIn(-FALLBACK_LATITUDE, FALLBACK_LATITUDE))
            ?: error("No solution for $date at ${p.latitude}, ${p.longitude}")

        val midnight = utcDate.atStartOfDay(ZoneOffset.UTC).toInstant()
        val m = p.method
        val times = raw.times.mapValues { (prayer, minutes) ->
            val rounded = when {
                m.ihtiyat == 0 -> round(minutes)
                prayer == Prayer.SUNRISE -> floor(minutes) - m.ihtiyat
                else -> ceil(minutes) + m.ihtiyat
            }
            val shift = (m.tweaks[prayer] ?: 0) + (p.offsets[prayer] ?: 0)
            midnight.plusSeconds((rounded.toLong() + shift) * 60)
        }
        // A correction of sunrise moves the start of Dhuha too.
        val dhuha = raw.dhuha.takeUnless(Double::isNaN)?.let {
            val rounded = if (m.ihtiyat == 0) round(it) else ceil(it) + m.ihtiyat
            midnight.plusSeconds((rounded.toLong() + (p.offsets[Prayer.SUNRISE] ?: 0)) * 60)
        }?.takeIf { it > times.getValue(Prayer.SUNRISE) && it < times.getValue(Prayer.DHUHR) }
        return PrayerDay(date, p.zone, times, dhuha)
    }

    private class Raw(val times: Map<Prayer, Double>, val dhuha: Double)

    /** Minutes after UTC midnight of [date], or null when the sun does not rise or set there. */
    private fun solve(date: LocalDate, p: CalcParams, lat: Double): Raw? {
        val jd0 = date.toEpochDay() + 2440587.5
        val guess = 720 - 4 * p.longitude

        fun transit(at: Double) = guess - sun(jd0 + at / 1440).equationOfTime

        /** Time the sun is at the altitude; [side] -1 before noon, +1 after. NaN if never. */
        fun at(side: Int, altitude: (Double) -> Double): Double {
            var t = guess + side * 360
            repeat(4) {
                val s = sun(jd0 + t / 1440)
                val h = altitude(s.declination)
                val c = (sinD(h) - sinD(lat) * sinD(s.declination)) / (cosD(lat) * cosD(s.declination))
                if (abs(c) > 1 || c.isNaN()) return Double.NaN
                t = guess - s.equationOfTime + side * 4 * Math.toDegrees(acos(c))
            }
            return t
        }

        val sunrise = at(-1) { HORIZON }
        val sunset = at(1) { HORIZON }
        val shadow = if (p.hanafi) 2.0 else 1.0
        val asr = at(1) { dec -> Math.toDegrees(atan(1 / (shadow + tan(Math.toRadians(abs(lat - dec)))))) }
        if (sunrise.isNaN() || sunset.isNaN() || asr.isNaN()) return null
        if (asr - transit(guess) < LEAST_DHUHR) return null // sun barely up: the times collapse

        // At high latitudes twilight may last all night: cap it at angle/60 of the night.
        val night = 1440 - (sunset - sunrise)
        fun cap(angle: Double, gap: Double): Double {
            val limit = angle / 60 * night
            return if (gap.isNaN() || gap > limit) limit else gap
        }

        val m = p.method
        val fajr = sunrise - cap(m.fajrAngle, sunrise - at(-1) { -m.fajrAngle })
        val maghrib = if (m.maghribAngle > 0) {
            sunset + cap(m.maghribAngle, at(1) { -m.maghribAngle } - sunset)
        } else {
            sunset
        }
        val isha = if (m.ishaMinutes > 0) {
            maghrib + m.ishaMinutes
        } else {
            sunset + cap(m.ishaAngle, at(1) { -m.ishaAngle } - sunset)
        }
        val times = mapOf(
            Prayer.FAJR to fajr,
            Prayer.SUNRISE to sunrise,
            Prayer.DHUHR to transit(guess),
            Prayer.ASR to asr,
            Prayer.MAGHRIB to maghrib,
            Prayer.ISHA to isha,
        )
        return Raw(times, at(-1) { DHUHA_ALTITUDE })
    }

    private class Sun(val declination: Double, val equationOfTime: Double)

    /** Low-precision solar position (Meeus ch. 25); good to a few seconds of time. */
    private fun sun(jd: Double): Sun {
        val t = (jd - 2451545.0) / 36525
        val l0 = 280.46646 + t * (36000.76983 + t * 0.0003032)
        val m = 357.52911 + t * (35999.05029 - t * 0.0001537)
        val c = (1.914602 - t * 0.004817) * sinD(m) + 0.019993 * sinD(2 * m) + 0.000289 * sinD(3 * m)
        val omega = 125.04 - 1934.136 * t
        val lambda = l0 + c - 0.00569 - 0.00478 * sinD(omega)
        val eps = 23.439291 - 0.0130042 * t + 0.00256 * cosD(omega)
        val ra = Math.toDegrees(atan2(cosD(eps) * sinD(lambda), cosD(lambda)))
        val dec = Math.toDegrees(asin(sinD(eps) * sinD(lambda)))
        val diff = (l0 - 0.0057183 - ra).mod(360.0).let { if (it > 180) it - 360 else it }
        return Sun(dec, 4 * diff)
    }

    private fun sinD(d: Double) = sin(Math.toRadians(d))
    private fun cosD(d: Double) = cos(Math.toRadians(d))
}
