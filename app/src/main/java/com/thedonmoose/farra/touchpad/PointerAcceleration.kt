package com.thedonmoose.farra.touchpad

import kotlin.math.hypot

data class FloatDelta(val dx: Float, val dy: Float)

object PointerAcceleration {
    fun scale(dx: Float, dy: Float, dtMs: Long, config: TouchpadConfig): FloatDelta {
        val safeDx = if (dx.isFinite()) dx else 0f
        val safeDy = if (dy.isFinite()) dy else 0f
        if (safeDx == 0f && safeDy == 0f) {
            return FloatDelta(0f, 0f)
        }

        val minDt = config.minVelocityDtMs.coerceAtLeast(1L)
        val maxDt = config.maxVelocityDtMs.coerceAtLeast(minDt)
        val clampedDtMs = dtMs.coerceIn(minDt, maxDt)

        val distance = hypot(safeDx, safeDy)
        val speedPxPerSec = distance / (clampedDtMs / 1000f)

        val low = config.accelLowVelocityPxPerSec
        val high = config.accelHighVelocityPxPerSec
        val t = if (high <= low) {
            if (speedPxPerSec >= high) 1f else 0f
        } else {
            ((speedPxPerSec - low) / (high - low)).coerceIn(0f, 1f)
        }

        val smooth = t * t * (3f - 2f * t)
        val accel = config.accelMinMultiplier +
            (config.accelMaxMultiplier - config.accelMinMultiplier) * smooth
        val multiplier = config.pointerBaseSensitivity * accel

        return FloatDelta(
            dx = safeDx * multiplier * config.horizontalMultiplier,
            dy = safeDy * multiplier,
        )
    }
}
