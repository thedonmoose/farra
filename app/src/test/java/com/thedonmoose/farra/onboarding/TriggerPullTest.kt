package com.thedonmoose.farra.onboarding

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TriggerPullTest {

    private val trigger = TriggerPull()

    @Test
    fun theAxisPressesAtHalfAndRearmsAtAQuarter() {
        assertFalse(trigger.axis(0.49f, 1))
        assertTrue(trigger.axis(0.5f, 2))
        assertFalse(trigger.axis(0.26f, 3))
        assertFalse(trigger.axis(1f, 4))
        assertFalse(trigger.axis(0.25f, 5))
        assertTrue(trigger.axis(0.5f, 6))
    }

    @Test
    fun aKeyAlonePressesOncePerHold() {
        assertTrue(trigger.keyDown(1))
        assertFalse(trigger.keyDown(2))
        trigger.keyUp(3)
        assertTrue(trigger.keyDown(4))
    }

    @Test
    fun keyThenAxisIsOnePull() {
        assertTrue(trigger.keyDown(1))
        assertFalse(trigger.axis(1f, 2))
        trigger.keyUp(3)
        assertFalse(trigger.axis(0.9f, 4))
    }

    @Test
    fun axisThenKeyIsOnePull() {
        assertTrue(trigger.axis(1f, 1))
        assertFalse(trigger.keyDown(2))
    }

    @Test
    fun samplesTakenWhileTheKeyWasHeldDoNotStartAnotherPull() {
        trigger.keyDown(10)
        trigger.keyUp(50)

        assertFalse(trigger.axis(1f, 20))
        trigger.axis(0f, 60)
        assertTrue(trigger.axis(1f, 70))
    }

    @Test
    fun aKeyFromAnAlreadyReleasedAxisPullDoesNotStartAnotherPull() {
        trigger.axis(1f, 10)
        trigger.axis(0f, 50)

        assertFalse(trigger.keyDown(20))
        trigger.keyUp(30)
        assertTrue(trigger.keyDown(60))
    }
}
