package com.warpbender.attitudeindicator.sensors

import android.hardware.SensorManager
import kotlin.math.asin
import kotlin.math.atan2

/** Roll, pitch and heading (yaw) in degrees, using the same convention as [SensorManager.getOrientation]. */
data class Attitude(val roll: Float, val pitch: Float, val heading: Float)

/**
 * Combines the accelerometer + magnetometer (an absolute but noisy/jittery reference)
 * with the gyroscope (smooth and responsive, but drifts over time) into a single
 * stable attitude estimate using a quaternion complementary filter.
 *
 * The gyroscope is integrated every step to carry the orientation forward, and on
 * every accelerometer/magnetometer update the result is nudged a small amount
 * ([driftCorrection]) back towards the absolute accel/mag reading. This keeps the
 * output smooth like a pure gyro integration while still self-correcting for gyro
 * drift, and it stays well-behaved through banks and dives because it never
 * operates on raw Euler angles.
 */
class AttitudeFusion(private val driftCorrection: Float = 0.02f) {

    private val gravity = FloatArray(3)
    private val geomagnetic = FloatArray(3)
    private var haveGravity = false
    private var haveGeomagnetic = false

    private var fused: Quaternion = Quaternion.IDENTITY
    private var initialized = false
    private var lastGyroTimestampNs: Long = 0L

    // Rotates the fused orientation into whatever frame was current the last
    // time resetDatum() was called, so the displayed attitude reads level
    // (roll = pitch = heading = 0) right after a reset even if the phone is
    // mounted at an angle.
    private var referenceInverse: Quaternion = Quaternion.IDENTITY

    private val rotationMatrix = FloatArray(9)

    fun onAccelerometer(values: FloatArray) {
        System.arraycopy(values, 0, gravity, 0, 3)
        haveGravity = true
        applyAbsoluteReference()
    }

    fun onMagnetometer(values: FloatArray) {
        System.arraycopy(values, 0, geomagnetic, 0, 3)
        haveGeomagnetic = true
        applyAbsoluteReference()
    }

    fun onGyroscope(values: FloatArray, timestampNs: Long) {
        if (!initialized) {
            // Nothing to integrate from yet; wait for the first accel/mag fix.
            lastGyroTimestampNs = timestampNs
            return
        }
        if (lastGyroTimestampNs != 0L) {
            val dt = (timestampNs - lastGyroTimestampNs) * NS_TO_S
            if (dt in 0f..MAX_DT) {
                val delta = Quaternion.fromAngularVelocity(values[0], values[1], values[2], dt)
                // Gyro rates are expressed in the device's own (body) frame, so the
                // incremental rotation is applied on the right of the current orientation.
                fused = (fused * delta).normalized()
            }
        }
        lastGyroTimestampNs = timestampNs
    }

    private fun applyAbsoluteReference() {
        if (!haveGravity || !haveGeomagnetic) return
        val success = SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)
        if (!success) return

        val absoluteQuaternion = Quaternion.fromRotationMatrix(rotationMatrix)
        fused = if (!initialized) {
            initialized = true
            absoluteQuaternion
        } else {
            Quaternion.slerp(fused, absoluteQuaternion, driftCorrection)
        }
    }

    /**
     * Re-zeros the datum to the phone's current orientation, so the gauge reads
     * level from this point on regardless of how the phone is actually mounted.
     */
    fun resetDatum() {
        if (initialized) {
            referenceInverse = fused.conjugate()
        }
    }

    /** Current fused attitude, or null until enough sensor data has arrived to produce a first fix. */
    fun currentAttitude(): Attitude? {
        if (!initialized) return null
        val display = (referenceInverse * fused).normalized()
        val r = display.toRotationMatrix()
        // Same extraction Android's SensorManager.getOrientation uses, kept consistent
        // with the matrix layout produced by Quaternion.toRotationMatrix().
        val heading = Math.toDegrees(atan2(r[1], r[4]).toDouble()).toFloat()
        val pitch = Math.toDegrees(asin((-r[7]).coerceIn(-1f, 1f).toDouble())).toFloat()
        val roll = Math.toDegrees(atan2(-r[6], r[8]).toDouble()).toFloat()
        return Attitude(roll = roll, pitch = pitch, heading = (heading + 360f) % 360f)
    }

    companion object {
        private const val NS_TO_S = 1f / 1_000_000_000f

        // Guards against a huge dt after the app is backgrounded and sensors pause.
        private const val MAX_DT = 0.5f
    }
}
