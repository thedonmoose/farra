package com.thedonmoose.farra.uhid

internal class MouseReportState {
    private var buttons: Int = 0

    fun move(dx: Int, dy: Int): ByteArray =
        buildReport(
            dx = dx.coerceIn(-MAX_AXIS_DELTA, MAX_AXIS_DELTA),
            dy = dy.coerceIn(-MAX_AXIS_DELTA, MAX_AXIS_DELTA),
            vertical = 0,
            horizontal = 0,
        )

    fun button(buttonMask: Int, down: Boolean): ByteArray {
        val masked = buttonMask and HidDescriptors.BUTTON_MASK_ALL
        buttons = if (down) {
            buttons or masked
        } else {
            buttons and masked.inv()
        }
        return buildReport(dx = 0, dy = 0, vertical = 0, horizontal = 0)
    }

    fun scroll(vertical: Int, horizontal: Int): ByteArray =
        buildReport(
            dx = 0,
            dy = 0,
            vertical = vertical.coerceIn(-MAX_SCROLL_DELTA, MAX_SCROLL_DELTA),
            horizontal = horizontal.coerceIn(-MAX_SCROLL_DELTA, MAX_SCROLL_DELTA),
        )

    fun releaseAll(): ByteArray {
        buttons = 0
        return ByteArray(HidDescriptors.MOUSE_REPORT_SIZE)
    }

    fun hasActiveInput(): Boolean = buttons != 0

    fun currentReport(): ByteArray = buildReport(dx = 0, dy = 0, vertical = 0, horizontal = 0)

    private fun buildReport(dx: Int, dy: Int, vertical: Int, horizontal: Int): ByteArray =
        byteArrayOf(
            buttons.toByte(),
            (dx and 0xFF).toByte(),
            ((dx shr 8) and 0xFF).toByte(),
            (dy and 0xFF).toByte(),
            ((dy shr 8) and 0xFF).toByte(),
            vertical.toByte(),
            horizontal.toByte(),
        )

    private companion object {
        const val MAX_AXIS_DELTA = 32767
        const val MAX_SCROLL_DELTA = 127
    }
}

internal class KeyboardReportState {
    private var modifiers: Int = 0
    private val keys = IntArray(ROLLOVER_SLOTS)

    fun key(usageCode: Int, down: Boolean): ByteArray? {
        when (usageCode) {
            in HidDescriptors.KEY_MODIFIER_MIN..HidDescriptors.KEY_MODIFIER_MAX -> {
                val bit = 1 shl (usageCode - HidDescriptors.KEY_MODIFIER_MIN)
                modifiers = if (down) {
                    modifiers or bit
                } else {
                    modifiers and bit.inv()
                }
                return currentReport()
            }

            in HidDescriptors.KEY_CODE_MIN..HidDescriptors.KEY_CODE_MAX -> {
                if (down) {
                    insertKey(usageCode)
                } else {
                    removeKey(usageCode)
                }
                return currentReport()
            }

            else -> return null
        }
    }

    fun releaseAll(): ByteArray {
        modifiers = 0
        keys.fill(0)
        return ByteArray(HidDescriptors.KEYBOARD_REPORT_SIZE)
    }

    fun hasActiveInput(): Boolean = modifiers != 0 || keys.any { it != 0 }

    fun currentReport(): ByteArray {
        val report = ByteArray(HidDescriptors.KEYBOARD_REPORT_SIZE)
        report[0] = modifiers.toByte()
        for (i in keys.indices) {
            report[2 + i] = keys[i].toByte()
        }
        return report
    }

    private fun insertKey(usageCode: Int) {
        var emptyIndex = -1
        for (i in keys.indices) {
            val current = keys[i]
            if (current == usageCode) return
            if (current == 0 && emptyIndex == -1) {
                emptyIndex = i
            }
        }
        if (emptyIndex != -1) {
            keys[emptyIndex] = usageCode
        }
    }

    private fun removeKey(usageCode: Int) {
        var writeIdx = 0
        for (readIdx in keys.indices) {
            val current = keys[readIdx]
            if (current != 0 && current != usageCode) {
                keys[writeIdx++] = current
            }
        }
        while (writeIdx < keys.size) {
            keys[writeIdx++] = 0
        }
    }

    private companion object {
        const val ROLLOVER_SLOTS = 6
    }
}
