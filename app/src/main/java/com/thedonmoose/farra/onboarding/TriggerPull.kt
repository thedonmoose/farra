package com.thedonmoose.farra.onboarding

private const val PRESS_THRESHOLD = 0.5f
private const val RELEASE_THRESHOLD = 0.25f

internal class TriggerPull {
    private var keyHeld = false
    private var axisHeld = false
    private var keyReleasedAt = Long.MIN_VALUE
    private var axisReleasedAt = Long.MIN_VALUE

    fun keyDown(at: Long): Boolean {
        val startsPull = !keyHeld && !axisHeld && at > axisReleasedAt
        keyHeld = true
        return startsPull
    }

    fun keyUp(at: Long) {
        keyHeld = false
        keyReleasedAt = at
    }

    fun axis(value: Float, at: Long): Boolean {
        if (value >= PRESS_THRESHOLD) {
            val startsPull = !axisHeld && !keyHeld && at > keyReleasedAt
            axisHeld = true
            return startsPull
        }
        if (value <= RELEASE_THRESHOLD && axisHeld) {
            axisHeld = false
            axisReleasedAt = at
        }
        return false
    }
}
