package com.thedonmoose.farra.restore

import kotlin.math.abs
import kotlin.math.hypot

internal enum class PullTabPhase { REST, PRESS, PULL, CARRY, PEEK, PEEK_PRESS }

internal enum class PullTabAction { RESTORE, QUIT }

internal class PullTabEngine(
    private val metrics: PullTabMetrics,
    private val rail: TabRail,
    placement: PillPlacement,
) {
    var phase = PullTabPhase.REST
        private set
    var side = placement.side
        private set
    var windowY = rail.yFor(placement.yFraction, metrics)
        private set
    var pressedKey: PeekKey? = null
        private set
    var peekDeadlineMs: Long? = null
        private set

    val placement: PillPlacement get() = PillPlacement(side, rail.fractionFor(windowY, metrics))

    val armed: Boolean get() = phase == PullTabPhase.PULL && inwardTravel >= metrics.pullThreshold

    val windowX: Int
        get() = when (phase) {
            PullTabPhase.REST, PullTabPhase.PRESS -> rail.dockedWindowX(side, 0f, metrics)
            PullTabPhase.PULL -> rail.dockedWindowX(side, pullExtension(inwardTravel, metrics), metrics)
            PullTabPhase.CARRY -> rail.carriedWindowX(side, pointerX, metrics)
            PullTabPhase.PEEK, PullTabPhase.PEEK_PRESS ->
                rail.dockedWindowX(side, metrics.drawerReach.toFloat(), metrics)
        }

    private val inwardTravel: Float
        get() = if (side == DockSide.LEFT) pointerX - downX else downX - pointerX

    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var downWindowY = 0
    private var downKey: PeekKey? = null
    private var pointerX = 0f
    private var leftSlop = false
    private val samples = ArrayDeque<Sample>()

    fun onDown(x: Float, y: Float, timeMs: Long) {
        downX = x
        downY = y
        downTimeMs = timeMs
        downWindowY = windowY
        pointerX = x
        leftSlop = false
        samples.clear()
        samples.addLast(Sample(timeMs, x))
        if (phase == PullTabPhase.PEEK) {
            downKey = keyAt(x, y)
            pressedKey = downKey
            peekDeadlineMs = null
            phase = PullTabPhase.PEEK_PRESS
        } else {
            phase = PullTabPhase.PRESS
        }
    }

    fun onMove(x: Float, y: Float, timeMs: Long) {
        pointerX = x
        samples.addLast(Sample(timeMs, x))
        while (samples.size > 2 && timeMs - samples.first().timeMs > VELOCITY_WINDOW_MS) samples.removeFirst()

        val dy = y - downY
        if (phase == PullTabPhase.PRESS) {
            if (hypot(x - downX, dy) > metrics.touchSlop) leftSlop = true
            if (leftSlop) {
                if (abs(dy) > abs(x - downX)) {
                    phase = PullTabPhase.CARRY
                } else if (inwardTravel > 0f) {
                    phase = PullTabPhase.PULL
                }
            }
        }
        if (phase == PullTabPhase.PULL && sideAt(x) != side && timeMs - downTimeMs >= CARRY_MIN_MS) {
            phase = PullTabPhase.CARRY
        }
        when (phase) {
            PullTabPhase.CARRY -> windowY = rail.clampY(downWindowY + dy.toInt(), metrics)
            PullTabPhase.PEEK_PRESS -> pressedKey = downKey?.takeIf { it == keyAt(x, y) }
            else -> Unit
        }
    }

    fun onUp(x: Float, y: Float, timeMs: Long): PullTabAction? {
        onMove(x, y, timeMs)
        when (phase) {
            PullTabPhase.PRESS -> if (leftSlop) rest() else peek(timeMs)
            PullTabPhase.PULL -> {
                val restores = armed || isInwardFlick()
                rest()
                if (restores) return PullTabAction.RESTORE
            }
            PullTabPhase.CARRY -> {
                side = sideAt(x)
                rest()
            }
            PullTabPhase.PEEK_PRESS -> {
                val key = pressedKey
                rest()
                return when (key) {
                    PeekKey.RESTORE -> PullTabAction.RESTORE
                    PeekKey.QUIT -> PullTabAction.QUIT
                    null -> null
                }
            }
            PullTabPhase.REST, PullTabPhase.PEEK -> Unit
        }
        return null
    }

    fun onCancel() = rest()

    fun onOutsideTouch() {
        if (phase == PullTabPhase.PEEK) rest()
    }

    fun onTimeout(nowMs: Long) {
        val deadline = peekDeadlineMs ?: return
        if (nowMs >= deadline) rest()
    }

    private fun rest() {
        phase = PullTabPhase.REST
        pressedKey = null
        downKey = null
        peekDeadlineMs = null
    }

    private fun peek(nowMs: Long) {
        phase = PullTabPhase.PEEK
        peekDeadlineMs = nowMs + PEEK_DURATION_MS
    }

    private fun sideAt(x: Float) = if (x > rail.centerX) DockSide.RIGHT else DockSide.LEFT

    private fun keyAt(x: Float, y: Float) = metrics.peekKeyAt(side, x - windowX, y - windowY)

    private fun isInwardFlick(): Boolean {
        val first = samples.first()
        val last = samples.last()
        val elapsedMs = (last.timeMs - first.timeMs).coerceAtLeast(1)
        val inwardDelta = if (side == DockSide.LEFT) last.x - first.x else first.x - last.x
        val inwardVelocity = inwardDelta * 1000f / elapsedMs
        return inwardDelta >= metrics.flickDistance && inwardVelocity >= metrics.flickVelocity
    }

    private data class Sample(val timeMs: Long, val x: Float)

    companion object {
        const val PEEK_DURATION_MS = 3_000L
        const val CARRY_MIN_MS = 250L
        const val VELOCITY_WINDOW_MS = 100L
    }
}
