package com.nashrulmalik.awqat.core

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object Qibla {
    private const val KAABA_LATITUDE = 21.422487
    private const val KAABA_LONGITUDE = 39.826206
    private const val EARTH_RADIUS_KM = 6371.0

    /** Direction of the shortest path to the Kaaba, in degrees clockwise from true north, 0 until 360. */
    fun bearing(latitude: Double, longitude: Double): Double {
        val lat = Math.toRadians(latitude)
        val kaaba = Math.toRadians(KAABA_LATITUDE)
        val dLon = Math.toRadians(KAABA_LONGITUDE - longitude)
        return Math.toDegrees(atan2(sin(dLon), cos(lat) * tan(kaaba) - sin(lat) * cos(dLon))).mod(360.0)
    }

    fun distanceKm(latitude: Double, longitude: Double): Double {
        val lat = Math.toRadians(latitude)
        val kaaba = Math.toRadians(KAABA_LATITUDE)
        val a = sin((kaaba - lat) / 2)
        val b = sin(Math.toRadians(KAABA_LONGITUDE - longitude) / 2)
        return 2 * EARTH_RADIUS_KM * asin(sqrt(a * a + cos(lat) * cos(kaaba) * b * b).coerceAtMost(1.0))
    }

    /** How far to turn from [heading] to [target]: -180 (left) until 180 (right). */
    fun turn(heading: Double, target: Double): Double = (target - heading + 180).mod(360.0) - 180
}
