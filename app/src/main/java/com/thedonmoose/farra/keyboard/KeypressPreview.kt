package com.thedonmoose.farra.keyboard

import kotlin.math.roundToInt

const val KEYPRESS_PREVIEW_LINGER_MS = 65L

fun isKeypressPreviewEligible(style: KeyStyle): Boolean =
    style == KeyStyle.STANDARD || style == KeyStyle.NUMBER

fun isKeypressPreviewEligible(key: KeySpec): Boolean = isKeypressPreviewEligible(key.style)

data class PreviewRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

data class KeypressPreviewBubble(
    val keyId: String,
    val label: String,
    val bounds: PreviewRect,
)

object KeypressPreviewGeometry {
    const val WIDTH_SCALE = 1.4f
    const val HEIGHT_SCALE = 1.4f

    fun bubbleBounds(
        key: PreviewRect,
        container: PreviewRect,
        gapPx: Float,
        edgeMarginPx: Float,
    ): PreviewRect {
        val width = key.width * WIDTH_SCALE
        val height = key.height * HEIGHT_SCALE
        val minLeft = container.left + edgeMarginPx
        val maxLeft = container.right - edgeMarginPx - width
        val centered = key.left + (key.width - width) / 2f
        val left = if (maxLeft < minLeft) minLeft else centered.coerceIn(minLeft, maxLeft)
        val top = (key.top - gapPx - height).coerceAtLeast(0f)
        return PreviewRect(left = left, top = top, width = width, height = height)
    }
}

object KeyGridGeometry {
    fun cellBounds(
        rowIndex: Int,
        rowCount: Int,
        startCol: Int,
        colSpan: Int,
        totalCols: Int,
        widthPx: Int,
        heightPx: Int,
    ): PreviewRect {
        val rowHeightPx = if (rowCount > 0) heightPx.toFloat() / rowCount else 0f
        val cellWidthPx = widthPx.toFloat() / totalCols
        val left = (startCol * cellWidthPx).roundToInt()
        val right = ((startCol + colSpan) * cellWidthPx).roundToInt()
        val top = (rowIndex * rowHeightPx).roundToInt()
        val bottom = ((rowIndex + 1) * rowHeightPx).roundToInt()
        return PreviewRect(
            left = left.toFloat(),
            top = top.toFloat(),
            width = (right - left).coerceAtLeast(0).toFloat(),
            height = (bottom - top).coerceAtLeast(0).toFloat(),
        )
    }
}

class KeypressPreviewTracker(
    private val lingerMs: Long = KEYPRESS_PREVIEW_LINGER_MS,
) {
    private val activeKeyByPointer = LinkedHashMap<Int, String>()
    private val lingerDeadlines = LinkedHashMap<String, Long>()
    private val labelOverrides = LinkedHashMap<String, String>()

    fun labelOverride(keyId: String): String? = labelOverrides[keyId]

    fun overrideLabel(keyId: String, label: String): Boolean {
        if (keyId !in visibleKeyIds) return false
        labelOverrides[keyId] = label
        return true
    }

    val visibleKeyIds: Set<String>
        get() = LinkedHashSet<String>().apply {
            addAll(activeKeyByPointer.values)
            addAll(lingerDeadlines.keys)
        }

    val isEmpty: Boolean
        get() = activeKeyByPointer.isEmpty() && lingerDeadlines.isEmpty()

    fun nextDeadlineMs(): Long? = lingerDeadlines.values.minOrNull()

    fun press(pointerId: Int, key: KeySpec): Boolean {
        if (!isKeypressPreviewEligible(key)) return false
        activeKeyByPointer[pointerId] = key.id
        lingerDeadlines.remove(key.id)
        labelOverrides.remove(key.id)
        return true
    }

    fun release(pointerId: Int, nowMs: Long) {
        val keyId = activeKeyByPointer.remove(pointerId) ?: return
        if (keyId !in activeKeyByPointer.values) {
            lingerDeadlines[keyId] = nowMs + lingerMs
        }
    }

    fun expire(nowMs: Long): Boolean {
        val removed = lingerDeadlines.entries.removeAll { it.value <= nowMs }
        labelOverrides.keys.retainAll(visibleKeyIds)
        return removed
    }

    fun retainKeys(keyIds: Set<String>): Boolean {
        val pointersRemoved = activeKeyByPointer.entries.removeAll { it.value !in keyIds }
        val lingersRemoved = lingerDeadlines.keys.removeAll { it !in keyIds }
        labelOverrides.keys.retainAll(keyIds)
        return pointersRemoved || lingersRemoved
    }

    fun clear() {
        activeKeyByPointer.clear()
        lingerDeadlines.clear()
        labelOverrides.clear()
    }
}
