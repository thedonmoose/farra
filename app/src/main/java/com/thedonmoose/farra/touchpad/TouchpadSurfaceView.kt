package com.thedonmoose.farra.touchpad

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.withClip
import com.thedonmoose.farra.settings.AppSettings
import kotlin.math.roundToInt

class TouchpadSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    var actionListener: TouchpadActionListener? = null
    var hapticsEnabled: Boolean = true

    private var appliedPointerBaseSensitivity: Float = Float.NaN
    private var appliedScrollSpeed: Float = Float.NaN
    private var appliedNaturalScroll: Boolean = true
    private var appliedLongPressDragEnabled: Boolean = true
    private var appliedLongPressTimeoutMs: Long = AppSettings.DEFAULT_LONG_PRESS_DRAG_TIMEOUT_MS.toLong()

    private val density: Float = resources.displayMetrics.density.let {
        if (it.isFinite() && it > 0f) it else 1f
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingLongPress: Runnable? = null

    private val scheduler = object : LongPressScheduler {
        override fun schedule(delayMs: Long, action: () -> Unit) {
            cancel()
            val runnable = Runnable {
                pendingLongPress = null
                action()
            }
            pendingLongPress = runnable
            mainHandler.postDelayed(runnable, delayMs)
        }

        override fun cancel() {
            pendingLongPress?.let { mainHandler.removeCallbacks(it) }
            pendingLongPress = null
        }
    }

    private val engine = TouchpadGestureEngine(
        config = TouchpadConfig.fromDensity(density),
        scheduler = scheduler,
        listener = TouchpadActionListener { action ->
            when (action) {
                TouchpadAction.DragStart -> {
                    if (hapticsEnabled) {
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    invalidate()
                }
                TouchpadAction.DragEnd -> invalidate()
                is TouchpadAction.TapClick -> {
                    if (hapticsEnabled) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
                is TouchpadAction.Move, is TouchpadAction.Scroll -> Unit
            }
            actionListener?.onAction(action)
        },
    )

    val isDragging: Boolean
        get() = engine.isDragging

    private val pointerBuffer = ArrayList<PointerSample>(MAX_TRACKED_POINTERS)
    private val indicatorX = FloatArray(MAX_TRACKED_POINTERS)
    private val indicatorY = FloatArray(MAX_TRACKED_POINTERS)
    private var indicatorCount: Int = 0

    private val leftExclusionRect = Rect()
    private val rightExclusionRect = Rect()
    private val exclusionRects = listOf(leftExclusionRect, rightExclusionRect)

    private var gridPoints = FloatArray(0)

    private val backgroundPaint = Paint().apply {
        style = Paint.Style.FILL
        color = COLOR_SURFACE_BG
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_DOT_GRID
        strokeWidth = 2.2f * density
        strokeCap = Paint.Cap.ROUND
    }

    private val edgeGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_EDGE_GUIDE
        strokeWidth = 1.5f * density
        strokeCap = Paint.Cap.ROUND
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = COLOR_BORDER_IDLE
    }

    private val touchFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val touchRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }

    private val dragGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f * density
        color = COLOR_DRAG_GLOW
    }

    private val normalRadiusPx = 24f * density
    private val dragRadiusPx = 28f * density
    private val dragGlowRadiusPx = 33f * density

    fun updateConfig(config: TouchpadConfig) {
        appliedPointerBaseSensitivity = Float.NaN
        engine.updateConfig(config)
    }

    fun updateSettings(
        pointerBaseSensitivity: Float = AppSettings.DEFAULT_POINTER_SENSITIVITY,
        scrollSpeed: Float = AppSettings.DEFAULT_SCROLL_SPEED,
        naturalScroll: Boolean = true,
        hapticsEnabled: Boolean = true,
        longPressDragEnabled: Boolean = true,
        longPressTimeoutMs: Long = AppSettings.DEFAULT_LONG_PRESS_DRAG_TIMEOUT_MS.toLong(),
    ) {
        this.hapticsEnabled = hapticsEnabled
        if (
            longPressDragEnabled != appliedLongPressDragEnabled ||
            longPressTimeoutMs != appliedLongPressTimeoutMs ||
            pointerBaseSensitivity != appliedPointerBaseSensitivity ||
            scrollSpeed != appliedScrollSpeed ||
            naturalScroll != appliedNaturalScroll
        ) {
            appliedPointerBaseSensitivity = pointerBaseSensitivity
            appliedScrollSpeed = scrollSpeed
            appliedNaturalScroll = naturalScroll
            appliedLongPressDragEnabled = longPressDragEnabled
            appliedLongPressTimeoutMs = longPressTimeoutMs
            engine.updateConfig(
                TouchpadConfig.fromDensity(
                    density = density,
                    naturalScroll = naturalScroll,
                    pointerBaseSensitivity = pointerBaseSensitivity,
                    scrollSpeed = scrollSpeed,
                    longPressDragEnabled = longPressDragEnabled,
                    longPressTimeoutMs = longPressTimeoutMs,
                ),
            )
        }
    }

    fun resetInput() {
        engine.cancel()
        indicatorCount = 0
        invalidate()
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        if (!enabled) {
            resetInput()
        } else {
            invalidate()
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) {
            resetInput()
        }
    }

    override fun onDetachedFromWindow() {
        resetInput()
        super.onDetachedFromWindow()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val w = right - left
        val h = bottom - top
        if (w <= 0 || h <= 0) return

        // Android limits systemGestureExclusionRects to 200dp per vertical edge.
        val edgeWidthPx = (EDGE_EXCLUSION_WIDTH_DP * density).roundToInt().coerceAtMost(w / 2)
        val maxEdgeHeightPx = (MAX_EDGE_EXCLUSION_HEIGHT_DP * density).roundToInt()
        val rectHeight = h.coerceAtMost(maxEdgeHeightPx)
        val rectTop = (h - rectHeight) / 2
        val rectBottom = rectTop + rectHeight

        leftExclusionRect.set(0, rectTop, edgeWidthPx, rectBottom)
        rightExclusionRect.set(w - edgeWidthPx, rectTop, w, rectBottom)
        systemGestureExclusionRects = exclusionRects
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildDotGrid(w, h)
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false

        val actionMasked = event.actionMasked
        when (actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                requestUnbufferedDispatch(event)
                fillCurrentPointers(event)
                updateIndicators(event, excludedIndex = -1)
                engine.onFrame(FrameAction.DOWN, pointerBuffer, event.eventTime)
                invalidate()
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                requestUnbufferedDispatch(event)
                fillCurrentPointers(event)
                updateIndicators(event, excludedIndex = -1)
                val pointerId = event.getPointerId(event.actionIndex)
                engine.onFrame(FrameAction.POINTER_DOWN, pointerBuffer, event.eventTime, pointerId)
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val historySize = event.historySize
                for (h in 0 until historySize) {
                    fillHistoricalPointers(event, h)
                    engine.onFrame(
                        action = FrameAction.MOVE,
                        pointers = pointerBuffer,
                        eventTimeMs = event.getHistoricalEventTime(h),
                    )
                }
                fillCurrentPointers(event)
                updateIndicators(event, excludedIndex = -1)
                engine.onFrame(FrameAction.MOVE, pointerBuffer, event.eventTime)
                invalidate()
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val actionIndex = event.actionIndex
                val pointerId = event.getPointerId(actionIndex)
                fillCurrentPointers(event)
                updateIndicators(event, excludedIndex = actionIndex)
                engine.onFrame(FrameAction.POINTER_UP, pointerBuffer, event.eventTime, pointerId)
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP -> {
                fillCurrentPointers(event)
                indicatorCount = 0
                engine.onFrame(FrameAction.UP, pointerBuffer, event.eventTime)
                performClick()
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                resetInput()
                return true
            }

            else -> return super.onTouchEvent(event)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.withClip(0f, 0f, w, h) {
            drawRect(0f, 0f, w, h, backgroundPaint)

            dotPaint.alpha = if (isEnabled) 255 else 96
            if (gridPoints.isNotEmpty()) {
                drawPoints(gridPoints, dotPaint)
            }

            val guideInset = 10f * density
            val guideHeight = (h * 0.28f).coerceAtMost(140f * density)
            val guideTop = (h - guideHeight) * 0.5f
            val guideBottom = guideTop + guideHeight
            edgeGuidePaint.alpha = if (isEnabled) 255 else 96
            drawLine(guideInset, guideTop, guideInset, guideBottom, edgeGuidePaint)
            drawLine(w - guideInset, guideTop, w - guideInset, guideBottom, edgeGuidePaint)

            val dragging = engine.isDragging
            borderPaint.color = if (dragging) COLOR_DRAG_RING else COLOR_BORDER_IDLE
            val halfStroke = borderPaint.strokeWidth * 0.5f
            drawRect(halfStroke, halfStroke, w - halfStroke, h - halfStroke, borderPaint)

            if (indicatorCount > 0 && isEnabled) {
                if (dragging) {
                    touchFillPaint.color = COLOR_DRAG_FILL
                    touchRingPaint.color = COLOR_DRAG_RING
                } else {
                    touchFillPaint.color = COLOR_TOUCH_FILL
                    touchRingPaint.color = COLOR_TOUCH_RING
                }

                val radius = if (dragging) dragRadiusPx else normalRadiusPx
                for (i in 0 until indicatorCount) {
                    val cx = indicatorX[i]
                    val cy = indicatorY[i]
                    if (dragging) {
                        drawCircle(cx, cy, dragGlowRadiusPx, dragGlowPaint)
                    }
                    drawCircle(cx, cy, radius, touchFillPaint)
                    drawCircle(cx, cy, radius, touchRingPaint)
                }
            }
        }
    }

    private fun fillCurrentPointers(event: MotionEvent) {
        pointerBuffer.clear()
        val count = event.pointerCount.coerceAtMost(MAX_TRACKED_POINTERS)
        for (i in 0 until count) {
            pointerBuffer.add(
                PointerSample(
                    id = event.getPointerId(i),
                    x = event.getX(i),
                    y = event.getY(i),
                ),
            )
        }
    }

    private fun fillHistoricalPointers(event: MotionEvent, historyIndex: Int) {
        pointerBuffer.clear()
        val count = event.pointerCount.coerceAtMost(MAX_TRACKED_POINTERS)
        for (i in 0 until count) {
            pointerBuffer.add(
                PointerSample(
                    id = event.getPointerId(i),
                    x = event.getHistoricalX(i, historyIndex),
                    y = event.getHistoricalY(i, historyIndex),
                ),
            )
        }
    }

    private fun updateIndicators(event: MotionEvent, excludedIndex: Int) {
        var outIndex = 0
        val count = event.pointerCount.coerceAtMost(MAX_TRACKED_POINTERS)
        for (i in 0 until count) {
            if (i == excludedIndex) continue
            indicatorX[outIndex] = event.getX(i)
            indicatorY[outIndex] = event.getY(i)
            outIndex++
        }
        indicatorCount = outIndex
    }

    private fun rebuildDotGrid(width: Int, height: Int) {
        if (width <= 0 || height <= 0) {
            gridPoints = FloatArray(0)
            return
        }
        val spacing = DOT_GRID_SPACING_DP * density
        val margin = DOT_GRID_MARGIN_DP * density
        if (width <= margin * 2f || height <= margin * 2f) {
            gridPoints = FloatArray(0)
            return
        }

        val cols = ((width - margin * 2f) / spacing).toInt() + 1
        val rows = ((height - margin * 2f) / spacing).toInt() + 1
        val startX = (width - (cols - 1) * spacing) * 0.5f
        val startY = (height - (rows - 1) * spacing) * 0.5f

        val points = FloatArray(cols * rows * 2)
        var idx = 0
        for (r in 0 until rows) {
            val y = startY + r * spacing
            for (c in 0 until cols) {
                points[idx++] = startX + c * spacing
                points[idx++] = y
            }
        }
        gridPoints = points
    }

    private companion object {
        const val MAX_TRACKED_POINTERS = 10
        const val EDGE_EXCLUSION_WIDTH_DP = 24f
        const val MAX_EDGE_EXCLUSION_HEIGHT_DP = 200f
        const val DOT_GRID_SPACING_DP = 24f
        const val DOT_GRID_MARGIN_DP = 20f

        const val COLOR_SURFACE_BG: Int = 0xFF11141B.toInt()
        const val COLOR_DOT_GRID: Int = 0xFF222938.toInt()
        const val COLOR_EDGE_GUIDE: Int = 0xFF293244.toInt()
        const val COLOR_BORDER_IDLE: Int = 0xFF1D2330.toInt()
        const val COLOR_TOUCH_FILL: Int = 0x3394A3B8
        const val COLOR_TOUCH_RING: Int = 0x99CBD5E1.toInt()
        const val COLOR_DRAG_FILL: Int = 0x4438BDF8
        const val COLOR_DRAG_RING: Int = 0xFF38BDF8.toInt()
        const val COLOR_DRAG_GLOW: Int = 0x2E38BDF8
    }
}
