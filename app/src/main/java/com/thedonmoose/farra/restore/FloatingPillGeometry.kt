package com.thedonmoose.farra.restore

import kotlin.math.hypot

data class PillPosition(val x: Int, val y: Int)

data class PillPlacement(val xFraction: Float = 1f, val yFraction: Float = 0.7f)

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

private fun fractionOf(value: Int, min: Int, max: Int): Float =
    ((value.coerceIn(min, max) - min).toFloat() / (max - min).coerceAtLeast(1)).coerceIn(0f, 1f)

fun placementFor(x: Int, y: Int, bounds: PillBounds): PillPlacement = PillPlacement(
    xFraction = fractionOf(x, bounds.minX, bounds.maxX),
    yFraction = fractionOf(y, bounds.minY, bounds.maxY),
)

fun positionFor(placement: PillPlacement, bounds: PillBounds): PillPosition = PillPosition(
    x = bounds.minX + ((bounds.maxX - bounds.minX) * placement.xFraction.coerceIn(0f, 1f)).toInt(),
    y = bounds.minY + ((bounds.maxY - bounds.minY) * placement.yFraction.coerceIn(0f, 1f)).toInt(),
)
