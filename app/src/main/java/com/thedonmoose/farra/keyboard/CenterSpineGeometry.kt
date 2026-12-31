package com.thedonmoose.farra.keyboard

data class CenterSpineBounds(
    val pad: PreviewRect,
    val leftButton: PreviewRect,
    val rightButton: PreviewRect,
)

object CenterSpineGeometry {
    private const val TOTAL_COLS = 26
    internal const val TOTAL_ROWS = 5
    internal const val GAP_START_COL = 10
    internal const val GAP_COLS = 6
    internal const val PAD_ROWS = 3
    internal const val BUTTON_COLS = 2

    fun bounds(widthPx: Int, heightPx: Int): CenterSpineBounds {
        fun cell(row: Int, startCol: Int, colSpan: Int): PreviewRect = KeyGridGeometry.cellBounds(
            rowIndex = row,
            rowCount = TOTAL_ROWS,
            startCol = startCol,
            colSpan = colSpan,
            totalCols = TOTAL_COLS,
            widthPx = widthPx,
            heightPx = heightPx,
        )

        val padTop = cell(row = 0, startCol = GAP_START_COL, colSpan = GAP_COLS)
        val padBottom = cell(row = PAD_ROWS - 1, startCol = GAP_START_COL, colSpan = GAP_COLS)
        return CenterSpineBounds(
            pad = padTop.copy(height = padBottom.bottom - padTop.top),
            leftButton = cell(row = PAD_ROWS, startCol = GAP_START_COL, colSpan = BUTTON_COLS),
            rightButton = cell(
                row = PAD_ROWS,
                startCol = GAP_START_COL + GAP_COLS - BUTTON_COLS,
                colSpan = BUTTON_COLS,
            ),
        )
    }
}
