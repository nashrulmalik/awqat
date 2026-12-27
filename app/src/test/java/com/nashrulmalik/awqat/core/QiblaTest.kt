package com.nashrulmalik.awqat.core

import org.junit.Assert.assertEquals
import org.junit.Test

class QiblaTest {
    /** Compared with the independent adhan2 library, on every continent. */
    @Test
    fun matchesAdhanLibrary() {
        val places = listOf(
            -7.7956 to 110.3695, -6.2088 to 106.8456, 51.5074 to -0.1278, 40.7128 to -74.006,
            -33.8688 to 151.2093, -33.9249 to 18.4241, 35.6762 to 139.6503, -23.5505 to -46.6333, 64.8 to -147.7,
        )
        for ((lat, lon) in places) {
            val expected = com.batoulapps.adhan2.Qibla(com.batoulapps.adhan2.Coordinates(lat, lon)).direction
            assertEquals("$lat, $lon", expected, Qibla.bearing(lat, lon), 0.01)
        }
    }

    @Test
    fun yogyakartaFacesWestNorthWest() {
        assertEquals(294.7, Qibla.bearing(-7.7956, 110.3695), 0.1)
        assertEquals(8340.0, Qibla.distanceKm(-7.7956, 110.3695), 50.0)
    }

    @Test
    fun turnsTheShortWayRound() {
        assertEquals(20.0, Qibla.turn(350.0, 10.0), 1e-9)
        assertEquals(-20.0, Qibla.turn(10.0, 350.0), 1e-9)
        assertEquals(-90.0, Qibla.turn(90.0, 0.0), 1e-9)
    }
}
