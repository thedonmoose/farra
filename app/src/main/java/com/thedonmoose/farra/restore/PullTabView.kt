package com.thedonmoose.farra.restore

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import kotlin.math.max

internal enum class PullTabDrawer { NONE, PULL, PEEK }

internal data class PullTabLook(
    val drawer: PullTabDrawer = PullTabDrawer.NONE,
    val armed: Boolean = false,
    val pressedKey: PeekKey? = null,
    val active: Boolean = false,
    val undocked: Boolean = false,
)

@SuppressLint("ViewConstructor")
internal class PullTabView(
    context: Context,
    private val metrics: PullTabMetrics,
    val side: DockSide,
) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val tab = metrics.tabRect(side)
    private val path = Path()
    private val radii = FloatArray(8)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = OUTLINE
        setShadowLayer(dp(3.5f), 0f, dp(2f), SHADOW)
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        textSize = dp(12f)
        letterSpacing = 0.06f
    }
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(2.2f)
    }

    private val capShader = vertical(tab.top, tab.bottom, CAP_TOP, CAP, CAP_BOTTOM)
    private val keyTop = metrics.pullKeyRect(side).top
    private val keyBottom = metrics.pullKeyRect(side).bottom
    private val keyShader = vertical(keyTop, keyBottom, CAP_TOP, CAP, CAP_BOTTOM)
    private val hotShader = vertical(keyTop, keyBottom, ORANGE_TOP, ORANGE, ORANGE_BOTTOM)
    private val quitShader = vertical(keyTop, keyBottom, QUIT_TOP, QUIT, QUIT_BOTTOM)

    var look = PullTabLook()
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(metrics.windowWidth, metrics.windowHeight)

    override fun onDraw(canvas: Canvas) {
        if (look.drawer != PullTabDrawer.NONE) drawDrawer(canvas)
        drawTab(canvas)
    }

    private fun drawDrawer(canvas: Canvas) {
        val rect = metrics.drawerRect(side)
        val left = rect.left.toFloat()
        val right = rect.right.toFloat()
        val top = rect.top.toFloat()
        val bottom = rect.bottom.toFloat()
        canvas.drawRect(left, top, right, bottom, shadow)
        fill.shader = null
        fill.color = CHASSIS
        canvas.drawRect(left, top + dp(1f), right, bottom - dp(1f), fill)
        stroke.color = RIM_DIM
        canvas.drawLine(left, top + dp(1.5f), right, top + dp(1.5f), stroke)
        canvas.drawLine(left, bottom - dp(1.5f), right, bottom - dp(1.5f), stroke)
        fill.color = WELL
        canvas.drawRect(left, top + dp(3f), right, bottom - dp(3f), fill)

        if (look.drawer == PullTabDrawer.PULL) {
            drawRestoreKey(canvas, metrics.pullKeyRect(side), hot = look.armed, pressed = false)
        } else {
            val restorePressed = look.pressedKey == PeekKey.RESTORE
            drawRestoreKey(canvas, metrics.peekKeyRect(side, PeekKey.RESTORE), hot = true, pressed = restorePressed)
            drawQuitKey(canvas, metrics.peekKeyRect(side, PeekKey.QUIT), pressed = look.pressedKey == PeekKey.QUIT)
        }
    }

    private fun drawRestoreKey(canvas: Canvas, rect: TabRect, hot: Boolean, pressed: Boolean) {
        val sink = drawKeyCap(canvas, rect, if (hot) hotShader else keyShader, if (hot) ORANGE_RIM else RIM, pressed)
        label.color = if (hot) INK_ON_HOT else INK
        val baseline = rect.centerY - (label.ascent() + label.descent()) / 2f - dp(1f) + sink
        canvas.drawText("FARRA", rect.centerX, baseline, label)
    }

    private fun drawQuitKey(canvas: Canvas, rect: TabRect, pressed: Boolean) {
        val sink = drawKeyCap(canvas, rect, if (pressed) quitShader else keyShader, if (pressed) QUIT_RIM else RIM, pressed)
        glyph.color = if (pressed) INK else QUIT_TOP
        val arm = dp(5f)
        val x = rect.centerX
        val y = rect.centerY - dp(1f) + sink
        canvas.drawLine(x - arm, y - arm, x + arm, y + arm, glyph)
        canvas.drawLine(x - arm, y + arm, x + arm, y - arm, glyph)
    }

    private fun drawKeyCap(canvas: Canvas, rect: TabRect, shader: Shader, rim: Int, pressed: Boolean): Float {
        val sink = if (pressed) dp(2f) else 0f
        val left = rect.left.toFloat()
        val top = rect.top.toFloat()
        val right = rect.right.toFloat()
        val bottom = rect.bottom.toFloat()
        fill.shader = null
        fill.color = OUTLINE
        canvas.drawRoundRect(left, top, right, bottom, dp(6f), dp(6f), fill)
        val capTop = top + dp(0.5f) + sink
        val capBottom = bottom - dp(3f) + sink
        fill.shader = shader
        canvas.drawRoundRect(left + dp(0.5f), capTop, right - dp(0.5f), capBottom, dp(5.5f), dp(5.5f), fill)
        stroke.color = rim
        canvas.drawRoundRect(left + dp(1f), capTop + dp(0.5f), right - dp(1f), capBottom - dp(0.5f), dp(5f), dp(5f), stroke)
        return sink
    }

    private fun drawTab(canvas: Canvas) {
        canvas.drawPath(tabPath(inset = 0f), shadow)
        fill.shader = capShader
        canvas.drawPath(tabPath(inset = dp(1f)), fill)
        stroke.color = if (look.active) ORANGE else RIM
        canvas.drawPath(tabPath(inset = dp(1.5f)), stroke)

        val centerX = tab.centerX
        val centerY = tab.centerY
        val gripHalf = dp(3f)
        for (offset in GRIP_OFFSETS_DP) {
            val y = centerY + dp(offset)
            stroke.color = OUTLINE
            canvas.drawLine(centerX - gripHalf, y, centerX + gripHalf, y, stroke)
            stroke.color = GRIP_LIGHT
            canvas.drawLine(centerX - gripHalf, y + dp(1f), centerX + gripHalf, y + dp(1f), stroke)
        }

        fill.shader = null
        fill.color = OUTLINE
        canvas.drawRoundRect(
            centerX - dp(2.5f), centerY - dp(11f), centerX + dp(2.5f), centerY + dp(11f), dp(1.8f), dp(1.8f), fill,
        )
        fill.color = ORANGE
        canvas.drawRoundRect(
            centerX - dp(1.75f), centerY - dp(10.25f), centerX + dp(1.75f), centerY + dp(10.25f), dp(1.4f), dp(1.4f), fill,
        )
    }

    private fun tabPath(inset: Float): Path {
        val inner = max(0f, dp(6f) - inset)
        val outer = if (look.undocked) inner else 0f
        val leftRadius = if (side == DockSide.RIGHT) inner else outer
        val rightRadius = if (side == DockSide.RIGHT) outer else inner
        radii.fill(leftRadius)
        radii.fill(rightRadius, 2, 6)
        path.rewind()
        path.addRoundRect(
            tab.left + inset, tab.top + inset, tab.right - inset, tab.bottom - inset, radii, Path.Direction.CW,
        )
        return path
    }

    private val TabRect.centerX: Float get() = (left + right) / 2f
    private val TabRect.centerY: Float get() = (top + bottom) / 2f

    private fun dp(value: Float) = value * density

    private fun vertical(top: Int, bottom: Int, vararg colors: Int) =
        LinearGradient(0f, top.toFloat(), 0f, bottom.toFloat(), colors, null, Shader.TileMode.CLAMP)

    private companion object {
        val GRIP_OFFSETS_DP = floatArrayOf(-25f, -21f, -17f, 16f, 20f, 24f)
        val OUTLINE = Color.parseColor("#08090B")
        val SHADOW = Color.parseColor("#6B000000")
        val CHASSIS = Color.parseColor("#141517")
        val WELL = Color.parseColor("#1C1E22")
        val CAP_TOP = Color.parseColor("#343841")
        val CAP = Color.parseColor("#24272C")
        val CAP_BOTTOM = Color.parseColor("#1F2227")
        val RIM = Color.parseColor("#858A95")
        val RIM_DIM = Color.parseColor("#5A5F69")
        val GRIP_LIGHT = Color.parseColor("#6D727D")
        val INK = Color.parseColor("#ECEAE4")
        val INK_ON_HOT = Color.parseColor("#111214")
        val ORANGE_TOP = Color.parseColor("#FF661A")
        val ORANGE = Color.parseColor("#FF5500")
        val ORANGE_BOTTOM = Color.parseColor("#D94800")
        val ORANGE_RIM = Color.parseColor("#FFB48C")
        val QUIT_TOP = Color.parseColor("#F05252")
        val QUIT = Color.parseColor("#EF4444")
        val QUIT_BOTTOM = Color.parseColor("#C22F2F")
        val QUIT_RIM = Color.parseColor("#FFB3B3")
    }
}
