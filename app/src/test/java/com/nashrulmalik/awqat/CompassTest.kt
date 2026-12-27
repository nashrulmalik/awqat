package com.nashrulmalik.awqat

import android.app.Application
import android.hardware.Sensor
import android.hardware.SensorManager
import android.view.Surface
import com.nashrulmalik.awqat.data.Compass
import com.nashrulmalik.awqat.data.CompassReading
import com.nashrulmalik.awqat.data.Places
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor
import kotlin.math.cos
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CompassTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val sensors = shadowOf(context.getSystemService(SensorManager::class.java))
    private var last: CompassReading? = null

    private fun compass(city: String, rotation: Int = Surface.ROTATION_0) =
        Compass(context, Places.all.first { it.name == city }, { rotation }) { last = it }

    private val vector = ShadowSensor.newInstance(Sensor.TYPE_ROTATION_VECTOR)
    private val magnet = ShadowSensor.newInstance(Sensor.TYPE_MAGNETIC_FIELD)

    private fun addSensors() {
        sensors.addSensor(vector)
        sensors.addSensor(magnet)
    }

    /** The phone lying flat with its top [degrees] clockwise from magnetic north. */
    private fun point(degrees: Double) {
        val half = Math.toRadians(-degrees) / 2
        send(floatArrayOf(0f, 0f, sin(half).toFloat(), cos(half).toFloat()))
    }

    private fun send(values: FloatArray) =
        sensors.sendSensorEventToListeners(SensorEventBuilder.newBuilder().setSensor(vector).setValues(values).build())

    @Test
    fun addsTheDeclinationOfThePlace() {
        addSensors()
        // Declination is about 12 degrees west in New York and under 1 degree in Yogyakarta.
        for ((city, declination) in listOf("Yogyakarta" to 0.6, "New York" to -12.5)) {
            compass(city).run { start(); point(90.0); stop() }
            assertEquals(city, 90 + declination, last!!.heading.toDouble(), 1.0)
            assertTrue(last!!.flat)
        }
    }

    @Test
    fun followsTheScreenWhenItIsRotated() {
        addSensors()
        compass("Yogyakarta", Surface.ROTATION_90).run { start(); point(0.0); stop() }
        assertEquals(90.0, last!!.heading.toDouble(), 2.0)
    }

    @Test
    fun smoothsAcrossNorthWithoutSpinningRound() {
        addSensors()
        val c = compass("Yogyakarta")
        c.start()
        point(350.0)
        repeat(5) {
            point(10.0)
            val h = last!!.heading
            assertTrue("$h", h > 345 || h < 15)
        }
    }

    @Test
    fun noticesAnUprightPhoneAndPoorAccuracy() {
        addSensors()
        val c = compass("Yogyakarta")
        c.start()
        val half = Math.toRadians(80.0) / 2
        send(floatArrayOf(sin(half).toFloat(), 0f, 0f, cos(half).toFloat()))
        assertFalse(last!!.flat)
        assertTrue(last!!.accurate)
        c.onAccuracyChanged(magnet, SensorManager.SENSOR_STATUS_UNRELIABLE)
        point(0.0)
        assertFalse(last!!.accurate)
    }

    @Test
    fun needsAMagnetometer() {
        assertFalse(compass("Yogyakarta").available)
        sensors.addSensor(vector)
        assertFalse(compass("Yogyakarta").available)
        sensors.addSensor(magnet)
        assertTrue(compass("Yogyakarta").available)
    }
}
