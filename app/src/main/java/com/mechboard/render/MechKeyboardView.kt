package com.mechboard.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.SparseIntArray
import android.view.MotionEvent
import android.view.View
import com.mechboard.input.ShiftState
import com.mechboard.layout.BuiltinLayouts
import com.mechboard.layout.KeyAction
import com.mechboard.layout.KeySpec
import com.mechboard.layout.Layer
import com.mechboard.layout.LayerSpec
import com.mechboard.layout.LayoutConfig
import com.mechboard.layout.LayoutEngine
import com.mechboard.layout.LayoutResult
import com.mechboard.layout.Limits
import kotlin.math.abs

/**
 * Flat Canvas keyboard view.
 *
 * Performance rule: onDraw() allocates nothing. All rectangles, colors, labels and
 * text sizes are prepared outside onDraw, in flat arrays.
 *
 * Touch rule: a key fires on ACTION_DOWN (not on release), so fast two-thumb typing
 * keeps the exact event order and never drops letters.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class MechKeyboardView(context: Context) : View(context) {

    interface Listener {
        fun onKeyDown(key: KeySpec)
        fun onKeyUp(key: KeySpec)
    }

    var listener: Listener? = null

    private val engine = LayoutEngine()
    private var config: LayoutConfig = BuiltinLayouts.defaultConfig
    private var layerSpec: LayerSpec = BuiltinLayouts.layer(Layer.LETTERS)
    private var result: LayoutResult? = null
    private var splitMode: Boolean = false
    private var theme: ThemePalette = BuiltinTheme.default
    private var shiftState: ShiftState = ShiftState.OFF
    private var enterLabel: String = "Enter"

    private val density = resources.displayMetrics.density
    private val paddingPx = PADDING_DP * density
    private var maxTravelPx = theme.pressTravelDp * density
    private var cornerRadiusPx = theme.keyCornerRadiusDp * density
    private var borderWidthPx = theme.chassisBorderWidthDp * density
    private val ledWidthPx = 13f * density
    private val ledHeightPx = 3.5f * density
    private val ledInsetPx = 5f * density

    private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val skirtPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ledPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val scratch = RectF()
    private val borderRect = RectF()

    // Flat per-key arrays. Index 0 until keyCount.
    private var keyCount = 0
    private var specs: Array<KeySpec?> = emptyArray()
    private var kl = FloatArray(0)
    private var kt = FloatArray(0)
    private var kr = FloatArray(0)
    private var kb = FloatArray(0)
    private var labels: Array<String?> = emptyArray()
    private var textSizes = FloatArray(0)
    private var faceColors = IntArray(0)
    private var skirtColors = IntArray(0)
    private var textColors = IntArray(0)
    private var pressedCount = IntArray(0)
    private var anim = FloatArray(0)
    private var shiftIndices = IntArray(0)
    private var shiftIndexCount = 0
    private val pointerKeys = SparseIntArray()

    init {
        borderPaint.strokeWidth = borderWidthPx
    }

    fun setThemePalette(newTheme: ThemePalette) {
        theme = newTheme
        maxTravelPx = newTheme.pressTravelDp * density
        cornerRadiusPx = newTheme.keyCornerRadiusDp * density
        borderWidthPx = newTheme.chassisBorderWidthDp * density
        borderPaint.strokeWidth = borderWidthPx
        updateBorderRect()
        applyColors()
        updateLabels()
        invalidate()
    }

    fun setLayoutConfig(newConfig: LayoutConfig) {
        config = newConfig
        recomputeLayout()
        invalidate()
    }

    fun setLayer(newLayer: LayerSpec) {
        layerSpec = newLayer
        recomputeLayout()
        invalidate()
    }

    fun setSplitMode(split: Boolean) {
        if (splitMode == split) return
        splitMode = split
        recomputeLayout()
        invalidate()
    }

    fun setShiftState(state: ShiftState) {
        if (shiftState == state) return
        shiftState = state
        applyColors()
        updateLabels()
        invalidate()
    }

    fun setEnterLabel(label: String) {
        if (enterLabel == label) return
        enterLabel = label
        updateLabels()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val rowCount = layerSpec.rows.size.coerceAtLeast(1)
        val rowGap = Limits.rowGapDp(config.rowGapDp)
        val desiredHeight = ((rowCount * KEY_ROW_DP + (rowCount - 1) * rowGap + PADDING_DP * 2f) * density).toInt() + 1
        val height = resolveSize(desiredHeight, heightMeasureSpec)
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateBorderRect()
        recomputeLayout()
    }

    private fun updateBorderRect() {
        val half = borderWidthPx / 2f
        borderRect.set(half, half, width - half, height - half)
    }

    private fun recomputeLayout() {
        if (width <= 0 || height <= 0) return
        val computed = engine.compute(
            layerSpec,
            if (splitMode) LayoutConfig.MODE_SPLIT else LayoutConfig.MODE_WHOLE,
            config,
            width.toFloat(),
            height.toFloat(),
            density,
            paddingPx
        )
        result = computed
        applyLayout(computed)
    }

    private fun applyLayout(computed: LayoutResult) {
        val placed = computed.placed
        val n = placed.size
        keyCount = n
        specs = Array(n) { placed[it].spec }
        kl = FloatArray(n)
        kt = FloatArray(n)
        kr = FloatArray(n)
        kb = FloatArray(n)
        for (i in 0 until n) {
            val r = placed[i].rect
            kl[i] = r.left
            kt[i] = r.top
            kr[i] = r.right
            kb[i] = r.bottom
        }
        faceColors = IntArray(n)
        skirtColors = IntArray(n)
        textColors = IntArray(n)
        labels = arrayOfNulls(n)
        textSizes = FloatArray(n)
        pressedCount = IntArray(n)
        anim = FloatArray(n)
        shiftIndices = IntArray(n)
        var sCount = 0
        for (i in 0 until n) {
            if (specs[i]!!.action == KeyAction.SHIFT) shiftIndices[sCount++] = i
        }
        shiftIndexCount = sCount
        pointerKeys.clear()
        applyColors()
        updateLabels()
    }

    private fun applyColors() {
        if (keyCount == 0) return
        for (i in 0 until keyCount) {
            val spec = specs[i]!!
            val c = theme.colorsFor(spec.id, spec.category)
            faceColors[i] = c.face
            skirtColors[i] = c.skirt
            textColors[i] = c.text
        }
        val active = when (shiftState) {
            ShiftState.OFF -> null
            ShiftState.ONE_SHOT -> theme.shiftOneShot
            ShiftState.CAPS_LOCK -> theme.shiftCapsLock
        }
        if (active != null) {
            for (j in 0 until shiftIndexCount) {
                val i = shiftIndices[j]
                faceColors[i] = active.face
                skirtColors[i] = active.skirt
                textColors[i] = active.text
            }
        }
    }

    private fun updateLabels() {
        if (keyCount == 0) return
        val inset = 8f * density
        val minText = 9f * density
        for (i in 0 until keyCount) {
            val spec = specs[i]!!
            val label = when (spec.action) {
                KeyAction.SHIFT -> if (shiftState == ShiftState.CAPS_LOCK) "CAPS" else "SHIFT"
                KeyAction.ENTER -> enterLabel
                else -> spec.label
            }
            labels[i] = label
            val keyW = kr[i] - kl[i]
            val keyH = kb[i] - kt[i]
            val len = label.length.coerceAtLeast(1)
            val base = keyH * 0.34f
            val byWidth = (keyW - inset) / (len * 0.62f)
            textSizes[i] = base.coerceAtMost(byWidth).coerceAtLeast(minText)
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(theme.chassisBg)
        if (keyCount == 0) return

        if (borderWidthPx > 0f) {
            borderPaint.color = theme.chassisBorder
            canvas.drawRoundRect(borderRect, cornerRadiusPx, cornerRadiusPx, borderPaint)
        }

        var needsFrame = false
        val faceRise = -maxTravelPx
        for (i in 0 until keyCount) {
            val target = if (pressedCount[i] > 0) 1f else 0f
            val cur = anim[i]
            var next = cur + (target - cur) * 0.45f
            if (abs(next - target) > 0.01f) {
                anim[i] = next
                needsFrame = true
            } else {
                next = target
                anim[i] = target
            }
            val travel = maxTravelPx * next

            // 1. Skirt (dark bottom bevel), fixed in place.
            skirtPaint.color = skirtColors[i]
            scratch.set(kl[i], kt[i], kr[i], kb[i])
            canvas.drawRoundRect(scratch, cornerRadiusPx, cornerRadiusPx, skirtPaint)

            // 2. Keycap face, moves down by travel when pressed.
            val offset = faceRise + travel
            scratch.set(kl[i], kt[i] + offset, kr[i], kb[i] + offset)
            facePaint.color = faceColors[i]
            canvas.drawRoundRect(scratch, cornerRadiusPx, cornerRadiusPx, facePaint)

            // 3. Monospace legend.
            val label = labels[i]
            if (label != null && label.isNotEmpty()) {
                textPaint.color = textColors[i]
                textPaint.textSize = textSizes[i]
                val baseline = scratch.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f
                canvas.drawText(label, scratch.centerX(), baseline, textPaint)
            }
        }

        // LED on the shift key: teal = one-shot, amber = caps lock.
        if (shiftIndexCount > 0 && shiftState != ShiftState.OFF) {
            ledPaint.color = if (shiftState == ShiftState.CAPS_LOCK) theme.ledCapsLock else theme.ledOneShot
            val radius = ledHeightPx * 0.5f
            for (j in 0 until shiftIndexCount) {
                val i = shiftIndices[j]
                val travel = maxTravelPx * anim[i]
                val right = kr[i] - ledInsetPx
                val top = kt[i] + faceRise + travel + ledInsetPx
                scratch.set(right - ledWidthPx, top, right, top + ledHeightPx)
                canvas.drawRoundRect(scratch, radius, radius, ledPaint)
            }
        }

        if (needsFrame) postInvalidateOnAnimation()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                val pid = event.getPointerId(idx)
                val res = result
                if (res != null) {
                    val keyIdx = engine.hitTest(res, event.getX(idx), event.getY(idx))
                    if (keyIdx in 0 until keyCount) {
                        pointerKeys.put(pid, keyIdx)
                        pressedCount[keyIdx]++
                        invalidate()
                        listener?.onKeyDown(specs[keyIdx]!!)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                releasePointer(event.getPointerId(event.actionIndex))
            }
            MotionEvent.ACTION_CANCEL -> {
                for (i in 0 until pointerKeys.size()) {
                    val keyIdx = pointerKeys.valueAt(i)
                    if (keyIdx in 0 until keyCount && pressedCount[keyIdx] > 0) {
                        pressedCount[keyIdx]--
                        if (pressedCount[keyIdx] == 0) listener?.onKeyUp(specs[keyIdx]!!)
                    }
                }
                pointerKeys.clear()
                invalidate()
            }
        }
        return true
    }

    private fun releasePointer(pid: Int) {
        val keyIdx = pointerKeys.get(pid, -1)
        if (keyIdx < 0) return
        pointerKeys.delete(pid)
        if (keyIdx < keyCount) {
            if (pressedCount[keyIdx] > 0) pressedCount[keyIdx]--
            if (pressedCount[keyIdx] == 0) listener?.onKeyUp(specs[keyIdx]!!)
        }
        invalidate()
    }

    companion object {
        const val KEY_ROW_DP = 52f
        const val PADDING_DP = 7f
    }
}
