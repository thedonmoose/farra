package com.thedonmoose.farra.touchpad

class ScrollStripEngine(
    private val config: TouchpadConfig,
    private val listener: TouchpadActionListener,
) {
    private val accumulator = SubPixelAccumulator()
    private var activePointerId: Long? = null
    private var lastY = 0f

    fun onDown(pointerId: Long, y: Float): Boolean {
        if (activePointerId != null) return false
        activePointerId = pointerId
        lastY = y
        accumulator.reset()
        return true
    }

    fun onMove(pointerId: Long, y: Float): Float {
        if (pointerId != activePointerId || !y.isFinite()) return 0f
        val dy = y - lastY
        lastY = y
        val step = config.scrollStepPx
        if (step.isFinite() && step > 0f) {
            val direction = if (config.naturalScroll) 1f else -1f
            val notches = accumulator.accumulate(dx = 0f, dy = dy / step * direction).dy
            if (notches != 0) {
                listener.onAction(TouchpadAction.Scroll(vertical = notches, horizontal = 0))
            }
        }
        return dy
    }

    fun onUp(pointerId: Long): Boolean {
        if (pointerId != activePointerId) return false
        reset()
        return true
    }

    fun reset() {
        activePointerId = null
        accumulator.reset()
    }
}
