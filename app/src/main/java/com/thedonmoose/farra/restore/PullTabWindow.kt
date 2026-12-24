package com.thedonmoose.farra.restore

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Region
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.doOnAttach
import kotlin.math.roundToInt

internal class PullTabWindow(
    private val context: Context,
    placement: PillPlacement,
    private val onAction: (PullTabAction) -> Unit,
) {
    private val manager = context.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val metrics = currentMetrics()
    private val rail = currentRail()
    private val engine = PullTabEngine(metrics, rail, placement)
    private val retractPeek = Runnable {
        engine.onTimeout(SystemClock.uptimeMillis())
        sync()
    }

    private var view = createView()
    private var params = createParams(engine.windowX, engine.windowY)
    private var retiringView: View? = null
    private var attached = false
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    private var shownPhase = PullTabPhase.REST
    private var slide: ValueAnimator? = null
    private var slideFromX = 0
    private var slideFromY = 0
    private var slideFraction = 1f

    val placement: PillPlacement get() = engine.placement

    fun attach(): Boolean {
        attached = addView()
        return attached
    }

    fun detach() {
        if (!attached) return
        attached = false
        handler.removeCallbacksAndMessages(null)
        cancelSlide()
        removeRetiringView()
        removeView(view)
    }

    fun matchesDisplay(): Boolean = currentRail() == rail && currentMetrics() == metrics

    private fun currentMetrics() = PullTabMetrics.fromDensity(
        density = context.resources.displayMetrics.density,
        touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
    )

    private fun currentRail(): TabRail {
        val windowMetrics = manager.currentWindowMetrics
        val insets = windowMetrics.windowInsets.getInsetsIgnoringVisibility(
            WindowInsets.Type.systemBars() or
                WindowInsets.Type.displayCutout() or
                WindowInsets.Type.mandatorySystemGestures(),
        )
        val bounds = windowMetrics.bounds
        return TabRail(
            left = insets.left,
            top = insets.top,
            right = bounds.width() - insets.right,
            bottom = bounds.height() - insets.bottom,
            displayWidth = bounds.width(),
        )
    }

    private fun createView(): PullTabView = PullTabView(context, metrics, engine.side).apply {
        doOnAttach { if (it === view) updateVisibleRegion() }
        contentDescription = "Restore Farra"
        isClickable = true
        setOnTouchListener { touched, event -> onTouch(touched, event) }
        ViewCompat.replaceAccessibilityAction(this, AccessibilityActionCompat.ACTION_CLICK, "Restore Farra") { _, _ ->
            onAction(PullTabAction.RESTORE)
            true
        }
        ViewCompat.addAccessibilityAction(this, "Quit Farra") { _, _ ->
            onAction(PullTabAction.QUIT)
            true
        }
    }

    private fun createParams(x: Int, y: Int) = WindowManager.LayoutParams(
        metrics.windowWidth,
        metrics.windowHeight,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        this.x = x
        this.y = y
        title = "FarraRestorePill"
        fitInsetsTypes = 0
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) setCanPlayMoveAnimation(false)
    }

    private fun onTouch(touched: View, event: MotionEvent): Boolean {
        val index = event.actionIndex
        var action: PullTabAction? = null
        when (event.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> engine.onOutsideTouch()

            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                engine.onDown(event.rawX, event.rawY, event.eventTime)
            }

            MotionEvent.ACTION_MOVE -> {
                val active = event.findPointerIndex(activePointerId)
                if (active < 0) return true
                engine.onMove(event.getRawX(active), event.getRawY(active), event.eventTime)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(index) != activePointerId) return true
                activePointerId = MotionEvent.INVALID_POINTER_ID
                action = engine.onUp(event.getRawX(index), event.getRawY(index), event.eventTime)
                if (engine.phase == PullTabPhase.PEEK) touched.performClick()
            }

            MotionEvent.ACTION_CANCEL -> {
                activePointerId = MotionEvent.INVALID_POINTER_ID
                engine.onCancel()
            }

            else -> return true
        }
        sync()
        action?.let(onAction)
        return true
    }

    private fun sync() {
        if (!attached) return
        handler.removeCallbacks(retractPeek)
        engine.peekDeadlineMs?.let { handler.postAtTime(retractPeek, it) }
        if (engine.side != view.side && !redock()) return
        if (engine.phase != shownPhase) {
            shownPhase = engine.phase
            startSlide()
        }
        render()
    }

    private fun redock(): Boolean {
        val oldView = view
        val tabLeft = params.x + metrics.tabRect(oldView.side).left
        removeRetiringView()
        view = createView()
        params = createParams(tabLeft - metrics.tabRect(engine.side).left, params.y)
        oldView.setOnTouchListener(null)
        if (!addView()) {
            view = oldView
            detach()
            return false
        }
        retiringView = oldView
        view.viewTreeObserver.registerFrameCommitCallback { handler.post(::removeRetiringView) }
        return true
    }

    private fun startSlide() {
        cancelSlide()
        slideFromX = params.x
        slideFromY = params.y
        slideFraction = 0f
        val following = engine.phase == PullTabPhase.PULL || engine.phase == PullTabPhase.CARRY
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (following) FOLLOW_MS else SETTLE_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                slideFraction = it.animatedValue as Float
                render()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (slide === animation) {
                        slide = null
                        removeRetiringView()
                        render()
                    }
                }
            })
        }
        slide = animator
        animator.start()
    }

    private fun cancelSlide() {
        val running = slide
        slide = null
        running?.cancel()
    }

    private fun render() {
        if (!attached) return
        view.look = lookFor(engine.phase)
        val x = slideFromX + ((engine.windowX - slideFromX) * slideFraction).roundToInt()
        val y = slideFromY + ((engine.windowY - slideFromY) * slideFraction).roundToInt()
        if (x == params.x && y == params.y) return
        params.x = x
        params.y = y
        updateVisibleRegion()
        try {
            manager.updateViewLayout(view, params)
        } catch (_: RuntimeException) {
        }
    }

    private fun lookFor(phase: PullTabPhase): PullTabLook {
        val drawer = when (phase) {
            PullTabPhase.PULL -> PullTabDrawer.PULL
            PullTabPhase.PEEK, PullTabPhase.PEEK_PRESS -> PullTabDrawer.PEEK
            PullTabPhase.CARRY -> PullTabDrawer.NONE
            PullTabPhase.REST, PullTabPhase.PRESS -> if (slide == null) PullTabDrawer.NONE else view.look.drawer
        }
        return PullTabLook(
            drawer = drawer,
            armed = engine.armed,
            pressedKey = engine.pressedKey,
            active = phase != PullTabPhase.REST,
            undocked = phase == PullTabPhase.CARRY,
        )
    }

    private fun updateVisibleRegion() {
        val visible = rail.visibleRect(params.x, metrics)?.let { Rect(it.left, it.top, it.right, it.bottom) } ?: Rect()
        view.systemGestureExclusionRects = listOf(visible)
        if (rail.hasSideInsets) {
            view.clipBounds = visible
            view.rootSurfaceControl?.setTouchableRegion(Region(visible))
        }
    }

    private fun addView(): Boolean = try {
        updateVisibleRegion()
        manager.addView(view, params)
        true
    } catch (_: RuntimeException) {
        false
    }

    private fun removeRetiringView() {
        retiringView?.let(::removeView)
        retiringView = null
    }

    private fun removeView(target: View) {
        try {
            manager.removeViewImmediate(target)
        } catch (_: RuntimeException) {
        }
    }

    private companion object {
        const val FOLLOW_MS = 90L
        const val SETTLE_MS = 200L
    }
}
