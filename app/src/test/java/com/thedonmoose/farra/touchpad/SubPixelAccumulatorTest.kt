package com.thedonmoose.farra.touchpad

import org.junit.Assert.assertEquals
import org.junit.Test

class SubPixelAccumulatorTest {

    @Test
    fun carriesFractionalRemaindersAcrossCalls() {
        val accumulator = SubPixelAccumulator()

        assertEquals(IntDelta(0, 0), accumulator.accumulate(0.4f, 0.3f))
        assertEquals(IntDelta(0, 0), accumulator.accumulate(0.4f, 0.3f))
        assertEquals(IntDelta(1, 0), accumulator.accumulate(0.4f, 0.3f))
        assertEquals(IntDelta(0, 1), accumulator.accumulate(0.1f, 0.2f))
    }

    @Test
    fun truncatesNegativeDeltasTowardZeroAndCarriesRemainder() {
        val accumulator = SubPixelAccumulator()

        assertEquals(IntDelta(0, 0), accumulator.accumulate(-0.6f, -0.4f))
        assertEquals(IntDelta(-1, -1), accumulator.accumulate(-0.6f, -0.7f))
        assertEquals(IntDelta(0, 0), accumulator.accumulate(0.1f, 0.05f))
        assertEquals(IntDelta(0, 0), accumulator.accumulate(0.5f, 0.5f))
        assertEquals(IntDelta(1, 1), accumulator.accumulate(0.7f, 0.6f))
    }

    @Test
    fun resetClearsAccumulatedRemainders() {
        val accumulator = SubPixelAccumulator()

        assertEquals(IntDelta(0, 0), accumulator.accumulate(0.8f, -0.8f))
        accumulator.reset()
        assertEquals(IntDelta(0, 0), accumulator.accumulate(0.4f, -0.4f))
        assertEquals(IntDelta(0, 0), accumulator.accumulate(0.4f, -0.4f))
        assertEquals(IntDelta(1, -1), accumulator.accumulate(0.4f, -0.4f))
    }

    @Test
    fun ignoresNonFiniteInputsWithoutCorruptingRemainder() {
        val accumulator = SubPixelAccumulator()

        assertEquals(IntDelta(0, 0), accumulator.accumulate(0.6f, 0.6f))
        assertEquals(IntDelta(0, 0), accumulator.accumulate(Float.NaN, Float.POSITIVE_INFINITY))
        assertEquals(IntDelta(0, 0), accumulator.accumulate(Float.NEGATIVE_INFINITY, Float.NaN))
        assertEquals(IntDelta(1, 1), accumulator.accumulate(0.5f, 0.5f))
    }
}
