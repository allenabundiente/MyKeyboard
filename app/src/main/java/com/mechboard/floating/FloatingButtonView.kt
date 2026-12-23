package com.mechboard.floating

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import kotlin.math.min

/**
 * Semi-transparent floating button, like an assistive touch button.
 * It draws with one Canvas and has no background animation loop.
 * A key press (or tap) gives a short pushed scale animation.
 */
class FloatingButtonView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Float): Float = value * density

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55000000.toInt() }
    private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x991C2233.toInt() }
    private val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22FFFFFF }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCCFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x4D7FE7E0
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
    }
    private val glyphStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFEAF7FF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = dp(1.8f)
        strokeCap = Paint.Cap.ROUND
    }
    private val glyphFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEAF7FF.toInt() }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF5FBFF.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val rect = RectF()

    private var label: String = ""
    private var sticky = false
    private var pressScale = 1f
    private var animator: ValueAnimator? = null

    private val hideLabel = Runnable {
        if (!sticky) {
            label = ""
            invalidate()
        }
    }

    init {
        contentDescription = "MechBoard floating button. Tap for shortcuts."
        isClickable = true
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    /** Shows a pressed key label for a short time with a pushed animation. */
    fun showKey(text: String) {
        val clean = text.trim().take(MAX_LABEL)
        if (clean.isEmpty()) return
        label = clean
        sticky = false
        labelPaint.textSize = labelSizeFor(clean.length)
        removeCallbacks(hideLabel)
        postDelayed(hideLabel, LABEL_MS)
        pulse()
        invalidate()
    }

    /** Shows a status label such as LISTEN until it is replaced. */
    fun showSticky(text: String) {
        val clean = text.trim().take(MAX_LABEL)
        if (clean.isEmpty()) return
        label = clean
        sticky = true
        labelPaint.textSize = labelSizeFor(clean.length)
        removeCallbacks(hideLabel)
        invalidate()
    }

    fun clearLabel() {
        label = ""
        sticky = false
        removeCallbacks(hideLabel)
        invalidate()
    }

    /** Small pushed animation for a button tap. */
    fun tapPulse() {
        pulse()
    }

    private fun pulse() {
        animator?.cancel()
        val next = ValueAnimator.ofFloat(1f, 0.86f, 1f)
        next.duration = PULSE_MS
        next.addUpdateListener { anim ->
            pressScale = anim.animatedValue as Float
            invalidate()
        }
        animator = next
        next.start()
    }

    private fun labelSizeFor(length: Int): Float = when {
        length <= 1 -> dp(27f)
        length == 2 -> dp(21f)
        length == 3 -> dp(17f)
        length <= 5 -> dp(13f)
        else -> dp(10.5f)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val radius = min(w, h) / 2f - dp(1.5f)
        canvas.save()
        canvas.scale(pressScale, pressScale, cx, cy)
        canvas.drawCircle(cx, cy + dp(2f), radius, shadowPaint)
        canvas.drawCircle(cx, cy, radius, facePaint)
        rect.set(cx - radius * 0.72f, cy - radius * 0.72f, cx + radius * 0.72f, cy + radius * 0.1f)
        canvas.drawOval(rect, glossPaint)
        canvas.drawCircle(cx, cy, radius, ringPaint)
        canvas.drawCircle(cx, cy, radius * 0.86f, accentPaint)
        if (label.isEmpty()) drawKeyboardGlyph(canvas, cx, cy, radius) else drawLabel(canvas, cx, cy, radius)
        canvas.restore()
    }

    private fun drawKeyboardGlyph(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val gw = radius * 0.58f
        val gh = radius * 0.42f
        rect.set(cx - gw, cy - gh, cx + gw, cy + gh)
        val corner = gw * 0.3f
        canvas.drawRoundRect(rect, corner, corner, glyphStroke)
        val dotY = cy - gh * 0.22f
        val dotR = gw * 0.085f
        for (i in -1..1) canvas.drawCircle(cx + i * gw * 0.42f, dotY, dotR, glyphFill)
        val barY = cy + gh * 0.36f
        canvas.drawLine(cx - gw * 0.42f, barY, cx + gw * 0.42f, barY, glyphStroke)
    }

    private fun drawLabel(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val maxWidth = radius * 1.5f
        val measured = labelPaint.measureText(label)
        if (measured > maxWidth && measured > 0f) {
            labelPaint.textSize = labelPaint.textSize * (maxWidth / measured)
        }
        val fm = labelPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, cx, baseline, labelPaint)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        removeCallbacks(hideLabel)
        super.onDetachedFromWindow()
    }

    private companion object {
        const val MAX_LABEL = 9
        const val LABEL_MS = 900L
        const val PULSE_MS = 170L
    }
}
