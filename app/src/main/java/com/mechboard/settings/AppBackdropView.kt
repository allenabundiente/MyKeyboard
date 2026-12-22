package com.mechboard.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated liquid glass backdrop for the settings screen.
 * It draws a color gradient, soft moving color blobs and an optional blurred
 * user image. No typed text is drawn or stored.
 */
class AppBackdropView(context: Context) : View(context) {

    private var theme: AppUiTheme = AppUiThemes.byId(null)
    private var image: Bitmap? = null
    private val backdropPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val veilPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaintA = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaintB = Paint(Paint.ANTI_ALIAS_FLAG)
    private val drawRect = Rect()
    private var glowRadiusPx = 1f
    private var animate = false

    fun setTheme(newTheme: AppUiTheme, background: Bitmap?) {
        theme = newTheme
        image = background
        rebuildShaders()
        invalidate()
    }

    fun setBackgroundBitmap(background: Bitmap?) {
        image = background
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        glowRadiusPx = (maxOf(w, h).coerceAtLeast(1)) * 0.62f
        rebuildShaders()
    }

    private fun rebuildShaders() {
        val h = height.coerceAtLeast(1)
        backdropPaint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(theme.bgTop, theme.bgBottom),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        veilPaint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(AppGlass.withAlpha(theme.bgTop, 90), AppGlass.withAlpha(theme.bgBottom, 190)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        val r = glowRadiusPx.coerceAtLeast(1f)
        glowPaintA.shader = RadialGradient(
            0f, 0f, r,
            intArrayOf(AppGlass.withAlpha(theme.glowA, 120), AppGlass.withAlpha(theme.glowA, 0)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        glowPaintB.shader = RadialGradient(
            0f, 0f, r,
            intArrayOf(AppGlass.withAlpha(theme.glowB, 110), AppGlass.withAlpha(theme.glowB, 0)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animate = true
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        animate = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), backdropPaint)

        val bmp = image
        if (bmp != null && !bmp.isRecycled) {
            centerCrop(bmp, w, h, drawRect)
            imagePaint.alpha = 210
            canvas.drawBitmap(bmp, null, drawRect, imagePaint)
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), veilPaint)
        }

        val angle = (SystemClock.uptimeMillis() % 14000L) / 14000f * 6.2831855f
        drawGlow(canvas, glowPaintA, w * (0.22f + 0.10f * sin(angle)), h * (0.16f + 0.05f * cos(angle)))
        drawGlow(canvas, glowPaintB, w * (0.82f + 0.10f * cos(angle * 0.8f)), h * (0.74f + 0.08f * sin(angle * 0.9f)))
        drawGlow(canvas, glowPaintA, w * (0.50f + 0.16f * sin(angle * 0.6f)), h * (0.46f + 0.10f * cos(angle * 0.7f)))

        if (animate) postInvalidateOnAnimation()
    }

    private fun drawGlow(canvas: Canvas, paint: Paint, cx: Float, cy: Float) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.drawCircle(0f, 0f, glowRadiusPx, paint)
        canvas.restore()
    }

    private fun centerCrop(bmp: Bitmap, viewW: Int, viewH: Int, out: Rect) {
        val bw = bmp.width.coerceAtLeast(1)
        val bh = bmp.height.coerceAtLeast(1)
        val scale = maxOf(viewW.toFloat() / bw, viewH.toFloat() / bh)
        val dw = (bw * scale).toInt()
        val dh = (bh * scale).toInt()
        val left = (viewW - dw) / 2
        val top = (viewH - dh) / 2
        out.set(left, top, left + dw, top + dh)
    }
}
