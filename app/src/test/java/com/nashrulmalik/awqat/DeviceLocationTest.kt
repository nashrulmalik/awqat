package com.nashrulmalik.awqat

import android.app.Application
import android.location.Address
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import com.nashrulmalik.awqat.data.DeviceLocation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Locale
import java.util.concurrent.CountDownLatch

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36])
class DeviceLocationTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val manager = shadowOf(context.getSystemService(LocationManager::class.java))

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(DeviceLocation.PERMISSION)
        manager.setLocationEnabled(true)
        manager.setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        manager.setProviderEnabled(LocationManager.GPS_PROVIDER, true)
    }

    private fun know(ageMinutes: Long) = manager.setLastKnownLocation(
        LocationManager.NETWORK_PROVIDER,
        Location(LocationManager.NETWORK_PROVIDER).apply {
            latitude = -7.71
            longitude = 110.36
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - ageMinutes * 60_000_000_000
        },
    )

    @Test(timeout = 30_000)
    fun aGeocoderThatNeverAnswersDoesNotBlock() {
        know(ageMinutes = 1)
        val place = runBlocking { DeviceLocation.find(context) { CountDownLatch(1).await(); null } }!!
        assertEquals("ID", place.country)
        assertEquals(-7.71, place.latitude, 0.0)
    }

    @Test(timeout = 30_000)
    fun sourcesThatNeverAnswerFallBackToAnOldPosition() {
        know(ageMinutes = 600)
        val address = Address(Locale.ROOT).apply { locality = "Sleman"; countryCode = "ID" }
        assertEquals("Sleman", runBlocking { DeviceLocation.find(context) { address } }!!.name)
    }

    @Test(timeout = 30_000)
    fun indonesiaIsNamedByRegencyAndOthersByLocality() {
        know(ageMinutes = 1)
        fun name(country: String, town: String?, regency: String?) = runBlocking {
            DeviceLocation.find(context) {
                Address(Locale.ROOT).apply { countryCode = country; locality = town; subAdminArea = regency }
            }
        }!!.name
        assertEquals("Kabupaten Sleman", name("ID", "Kecamatan Kalasan", "Kabupaten Sleman"))
        assertEquals("Kecamatan Kalasan", name("ID", "Kecamatan Kalasan", null))
        assertEquals("Shah Alam", name("MY", "Shah Alam", "Petaling"))
    }

    @Test(timeout = 30_000)
    fun sourcesThatNeverAnswerWithNothingKnownFail() {
        assertNull(runBlocking { DeviceLocation.find(context) { null } })
    }

    @Test(timeout = 5_000)
    fun locationTurnedOffFailsAtOnce() {
        manager.setLocationEnabled(false)
        assertNull(runBlocking { DeviceLocation.find(context) { null } })
    }
}
