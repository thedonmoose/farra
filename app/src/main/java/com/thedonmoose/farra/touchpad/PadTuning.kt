package com.thedonmoose.farra.touchpad

data class PadTuning(
    val horizontalMultiplier: Float = 1f,
    val typingCooldownMs: Long = 0L,
    val edgeTapInsetDp: Float = 0f,
) {
    companion object {
        const val CENTER_SPINE_HORIZONTAL_MULTIPLIER = 1.6f
        const val CENTER_SPINE_TYPING_COOLDOWN_MS = 150L
        const val CENTER_SPINE_EDGE_TAP_INSET_DP = 6f

        val DEFAULT = PadTuning()
        val CENTER_SPINE = PadTuning(
            horizontalMultiplier = CENTER_SPINE_HORIZONTAL_MULTIPLIER,
            typingCooldownMs = CENTER_SPINE_TYPING_COOLDOWN_MS,
            edgeTapInsetDp = CENTER_SPINE_EDGE_TAP_INSET_DP,
        )
    }
}
