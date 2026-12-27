package com.nashrulmalik.awqat.data

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import java.time.Instant
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** @param heading where the top of the screen points, in degrees clockwise from true north. */
data class CompassReading(val heading: Float, val flat: Boolean, val accurate: Boolean)

/** Reads the phone's heading. A compass points to magnetic north, so the declination of [place] is added. */
class Compass(
    context: Context,
    place: Place,
    private val displayRotation: () -> Int,
    private val onReading: (CompassReading) -> Unit,
) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val rotation = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        ?: sensors.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
    private val magnet = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val declination = GeomagneticField(
        place.latitude.toFloat(), place.longitude.toFloat(), 0f, Instant.now().toEpochMilli(),
    ).declination

    // Some phones report poor accuracy only on the magnetometer, others only on the combined sensor.
    private val accuracy = mutableMapOf<Int, Int>()
    private var x = 0.0
    private var y = 0.0
    private var started = false

    // A rotation vector made without a magnetometer has no fixed north.
    val available get() = rotation != null && magnet != null

    fun start() {
        started = false
        if (!available) return
        sensors.registerListener(this, rotation, SensorManager.SENSOR_DELAY_GAME)
        sensors.registerListener(this, magnet, SensorManager.SENSOR_DELAY_NORMAL)
    }

    fun stop() = sensors.unregisterListener(this)

    override fun onAccuracyChanged(sensor: Sensor, value: Int) {
        accuracy[sensor.type] = value
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) return
        val device = FloatArray(9)
        // Some phones send more values than the call accepts.
        SensorManager.getRotationMatrixFromVector(device, event.values.copyOf(minOf(event.values.size, 4)))
        val (axisX, axisY) = when (displayRotation()) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        val screen = FloatArray(9)
        SensorManager.remapCoordinateSystem(device, axisX, axisY, screen)
        val angles = SensorManager.getOrientation(screen, FloatArray(3))

        // Averaging the direction as a vector avoids a jump between 359 and 0 degrees.
        val azimuth = angles[0].toDouble()
        val weight = if (started) 0.15 else 1.0
        started = true
        x += weight * (cos(azimuth) - x)
        y += weight * (sin(azimuth) - y)
        val heading = (Math.toDegrees(atan2(y, x)) + declination).mod(360.0).toFloat()

        // screen[8] is the cosine of the tilt away from lying face up.
        val poor = accuracy.values.any { it <= SensorManager.SENSOR_STATUS_ACCURACY_LOW }
        onReading(CompassReading(heading, flat = screen[8] > FLAT, accurate = !poor))
    }

    private companion object {
        const val FLAT = 0.7f // about 45 degrees
    }
}
