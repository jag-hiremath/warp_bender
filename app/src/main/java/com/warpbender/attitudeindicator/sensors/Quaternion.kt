package com.warpbender.attitudeindicator.sensors

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Minimal Hamilton quaternion (w, x, y, z) used to fuse sensor readings without
 * the gimbal-lock issues that plague direct Euler-angle averaging.
 */
data class Quaternion(val w: Float, val x: Float, val y: Float, val z: Float) {

    operator fun times(o: Quaternion): Quaternion = Quaternion(
        w = w * o.w - x * o.x - y * o.y - z * o.z,
        x = w * o.x + x * o.w + y * o.z - z * o.y,
        y = w * o.y - x * o.z + y * o.w + z * o.x,
        z = w * o.z + x * o.y - y * o.x + z * o.w
    )

    /** Inverse rotation; equivalent to the true inverse for a unit quaternion. */
    fun conjugate(): Quaternion = Quaternion(w, -x, -y, -z)

    fun normalized(): Quaternion {
        val n = sqrt(w * w + x * x + y * y + z * z)
        if (n < 1e-9f) return IDENTITY
        return Quaternion(w / n, x / n, y / n, z / n)
    }

    /** Row-major 3x3 rotation matrix, laid out to match [android.hardware.SensorManager.getRotationMatrix]. */
    fun toRotationMatrix(): FloatArray {
        val (w, x, y, z) = this
        return floatArrayOf(
            1 - 2 * (y * y + z * z), 2 * (x * y - w * z), 2 * (x * z + w * y),
            2 * (x * y + w * z), 1 - 2 * (x * x + z * z), 2 * (y * z - w * x),
            2 * (x * z - w * y), 2 * (y * z + w * x), 1 - 2 * (x * x + y * y)
        )
    }

    companion object {
        val IDENTITY = Quaternion(1f, 0f, 0f, 0f)

        /** Builds the rotation quaternion representing an angular-velocity vector integrated over [dtSeconds]. */
        fun fromAngularVelocity(wx: Float, wy: Float, wz: Float, dtSeconds: Float): Quaternion {
            val speed = sqrt(wx * wx + wy * wy + wz * wz)
            if (speed < 1e-8f) return IDENTITY
            val halfAngle = speed * dtSeconds / 2f
            val s = sin(halfAngle) / speed
            return Quaternion(cos(halfAngle), wx * s, wy * s, wz * s).normalized()
        }

        /** Shepperd's method: converts a row-major rotation matrix (as from [android.hardware.SensorManager]) to a quaternion. */
        fun fromRotationMatrix(r: FloatArray): Quaternion {
            val m00 = r[0]; val m01 = r[1]; val m02 = r[2]
            val m10 = r[3]; val m11 = r[4]; val m12 = r[5]
            val m20 = r[6]; val m21 = r[7]; val m22 = r[8]
            val trace = m00 + m11 + m22

            return if (trace > 0f) {
                val s = sqrt(trace + 1f) * 2f
                Quaternion(
                    w = 0.25f * s,
                    x = (m21 - m12) / s,
                    y = (m02 - m20) / s,
                    z = (m10 - m01) / s
                )
            } else if (m00 > m11 && m00 > m22) {
                val s = sqrt(1f + m00 - m11 - m22) * 2f
                Quaternion(
                    w = (m21 - m12) / s,
                    x = 0.25f * s,
                    y = (m01 + m10) / s,
                    z = (m02 + m20) / s
                )
            } else if (m11 > m22) {
                val s = sqrt(1f + m11 - m00 - m22) * 2f
                Quaternion(
                    w = (m02 - m20) / s,
                    x = (m01 + m10) / s,
                    y = 0.25f * s,
                    z = (m12 + m21) / s
                )
            } else {
                val s = sqrt(1f + m22 - m00 - m11) * 2f
                Quaternion(
                    w = (m10 - m01) / s,
                    x = (m02 + m20) / s,
                    y = (m12 + m21) / s,
                    z = 0.25f * s
                )
            }.normalized()
        }

        /** Spherical linear interpolation from [a] to [b]; [t]=0 returns [a], [t]=1 returns [b]. */
        fun slerp(a: Quaternion, b: Quaternion, t: Float): Quaternion {
            var bx = b.x; var by = b.y; var bz = b.z; var bw = b.w
            var dot = a.w * bw + a.x * bx + a.y * by + a.z * bz

            // Quaternions q and -q represent the same rotation; pick the shortest path.
            if (dot < 0f) {
                bw = -bw; bx = -bx; by = -by; bz = -bz
                dot = -dot
            }

            if (dot > 0.9995f) {
                // Nearly identical; linear interpolation avoids a division by ~0 in sin(theta).
                return Quaternion(
                    a.w + t * (bw - a.w),
                    a.x + t * (bx - a.x),
                    a.y + t * (by - a.y),
                    a.z + t * (bz - a.z)
                ).normalized()
            }

            val theta0 = kotlin.math.acos(dot.coerceIn(-1f, 1f))
            val theta = theta0 * t
            val sinTheta0 = sin(theta0)
            val s1 = sin(theta) / sinTheta0
            val s0 = sin(theta0 - theta) / sinTheta0

            return Quaternion(
                s0 * a.w + s1 * bw,
                s0 * a.x + s1 * bx,
                s0 * a.y + s1 * by,
                s0 * a.z + s1 * bz
            ).normalized()
        }
    }
}
