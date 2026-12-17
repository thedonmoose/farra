package com.thedonmoose.farra.keyboard

data class ResolvedKeyLabel(
    val label: String,
    val hint: String?,
)

fun resolveKeyLabel(
    key: KeySpec,
    shiftActive: Boolean,
    capsLockOn: Boolean = false,
): ResolvedKeyLabel {
    val shifted = key.shiftedLabel ?: return ResolvedKeyLabel(key.label, null)
    if (key.isLetter) {
        return ResolvedKeyLabel(if (shiftActive != capsLockOn) shifted else key.label, null)
    }
    return if (shiftActive) {
        ResolvedKeyLabel(shifted, key.label)
    } else {
        ResolvedKeyLabel(key.label, shifted)
    }
}
