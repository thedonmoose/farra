package com.thedonmoose.farra.keyboard

const val SHIFT_DOUBLE_TAP_WINDOW_MS = 300L

class ShiftDoubleTapDetector(
    private val windowMs: Long = SHIFT_DOUBLE_TAP_WINDOW_MS,
) {
    private var lastTapKeyId: String? = null
    private var lastTapReleaseMs = 0L

    fun isDoubleTap(keyId: String, nowMs: Long): Boolean =
        lastTapKeyId == keyId && nowMs - lastTapReleaseMs in 0..windowMs

    fun onTapReleased(keyId: String, nowMs: Long) {
        lastTapKeyId = keyId
        lastTapReleaseMs = nowMs
    }

    fun clear() {
        lastTapKeyId = null
    }
}
