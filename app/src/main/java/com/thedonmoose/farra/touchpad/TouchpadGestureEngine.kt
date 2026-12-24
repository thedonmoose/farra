package com.thedonmoose.farra.touchpad

import com.thedonmoose.farra.uhid.HidDescriptors
import kotlin.math.hypot

interface LongPressScheduler {
    fun schedule(delayMs: Long, action: () -> Unit)

    fun cancel()
}

data class PointerSample(val id: Int, val x: Float, val y: Float)

enum class FrameAction {
    DOWN,
    POINTER_DOWN,
    MOVE,
    POINTER_UP,
    UP,
    CANCEL,
}

class TouchpadGestureEngine(
    private var config: TouchpadConfig = TouchpadConfig(),
    private val scheduler: LongPressScheduler,
    private val listener: TouchpadActionListener,
) {
    private sealed interface State {
        data object Idle : State

        data class SinglePending(
            val pointerId: Int,
            val downX: Float,
            val downY: Float,
            var lastX: Float,
            var lastY: Float,
            val downTimeMs: Long,
            var lastTimeMs: Long,
            var longPressPending: Boolean = true,
            var typingGuarded: Boolean = false,
            val nearEdge: Boolean = false,
        ) : State

        data class SingleMove(
            val pointerId: Int,
            var lastX: Float,
            var lastY: Float,
            var lastTimeMs: Long,
        ) : State

        data class LongPressDragging(
            val dragPointerId: Int,
            var lastX: Float,
            var lastY: Float,
            var lastTimeMs: Long,
        ) : State

        data class TwoFingerPending(
            val pointer1Id: Int,
            val down1X: Float,
            val down1Y: Float,
            var last1X: Float,
            var last1Y: Float,
            val pointer2Id: Int,
            val down2X: Float,
            val down2Y: Float,
            var last2X: Float,
            var last2Y: Float,
            val downTimeMs: Long,
            var lastTimeMs: Long,
            var typingGuarded: Boolean,
        ) : State

        data class TwoFingerTapCompleting(
            val remainingPointerId: Int,
            val downX: Float,
            val downY: Float,
            var lastX: Float,
            var lastY: Float,
            val startTimeMs: Long,
            var lastTimeMs: Long,
            var typingGuarded: Boolean,
        ) : State

        data class TwoFingerScroll(
            val pointer1Id: Int,
            var last1X: Float,
            var last1Y: Float,
            val pointer2Id: Int,
            var last2X: Float,
            var last2Y: Float,
            var lastTimeMs: Long,
        ) : State

        data object IgnoredMultiTouch : State
    }

    private val moveAccumulator = SubPixelAccumulator()
    private val scrollAccumulator = SubPixelAccumulator()
    private var state: State = State.Idle
    private var longPressGeneration: Long = 0L
    private var lastTypingMs: Long? = null

    var surfaceWidthPx: Float = 0f

    val isDragging: Boolean
        get() = state is State.LongPressDragging

    fun updateConfig(config: TouchpadConfig) {
        this.config = config
    }

    fun onTyping(eventTimeMs: Long) {
        if (config.typingCooldownMs <= 0L) return
        lastTypingMs = eventTimeMs
        when (val current = state) {
            is State.SinglePending -> {
                current.typingGuarded = true
                cancelPendingLongPress(current)
            }
            is State.TwoFingerPending -> current.typingGuarded = true
            is State.TwoFingerTapCompleting -> current.typingGuarded = true
            else -> Unit
        }
    }

    fun onFrame(
        action: FrameAction,
        pointers: List<PointerSample>,
        eventTimeMs: Long,
        actionPointerId: Int? = null,
    ) {
        if (action == FrameAction.CANCEL) {
            cancel()
            return
        }

        if (action == FrameAction.DOWN) {
            if (state !is State.Idle) {
                cancel()
            }
            handleDown(pointers, eventTimeMs, actionPointerId)
            return
        }

        when (val current = state) {
            State.Idle -> handleIdle(action, pointers, eventTimeMs)
            is State.SinglePending -> handleSinglePending(current, action, pointers, eventTimeMs, actionPointerId)
            is State.SingleMove -> handleSingleMove(current, action, pointers, eventTimeMs, actionPointerId)
            is State.LongPressDragging -> handleLongPressDragging(current, action, pointers, eventTimeMs, actionPointerId)
            is State.TwoFingerPending -> handleTwoFingerPending(current, action, pointers, eventTimeMs, actionPointerId)
            is State.TwoFingerTapCompleting -> handleTwoFingerTapCompleting(current, action, pointers, eventTimeMs)
            is State.TwoFingerScroll -> handleTwoFingerScroll(current, action, pointers, eventTimeMs, actionPointerId)
            State.IgnoredMultiTouch -> handleIgnoredMultiTouch(action)
        }
    }

    fun cancel() {
        cancelLongPress()
        val wasDragging = state is State.LongPressDragging
        state = State.Idle
        moveAccumulator.reset()
        scrollAccumulator.reset()
        if (wasDragging) {
            listener.onAction(TouchpadAction.DragEnd)
        }
    }

    private fun handleDown(
        pointers: List<PointerSample>,
        eventTimeMs: Long,
        actionPointerId: Int?,
    ) {
        val primary = findPointer(pointers, actionPointerId) ?: pointers.firstOrNull() ?: return
        moveAccumulator.reset()
        scrollAccumulator.reset()
        val typingGuarded = isTypingCooldown(eventTimeMs)
        val nearEdge = isNearEdge(primary.x)
        val clickAllowed = !typingGuarded && !nearEdge
        state = State.SinglePending(
            pointerId = primary.id,
            downX = primary.x,
            downY = primary.y,
            lastX = primary.x,
            lastY = primary.y,
            downTimeMs = eventTimeMs,
            lastTimeMs = eventTimeMs,
            longPressPending = clickAllowed,
            typingGuarded = typingGuarded,
            nearEdge = nearEdge,
        )
        if (clickAllowed) scheduleLongPress()
    }

    private fun handleIdle(
        action: FrameAction,
        pointers: List<PointerSample>,
        eventTimeMs: Long,
    ) {
        if (action == FrameAction.POINTER_DOWN && pointers.size >= 2) {
            moveAccumulator.reset()
            scrollAccumulator.reset()
            if (pointers.size == 2) {
                enterTwoFingerPending(pointers[0], pointers[1], eventTimeMs)
            } else {
                state = State.IgnoredMultiTouch
            }
        }
    }

    private fun handleSinglePending(
        current: State.SinglePending,
        action: FrameAction,
        pointers: List<PointerSample>,
        eventTimeMs: Long,
        actionPointerId: Int?,
    ) {
        when (action) {
            FrameAction.MOVE -> {
                val p = findPointer(pointers, current.pointerId) ?: return
                if (isTypingCooldown(eventTimeMs)) {
                    state = current.copy(
                        downX = p.x,
                        downY = p.y,
                        lastX = p.x,
                        lastY = p.y,
                        downTimeMs = eventTimeMs,
                        lastTimeMs = eventTimeMs,
                    )
                    return
                }
                val dist = hypot(p.x - current.downX, p.y - current.downY)
                if (dist > config.tapSlopPx) {
                    cancelPendingLongPress(current)
                    emitAcceleratedMove(
                        dx = p.x - current.downX,
                        dy = p.y - current.downY,
                        dtMs = eventTimeMs - current.downTimeMs,
                    )
                    state = State.SingleMove(
                        pointerId = p.id,
                        lastX = p.x,
                        lastY = p.y,
                        lastTimeMs = eventTimeMs,
                    )
                } else {
                    if (dist > config.longPressSlopPx) {
                        cancelPendingLongPress(current)
                    }
                    current.lastX = p.x
                    current.lastY = p.y
                    current.lastTimeMs = eventTimeMs
                }
            }

            FrameAction.POINTER_DOWN -> {
                cancelPendingLongPress(current)
                if (pointers.size == 2) {
                    val p1 = findPointer(pointers, current.pointerId) ?: pointers[0]
                    val p2 = pointers.firstOrNull { it.id != p1.id } ?: pointers[1]
                    scrollAccumulator.reset()
                    enterTwoFingerPending(p1, p2, eventTimeMs, typingGuarded = current.typingGuarded)
                } else if (pointers.size >= 3) {
                    state = State.IgnoredMultiTouch
                }
            }

            FrameAction.POINTER_UP -> {
                cancelPendingLongPress(current)
                val liftedId = resolveLiftedPointerId(pointers, actionPointerId, setOf(current.pointerId))
                val remaining = pointers.firstOrNull { it.id != liftedId }
                if (remaining != null) {
                    moveAccumulator.reset()
                    state = State.SingleMove(
                        pointerId = remaining.id,
                        lastX = remaining.x,
                        lastY = remaining.y,
                        lastTimeMs = eventTimeMs,
                    )
                } else {
                    resetToIdle()
                }
            }

            FrameAction.UP -> {
                cancelPendingLongPress(current)
                val p = findPointer(pointers, current.pointerId)
                val upX = p?.x ?: current.lastX
                val upY = p?.y ?: current.lastY
                val dist = hypot(upX - current.downX, upY - current.downY)
                val elapsed = eventTimeMs - current.downTimeMs
                val clickAllowed = !current.typingGuarded && !current.nearEdge
                resetToIdle()
                if (clickAllowed && dist <= config.tapSlopPx && elapsed <= config.tapTimeoutMs) {
                    listener.onAction(TouchpadAction.TapClick(HidDescriptors.BUTTON_LEFT))
                }
            }

            FrameAction.DOWN, FrameAction.CANCEL -> Unit
        }
    }

    private fun handleSingleMove(
        current: State.SingleMove,
        action: FrameAction,
        pointers: List<PointerSample>,
        eventTimeMs: Long,
        actionPointerId: Int?,
    ) {
        when (action) {
            FrameAction.MOVE -> {
                val p = findPointer(pointers, current.pointerId) ?: return
                emitAcceleratedMove(
                    dx = p.x - current.lastX,
                    dy = p.y - current.lastY,
                    dtMs = eventTimeMs - current.lastTimeMs,
                )
                current.lastX = p.x
                current.lastY = p.y
                current.lastTimeMs = eventTimeMs
            }

            FrameAction.POINTER_DOWN -> {
                if (pointers.size == 2) {
                    val p1 = findPointer(pointers, current.pointerId) ?: pointers[0]
                    val p2 = pointers.firstOrNull { it.id != p1.id } ?: pointers[1]
                    scrollAccumulator.reset()
                    enterTwoFingerPending(p1, p2, eventTimeMs)
                } else if (pointers.size >= 3) {
                    state = State.IgnoredMultiTouch
                }
            }

            FrameAction.POINTER_UP -> {
                val liftedId = resolveLiftedPointerId(pointers, actionPointerId, setOf(current.pointerId))
                if (liftedId == current.pointerId) {
                    val remaining = pointers.firstOrNull { it.id != liftedId }
                    if (remaining != null) {
                        moveAccumulator.reset()
                        state = State.SingleMove(
                            pointerId = remaining.id,
                            lastX = remaining.x,
                            lastY = remaining.y,
                            lastTimeMs = eventTimeMs,
                        )
                    } else {
                        resetToIdle()
                    }
                }
            }

            FrameAction.UP -> resetToIdle()

            FrameAction.DOWN, FrameAction.CANCEL -> Unit
        }
    }

    private fun handleLongPressDragging(
        current: State.LongPressDragging,
        action: FrameAction,
        pointers: List<PointerSample>,
        eventTimeMs: Long,
        actionPointerId: Int?,
    ) {
        when (action) {
            FrameAction.MOVE -> {
                val p = findPointer(pointers, current.dragPointerId) ?: return
                emitAcceleratedMove(
                    dx = p.x - current.lastX,
                    dy = p.y - current.lastY,
                    dtMs = eventTimeMs - current.lastTimeMs,
                )
                current.lastX = p.x
                current.lastY = p.y
                current.lastTimeMs = eventTimeMs
            }

            FrameAction.POINTER_DOWN -> Unit

            FrameAction.POINTER_UP -> {
                val liftedId = resolveLiftedPointerId(pointers, actionPointerId, setOf(current.dragPointerId))
                if (liftedId == current.dragPointerId) {
                    val remaining = pointers.firstOrNull { it.id != liftedId }
                    moveAccumulator.reset()
                    scrollAccumulator.reset()
                    state = if (remaining != null) {
                        State.SingleMove(
                            pointerId = remaining.id,
                            lastX = remaining.x,
                            lastY = remaining.y,
                            lastTimeMs = eventTimeMs,
                        )
                    } else {
                        State.Idle
                    }
                    listener.onAction(TouchpadAction.DragEnd)
                }
            }

            FrameAction.UP -> cancel()

            FrameAction.DOWN, FrameAction.CANCEL -> Unit
        }
    }

    private fun handleTwoFingerPending(
        current: State.TwoFingerPending,
        action: FrameAction,
        pointers: List<PointerSample>,
        eventTimeMs: Long,
        actionPointerId: Int?,
    ) {
        when (action) {
            FrameAction.MOVE -> {
                val p1 = findPointer(pointers, current.pointer1Id) ?: return
                val p2 = findPointer(pointers, current.pointer2Id) ?: return
                if (isTypingCooldown(eventTimeMs)) {
                    state = current.copy(
                        down1X = p1.x,
                        down1Y = p1.y,
                        last1X = p1.x,
                        last1Y = p1.y,
                        down2X = p2.x,
                        down2Y = p2.y,
                        last2X = p2.x,
                        last2Y = p2.y,
                        lastTimeMs = eventTimeMs,
                    )
                    return
                }
                val dist1 = hypot(p1.x - current.down1X, p1.y - current.down1Y)
                val dist2 = hypot(p2.x - current.down2X, p2.y - current.down2Y)
                if (dist1 > config.twoFingerSlopPx || dist2 > config.twoFingerSlopPx) {
                    scrollAccumulator.reset()
                    val avgDx = ((p1.x - current.down1X) + (p2.x - current.down2X)) * 0.5f
                    val avgDy = ((p1.y - current.down1Y) + (p2.y - current.down2Y)) * 0.5f
                    emitScroll(avgDx, avgDy)
                    state = State.TwoFingerScroll(
                        pointer1Id = p1.id,
                        last1X = p1.x,
                        last1Y = p1.y,
                        pointer2Id = p2.id,
                        last2X = p2.x,
                        last2Y = p2.y,
                        lastTimeMs = eventTimeMs,
                    )
                } else {
                    current.last1X = p1.x
                    current.last1Y = p1.y
                    current.last2X = p2.x
                    current.last2Y = p2.y
                    current.lastTimeMs = eventTimeMs
                }
            }

            FrameAction.POINTER_DOWN -> {
                if (pointers.size >= 3) {
                    state = State.IgnoredMultiTouch
                }
            }

            FrameAction.POINTER_UP -> {
                val liftedId = resolveLiftedPointerId(
                    pointers = pointers,
                    actionPointerId = actionPointerId,
                    trackedIds = setOf(current.pointer1Id, current.pointer2Id),
                )
                val remaining = pointers.firstOrNull { it.id != liftedId }
                if (remaining != null) {
                    state = State.TwoFingerTapCompleting(
                        remainingPointerId = remaining.id,
                        downX = remaining.x,
                        downY = remaining.y,
                        lastX = remaining.x,
                        lastY = remaining.y,
                        startTimeMs = current.downTimeMs,
                        lastTimeMs = eventTimeMs,
                        typingGuarded = current.typingGuarded,
                    )
                } else {
                    resetToIdle()
                }
            }

            FrameAction.UP -> {
                val elapsed = eventTimeMs - current.downTimeMs
                resetToIdle()
                if (!current.typingGuarded && elapsed <= config.twoFingerTapTimeoutMs) {
                    listener.onAction(TouchpadAction.TapClick(HidDescriptors.BUTTON_RIGHT))
                }
            }

            FrameAction.DOWN, FrameAction.CANCEL -> Unit
        }
    }

    private fun handleTwoFingerTapCompleting(
        current: State.TwoFingerTapCompleting,
        action: FrameAction,
        pointers: List<PointerSample>,
        eventTimeMs: Long,
    ) {
        when (action) {
            FrameAction.MOVE -> {
                val p = findPointer(pointers, current.remainingPointerId) ?: return
                val dist = hypot(p.x - current.downX, p.y - current.downY)
                if (dist > config.tapSlopPx) {
                    moveAccumulator.reset()
                    state = State.SingleMove(
                        pointerId = p.id,
                        lastX = p.x,
                        lastY = p.y,
                        lastTimeMs = eventTimeMs,
                    )
                } else {
                    current.lastX = p.x
                    current.lastY = p.y
                    current.lastTimeMs = eventTimeMs
                }
            }

            FrameAction.POINTER_DOWN -> {
                state = State.IgnoredMultiTouch
            }

            FrameAction.POINTER_UP -> Unit

            FrameAction.UP -> {
                val p = findPointer(pointers, current.remainingPointerId)
                val upX = p?.x ?: current.lastX
                val upY = p?.y ?: current.lastY
                val dist = hypot(upX - current.downX, upY - current.downY)
                val elapsed = eventTimeMs - current.startTimeMs
                resetToIdle()
                if (!current.typingGuarded && dist <= config.tapSlopPx && elapsed <= config.twoFingerTapTimeoutMs) {
                    listener.onAction(TouchpadAction.TapClick(HidDescriptors.BUTTON_RIGHT))
                }
            }

            FrameAction.DOWN, FrameAction.CANCEL -> Unit
        }
    }

    private fun handleTwoFingerScroll(
        current: State.TwoFingerScroll,
        action: FrameAction,
        pointers: List<PointerSample>,
        eventTimeMs: Long,
        actionPointerId: Int?,
    ) {
        when (action) {
            FrameAction.MOVE -> {
                val p1 = findPointer(pointers, current.pointer1Id) ?: return
                val p2 = findPointer(pointers, current.pointer2Id) ?: return
                val avgDx = ((p1.x - current.last1X) + (p2.x - current.last2X)) * 0.5f
                val avgDy = ((p1.y - current.last1Y) + (p2.y - current.last2Y)) * 0.5f
                emitScroll(avgDx, avgDy)
                current.last1X = p1.x
                current.last1Y = p1.y
                current.last2X = p2.x
                current.last2Y = p2.y
                current.lastTimeMs = eventTimeMs
            }

            FrameAction.POINTER_DOWN -> {
                if (pointers.size >= 3) {
                    scrollAccumulator.reset()
                    state = State.IgnoredMultiTouch
                }
            }

            FrameAction.POINTER_UP -> {
                val liftedId = resolveLiftedPointerId(
                    pointers = pointers,
                    actionPointerId = actionPointerId,
                    trackedIds = setOf(current.pointer1Id, current.pointer2Id),
                )
                val remaining = pointers.firstOrNull { it.id != liftedId }
                scrollAccumulator.reset()
                moveAccumulator.reset()
                state = if (remaining != null) {
                    State.SingleMove(
                        pointerId = remaining.id,
                        lastX = remaining.x,
                        lastY = remaining.y,
                        lastTimeMs = eventTimeMs,
                    )
                } else {
                    State.Idle
                }
            }

            FrameAction.UP -> resetToIdle()

            FrameAction.DOWN, FrameAction.CANCEL -> Unit
        }
    }

    private fun handleIgnoredMultiTouch(action: FrameAction) {
        if (action == FrameAction.UP) {
            resetToIdle()
        }
    }

    private fun enterTwoFingerPending(
        p1: PointerSample,
        p2: PointerSample,
        eventTimeMs: Long,
        typingGuarded: Boolean = false,
    ) {
        state = State.TwoFingerPending(
            pointer1Id = p1.id,
            down1X = p1.x,
            down1Y = p1.y,
            last1X = p1.x,
            last1Y = p1.y,
            pointer2Id = p2.id,
            down2X = p2.x,
            down2Y = p2.y,
            last2X = p2.x,
            last2Y = p2.y,
            downTimeMs = eventTimeMs,
            lastTimeMs = eventTimeMs,
            typingGuarded = typingGuarded || isTypingCooldown(eventTimeMs),
        )
    }

    private fun isTypingCooldown(eventTimeMs: Long): Boolean {
        val typedAtMs = lastTypingMs ?: return false
        return eventTimeMs - typedAtMs < config.typingCooldownMs
    }

    private fun isNearEdge(x: Float): Boolean {
        val inset = config.edgeTapInsetPx
        return inset > 0f && surfaceWidthPx > 0f && (x < inset || x > surfaceWidthPx - inset)
    }

    private fun scheduleLongPress() {
        if (!config.longPressDragEnabled) return
        val generation = ++longPressGeneration
        scheduler.schedule(config.longPressTimeoutMs) {
            val current = state
            if (generation != longPressGeneration || current !is State.SinglePending || !current.longPressPending) {
                return@schedule
            }
            current.longPressPending = false
            moveAccumulator.reset()
            state = State.LongPressDragging(
                dragPointerId = current.pointerId,
                lastX = current.lastX,
                lastY = current.lastY,
                lastTimeMs = current.lastTimeMs,
            )
            listener.onAction(TouchpadAction.DragStart)
        }
    }

    private fun cancelPendingLongPress(current: State.SinglePending) {
        if (current.longPressPending) {
            current.longPressPending = false
            cancelLongPress()
        }
    }

    private fun cancelLongPress() {
        longPressGeneration++
        scheduler.cancel()
    }

    private fun resetToIdle() {
        cancelLongPress()
        state = State.Idle
        moveAccumulator.reset()
        scrollAccumulator.reset()
    }

    private fun emitAcceleratedMove(dx: Float, dy: Float, dtMs: Long) {
        val scaled = PointerAcceleration.scale(dx, dy, dtMs, config)
        val intDelta = moveAccumulator.accumulate(scaled.dx, scaled.dy)
        if (intDelta.dx != 0 || intDelta.dy != 0) {
            listener.onAction(TouchpadAction.Move(intDelta.dx, intDelta.dy))
        }
    }

    private fun emitScroll(avgDx: Float, avgDy: Float) {
        val step = config.scrollStepPx
        if (!step.isFinite() || step <= 0f) return
        val sign = if (config.naturalScroll) 1f else -1f
        val rawVertical = (avgDy / step) * sign
        val rawHorizontal = (-avgDx / step) * sign
        val intDelta = scrollAccumulator.accumulate(rawHorizontal, rawVertical)
        if (intDelta.dx != 0 || intDelta.dy != 0) {
            listener.onAction(TouchpadAction.Scroll(vertical = intDelta.dy, horizontal = intDelta.dx))
        }
    }

    private fun findPointer(pointers: List<PointerSample>, id: Int?): PointerSample? {
        if (id == null) return null
        for (i in pointers.indices) {
            val p = pointers[i]
            if (p.id == id) return p
        }
        return null
    }

    private fun resolveLiftedPointerId(
        pointers: List<PointerSample>,
        actionPointerId: Int?,
        trackedIds: Set<Int>,
    ): Int? {
        if (actionPointerId != null) return actionPointerId
        for (trackedId in trackedIds) {
            if (findPointer(pointers, trackedId) == null) {
                return trackedId
            }
        }
        return pointers.lastOrNull()?.id
    }
}
