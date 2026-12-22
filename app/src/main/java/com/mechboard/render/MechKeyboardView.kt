package com.mechboard.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.SparseArray
import android.util.SparseIntArray
import android.util.SparseLongArray
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.mechboard.input.ShiftState
import com.mechboard.layout.BuiltinLayouts
import com.mechboard.layout.KeyAction
import com.mechboard.layout.KeySpec
import com.mechboard.layout.LayerSpec
import com.mechboard.layout.LayoutConfig
import com.mechboard.layout.LayoutEngine
import com.mechboard.layout.LayoutResult
import com.mechboard.layout.Limits
import kotlin.math.abs

/**
 * Flat Canvas keyboard view.
 *
 * Performance rule: onDraw() allocates nothing. All rectangles, colors, labels,
 * text sizes and popup cells are prepared outside onDraw, in flat arrays.
 *
 * Touch rule: a key fires on ACTION_DOWN (not on release), so fast two-thumb typing
 * keeps the exact event order and never drops letters.
 *
 * Long press: holding a key with alternates opens an accent popup. Slide to pick
 * an alternate and lift to type it. The base character is replaced on commit.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class MechKeyboardView(context: Context) : View(context) {

    interface Listener {
        fun onKeyDown(key: KeySpec)
        fun onKeyUp(key: KeySpec)

        /** Returns the alternates to show for a long press, or an empty list for none. */
        fun onKeyLongPress(key: KeySpec): List<String> = emptyList()

        /** Called when the user lifts the finger on an alternate in the popup. */
        fun onAlternateSelected(key: KeySpec, text: String) {}

        /** Called when the accent popup opens or its selection moves. */
        fun onPopupTick() {}

        /** Called when the user slides on a space key: -1 left, +1 right. */
        fun onSpaceSlide(direction: Int) {}
    }

    var listener: Listener? = null

    private val engine = LayoutEngine()
    private var config: LayoutConfig = BuiltinLayouts.defaultConfig
    private var layerSpec: LayerSpec = BuiltinLayouts.layer(com.mechboard.layout.Layer.LETTERS)
    private var result: LayoutResult? = null
    private var keyboardMode: String = LayoutConfig.MODE_WHOLE
    private var panelLeft: Float = 0f
    private var panelRight: Float = 0f
    private var rowHeightDp: Float = KEY_ROW_DP
    private var insetLeft: Int = 0
    private var insetRight: Int = 0
    private var insetBottom: Int = 0
    private var oneHanded: String = "off"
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
    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val popupBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val popupSelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val popupBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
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
    private var animVel = FloatArray(0)
    private var shiftIndices = IntArray(0)
    private var shiftIndexCount = 0
    private val pointerKeys = SparseIntArray()
    private val spaceStepPx = SPACE_SLIDE_STEP_DP * density
    private var spacePointerId = -1
    private var spaceLastX = 0f
    private var spaceAccum = 0f

    // Long-press tracking. Only one popup can be open at a time.
    private val handler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val pendingSince = SparseLongArray()
    private val pendingDown = SparseArray<FloatArray>()
    private var popupActive = false
    private var popupPointerId = -1
    private var popupKeyIndex = -1
    private var popupCount = 0
    private var popupSelected = 0
    private var popupLeft = 0f
    private var popupRight = 0f
    private var popupTop = 0f
    private var popupBottom = 0f
    private val popupLabels: Array<String?> = arrayOfNulls(MAX_ALTERNATES)
    private val popupCellLeft = FloatArray(MAX_ALTERNATES)
    private val popupCellRight = FloatArray(MAX_ALTERNATES)
    private val popupTextSize = FloatArray(MAX_ALTERNATES)
    private var popupBgColor = theme.colorsFor("space_l", "space").face
    private var popupTextColor = theme.colorsFor("alpha", "alpha").face
    private var lastFrameMs = 0L

    private val longPressRunnable = Runnable { checkLongPress() }

    init {
        borderPaint.strokeWidth = borderWidthPx
        popupBorderPaint.strokeWidth = 1.25f * density
        contentDescription = "MechBoard keyboard"
    }

    fun setThemePalette(newTheme: ThemePalette) {
        theme = newTheme
        maxTravelPx = newTheme.pressTravelDp * density
        cornerRadiusPx = newTheme.keyCornerRadiusDp * density
        borderWidthPx = newTheme.chassisBorderWidthDp * density
        borderPaint.strokeWidth = borderWidthPx
        popupBgColor = newTheme.colorsFor("space_l", "space").face
        popupTextColor = newTheme.colorsFor("alpha", "alpha").face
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
        val rowCountChanged = layerSpec.rows.size != newLayer.rows.size
        layerSpec = newLayer
        if (rowCountChanged) requestLayout()
        recomputeLayout()
        invalidate()
    }

    /** Switches between normal (whole), split and floating (compact centered) keyboard. */
    fun setKeyboardMode(mode: String) {
        val clean = when (mode) {
            LayoutConfig.MODE_SPLIT, LayoutConfig.MODE_FLOATING -> mode
            else -> LayoutConfig.MODE_WHOLE
        }
        if (keyboardMode == clean) return
        keyboardMode = clean
        recomputeLayout()
        invalidate()
    }

    /** Kept for callers that only need whole and split. */
    fun setSplitMode(split: Boolean) {
        setKeyboardMode(if (split) LayoutConfig.MODE_SPLIT else LayoutConfig.MODE_WHOLE)
    }

    /** Center gap width in split mode. Clamped to the guide limits. */
    fun setSplitGapDp(dp: Float) {
        val clamped = Limits.splitGapDp(dp)
        if (config.splitGapDp == clamped) return
        config = config.copy(splitGapDp = clamped)
        recomputeLayout()
        invalidate()
    }

    /** Key row height in dp. Changes the measured height and needs a new layout pass. */
    fun setRowHeightDp(dp: Float) {
        val clamped = if (dp.isNaN()) KEY_ROW_DP else dp.coerceIn(MIN_ROW_HEIGHT_DP, MAX_ROW_HEIGHT_DP)
        if (rowHeightDp == clamped) return
        rowHeightDp = clamped
        requestLayout()
        recomputeLayout()
        invalidate()
    }

    /**
     * System insets in pixels: navigation bar, status bar area and display cutouts.
     * Keys stay inside the remaining area so nothing sits under a bar or a cutout.
     */
    fun setSystemInsets(left: Int, right: Int, bottom: Int) {
        val l = left.coerceAtLeast(0)
        val r = right.coerceAtLeast(0)
        val b = bottom.coerceAtLeast(0)
        if (l == insetLeft && r == insetRight && b == insetBottom) return
        val bottomChanged = b != insetBottom
        insetLeft = l
        insetRight = r
        insetBottom = b
        if (bottomChanged) requestLayout()
        recomputeLayout()
        invalidate()
    }

    /** Moves the keys toward one thumb on phones: "off", "left" or "right". */
    fun setOneHanded(mode: String) {
        val clean = if (mode == "left" || mode == "right") mode else "off"
        if (oneHanded == clean) return
        oneHanded = clean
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
        val desiredHeight = ((rowCount * rowHeightDp + (rowCount - 1) * rowGap + PADDING_DP * 2f) * density).toInt() + 1 + insetBottom
        val height = resolveSize(desiredHeight, heightMeasureSpec)
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateBorderRect()
        recomputeLayout()
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(longPressRunnable)
        pendingSince.clear()
        pendingDown.clear()
        super.onDetachedFromWindow()
    }

    private fun updateBorderRect() {
        val half = borderWidthPx / 2f
        val h = height.toFloat()
        if (keyboardMode == LayoutConfig.MODE_FLOATING) {
            borderRect.set(panelLeft + half, half, panelRight - half, h - half)
        } else {
            borderRect.set(half, half, width.toFloat() - half, h - half)
        }
    }

    private fun recomputeLayout() {
        if (width <= 0 || height <= 0) return
        val floating = keyboardMode == LayoutConfig.MODE_FLOATING
        val screenWidth = (width - insetLeft - insetRight).toFloat().coerceAtLeast(0f)
        val floatingMargin = if (floating) screenWidth * FLOATING_MARGIN_FRACTION else 0f
        panelLeft = insetLeft + floatingMargin
        panelRight = width - insetRight - floatingMargin
        val baseUsable = (width.toFloat() - (paddingPx + insetLeft) - (paddingPx + insetRight)).coerceAtLeast(0f)
        val oneHandActive = !floating && (oneHanded == "left" || oneHanded == "right")
        val shift = if (oneHandActive) baseUsable * ONE_HANDED_FRACTION else 0f
        val extraLeft = floatingMargin + if (oneHandActive && oneHanded == "right") shift else 0f
        val extraRight = floatingMargin + if (oneHandActive && oneHanded == "left") shift else 0f
        val computed = engine.compute(
            layerSpec,
            if (keyboardMode == LayoutConfig.MODE_SPLIT) LayoutConfig.MODE_SPLIT else LayoutConfig.MODE_WHOLE,
            config,
            width.toFloat(),
            height.toFloat(),
            density,
            paddingPx + insetLeft + extraLeft,
            paddingPx,
            paddingPx + insetRight + extraRight,
            paddingPx + insetBottom
        )
        result = computed
        updateBorderRect()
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
        animVel = FloatArray(n)
        shiftIndices = IntArray(n)
        var sCount = 0
        for (i in 0 until n) {
            if (specs[i]!!.action == KeyAction.SHIFT) shiftIndices[sCount++] = i
        }
        shiftIndexCount = sCount
        pointerKeys.clear()
        handler.removeCallbacks(longPressRunnable)
        pendingSince.clear()
        pendingDown.clear()
        popupActive = false
        popupPointerId = -1
        popupKeyIndex = -1
        popupCount = 0
        spacePointerId = -1
        spaceAccum = 0f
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
        if (keyboardMode == LayoutConfig.MODE_FLOATING) {
            scratch.set(panelLeft, 0f, panelRight, height.toFloat())
            panelPaint.color = theme.chassisBg
            canvas.drawRoundRect(scratch, cornerRadiusPx * 1.5f, cornerRadiusPx * 1.5f, panelPaint)
        } else {
            canvas.drawColor(theme.chassisBg)
        }
        if (keyCount == 0) return

        val now = drawingTime
        val dt = if (lastFrameMs == 0L) 16f else (now - lastFrameMs).coerceIn(4L, 32L).toFloat()
        lastFrameMs = now

        if (borderWidthPx > 0f) {
            borderPaint.color = theme.chassisBorder
            canvas.drawRoundRect(borderRect, cornerRadiusPx, cornerRadiusPx, borderPaint)
        }

        var needsFrame = false
        val faceRise = -maxTravelPx
        for (i in 0 until keyCount) {
            val target = if (pressedCount[i] > 0) 1f else 0f
            var pos = anim[i]
            var vel = animVel[i]
            val pressing = target > 0.5f
            // Press is fast and almost critical. Release is springier with a small bounce.
            val omega = if (pressing) 0.22f else 0.14f
            val zeta = if (pressing) 0.88f else 0.55f
            val stiffness = omega * omega
            val damping = 2f * zeta * omega
            var remaining = dt
            while (remaining > 0f) {
                val step = if (remaining > 4f) 4f else remaining
                remaining -= step
                val accel = stiffness * (target - pos) - damping * vel
                vel += accel * step
                pos += vel * step
            }
            if (pressing) {
                if (pos > 1f) {
                    pos = 1f
                    if (vel > 0f) vel = 0f
                } else if (1f - pos < 0.004f && abs(vel) < 0.02f) {
                    pos = 1f
                    vel = 0f
                }
                if (pos < 1f) needsFrame = true
            } else {
                if (abs(pos) < 0.004f && abs(vel) < 0.01f) {
                    pos = 0f
                    vel = 0f
                } else {
                    needsFrame = true
                }
            }
            anim[i] = pos
            animVel[i] = vel
            val travel = maxTravelPx * pos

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

        // Accent popup above the held key.
        if (popupActive && popupCount > 0) {
            scratch.set(popupLeft, popupTop, popupRight, popupBottom)
            popupBgPaint.color = popupBgColor
            canvas.drawRoundRect(scratch, cornerRadiusPx, cornerRadiusPx, popupBgPaint)
            popupBorderPaint.color = theme.chassisBorder
            canvas.drawRoundRect(scratch, cornerRadiusPx, cornerRadiusPx, popupBorderPaint)

            val cellTop = popupTop + POPUP_PAD_DP * density
            val cellBottom = popupBottom - POPUP_PAD_DP * density
            val cellRadius = cornerRadiusPx * 0.75f
            for (i in 0 until popupCount) {
                scratch.set(popupCellLeft[i], cellTop, popupCellRight[i], cellBottom)
                val selected = i == popupSelected
                if (selected) {
                    popupSelPaint.color = theme.shiftOneShot.face
                    canvas.drawRoundRect(scratch, cellRadius, cellRadius, popupSelPaint)
                    textPaint.color = theme.shiftOneShot.text
                } else {
                    textPaint.color = popupTextColor
                }
                val label = popupLabels[i]
                if (label != null && label.isNotEmpty()) {
                    textPaint.textSize = popupTextSize[i]
                    val baseline = scratch.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f
                    canvas.drawText(label, scratch.centerX(), baseline, textPaint)
                }
            }
        }

        if (needsFrame) postInvalidateOnAnimation()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (popupActive) finishPopup(commit = false)
                val idx = event.actionIndex
                val pid = event.getPointerId(idx)
                val x = event.getX(idx)
                val y = event.getY(idx)
                if (keyboardMode == LayoutConfig.MODE_FLOATING && (x < panelLeft || x > panelRight)) {
                    return true
                }
                val res = result
                if (res != null) {
                    val keyIdx = engine.hitTest(res, x, y)
                    if (keyIdx in 0 until keyCount) {
                        pointerKeys.put(pid, keyIdx)
                        pressedCount[keyIdx]++
                        invalidate()
                        val spec = specs[keyIdx]!!
                        listener?.onKeyDown(spec)
                        if (spec.action == KeyAction.SPACE && spacePointerId == -1) {
                            spacePointerId = pid
                            spaceLastX = x
                            spaceAccum = 0f
                        }
                        if (spec.action == KeyAction.CHARACTER && spec.altCodes.isNotEmpty() && !popupActive) {
                            scheduleLongPress(pid, x, y)
                        }
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (!popupActive && spacePointerId >= 0) {
                    val sidx = event.findPointerIndex(spacePointerId)
                    if (sidx >= 0) {
                        val sx = event.getX(sidx)
                        spaceAccum += sx - spaceLastX
                        spaceLastX = sx
                        while (spaceAccum >= spaceStepPx) {
                            spaceAccum -= spaceStepPx
                            listener?.onSpaceSlide(1)
                        }
                        while (spaceAccum <= -spaceStepPx) {
                            spaceAccum += spaceStepPx
                            listener?.onSpaceSlide(-1)
                        }
                    }
                }
                if (popupActive) {
                    val idx = event.findPointerIndex(popupPointerId)
                    if (idx >= 0) updatePopupSelection(event.getX(idx))
                } else if (pendingSince.size() > 0) {
                    var i = pendingSince.size() - 1
                    while (i >= 0) {
                        val pid = pendingSince.keyAt(i)
                        val idx = event.findPointerIndex(pid)
                        if (idx >= 0) {
                            val down = pendingDown.get(pid)
                            if (down != null) {
                                val dx = event.getX(idx) - down[0]
                                val dy = event.getY(idx) - down[1]
                                if (dx * dx + dy * dy > touchSlop * touchSlop) {
                                    pendingSince.removeAt(i)
                                    pendingDown.remove(pid)
                                }
                            }
                        }
                        i--
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val pid = event.getPointerId(event.actionIndex)
                if (pid == spacePointerId) {
                    spacePointerId = -1
                    spaceAccum = 0f
                }
                if (popupActive && pid == popupPointerId) {
                    finishPopup(commit = true)
                } else {
                    cancelPending(pid)
                    releasePointer(pid)
                }
                if (pendingSince.size() == 0) handler.removeCallbacks(longPressRunnable)
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                pendingSince.clear()
                pendingDown.clear()
                popupActive = false
                popupPointerId = -1
                popupKeyIndex = -1
                popupCount = 0
                spacePointerId = -1
                spaceAccum = 0f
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

    private fun scheduleLongPress(pid: Int, x: Float, y: Float) {
        pendingSince.put(pid, SystemClock.uptimeMillis())
        pendingDown.put(pid, floatArrayOf(x, y))
        handler.removeCallbacks(longPressRunnable)
        handler.postDelayed(longPressRunnable, LONG_PRESS_MS)
    }

    private fun cancelPending(pid: Int) {
        pendingSince.delete(pid)
        pendingDown.remove(pid)
    }

    private fun checkLongPress() {
        if (popupActive) return
        val now = SystemClock.uptimeMillis()
        var nextDelay = Long.MAX_VALUE
        var i = pendingSince.size() - 1
        while (i >= 0) {
            val pid = pendingSince.keyAt(i)
            val elapsed = now - pendingSince.valueAt(i)
            if (elapsed >= LONG_PRESS_MS - 2L) {
                val keyIdx = pointerKeys.get(pid, -1)
                val key = if (keyIdx in 0 until keyCount) specs[keyIdx] else null
                val alts = if (key != null) listener?.onKeyLongPress(key) ?: emptyList() else emptyList()
                pendingSince.removeAt(i)
                pendingDown.remove(pid)
                if (key != null && keyIdx in 0 until keyCount && alts.isNotEmpty() && !popupActive) {
                    openPopup(pid, keyIdx, alts)
                    return
                }
            } else {
                val d = (LONG_PRESS_MS - elapsed).coerceAtLeast(1L)
                if (d < nextDelay) nextDelay = d
            }
            i--
        }
        if (nextDelay != Long.MAX_VALUE && !popupActive) {
            handler.postDelayed(longPressRunnable, nextDelay)
        }
    }

    private fun openPopup(pid: Int, keyIdx: Int, alts: List<String>) {
        preparePopup(keyIdx, alts)
        popupActive = true
        popupPointerId = pid
        popupKeyIndex = keyIdx
        popupSelected = 0
        handler.removeCallbacks(longPressRunnable)
        pendingSince.clear()
        pendingDown.clear()
        listener?.onPopupTick()
        invalidate()
    }

    private fun preparePopup(keyIdx: Int, alts: List<String>) {
        val count = minOf(alts.size, MAX_ALTERNATES)
        popupCount = count
        if (count == 0) return
        val cellH = POPUP_CELL_H_DP * density
        val pad = POPUP_PAD_DP * density
        val cellGap = POPUP_CELL_GAP_DP * density
        val gaps = cellGap * (count - 1)
        val bounds = result
        val contentLeft = bounds?.contentLeft ?: paddingPx
        val contentRight = bounds?.contentRight ?: (width - paddingPx)
        val contentTop = bounds?.contentTop ?: paddingPx
        val contentBottom = bounds?.contentBottom ?: (height - paddingPx)
        val available = (contentRight - contentLeft).coerceAtLeast(1f)
        var cellW = POPUP_CELL_W_DP * density
        val panelNeeded = cellW * count + gaps + pad * 2f
        if (panelNeeded > available) {
            cellW = ((available - gaps - pad * 2f) / count).coerceAtLeast(8f * density)
        }
        val panelW = cellW * count + gaps + pad * 2f
        val panelH = cellH + pad * 2f

        val keyCenter = (kl[keyIdx] + kr[keyIdx]) * 0.5f
        var left = keyCenter - panelW * 0.5f
        val maxLeft = (contentRight - panelW).coerceAtLeast(contentLeft)
        left = left.coerceIn(contentLeft, maxLeft)
        popupLeft = left
        popupRight = left + panelW

        val gapAbove = POPUP_KEY_GAP_DP * density
        var top = kt[keyIdx] - gapAbove - panelH
        if (top < contentTop) {
            top = kb[keyIdx] + gapAbove
            val maxTop = (contentBottom - panelH).coerceAtLeast(contentTop)
            if (top > maxTop) top = maxTop
        }
        popupTop = top
        popupBottom = top + panelH

        val maxText = POPUP_TEXT_MAX_DP * density
        val minText = POPUP_TEXT_MIN_DP * density
        val textInset = 6f * density
        for (i in 0 until count) {
            val label = alts[i]
            popupLabels[i] = label
            val cl = popupLeft + pad + i * (cellW + cellGap)
            popupCellLeft[i] = cl
            popupCellRight[i] = cl + cellW
            val inner = (cellW - textInset).coerceAtLeast(4f * density)
            val byWidth = inner / (label.length.coerceAtLeast(1) * 0.62f)
            popupTextSize[i] = maxText.coerceAtMost(byWidth).coerceAtLeast(minText)
        }
        for (i in count until MAX_ALTERNATES) popupLabels[i] = null
    }

    private fun updatePopupSelection(x: Float) {
        if (!popupActive || popupCount == 0) return
        var sel = popupCount - 1
        for (i in 0 until popupCount) {
            if (x <= popupCellRight[i]) {
                sel = i
                break
            }
        }
        if (sel != popupSelected) {
            popupSelected = sel
            listener?.onPopupTick()
            invalidate()
        }
    }

    private fun finishPopup(commit: Boolean) {
        if (!popupActive) return
        val pid = popupPointerId
        val keyIdx = popupKeyIndex
        val text = if (commit && popupSelected in 0 until popupCount) popupLabels[popupSelected] else null
        popupActive = false
        popupPointerId = -1
        popupKeyIndex = -1
        popupCount = 0
        val key = if (keyIdx in 0 until keyCount) specs[keyIdx] else null
        releasePointer(pid)
        if (key != null && text != null) listener?.onAlternateSelected(key, text)
        invalidate()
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
        const val MIN_ROW_HEIGHT_DP = 40f
        const val MAX_ROW_HEIGHT_DP = 80f
        const val PADDING_DP = 7f
        const val LONG_PRESS_MS = 350L
        const val ONE_HANDED_FRACTION = 0.24f
        const val FLOATING_MARGIN_FRACTION = 0.10f
        const val SPACE_SLIDE_STEP_DP = 18f
        const val MAX_ALTERNATES = 12
        private const val POPUP_CELL_W_DP = 32f
        private const val POPUP_CELL_H_DP = 38f
        private const val POPUP_PAD_DP = 4f
        private const val POPUP_CELL_GAP_DP = 3f
        private const val POPUP_KEY_GAP_DP = 6f
        private const val POPUP_TEXT_MAX_DP = 20f
        private const val POPUP_TEXT_MIN_DP = 9f
    }
}
