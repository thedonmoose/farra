package com.thedonmoose.farra.touchpad

fun interface PointerFrameSink {
    fun onFrame(action: FrameAction, pointers: List<PointerSample>, eventTimeMs: Long, actionPointerId: Int?)
}

class ScopedPointerTracker(private val sink: PointerFrameSink) {
    private val active = ArrayList<PointerSample>()

    val pointers: List<PointerSample>
        get() = active

    fun onDown(pointer: PointerSample, eventTimeMs: Long) {
        if (indexOf(pointer.id) >= 0) return
        active += pointer
        val action = if (active.size == 1) FrameAction.DOWN else FrameAction.POINTER_DOWN
        sink.onFrame(action, active, eventTimeMs, pointer.id)
    }

    fun onMove(moved: List<PointerSample>, eventTimeMs: Long) {
        var changed = false
        for (pointer in moved) {
            changed = replace(pointer) || changed
        }
        if (changed) sink.onFrame(FrameAction.MOVE, active, eventTimeMs, null)
    }

    fun onUp(pointer: PointerSample, eventTimeMs: Long) {
        val index = indexOf(pointer.id)
        if (index < 0) return
        active[index] = pointer
        val action = if (active.size == 1) FrameAction.UP else FrameAction.POINTER_UP
        sink.onFrame(action, active, eventTimeMs, pointer.id)
        active.removeAll { it.id == pointer.id }
    }

    fun clear() {
        active.clear()
    }

    private fun replace(pointer: PointerSample): Boolean {
        val index = indexOf(pointer.id)
        if (index < 0 || active[index] == pointer) return false
        active[index] = pointer
        return true
    }

    private fun indexOf(pointerId: Int): Int = active.indexOfFirst { it.id == pointerId }
}
