package com.thedonmoose.farra.touchpad

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.withClip
import com.thedonmoose.farra.settings.AppSettings
import kotlin.math.roundToInt

@SuppressLint("ViewConstructor")
class TouchpadSurfaceView(
    context: Context,
    palette: TouchpadPalette,
) : View(context) {

    var palette: TouchpadPalette = palette
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    var plateInsetDp: Float = PLATE_INSET_DP
        set(value) {
            if (field == value) return
            field = value
            updatePlateRect(width, height)
            invalidate()
        }

    var actionListener: TouchpadActionListener? = null
    var hapticsEnabled: Boolean = true

    private var appliedPointerBaseSensitivity: Float = Float.NaN
    private var appliedScrollSpeed: Float = Float.NaN
    private var appliedNaturalScroll: Boolean = true
    private var appliedTuning: PadTuning = PadTuning.DEFAULT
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

    private val scopedPointers = ScopedPointerTracker(engine::onFrame)

    val isDragging: Boolean
        get() = engine.isDragging

    private val pointerBuffer = ArrayList<PointerSample>(MAX_TRACKED_POINTERS)
    private val indicatorX = FloatArray(MAX_TRACKED_POINTERS)
    private val indicatorY = FloatArray(MAX_TRACKED_POINTERS)
    private var indicatorCount: Int = 0

    private val leftExclusionRect = Rect()
    private val rightExclusionRect = Rect()
    private val exclusionRects = listOf(leftExclusionRect, rightExclusionRect)

    private val plateRect = RectF()
    private val plateRadiusPx = PLATE_RADIUS_DP * density

    private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val touchFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }

    private val dragGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f * density
    }

    private val normalRadiusPx = 24f * density
    private val dragRadiusPx = 28f * density
    private val dragGlowOffsetPx = 5f * density
    private val crosshairOverlapPx = 6f * density
    private val crosshairArmPx = 18f * density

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
        tuning: PadTuning = PadTuning.DEFAULT,
    ) {
        this.hapticsEnabled = hapticsEnabled
        if (
            longPressDragEnabled != appliedLongPressDragEnabled ||
            longPressTimeoutMs != appliedLongPressTimeoutMs ||
            pointerBaseSensitivity != appliedPointerBaseSensitivity ||
            scrollSpeed != appliedScrollSpeed ||
            naturalScroll != appliedNaturalScroll ||
            tuning != appliedTuning
        ) {
            appliedPointerBaseSensitivity = pointerBaseSensitivity
            appliedScrollSpeed = scrollSpeed
            appliedNaturalScroll = naturalScroll
            appliedTuning = tuning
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
                    tuning = tuning,
                ),
            )
        }
    }

    fun onTyping(eventTimeMs: Long) = engine.onTyping(eventTimeMs)

    fun onScopedDown(pointer: PointerSample, eventTimeMs: Long) {
        if (!isEnabled) return
        if (scopedPointers.pointers.isEmpty()) {
            requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_POINTER)
        }
        scopedPointers.onDown(pointer, eventTimeMs)
        updateScopedIndicators()
    }

    fun onScopedMove(moved: List<PointerSample>, eventTimeMs: Long) {
        if (!isEnabled) return
        scopedPointers.onMove(moved, eventTimeMs)
        updateScopedIndicators()
    }

    fun onScopedUp(pointer: PointerSample, eventTimeMs: Long) {
        if (!isEnabled) return
        scopedPointers.onUp(pointer, eventTimeMs)
        if (scopedPointers.pointers.isEmpty()) {
            requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_NONE)
        }
        updateScopedIndicators()
    }

    fun resetInput() {
        requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_NONE)
        scopedPointers.clear()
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
        engine.surfaceWidthPx = w.toFloat()
        updatePlateRect(w, h)
    }

    private fun updatePlateRect(w: Int, h: Int) {
        val inset = plateInsetDp * density
        plateRect.set(inset, inset, w - inset, h - inset)
        if (plateRect.isEmpty) plateRect.setEmpty()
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

        val dragging = engine.isDragging
        canvas.withClip(0f, 0f, w, h) {
            drawColor(palette.chassis)
            platePaint.color = palette.plate
            drawRoundRect(plateRect, plateRadiusPx, plateRadiusPx, platePaint)

            borderPaint.color = if (dragging) palette.drag else palette.plateRim
            borderPaint.strokeWidth = (if (dragging) 1.5f else 1f) * density
            drawRoundRect(plateRect, plateRadiusPx, plateRadiusPx, borderPaint)

            if (indicatorCount > 0 && isEnabled) {
                drawCrosshairs(this, dragging)
            }
        }
    }

    private fun drawCrosshairs(canvas: Canvas, dragging: Boolean) {
        val radius = if (dragging) dragRadiusPx else normalRadiusPx
        val armStart = radius - crosshairOverlapPx
        val armEnd = radius + crosshairArmPx
        touchFillPaint.color = if (dragging) palette.dragFill else palette.touchFill
        crosshairPaint.color = if (dragging) palette.drag else palette.touch
        dragGlowPaint.color = palette.dragGlow
        for (i in 0 until indicatorCount) {
            val cx = indicatorX[i]
            val cy = indicatorY[i]
            if (dragging) {
                canvas.drawCircle(cx, cy, radius + dragGlowOffsetPx, dragGlowPaint)
            }
            canvas.drawCircle(cx, cy, radius, touchFillPaint)
            canvas.drawCircle(cx, cy, radius, crosshairPaint)
            canvas.drawLine(cx - armEnd, cy, cx - armStart, cy, crosshairPaint)
            canvas.drawLine(cx + armStart, cy, cx + armEnd, cy, crosshairPaint)
            canvas.drawLine(cx, cy - armEnd, cx, cy - armStart, crosshairPaint)
            canvas.drawLine(cx, cy + armStart, cx, cy + armEnd, crosshairPaint)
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

    private fun updateScopedIndicators() {
        val pointers = scopedPointers.pointers
        indicatorCount = pointers.size.coerceAtMost(MAX_TRACKED_POINTERS)
        for (i in 0 until indicatorCount) {
            indicatorX[i] = pointers[i].x
            indicatorY[i] = pointers[i].y
        }
        invalidate()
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

    private companion object {
        const val MAX_TRACKED_POINTERS = 10
        const val EDGE_EXCLUSION_WIDTH_DP = 24f
        const val MAX_EDGE_EXCLUSION_HEIGHT_DP = 200f
        const val PLATE_INSET_DP = 6f
        const val PLATE_RADIUS_DP = 9f
    }
}
