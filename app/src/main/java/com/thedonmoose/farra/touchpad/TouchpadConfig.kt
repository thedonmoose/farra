package com.thedonmoose.farra.touchpad

import com.thedonmoose.farra.settings.AppSettings

data class TouchpadConfig(
    val pointerBaseSensitivity: Float = AppSettings.DEFAULT_POINTER_SENSITIVITY,
    val accelMinMultiplier: Float = 0.75f,
    val accelMaxMultiplier: Float = 2.4f,
    val accelLowVelocityPxPerSec: Float = 200f,
    val accelHighVelocityPxPerSec: Float = 2800f,
    val scrollStepPx: Float = 48f,
    val naturalScroll: Boolean = true,
    val tapSlopPx: Float = 24f,
    val longPressSlopPx: Float = 8.4f,
    val twoFingerSlopPx: Float = 28f,
    val tapTimeoutMs: Long = 220L,
    val twoFingerTapTimeoutMs: Long = 260L,
    val longPressTimeoutMs: Long = AppSettings.DEFAULT_LONG_PRESS_DRAG_TIMEOUT_MS.toLong(),
    val longPressDragEnabled: Boolean = true,
    val minVelocityDtMs: Long = 4L,
    val maxVelocityDtMs: Long = 100L,
    val horizontalMultiplier: Float = 1f,
    val typingCooldownMs: Long = 0L,
    val edgeTapInsetPx: Float = 0f,
) {
    companion object {
        private const val ACCEL_LOW_VELOCITY_DP_PER_SEC = 80f
        private const val ACCEL_HIGH_VELOCITY_DP_PER_SEC = 1100f
        private const val SCROLL_STEP_DP = 18f
        private const val TAP_SLOP_DP = 10f
        private const val LONG_PRESS_SLOP_DP = 3.5f
        private const val TWO_FINGER_SLOP_DP = 12f

        fun fromDensity(
            density: Float,
            naturalScroll: Boolean = true,
            pointerBaseSensitivity: Float = AppSettings.DEFAULT_POINTER_SENSITIVITY,
            scrollSpeed: Float = AppSettings.DEFAULT_SCROLL_SPEED,
            longPressDragEnabled: Boolean = true,
            longPressTimeoutMs: Long = AppSettings.DEFAULT_LONG_PRESS_DRAG_TIMEOUT_MS.toLong(),
            tuning: PadTuning = PadTuning.DEFAULT,
        ): TouchpadConfig {
            val safeDensity = if (density.isFinite() && density > 0f) density else 1f
            val safeScrollSpeed = if (scrollSpeed.isFinite() && scrollSpeed > 0f) scrollSpeed else 1f
            return TouchpadConfig(
                pointerBaseSensitivity = pointerBaseSensitivity,
                accelLowVelocityPxPerSec = ACCEL_LOW_VELOCITY_DP_PER_SEC * safeDensity,
                accelHighVelocityPxPerSec = ACCEL_HIGH_VELOCITY_DP_PER_SEC * safeDensity,
                scrollStepPx = (SCROLL_STEP_DP / safeScrollSpeed) * safeDensity,
                naturalScroll = naturalScroll,
                tapSlopPx = TAP_SLOP_DP * safeDensity,
                longPressSlopPx = LONG_PRESS_SLOP_DP * safeDensity,
                twoFingerSlopPx = TWO_FINGER_SLOP_DP * safeDensity,
                longPressDragEnabled = longPressDragEnabled,
                longPressTimeoutMs = longPressTimeoutMs,
                horizontalMultiplier = tuning.horizontalMultiplier,
                typingCooldownMs = tuning.typingCooldownMs,
                edgeTapInsetPx = tuning.edgeTapInsetDp * safeDensity,
            )
        }
    }
}
