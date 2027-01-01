package com.thedonmoose.farra.settings

import com.thedonmoose.farra.shizuku.BackendMode

data class AppSettings(
    val pointerSensitivity: Float = DEFAULT_POINTER_SENSITIVITY,
    val scrollSpeed: Float = DEFAULT_SCROLL_SPEED,
    val naturalScroll: Boolean = true,
    val padLayout: PadLayout = PadLayout.BOTTOM,
    val hapticsEnabled: Boolean = true,
    val keypressPreviewEnabled: Boolean = true,
    val keepScreenOn: Boolean = false,
    val backendMode: BackendMode = BackendMode.AUTO,
    val restoreTrigger: RestoreTrigger = RestoreTrigger.NONE,
    val keyboardLayout: KeyboardLayoutId = KeyboardLayoutId.THUMB_FIRST_HYBRID,
    val modifierBehavior: ModifierBehavior = ModifierBehavior.HOLD,
    val longPressDragEnabled: Boolean = true,
    val longPressDragTimeoutMs: Int = DEFAULT_LONG_PRESS_DRAG_TIMEOUT_MS,
    val onboardingCompleted: Boolean = false,
) {
    fun resetToDefaults(): AppSettings = AppSettings(onboardingCompleted = onboardingCompleted)

    fun sanitized(): AppSettings = copy(
        pointerSensitivity = sanitizeFloat(
            value = pointerSensitivity,
            default = DEFAULT_POINTER_SENSITIVITY,
            min = MIN_POINTER_SENSITIVITY,
            max = MAX_POINTER_SENSITIVITY,
        ),
        scrollSpeed = sanitizeFloat(
            value = scrollSpeed,
            default = DEFAULT_SCROLL_SPEED,
            min = MIN_SCROLL_SPEED,
            max = MAX_SCROLL_SPEED,
        ),
        longPressDragTimeoutMs = longPressDragTimeoutMs.coerceIn(
            MIN_LONG_PRESS_DRAG_TIMEOUT_MS,
            MAX_LONG_PRESS_DRAG_TIMEOUT_MS,
        ),
    )

    companion object {
        const val DEFAULT_POINTER_SENSITIVITY = 1.15f
        const val MIN_POINTER_SENSITIVITY = 0.4f
        const val MAX_POINTER_SENSITIVITY = 2.5f

        const val DEFAULT_SCROLL_SPEED = 1.0f
        const val MIN_SCROLL_SPEED = 0.4f
        const val MAX_SCROLL_SPEED = 2.5f

        const val DEFAULT_LONG_PRESS_DRAG_TIMEOUT_MS = 500
        const val MIN_LONG_PRESS_DRAG_TIMEOUT_MS = 250
        const val MAX_LONG_PRESS_DRAG_TIMEOUT_MS = 1000
        const val LONG_PRESS_DRAG_TIMEOUT_STEP_MS = 50

        private fun sanitizeFloat(value: Float, default: Float, min: Float, max: Float): Float =
            if (value.isFinite()) value.coerceIn(min, max) else default
    }
}
