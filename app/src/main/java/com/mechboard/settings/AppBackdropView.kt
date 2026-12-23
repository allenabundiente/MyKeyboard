package com.mechboard.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * Static liquid glass backdrop for the settings screen.
 * It draws a color gradient, soft color glows and an optional blurred user image.
 * The backdrop is drawn once into a cache bitmap. It has no animation, so it
 * cannot slow down or block app loading. No typed text is drawn or stored.
 */
class AppBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var theme: AppUiTheme = AppUiThemes.byId(null)
    private var image: Bitmap? = null
    private val backdropPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val veilPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaintA = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaintB = Paint(Paint.ANTI_ALIAS_FLAG)
    private val drawRect = Rect()
    private var glowRadiusPx = 1f
    private var cache: Bitmap? = null
    private var cacheDirty = true

    fun setTheme(newTheme: AppUiTheme, background: Bitmap?) {
        theme = newTheme
        image = background
        cacheDirty = true
        rebuildShaders()
        invalidate()
    }

    fun setBackgroundBitmap(background: Bitmap?) {
        image = background
        cacheDirty = true
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        glowRadiusPx = (maxOf(w, h).coerceAtLeast(1)) * 0.62f
        rebuildShaders()
        cacheDirty = true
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

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cache?.recycle()
        cache = null
        cacheDirty = true
    }

    override fun onDraw(canvas: Canvas) {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        if (cacheDirty || cache == null || cache?.isRecycled == true) {
            cache?.recycle()
            cache = buildCache(w, h)
            cacheDirty = false
        }
        val cached = cache
        if (cached != null && !cached.isRecycled) {
            canvas.drawBitmap(cached, 0f, 0f, null)
            return
        }
        drawScene(canvas, w, h)
    }

    /** Draws the fixed backdrop once into a bitmap. Falls back to direct draw on error. */
    private fun buildCache(w: Int, h: Int): Bitmap? {
        return try {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
                drawScene(Canvas(bmp), w, h)
            }
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun drawScene(canvas: Canvas, w: Int, h: Int) {
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), backdropPaint)

        val bmp = image
        if (bmp != null && !bmp.isRecycled) {
            centerCrop(bmp, w, h, drawRect)
            imagePaint.alpha = 210
            canvas.drawBitmap(bmp, null, drawRect, imagePaint)
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), veilPaint)
        }

        drawGlow(canvas, glowPaintA, w * 0.22f, h * 0.16f)
        drawGlow(canvas, glowPaintB, w * 0.82f, h * 0.74f)
        drawGlow(canvas, glowPaintA, w * 0.50f, h * 0.46f)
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
