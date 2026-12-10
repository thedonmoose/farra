package com.thedonmoose.farra.restore

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.thedonmoose.farra.LaunchActivity

internal class FloatingPillController(context: Context) {
    private val appContext = context.applicationContext
    private val displayManager = appContext.getSystemService(DisplayManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var placement = PillPlacement()
    private var pillView: View? = null
    private var windowManager: WindowManager? = null
    private var params: WindowManager.LayoutParams? = null
    private var targetDisplayId = Display.DEFAULT_DISPLAY

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit

        override fun onDisplayRemoved(displayId: Int) {
            if (displayId == targetDisplayId) dismiss()
        }

        override fun onDisplayChanged(displayId: Int) {
            if (displayId == targetDisplayId) reclampToDisplay()
        }
    }

    fun show(displayId: Int) {
        dismiss()
        val display = displayManager.getDisplay(displayId)
            ?: displayManager.getDisplay(Display.DEFAULT_DISPLAY)
            ?: return
        targetDisplayId = display.displayId

        val windowContext = appContext
            .createDisplayContext(display)
            .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        val manager = windowContext.getSystemService(WindowManager::class.java)
        val view = buildView(windowContext)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val bounds = boundsFor(windowContext, manager, view.measuredWidth, view.measuredHeight)
        val position = positionFor(placement, bounds)
        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = position.x
            y = position.y
            title = "FarraRestorePill"
        }
        attachTouchHandling(view, windowContext, manager, layoutParams)

        try {
            manager.addView(view, layoutParams)
        } catch (_: RuntimeException) {
            return
        }
        pillView = view
        windowManager = manager
        params = layoutParams
        displayManager.registerDisplayListener(displayListener, handler)
    }

    private fun reclampToDisplay() {
        val view = pillView ?: return
        val manager = windowManager ?: return
        val layoutParams = params ?: return
        runCatching {
            val position = positionFor(placement, boundsFor(view.context, manager, view.width, view.height))
            layoutParams.x = position.x
            layoutParams.y = position.y
            updateLayout(manager, view, layoutParams)
        }
    }

    fun dismiss() {
        val view = pillView ?: return
        pillView = null
        displayManager.unregisterDisplayListener(displayListener)
        try {
            windowManager?.removeViewImmediate(view)
        } catch (_: RuntimeException) {
        }
        windowManager = null
        params = null
    }

    private fun buildView(context: Context): View {
        val density = context.resources.displayMetrics.density
        fun dp(value: Float) = (value * density).toInt()
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(38f)
            setPadding(dp(14f), 0, dp(16f), 0)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(19f).toFloat()
                setColor(PILL_BACKGROUND)
                setStroke(dp(1f), PILL_BORDER)
            }
            contentDescription = "Restore Farra"
            elevation = dp(4f).toFloat()
        }
        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(DOT_GREEN)
            }
        }
        row.addView(dot, LinearLayout.LayoutParams(dp(8f), dp(8f)).apply { marginEnd = dp(8f) })
        val label = TextView(context).apply {
            text = "Farra"
            setTextColor(LABEL_COLOR)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        row.addView(label)
        return row
    }

    private fun attachTouchHandling(
        view: View,
        context: Context,
        manager: WindowManager,
        layoutParams: WindowManager.LayoutParams,
    ) {
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var dragging = false

        fun currentBounds() = boundsFor(context, manager, view.width, view.height)

        fun finishDrag() {
            placement = placementFor(layoutParams.x, layoutParams.y, currentBounds())
        }

        view.setOnClickListener { restore() }
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = layoutParams.x
                    startY = layoutParams.y
                    dragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (!dragging && !isTap(downRawX, downRawY, event.rawX, event.rawY, touchSlop)) {
                        dragging = true
                    }
                    if (dragging) {
                        val moved = clampPillPosition(
                            startX + (event.rawX - downRawX).toInt(),
                            startY + (event.rawY - downRawY).toInt(),
                            currentBounds(),
                        )
                        layoutParams.x = moved.x
                        layoutParams.y = moved.y
                        updateLayout(manager, view, layoutParams)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (dragging) finishDrag() else v.performClick()
                    dragging = false
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    if (dragging) finishDrag()
                    dragging = false
                    true
                }

                else -> false
            }
        }
    }

    private fun updateLayout(manager: WindowManager, view: View, layoutParams: WindowManager.LayoutParams) {
        if (pillView !== view) return
        try {
            manager.updateViewLayout(view, layoutParams)
        } catch (_: RuntimeException) {
        }
    }

    private fun restore() {
        val intent = Intent(appContext, LaunchActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            appContext.startActivity(intent)
        } catch (_: RuntimeException) {
            dismiss()
        }
    }

    private fun boundsFor(context: Context, manager: WindowManager, pillWidth: Int, pillHeight: Int): PillBounds {
        val metrics = manager.currentWindowMetrics.bounds
        return PillBounds(
            displayWidth = metrics.width(),
            displayHeight = metrics.height(),
            pillWidth = pillWidth,
            pillHeight = pillHeight,
            margin = (EDGE_MARGIN_DP * context.resources.displayMetrics.density).toInt(),
        )
    }

    private companion object {
        const val EDGE_MARGIN_DP = 8f
        val PILL_BACKGROUND = Color.parseColor("#161922")
        val PILL_BORDER = Color.parseColor("#323B52")
        val DOT_GREEN = Color.parseColor("#4ADE80")
        val LABEL_COLOR = Color.parseColor("#F1F5F9")
    }
}
