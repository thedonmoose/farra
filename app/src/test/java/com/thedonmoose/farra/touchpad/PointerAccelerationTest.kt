package com.thedonmoose.farra.touchpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PointerAccelerationTest {

    private val config = TouchpadConfig(
        pointerBaseSensitivity = 1.0f,
        accelMinMultiplier = 0.75f,
        accelMaxMultiplier = 2.4f,
        accelLowVelocityPxPerSec = 200f,
        accelHighVelocityPxPerSec = 2800f,
        minVelocityDtMs = 4L,
        maxVelocityDtMs = 100L,
    )

    @Test
    fun zeroDeltaReturnsZero() {
        assertEquals(FloatDelta(0f, 0f), PointerAcceleration.scale(0f, 0f, 16L, config))
    }

    @Test
    fun slowMoveClampsToMinMultiplier() {
        val delta = PointerAcceleration.scale(1f, 0f, 100L, config)
        assertEquals(0.75f, delta.dx, 1e-5f)
        assertEquals(0f, delta.dy, 1e-5f)
    }

    @Test
    fun fastMoveClampsToMaxMultiplier() {
        val delta = PointerAcceleration.scale(100f, 0f, 10L, config)
        assertEquals(240f, delta.dx, 1e-3f)
        assertEquals(0f, delta.dy, 1e-5f)
    }

    @Test
    fun multiplierIncreasesMonotonicallyBetweenLowAndHighVelocity() {
        val dtMs = 10L
        val low = PointerAcceleration.scale(2f, 0f, dtMs, config).dx / 2f
        val midLow = PointerAcceleration.scale(8f, 0f, dtMs, config).dx / 8f
        val midHigh = PointerAcceleration.scale(18f, 0f, dtMs, config).dx / 18f
        val high = PointerAcceleration.scale(28f, 0f, dtMs, config).dx / 28f

        assertEquals(0.75f, low, 1e-4f)
        assertTrue(midLow > low)
        assertTrue(midHigh > midLow)
        assertTrue(high > midHigh)
        assertEquals(2.4f, high, 1e-4f)
    }

    @Test
    fun dtClampingPreventsDivideByZeroAndPauseSpikes() {
        val zeroDt = PointerAcceleration.scale(10f, 0f, 0L, config)
        val negativeDt = PointerAcceleration.scale(10f, 0f, -20L, config)
        val minDt = PointerAcceleration.scale(10f, 0f, config.minVelocityDtMs, config)
        assertEquals(minDt.dx, zeroDt.dx, 1e-5f)
        assertEquals(minDt.dx, negativeDt.dx, 1e-5f)

        val hugeDt = PointerAcceleration.scale(10f, 0f, 50_000L, config)
        val maxDt = PointerAcceleration.scale(10f, 0f, config.maxVelocityDtMs, config)
        assertEquals(maxDt.dx, hugeDt.dx, 1e-5f)
    }

    @Test
    fun handlesDegenerateThresholdsAndNonFiniteInputsSafely() {
        val degenerate = config.copy(
            accelLowVelocityPxPerSec = 500f,
            accelHighVelocityPxPerSec = 500f,
        )
        val slow = PointerAcceleration.scale(1f, 0f, 100L, degenerate)
        assertEquals(0.75f, slow.dx, 1e-5f)

        val fast = PointerAcceleration.scale(50f, 0f, 10L, degenerate)
        assertEquals(50f * 2.4f, fast.dx, 1e-3f)

        assertEquals(
            FloatDelta(0f, 0f),
            PointerAcceleration.scale(Float.NaN, Float.POSITIVE_INFINITY, 16L, config),
        )
    }

    @Test
    fun fromDensityScalesThresholdsAndGuardsInvalidDensity() {
        val scaled = TouchpadConfig.fromDensity(3f, naturalScroll = false, pointerBaseSensitivity = 1.5f)
        assertEquals(1.5f, scaled.pointerBaseSensitivity, 1e-5f)
        assertEquals(false, scaled.naturalScroll)
        assertEquals(240f, scaled.accelLowVelocityPxPerSec, 1e-5f)
        assertEquals(3300f, scaled.accelHighVelocityPxPerSec, 1e-5f)
        assertEquals(54f, scaled.scrollStepPx, 1e-5f)
        assertEquals(30f, scaled.tapSlopPx, 1e-5f)
        assertEquals(36f, scaled.twoFingerSlopPx, 1e-5f)

        val fallback = TouchpadConfig.fromDensity(0f)
        assertEquals(80f, fallback.accelLowVelocityPxPerSec, 1e-5f)
    }
}
