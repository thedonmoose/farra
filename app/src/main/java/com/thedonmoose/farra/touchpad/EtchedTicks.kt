package com.thedonmoose.farra.touchpad

private const val TICK_SPACING_DP = 12f
private const val TICK_MARGIN_DP = 16f
private const val TICK_EDGE_GAP_DP = 4f
private const val MINOR_TICK_DP = 4f
private const val MAJOR_TICK_DP = 8f
private const val MAJOR_TICK_INTERVAL = 5
private const val FLOATS_PER_LINE = 4

internal fun etchedTickLines(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    density: Float,
): FloatArray {
    val spacing = TICK_SPACING_DP * density
    val margin = TICK_MARGIN_DP * density
    val edge = TICK_EDGE_GAP_DP * density
    val columns = tickCount(right - left, margin, spacing)
    val rows = tickCount(bottom - top, margin, spacing)
    val firstX = centeredStart(left, right, columns, spacing)
    val firstY = centeredStart(top, bottom, rows, spacing)
    val lines = FloatArray((columns + rows) * FLOATS_PER_LINE)
    var index = 0
    for (column in 0 until columns) {
        val x = firstX + column * spacing
        lines[index++] = x
        lines[index++] = top + edge
        lines[index++] = x
        lines[index++] = top + edge + tickLength(column) * density
    }
    for (row in 0 until rows) {
        val y = firstY + row * spacing
        lines[index++] = left + edge
        lines[index++] = y
        lines[index++] = left + edge + tickLength(row) * density
        lines[index++] = y
    }
    return lines
}

private fun centeredStart(from: Float, to: Float, count: Int, spacing: Float): Float =
    (from + to - (count - 1) * spacing) / 2f

private fun tickCount(length: Float, margin: Float, spacing: Float): Int {
    val usable = length - margin * 2f
    return if (usable < 0f) 0 else (usable / spacing).toInt() + 1
}

private fun tickLength(index: Int): Float =
    if (index % MAJOR_TICK_INTERVAL == 0) MAJOR_TICK_DP else MINOR_TICK_DP
