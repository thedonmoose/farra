package com.thedonmoose.farra.restore

import kotlin.math.hypot

enum class PillEdge { LEFT, RIGHT }

data class PillPosition(val x: Int, val y: Int)

data class PillPlacement(val edge: PillEdge = PillEdge.RIGHT, val yFraction: Float = 0.5f)

data class PillBounds(
    val displayWidth: Int,
    val displayHeight: Int,
    val pillWidth: Int,
    val pillHeight: Int,
    val margin: Int,
) {
    val minX: Int get() = margin
    val maxX: Int get() = (displayWidth - pillWidth - margin).coerceAtLeast(minX)
    val minY: Int get() = margin
    val maxY: Int get() = (displayHeight - pillHeight - margin).coerceAtLeast(minY)
}

fun clampPillPosition(x: Int, y: Int, bounds: PillBounds): PillPosition =
    PillPosition(x.coerceIn(bounds.minX, bounds.maxX), y.coerceIn(bounds.minY, bounds.maxY))

fun isTap(downX: Float, downY: Float, upX: Float, upY: Float, touchSlop: Float): Boolean =
    hypot(upX - downX, upY - downY) <= touchSlop

fun nearestEdge(x: Int, bounds: PillBounds): PillEdge {
    val centerX = x + bounds.pillWidth / 2
    return if (centerX < bounds.displayWidth / 2) PillEdge.LEFT else PillEdge.RIGHT
}

fun snapToEdge(x: Int, y: Int, bounds: PillBounds): PillPlacement {
    val travel = (bounds.maxY - bounds.minY).coerceAtLeast(1)
    val clampedY = y.coerceIn(bounds.minY, bounds.maxY)
    return PillPlacement(
        edge = nearestEdge(x, bounds),
        yFraction = ((clampedY - bounds.minY).toFloat() / travel).coerceIn(0f, 1f),
    )
}

fun positionFor(placement: PillPlacement, bounds: PillBounds): PillPosition {
    val x = if (placement.edge == PillEdge.LEFT) bounds.minX else bounds.maxX
    val y = bounds.minY + ((bounds.maxY - bounds.minY) * placement.yFraction.coerceIn(0f, 1f)).toInt()
    return PillPosition(x, y)
}
