package com.thedonmoose.farra.restore

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class DockSide { LEFT, RIGHT }

internal enum class PeekKey { RESTORE, QUIT }

internal data class PillPlacement(val side: DockSide = DockSide.RIGHT, val yFraction: Float = 0.7f)

internal data class TabRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top

    fun outset(horizontal: Int, vertical: Int) =
        TabRect(left - horizontal, top - vertical, right + horizontal, bottom + vertical)

    fun contains(x: Float, y: Float): Boolean = x >= left && x < right && y >= top && y < bottom
}

internal data class PullTabMetrics(
    val tabWidth: Int,
    val tabHeight: Int,
    val touchWidth: Int,
    val touchHeight: Int,
    val drawerHeight: Int,
    val restoreKeyWidth: Int,
    val quitKeyWidth: Int,
    val keyHeight: Int,
    val keyGap: Int,
    val edgeMargin: Int,
    val touchSlop: Float,
    val pullThreshold: Float,
    val pullOvershoot: Float,
    val flickDistance: Float,
    val flickVelocity: Float,
    val edgeCapture: Float,
) {
    val drawerReach: Int get() = restoreKeyWidth + quitKeyWidth + keyGap * 3
    val windowWidth: Int get() = touchWidth + drawerReach
    val windowHeight: Int get() = touchHeight

    fun tabRect(side: DockSide): TabRect {
        val top = (windowHeight - tabHeight) / 2
        return fromEdgeFace(side, -tabWidth, tabWidth, top, tabHeight)
    }

    fun drawerRect(side: DockSide): TabRect =
        fromEdgeFace(side, 0, drawerReach, (windowHeight - drawerHeight) / 2, drawerHeight)

    fun pullKeyRect(side: DockSide): TabRect = keyRect(side, keyGap, restoreKeyWidth)

    fun peekKeyRect(side: DockSide, key: PeekKey): TabRect = when (key) {
        PeekKey.QUIT -> keyRect(side, keyGap, quitKeyWidth)
        PeekKey.RESTORE -> keyRect(side, keyGap * 2 + quitKeyWidth, restoreKeyWidth)
    }

    fun peekKeyAt(side: DockSide, x: Float, y: Float): PeekKey? = when {
        peekKeyRect(side, PeekKey.RESTORE).outset(keyGap, keyGap).contains(x, y) -> PeekKey.RESTORE
        peekKeyRect(side, PeekKey.QUIT).outset(0, keyGap).contains(x, y) -> PeekKey.QUIT
        else -> null
    }

    private fun keyRect(side: DockSide, offset: Int, width: Int) =
        fromEdgeFace(side, offset, width, (windowHeight - keyHeight) / 2, keyHeight)

    private fun fromEdgeFace(side: DockSide, offset: Int, width: Int, top: Int, height: Int): TabRect {
        val left = when (side) {
            DockSide.RIGHT -> touchWidth + offset
            DockSide.LEFT -> drawerReach - offset - width
        }
        return TabRect(left, top, left + width, top + height)
    }

    companion object {
        fun fromDensity(density: Float, touchSlop: Float): PullTabMetrics {
            fun px(dp: Float) = (dp * density).roundToInt()
            return PullTabMetrics(
                tabWidth = px(12f),
                tabHeight = px(64f),
                touchWidth = px(28f),
                touchHeight = px(80f),
                drawerHeight = px(56f),
                restoreKeyWidth = px(60f),
                quitKeyWidth = px(36f),
                keyHeight = px(44f),
                keyGap = px(6f),
                edgeMargin = px(8f),
                touchSlop = touchSlop,
                pullThreshold = 72f * density,
                pullOvershoot = 12f * density,
                flickDistance = 24f * density,
                flickVelocity = 600f * density,
                edgeCapture = 56f * density,
            )
        }
    }
}

internal data class TabRail(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val displayWidth: Int = right,
) {
    val centerX: Float get() = (left + right) / 2f
    val hasSideInsets: Boolean get() = left > 0 || right < displayWidth

    fun minY(metrics: PullTabMetrics): Int = top + metrics.edgeMargin

    fun maxY(metrics: PullTabMetrics): Int =
        (bottom - metrics.edgeMargin - metrics.windowHeight).coerceAtLeast(minY(metrics))

    fun clampY(y: Int, metrics: PullTabMetrics): Int = y.coerceIn(minY(metrics), maxY(metrics))

    fun yFor(fraction: Float, metrics: PullTabMetrics): Int {
        val min = minY(metrics)
        return min + ((maxY(metrics) - min) * fraction.coerceIn(0f, 1f)).roundToInt()
    }

    fun fractionFor(y: Int, metrics: PullTabMetrics): Float {
        val min = minY(metrics)
        return (clampY(y, metrics) - min).toFloat() / (maxY(metrics) - min).coerceAtLeast(1)
    }

    fun dockedWindowX(side: DockSide, extension: Float, metrics: PullTabMetrics): Int = when (side) {
        DockSide.RIGHT -> right - metrics.touchWidth - extension.roundToInt()
        DockSide.LEFT -> left - metrics.drawerReach + extension.roundToInt()
    }

    fun carriedWindowX(side: DockSide, pointerX: Float, metrics: PullTabMetrics): Int {
        val travel = when (side) {
            DockSide.RIGHT -> right - pointerX
            DockSide.LEFT -> pointerX - left
        }
        val tabFromEdge = when {
            travel < metrics.edgeCapture -> 0f
            travel < metrics.edgeCapture * 2 -> (travel - metrics.edgeCapture) * 2
            else -> travel
        }
        val extension = (tabFromEdge - metrics.tabWidth / 2f)
            .coerceIn(0f, (right - left - metrics.tabWidth).coerceAtLeast(0).toFloat())
        return dockedWindowX(side, extension, metrics)
    }

    fun visibleRect(windowX: Int, metrics: PullTabMetrics): TabRect? {
        val visibleLeft = max(left - windowX, 0)
        val visibleRight = min(right - windowX, metrics.windowWidth)
        if (visibleLeft >= visibleRight) return null
        return TabRect(visibleLeft, 0, visibleRight, metrics.windowHeight)
    }
}

internal fun pullExtension(inwardTravel: Float, metrics: PullTabMetrics): Float {
    val travel = inwardTravel.coerceAtLeast(0f)
    if (travel <= metrics.pullThreshold) return travel
    return metrics.pullThreshold + ((travel - metrics.pullThreshold) * 0.2f).coerceAtMost(metrics.pullOvershoot)
}
