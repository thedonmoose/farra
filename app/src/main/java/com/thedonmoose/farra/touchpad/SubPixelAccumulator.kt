package com.thedonmoose.farra.touchpad

data class IntDelta(val dx: Int, val dy: Int)

class SubPixelAccumulator {
    private var remainderX: Float = 0f
    private var remainderY: Float = 0f

    fun accumulate(dx: Float, dy: Float): IntDelta {
        val safeDx = if (dx.isFinite()) dx else 0f
        val safeDy = if (dy.isFinite()) dy else 0f

        val totalX = remainderX + safeDx
        val totalY = remainderY + safeDy

        val intX = if (totalX.isFinite()) totalX.toInt() else 0
        val intY = if (totalY.isFinite()) totalY.toInt() else 0

        remainderX = if (totalX.isFinite()) totalX - intX else 0f
        remainderY = if (totalY.isFinite()) totalY - intY else 0f

        return IntDelta(dx = intX, dy = intY)
    }

    fun reset() {
        remainderX = 0f
        remainderY = 0f
    }
}
