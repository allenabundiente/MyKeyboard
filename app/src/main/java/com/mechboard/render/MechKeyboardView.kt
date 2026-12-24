package com.mechboard.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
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
import com.mechboard.settings.SettingsLimits
import java.io.File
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

        /** Called when the space key is tapped without a slide. */
        fun onSpaceTap(key: KeySpec) {}

        /** Called when space slide text seeking starts or stops. */
        fun onSpaceSeekState(active: Boolean) {}

        /** Hidden alternates shown in the key press preview. */
        fun onKeyPreviewAlternates(key: KeySpec): List<String> = key.altCodes

        /** Called when a finger touches the keys, so controller hints can hide again. */
        fun onKeyboardTouch() {}

        /** Edit mode: a key was tapped to select it. */
        fun onKeyEditSelected(key: KeySpec) {}

        /** Edit mode: a key was dragged onto another key and should swap with it. */
        fun onKeyEditSwap(fromKey: KeySpec, toKey: KeySpec) {}
    }

    var listener: Listener? = null

    private val engine = LayoutEngine()
    private var config: LayoutConfig = BuiltinLayouts.defaultConfig
    private var layerSpec: LayerSpec = BuiltinLayouts.layer(com.mechboard.layout.Layer.LETTERS)
    private var result: LayoutResult? = null
    private var keyboardMode: String = LayoutConfig.MODE_WHOLE
    private var chassisBorderVisible: Boolean = true
    private var legendColor: Int? = null
    private var borderDash: DashPathEffect? = null
    private var rowHeightDp: Float = KEY_ROW_DP
    private var insetLeft: Int = 0
    private var insetRight: Int = 0
    private var insetBottom: Int = 0
    private var oneHanded: String = "off"
    private var surfaceStyleOverride: String = "theme"
    private var keyFontId: String = SettingsLimits.DEFAULT_KEY_FONT
    private var spaceSeekEnabled: Boolean = true
    private var spaceSeeking: Boolean = false
    private var spaceTotalDx: Float = 0f
    private var spaceKeyIndex: Int = -1
    private var theme: ThemePalette = BuiltinTheme.default
    private var shiftState: ShiftState = ShiftState.OFF
    private var ctrlActive: Boolean = false
    private var enterLabel: String = "Enter"
    private var editMode: Boolean = false
    private var editSelectedKeyId: String? = null
    private var editSelectedIndex: Int = -1
    private var editTargetIndex: Int = -1
    private var editDragIndex: Int = -1
    private var editDownIndex: Int = -1
    private var editDownX: Float = 0f
    private var editDownY: Float = 0f
    private var editDragging: Boolean = false
    private var editDragX: Float = 0f
    private var editDragY: Float = 0f

    // Controller support: a key highlight moved by the left stick or D-pad, and
    // small controller button icons drawn on keys as hints.
    private var focusIndex: Int = -1
    private var hintIcons: Map<KeyAction, Int> = emptyMap()
    private var focusPressIconRes: Int? = null
    private var controllerHintsEnabled: Boolean = true
    private var hintBitmaps: Array<Bitmap?> = emptyArray()
    private var focusPressBitmap: Bitmap? = null
    private val controllerIconCache = HashMap<Int, Bitmap?>()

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
    private val popupBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val popupSelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val popupBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val editSelectPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val editTargetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val scratch = RectF()
    private val borderRect = RectF()
    private val glassRect = RectF()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val glassGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glassHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glassStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val liquidPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var liquidBandWidth = 1f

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
    private var keyBitmaps: Array<Bitmap?> = emptyArray()
    private var pressedCount = IntArray(0)
    private var anim = FloatArray(0)
    private var animVel = FloatArray(0)
    private var shiftIndices = IntArray(0)
    private var shiftIndexCount = 0
    private var ctrlIndices = IntArray(0)
    private var ctrlIndexCount = 0
    private val pointerKeys = SparseIntArray()
    private val spaceStepPx = SPACE_SLIDE_STEP_DP * density
    private val spaceSeekStartPx = 8f * density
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
    private var previewActive = false
    private var previewPointerId = -1
    private var previewKeyIndex = -1
    private var previewLeft = 0f
    private var previewRight = 0f
    private var previewTop = 0f
    private var previewBottom = 0f
    private var previewLabel: String? = null
    private var previewTextSize = 0f
    private var previewAltCount = 0
    private val previewAltLabels: Array<String?> = arrayOfNulls(MAX_ALTERNATES)
    private val previewAltLeft = FloatArray(MAX_ALTERNATES)
    private val previewAltRight = FloatArray(MAX_ALTERNATES)
    private val previewAltTextSize = FloatArray(MAX_ALTERNATES)
    private var previewAltColor = theme.shiftOneShot.face
    private var lastFrameMs = 0L

    private val longPressRunnable = Runnable { checkLongPress() }

    init {
        borderPaint.strokeWidth = borderWidthPx
        popupBorderPaint.strokeWidth = 1.25f * density
        editSelectPaint.strokeWidth = 2.5f * density
        editTargetPaint.strokeWidth = 2.5f * density
        contentDescription = "MechBoard keyboard"
    }

    fun setThemePalette(newTheme: ThemePalette) {
        theme = newTheme
        maxTravelPx = newTheme.pressTravelDp * density
        cornerRadiusPx = newTheme.keyCornerRadiusDp * density
        borderWidthPx = newTheme.chassisBorderWidthDp * density
        borderPaint.strokeWidth = borderWidthPx
        borderDash = DashPathEffect(floatArrayOf(10f * density, 6f * density), 0f)
        popupBgColor = newTheme.colorsFor("space_l", "space").face
        popupTextColor = newTheme.colorsFor("alpha", "alpha").face
        previewAltColor = newTheme.shiftOneShot.face
        updateBorderRect()
        updateGlassPaints()
        applyColors()
        updateLabels()
        invalidate()
    }

    /** Solid keys, frosted glass or liquid glass. "theme" uses the current theme style. */
    fun setSurfaceStyle(style: String) {
        val clean = if (style == "solid" || style == "frosted" || style == "liquid") style else "theme"
        if (surfaceStyleOverride == clean) return
        surfaceStyleOverride = clean
        updateGlassPaints()
        applyColors()
        invalidate()
    }

    /** Font style for key labels and popups. */
    fun setKeyFont(fontId: String) {
        val clean = SettingsLimits.normalizeKeyFont(fontId)
        if (keyFontId == clean) return
        keyFontId = clean
        applyTypeface()
        updateLabels()
        invalidate()
    }

    /** Tap on the space bar types a space; slide left or right to seek in the text. */
    fun setSpaceSeekEnabled(enabled: Boolean) {
        if (spaceSeekEnabled == enabled) return
        spaceSeekEnabled = enabled
        if (!enabled && spaceSeeking) {
            spaceSeeking = false
            listener?.onSpaceSeekState(false)
            invalidate()
        }
    }

    private fun applyTypeface() {
        var fakeBold = false
        val tf = when (keyFontId) {
            "mono_bold" -> { fakeBold = true; Typeface.MONOSPACE }
            "mono" -> Typeface.MONOSPACE
            "sans" -> Typeface.create("sans-serif", Typeface.NORMAL)
            "sans_bold" -> Typeface.create("sans-serif", Typeface.BOLD)
            "sans_medium" -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            "condensed_bold" -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
            "serif" -> Typeface.create("serif", Typeface.NORMAL)
            "serif_bold" -> Typeface.create("serif", Typeface.BOLD)
            "casual" -> Typeface.create("casual", Typeface.NORMAL)
            "cursive" -> Typeface.create("cursive", Typeface.NORMAL)
            else -> { fakeBold = true; Typeface.MONOSPACE }
        }
        textPaint.typeface = tf
        textPaint.isFakeBoldText = fakeBold
    }

    private fun effectiveSurface(): String {
        val style = if (surfaceStyleOverride == "theme") theme.glassStyle else surfaceStyleOverride
        return if (style == ThemePalette.GLASS_FROSTED || style == ThemePalette.GLASS_LIQUID) style else ThemePalette.GLASS_SOLID
    }

    private fun updateGlassPaints() {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        glassStrokePaint.strokeWidth = (1f * density).coerceAtLeast(1f)
        glassGlowPaint.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(
                (glassAlpha(theme.chassisBorder, 34)),
                0x00000000,
                glassAlpha(theme.shiftOneShot.face, 30)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        liquidBandWidth = (w * 0.34f).coerceAtLeast(80f * density)
        liquidPaint.shader = LinearGradient(
            0f, 0f, liquidBandWidth, 0f,
            intArrayOf(0x00FFFFFF, 0x26FFFFFF, 0x00FFFFFF),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private fun glassAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private fun glassFace(color: Int, style: String): Int {
        if (style == ThemePalette.GLASS_SOLID) return color
        val mix = if (style == ThemePalette.GLASS_LIQUID) 0.12f else 0.16f
        val r = (Color.red(color) * (1f - mix) + 255f * mix).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * (1f - mix) + 255f * mix).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * (1f - mix) + 255f * mix).toInt().coerceIn(0, 255)
        val alpha = if (style == ThemePalette.GLASS_LIQUID) 0xDC else 0xEC
        return (alpha shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun setLayoutConfig(newConfig: LayoutConfig) {
        config = newConfig
        recomputeLayout()
        invalidate()
    }

    fun setLayer(newLayer: LayerSpec) {
        val rowCountChanged = layerSpec.rows.size != newLayer.rows.size
        layerSpec = newLayer
        focusIndex = -1
        if (rowCountChanged) requestLayout()
        recomputeLayout()
        invalidate()
    }

    /**
     * Switches between normal (whole), split and floating. Floating acts like whole
     * inside this view: the keyboard panel around the view sets its width and position.
     */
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

    /** Hides the chassis border when the floating panel draws its own outer outline. */
    fun setChassisBorderVisible(visible: Boolean) {
        if (chassisBorderVisible == visible) return
        chassisBorderVisible = visible
        invalidate()
    }

    /** Legend color override for letters, symbols and words, or null for the theme color. */
    fun setLegendColor(color: Int?) {
        val clean = color?.let { it or 0xFF000000.toInt() }
        if (legendColor == clean) return
        legendColor = clean
        applyColors()
        invalidate()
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

    fun setCtrlActive(active: Boolean) {
        if (ctrlActive == active) return
        ctrlActive = active
        applyColors()
        invalidate()
    }

    /** Edit mode turns key drags into swaps and taps into selections. Typing stops. */
    fun setEditMode(enabled: Boolean) {
        if (editMode == enabled) return
        editMode = enabled
        cancelActiveTouches()
        resetEditDrag()
        parent?.requestDisallowInterceptTouchEvent(false)
        if (!enabled) editSelectedKeyId = null
        updateEditIndices()
        invalidate()
    }

    fun setEditSelectedKey(keyId: String?) {
        if (editSelectedKeyId == keyId) return
        editSelectedKeyId = keyId
        updateEditIndices()
        invalidate()
    }

    fun setEnterLabel(label: String) {
        if (enterLabel == label) return
        enterLabel = label
        updateLabels()
        invalidate()
    }

    /**
     * Sets the controller hints: key action to icon drawable, the icon for the
     * button that types the highlighted key, and whether hints are drawn at all.
     */
    fun setControllerHints(hints: Map<KeyAction, Int>, focusIconRes: Int?, enabled: Boolean) {
        if (hintIcons == hints && focusPressIconRes == focusIconRes && controllerHintsEnabled == enabled) return
        hintIcons = hints
        focusPressIconRes = focusIconRes
        controllerHintsEnabled = enabled
        focusPressBitmap = if (enabled) loadControllerIcon(focusIconRes) else null
        updateHintBitmaps()
        invalidate()
    }

    /** Moves the key highlight one step. The first call shows it on a center key. */
    fun moveFocus(dx: Int, dy: Int): Boolean {
        if (editMode || keyCount == 0) return false
        if (focusIndex !in 0 until keyCount) {
            focusIndex = nearestKeyToCenter()
            invalidate()
            return true
        }
        if (dx == 0 && dy == 0) return true
        val cur = focusIndex
        val cx = (kl[cur] + kr[cur]) * 0.5f
        val cy = (kt[cur] + kb[cur]) * 0.5f
        var best = -1
        var bestScore = Float.MAX_VALUE
        for (i in 0 until keyCount) {
            if (i == cur) continue
            val ix = (kl[i] + kr[i]) * 0.5f
            val iy = (kt[i] + kb[i]) * 0.5f
            val ddx = ix - cx
            val ddy = iy - cy
            if (dx < 0 && ddx > -1f) continue
            if (dx > 0 && ddx < 1f) continue
            if (dy < 0 && ddy > -1f) continue
            if (dy > 0 && ddy < 1f) continue
            // Stay in the key's row or column so the highlight moves one step.
            if (dx != 0 && abs(ddx) < abs(ddy)) continue
            if (dy != 0 && abs(ddy) < abs(ddx)) continue
            val score = if (dx != 0) abs(ddx) + abs(ddy) * 3f else abs(ddy) + abs(ddx) * 3f
            if (score < bestScore) {
                bestScore = score
                best = i
            }
        }
        if (best >= 0 && best != focusIndex) {
            focusIndex = best
            invalidate()
        }
        return true
    }

    /** Clears the controller key highlight. */
    fun clearKeyFocus() {
        if (focusIndex == -1) return
        focusIndex = -1
        invalidate()
    }

    /**
     * Types the highlighted key. Returns false when no key is highlighted yet;
     * the first call then shows the highlight.
     */
    fun activateFocusedKey(): Boolean {
        if (editMode || keyCount == 0) return false
        if (focusIndex !in 0 until keyCount) {
            focusIndex = nearestKeyToCenter()
            invalidate()
            return false
        }
        val idx = focusIndex
        val spec = specs[idx] ?: return false
        pressedCount[idx]++
        invalidate()
        if (spec.action == KeyAction.SPACE) {
            listener?.onSpaceTap(spec)
        } else {
            listener?.onKeyDown(spec)
        }
        // Spring the key cap back after a short visual press.
        postDelayed({
            if (idx in 0 until keyCount) {
                if (pressedCount[idx] > 0) pressedCount[idx]--
                listener?.onKeyUp(spec)
                invalidate()
            }
        }, CONTROLLER_PRESS_MS)
        return true
    }

    private fun nearestKeyToCenter(): Int {
        if (keyCount == 0) return -1
        val cx = width * 0.5f
        val cy = height * 0.55f
        var best = 0
        var bestDist = Float.MAX_VALUE
        for (i in 0 until keyCount) {
            val dx = (kl[i] + kr[i]) * 0.5f - cx
            val dy = (kt[i] + kb[i]) * 0.5f - cy
            val dist = dx * dx + dy * dy
            if (dist < bestDist) {
                bestDist = dist
                best = i
            }
        }
        return best
    }

    private fun updateHintBitmaps() {
        val n = keyCount
        val next = arrayOfNulls<Bitmap>(n)
        if (controllerHintsEnabled) {
            for (i in 0 until n) {
                next[i] = loadControllerIcon(hintIcons[specs[i]?.action])
            }
        }
        hintBitmaps = next
    }

    private fun loadControllerIcon(resId: Int?): Bitmap? {
        if (resId == null || resId == 0) return null
        if (controllerIconCache.containsKey(resId)) return controllerIconCache[resId]
        val bmp = try {
            BitmapFactory.decodeResource(resources, resId)
        } catch (_: Exception) {
            null
        }
        controllerIconCache[resId] = bmp
        return bmp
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
        updateGlassPaints()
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
        borderRect.set(half, half, width.toFloat() - half, h - half)
    }

    private fun recomputeLayout() {
        if (width <= 0 || height <= 0) return
        val baseUsable = (width.toFloat() - (paddingPx + insetLeft) - (paddingPx + insetRight)).coerceAtLeast(0f)
        val oneHandActive = keyboardMode != LayoutConfig.MODE_FLOATING && (oneHanded == "left" || oneHanded == "right")
        val shift = if (oneHandActive) baseUsable * ONE_HANDED_FRACTION else 0f
        val extraLeft = if (oneHandActive && oneHanded == "right") shift else 0f
        val extraRight = if (oneHandActive && oneHanded == "left") shift else 0f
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
        keyBitmaps = Array(n) { i -> loadKeyBitmap(specs[i]?.customImage) }
        updateHintBitmaps()
        if (focusIndex >= n) focusIndex = -1
        labels = arrayOfNulls(n)
        textSizes = FloatArray(n)
        pressedCount = IntArray(n)
        anim = FloatArray(n)
        animVel = FloatArray(n)
        shiftIndices = IntArray(n)
        ctrlIndices = IntArray(n)
        var sCount = 0
        var cCount = 0
        for (i in 0 until n) {
            when (specs[i]!!.action) {
                KeyAction.SHIFT -> shiftIndices[sCount++] = i
                KeyAction.CTRL -> ctrlIndices[cCount++] = i
                else -> {}
            }
        }
        shiftIndexCount = sCount
        ctrlIndexCount = cCount
        pointerKeys.clear()
        handler.removeCallbacks(longPressRunnable)
        pendingSince.clear()
        pendingDown.clear()
        popupActive = false
        popupPointerId = -1
        popupKeyIndex = -1
        popupCount = 0
        previewActive = false
        previewPointerId = -1
        previewKeyIndex = -1
        previewAltCount = 0
        spacePointerId = -1
        spaceAccum = 0f
        spaceTotalDx = 0f
        spaceSeeking = false
        spaceKeyIndex = -1
        resetEditDrag()
        updateEditIndices()
        applyColors()
        updateLabels()
    }

    private fun applyColors() {
        if (keyCount == 0) return
        val glassStyle = effectiveSurface()
        for (i in 0 until keyCount) {
            val spec = specs[i]!!
            val c = spec.customColor?.let { ThemePalette.customKeyColors(it) }
                ?: theme.colorsFor(spec.id, spec.category)
            faceColors[i] = glassFace(c.face, glassStyle)
            skirtColors[i] = c.skirt
            textColors[i] = legendColor ?: c.text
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
        if (ctrlActive) {
            for (j in 0 until ctrlIndexCount) {
                val i = ctrlIndices[j]
                faceColors[i] = theme.shiftOneShot.face
                skirtColors[i] = theme.shiftOneShot.skirt
                textColors[i] = theme.shiftOneShot.text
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
        val glassStyle = effectiveSurface()
        canvas.drawColor(theme.chassisBg)
        if (glassStyle != ThemePalette.GLASS_SOLID && keyCount > 0) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glassGlowPaint)
        }
        if (keyCount == 0) return

        val now = drawingTime
        val dt = if (lastFrameMs == 0L) 16f else (now - lastFrameMs).coerceIn(4L, 32L).toFloat()
        lastFrameMs = now

        if (borderWidthPx > 0f && chassisBorderVisible) drawChassisBorder(canvas)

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
            val spec = specs[i]

            // Frosted and liquid glass: glossy top band and a bright glass edge.
            if (glassStyle != ThemePalette.GLASS_SOLID) {
                val keyH = kb[i] - kt[i]
                glassRect.set(kl[i] + 1.5f, kt[i] + offset + 1.5f, kr[i] - 1.5f, kt[i] + offset + keyH * 0.42f)
                glassHighlightPaint.color = if (glassStyle == ThemePalette.GLASS_LIQUID) 0x24FFFFFF else 0x30FFFFFF
                canvas.drawRoundRect(glassRect, cornerRadiusPx, cornerRadiusPx, glassHighlightPaint)
                glassStrokePaint.color = if (glassStyle == ThemePalette.GLASS_LIQUID) 0x5CFFFFFF else 0x66FFFFFF
                glassRect.set(kl[i] + 1f, kt[i] + offset + 1f, kr[i] - 1f, kb[i] + offset - 1f)
                canvas.drawRoundRect(glassRect, cornerRadiusPx, cornerRadiusPx, glassStrokePaint)
            }

            // 3. Legend, or a custom photo/icon image that replaces the label.
            val bitmap = keyBitmaps[i]
            val label = labels[i]
            if (bitmap != null && !bitmap.isRecycled) {
                val inset = 9f * density
                val availW = (scratch.width() - inset * 2f).coerceAtLeast(1f)
                val availH = (scratch.height() - inset * 2f).coerceAtLeast(1f)
                val imageScale = spec?.customImageScale?.coerceIn(0.4f, 1.6f) ?: 1f
                val scale = minOf(availW / bitmap.width, availH / bitmap.height) * imageScale
                val drawW = bitmap.width * scale
                val drawH = bitmap.height * scale
                val left = scratch.centerX() - drawW * 0.5f
                val top = scratch.centerY() - drawH * 0.5f
                scratch.set(left, top, left + drawW, top + drawH)
                val tint = spec?.customImageTint
                bitmapPaint.colorFilter = if (tint != null) {
                    PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_ATOP)
                } else {
                    null
                }
                canvas.drawBitmap(bitmap, null, scratch, bitmapPaint)
                bitmapPaint.colorFilter = null
                scratch.set(kl[i], kt[i] + offset, kr[i], kb[i] + offset)
            } else if (label != null && label.isNotEmpty()) {
                textPaint.color = textColors[i]
                val seekingLabel = spaceSeeking && spec?.action == KeyAction.SPACE
                val drawLabel = if (seekingLabel) "◀ SEEK ▶" else label
                textPaint.textSize = if (seekingLabel) textSizes[i] * 0.72f else textSizes[i]
                val baseline = scratch.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f
                canvas.drawText(drawLabel, scratch.centerX(), baseline, textPaint)
            }

            // 3b. Controller button hint at the bottom-right corner of the key.
            if (controllerHintsEnabled) {
                val hint = hintBitmaps.getOrNull(i)
                if (hint != null && !hint.isRecycled) {
                    val keyW = kr[i] - kl[i]
                    val keyH = kb[i] - kt[i]
                    val size = (keyH * 0.32f).coerceAtMost(keyW * 0.28f)
                        .coerceAtMost(20f * density).coerceAtLeast(8f * density)
                    val pad = 3f * density
                    val left = kr[i] - pad - size
                    val top = kb[i] + offset - pad - size
                    scratch.set(left, top, left + size, top + size)
                    canvas.drawBitmap(hint, null, scratch, bitmapPaint)
                    scratch.set(kl[i], kt[i] + offset, kr[i], kb[i] + offset)
                }
            }

            // 4. Small dot marks keys that have hidden long-press symbols.
            if (spec != null && spec.action == KeyAction.CHARACTER && spec.altCodes.isNotEmpty()) {
                ledPaint.color = (textColors[i] and 0x00FFFFFF) or 0xB0000000.toInt()
                val dotX = kr[i] - 5.5f * density
                val dotY = kt[i] + offset + 5.5f * density
                canvas.drawCircle(dotX, dotY, 1.5f * density, ledPaint)
            }
        }

        // Controller key highlight moved by the left stick or D-pad.
        if (focusIndex in 0 until keyCount && !editMode) {
            val i = focusIndex
            editSelectPaint.color = theme.shiftOneShot.face
            scratch.set(kl[i] + 1.5f, kt[i] + 1.5f, kr[i] - 1.5f, kb[i] - 1.5f)
            canvas.drawRoundRect(scratch, cornerRadiusPx, cornerRadiusPx, editSelectPaint)
            if (controllerHintsEnabled) {
                val press = focusPressBitmap
                if (press != null && !press.isRecycled) {
                    val keyW = kr[i] - kl[i]
                    val keyH = kb[i] - kt[i]
                    val size = (keyH * 0.32f).coerceAtMost(keyW * 0.26f)
                        .coerceAtMost(20f * density).coerceAtLeast(8f * density)
                    val pad = 3f * density
                    scratch.set(kl[i] + pad, kt[i] + pad, kl[i] + pad + size, kt[i] + pad + size)
                    canvas.drawBitmap(press, null, scratch, bitmapPaint)
                }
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

        // Liquid glass: a soft static light band across the keys. No animation loop,
        // so the keyboard does not redraw every frame and never blocks loading.
        if (glassStyle == ThemePalette.GLASS_LIQUID && keyCount > 0 && width > 0) {
            canvas.save()
            canvas.translate(width * 0.18f, 0f)
            canvas.drawRect(0f, 0f, liquidBandWidth, height.toFloat(), liquidPaint)
            canvas.restore()
        }

        // Key press preview with the hidden alternates.
        if (previewActive && previewKeyIndex in 0 until keyCount && !editMode) {
            scratch.set(previewLeft, previewTop, previewRight, previewBottom)
            popupBgPaint.color = popupBgColor
            canvas.drawRoundRect(scratch, cornerRadiusPx, cornerRadiusPx, popupBgPaint)
            popupBorderPaint.color = theme.chassisBorder
            canvas.drawRoundRect(scratch, cornerRadiusPx, cornerRadiusPx, popupBorderPaint)

            val bigTop = previewTop + POPUP_PAD_DP * density
            val bigCenterY = if (previewAltCount > 0) {
                bigTop + PREVIEW_BIG_H_DP * density * 0.5f
            } else {
                (previewTop + previewBottom) * 0.5f
            }
            val mainLabel = previewLabel
            if (!mainLabel.isNullOrEmpty()) {
                textPaint.color = popupTextColor
                textPaint.textSize = previewTextSize
                val baseline = bigCenterY - (textPaint.descent() + textPaint.ascent()) * 0.5f
                canvas.drawText(mainLabel, (previewLeft + previewRight) * 0.5f, baseline, textPaint)
            }
            if (previewAltCount > 0) {
                textPaint.color = previewAltColor
                val altCenterY = bigTop + PREVIEW_BIG_H_DP * density + PREVIEW_ALT_H_DP * density * 0.5f
                for (i in 0 until previewAltCount) {
                    val label = previewAltLabels[i] ?: continue
                    textPaint.textSize = previewAltTextSize[i]
                    val baseline = altCenterY - (textPaint.descent() + textPaint.ascent()) * 0.5f
                    canvas.drawText(label, (previewAltLeft[i] + previewAltRight[i]) * 0.5f, baseline, textPaint)
                }
            }
        }

        // Edit mode: selected key, swap target and dragged key copy.
        if (editMode && keyCount > 0) {
            if (editSelectedIndex in 0 until keyCount) {
                val i = editSelectedIndex
                editSelectPaint.color = theme.shiftOneShot.face
                scratch.set(kl[i] + 1.5f, kt[i] + 1.5f, kr[i] - 1.5f, kb[i] - 1.5f)
                canvas.drawRoundRect(scratch, cornerRadiusPx, cornerRadiusPx, editSelectPaint)
            }
            if (editDragging && editTargetIndex in 0 until keyCount && editTargetIndex != editDragIndex) {
                val i = editTargetIndex
                editTargetPaint.color = theme.ledCapsLock
                scratch.set(kl[i] + 1.5f, kt[i] + 1.5f, kr[i] - 1.5f, kb[i] - 1.5f)
                canvas.drawRoundRect(scratch, cornerRadiusPx, cornerRadiusPx, editTargetPaint)
            }
            if (editDragging && editDragIndex in 0 until keyCount) {
                val i = editDragIndex
                val halfW = (kr[i] - kl[i]) * 0.5f
                val halfH = (kb[i] - kt[i]) * 0.5f
                val left = editDragX - halfW
                val top = editDragY - halfH
                val right = left + kr[i] - kl[i]
                val bottom = top + kb[i] - kt[i]
                skirtPaint.color = skirtColors[i]
                scratch.set(left, top + maxTravelPx, right, bottom + maxTravelPx)
                canvas.drawRoundRect(scratch, cornerRadiusPx, cornerRadiusPx, skirtPaint)
                facePaint.color = faceColors[i]
                scratch.set(left, top, right, bottom)
                canvas.drawRoundRect(scratch, cornerRadiusPx, cornerRadiusPx, facePaint)
                val dragLabel = labels[i]
                if (!dragLabel.isNullOrEmpty()) {
                    textPaint.color = textColors[i]
                    textPaint.textSize = textSizes[i]
                    val baseline = scratch.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f
                    canvas.drawText(dragLabel, scratch.centerX(), baseline, textPaint)
                }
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
        if (editMode) {
            handleEditTouch(event)
            return true
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    if (focusIndex >= 0) focusIndex = -1
                    listener?.onKeyboardTouch()
                }
                if (popupActive) finishPopup(commit = false)
                val idx = event.actionIndex
                val pid = event.getPointerId(idx)
                val x = event.getX(idx)
                val y = event.getY(idx)
                val res = result
                if (res != null) {
                    val keyIdx = engine.hitTest(res, x, y)
                    if (keyIdx in 0 until keyCount) {
                        pointerKeys.put(pid, keyIdx)
                        pressedCount[keyIdx]++
                        invalidate()
                        val spec = specs[keyIdx]!!
                        if (spec.action == KeyAction.SPACE && spaceSeekEnabled) {
                            // Wait for release: a tap types a space, a slide seeks in the text.
                            if (spacePointerId == -1) {
                                spacePointerId = pid
                                spaceLastX = x
                                spaceAccum = 0f
                                spaceTotalDx = 0f
                                spaceKeyIndex = keyIdx
                                spaceSeeking = false
                            }
                        } else {
                            listener?.onKeyDown(spec)
                            if (spec.action == KeyAction.SPACE && spacePointerId == -1) {
                                spacePointerId = pid
                                spaceLastX = x
                                spaceAccum = 0f
                                spaceTotalDx = 0f
                                spaceKeyIndex = keyIdx
                            }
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
                        if (spaceSeekEnabled) {
                            val dx = sx - spaceLastX
                            spaceLastX = sx
                            if (!spaceSeeking) {
                                spaceTotalDx += dx
                                if (abs(spaceTotalDx) >= spaceSeekStartPx) {
                                    spaceSeeking = true
                                    spaceAccum = 0f
                                    listener?.onSpaceSeekState(true)
                                    invalidate()
                                }
                            } else {
                                spaceAccum += dx
                                while (spaceAccum >= spaceStepPx) {
                                    spaceAccum -= spaceStepPx
                                    listener?.onSpaceSlide(1)
                                    listener?.onPopupTick()
                                }
                                while (spaceAccum <= -spaceStepPx) {
                                    spaceAccum += spaceStepPx
                                    listener?.onSpaceSlide(-1)
                                    listener?.onPopupTick()
                                }
                            }
                        } else {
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
                    val keyIdx = spaceKeyIndex
                    val wasSeeking = spaceSeeking
                    val seekWasEnabled = spaceSeekEnabled
                    spacePointerId = -1
                    spaceAccum = 0f
                    spaceTotalDx = 0f
                    spaceSeeking = false
                    spaceKeyIndex = -1
                    if (seekWasEnabled && !wasSeeking && keyIdx in 0 until keyCount) {
                        val key = specs.getOrNull(keyIdx)
                        if (key != null && key.action == KeyAction.SPACE) listener?.onSpaceTap(key)
                    }
                    if (wasSeeking) listener?.onSpaceSeekState(false)
                    invalidate()
                }
                if (popupActive && pid == popupPointerId) {
                    finishPopup(commit = true)
                } else {
                    cancelPending(pid)
                    releasePointer(pid)
                    clearPressPreview(pid)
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
                previewActive = false
                previewPointerId = -1
                previewKeyIndex = -1
                previewAltCount = 0
                val seekWasActive = spaceSeeking
                spacePointerId = -1
                spaceAccum = 0f
                spaceTotalDx = 0f
                spaceSeeking = false
                spaceKeyIndex = -1
                if (seekWasActive) listener?.onSpaceSeekState(false)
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
        previewActive = false
        previewPointerId = -1
        previewKeyIndex = -1
        previewAltCount = 0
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

    private fun hitKeyAt(x: Float, y: Float): Int {
        val res = result ?: return -1
        val idx = engine.hitTest(res, x, y)
        return if (idx in 0 until keyCount) idx else -1
    }

    private fun updateEditIndices() {
        var selected = -1
        if (editSelectedKeyId != null) {
            for (i in 0 until keyCount) {
                if (specs[i]?.id == editSelectedKeyId) {
                    selected = i
                    break
                }
            }
        }
        editSelectedIndex = selected
    }

    private fun resetEditDrag() {
        editTargetIndex = -1
        editDragIndex = -1
        editDownIndex = -1
        editDownX = 0f
        editDownY = 0f
        editDragging = false
        editDragX = 0f
        editDragY = 0f
    }

    private fun cancelActiveTouches() {
        handler.removeCallbacks(longPressRunnable)
        pendingSince.clear()
        pendingDown.clear()
        popupActive = false
        popupPointerId = -1
        popupKeyIndex = -1
        popupCount = 0
        previewActive = false
        previewPointerId = -1
        previewKeyIndex = -1
        previewAltCount = 0
        spacePointerId = -1
        spaceAccum = 0f
        spaceTotalDx = 0f
        spaceSeeking = false
        spaceKeyIndex = -1
        pointerKeys.clear()
        if (pressedCount.isNotEmpty()) pressedCount.fill(0)
    }

    private fun handleEditTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val x = event.getX(0)
                val y = event.getY(0)
                val idx = hitKeyAt(x, y)
                resetEditDrag()
                editDownIndex = idx
                editDragIndex = idx
                editDownX = x
                editDownY = y
                editDragX = x
                editDragY = y
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (editDownIndex in 0 until keyCount) {
                    val x = event.getX(0)
                    val y = event.getY(0)
                    if (!editDragging) {
                        val dx = x - editDownX
                        val dy = y - editDownY
                        if (dx * dx + dy * dy > touchSlop * touchSlop) editDragging = true
                    }
                    if (editDragging) {
                        editDragX = x
                        editDragY = y
                        val target = hitKeyAt(x, y)
                        editTargetIndex = if (target in 0 until keyCount && target != editDragIndex) target else -1
                        invalidate()
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (editDownIndex in 0 until keyCount) {
                    val fromIdx = editDragIndex
                    if (editDragging && editTargetIndex in 0 until keyCount && editTargetIndex != fromIdx) {
                        val from = specs.getOrNull(fromIdx)
                        val to = specs.getOrNull(editTargetIndex)
                        if (from != null && to != null) listener?.onKeyEditSwap(from, to)
                    } else if (!editDragging) {
                        specs.getOrNull(editDownIndex)?.let { listener?.onKeyEditSelected(it) }
                    }
                }
                resetEditDrag()
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                resetEditDrag()
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
            }
            else -> {}
        }
    }

    private fun drawChassisBorder(canvas: Canvas) {
        borderPaint.pathEffect = null
        when (theme.borderStyle) {
            ThemePalette.BORDER_NONE -> return
            ThemePalette.BORDER_DASHED -> {
                borderPaint.color = theme.chassisBorder
                borderPaint.pathEffect = borderDash
                canvas.drawRoundRect(borderRect, cornerRadiusPx, cornerRadiusPx, borderPaint)
                borderPaint.pathEffect = null
            }
            ThemePalette.BORDER_DOUBLE -> {
                borderPaint.color = theme.chassisBorder
                canvas.drawRoundRect(borderRect, cornerRadiusPx, cornerRadiusPx, borderPaint)
                val inset = 4.5f * density
                if (width > inset * 2f && height > inset * 2f) {
                    borderPaint.strokeWidth = (borderWidthPx * 0.6f).coerceAtLeast(1f)
                    scratch.set(borderRect.left + inset, borderRect.top + inset, borderRect.right - inset, borderRect.bottom - inset)
                    canvas.drawRoundRect(scratch, (cornerRadiusPx - inset).coerceAtLeast(0f), (cornerRadiusPx - inset).coerceAtLeast(0f), borderPaint)
                    borderPaint.strokeWidth = borderWidthPx
                }
            }
            ThemePalette.BORDER_CORNER -> {
                borderPaint.color = theme.chassisBorder
                val inset = 1.5f * density
                val len = 16f * density
                val l = borderRect.left + inset
                val t = borderRect.top + inset
                val r = borderRect.right - inset
                val b = borderRect.bottom - inset
                if (r - l > len && b - t > len) {
                    canvas.drawLine(l, t, l + len, t, borderPaint)
                    canvas.drawLine(l, t, l, t + len, borderPaint)
                    canvas.drawLine(r, t, r - len, t, borderPaint)
                    canvas.drawLine(r, t, r, t + len, borderPaint)
                    canvas.drawLine(l, b, l + len, b, borderPaint)
                    canvas.drawLine(l, b, l, b - len, borderPaint)
                    canvas.drawLine(r, b, r - len, b, borderPaint)
                    canvas.drawLine(r, b, r, b - len, borderPaint)
                }
            }
            ThemePalette.BORDER_HUD -> {
                borderPaint.color = theme.chassisBorder
                canvas.drawRoundRect(borderRect, cornerRadiusPx, cornerRadiusPx, borderPaint)
                val inset = 4f * density
                val len = 10f * density
                val l = borderRect.left + inset
                val t = borderRect.top + inset
                val r = borderRect.right - inset
                val b = borderRect.bottom - inset
                if (r - l > len && b - t > len) {
                    canvas.drawLine(l, t, l + len, t, borderPaint)
                    canvas.drawLine(l, t, l, t + len, borderPaint)
                    canvas.drawLine(r, b, r - len, b, borderPaint)
                    canvas.drawLine(r, b, r, b - len, borderPaint)
                    canvas.drawLine(borderRect.centerX() - len, b, borderRect.centerX() + len, b, borderPaint)
                    canvas.drawLine(l, borderRect.centerY(), l + len * 0.5f, borderRect.centerY(), borderPaint)
                }
            }
            else -> {
                borderPaint.color = theme.chassisBorder
                canvas.drawRoundRect(borderRect, cornerRadiusPx, cornerRadiusPx, borderPaint)
            }
        }
    }

    private fun loadKeyBitmap(name: String?): Bitmap? {
        if (name == null) return null
        if (!name.matches(Regex("^[a-z0-9_]{1,32}\\.png$"))) return null
        return try {
            val file = File(File(context.filesDir, "key_images"), name)
            if (!file.isFile) return null
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    private fun preparePressPreview(keyIdx: Int, pid: Int) {
        val res = result ?: return
        val spec = specs[keyIdx] ?: return
        val label = labels[keyIdx] ?: spec.label
        val hidden = if (spec.action == KeyAction.CHARACTER && spec.altCodes.isNotEmpty()) {
            listener?.onKeyPreviewAlternates(spec) ?: spec.altCodes
        } else {
            emptyList()
        }
        val count = minOf(hidden.size, MAX_ALTERNATES)
        val pad = POPUP_PAD_DP * density
        val bigH = PREVIEW_BIG_H_DP * density
        val altH = if (count > 0) PREVIEW_ALT_H_DP * density else 0f
        val panelH = pad * 2f + bigH + altH
        val contentLeft = res.contentLeft
        val contentRight = res.contentRight
        val contentTop = res.contentTop
        val contentBottom = res.contentBottom
        val available = (contentRight - contentLeft).coerceAtLeast(1f)
        val cellGap = PREVIEW_CELL_GAP_DP * density
        val gaps = if (count > 1) cellGap * (count - 1) else 0f
        var cellW = PREVIEW_CELL_W_DP * density
        if (count > 0 && cellW * count + gaps + pad * 2f > available) {
            cellW = ((available - gaps - pad * 2f) / count).coerceAtLeast(8f * density)
        }
        val panelW = if (count > 0) {
            cellW * count + gaps + pad * 2f
        } else {
            val minW = minOf(38f * density, available)
            ((label.length + 2) * 14f * density).coerceIn(minW, available)
        }
        val keyCenterX = (kl[keyIdx] + kr[keyIdx]) * 0.5f
        var left = keyCenterX - panelW * 0.5f
        val maxLeft = (contentRight - panelW).coerceAtLeast(contentLeft)
        left = left.coerceIn(contentLeft, maxLeft)
        previewLeft = left
        previewRight = left + panelW
        val keyGap = POPUP_KEY_GAP_DP * density
        var top = kt[keyIdx] - keyGap - panelH
        if (top < contentTop) {
            top = kb[keyIdx] + keyGap
            val maxTop = (contentBottom - panelH).coerceAtLeast(contentTop)
            if (top > maxTop) top = maxTop
        }
        previewTop = top
        previewBottom = top + panelH
        previewLabel = label
        var mainSize = PREVIEW_BIG_TEXT_DP * density
        val byWidth = (panelW - pad * 2f) / (label.length.coerceAtLeast(1) * 0.62f)
        if (mainSize > byWidth) mainSize = byWidth
        if (mainSize < 9f * density) mainSize = 9f * density
        previewTextSize = mainSize
        previewAltCount = count
        if (count > 0) {
            var cx = previewLeft + pad
            for (i in 0 until count) {
                val alt = hidden[i]
                previewAltLabels[i] = alt
                previewAltLeft[i] = cx
                previewAltRight[i] = cx + cellW
                val inner = (cellW - PREVIEW_TEXT_INSET_DP * density).coerceAtLeast(4f * density)
                val altByWidth = inner / (alt.length.coerceAtLeast(1) * 0.62f)
                previewAltTextSize[i] = (PREVIEW_ALT_TEXT_DP * density)
                    .coerceAtMost(altByWidth)
                    .coerceAtLeast(PREVIEW_ALT_MIN_DP * density)
                cx += cellW + cellGap
            }
            for (i in count until MAX_ALTERNATES) previewAltLabels[i] = null
        }
        previewActive = true
        previewPointerId = pid
        previewKeyIndex = keyIdx
        invalidate()
    }

    private fun clearPressPreview(pid: Int) {
        if (!previewActive || previewPointerId != pid) return
        previewActive = false
        previewPointerId = -1
        previewKeyIndex = -1
        previewAltCount = 0
        invalidate()
    }

    companion object {
        const val KEY_ROW_DP = 52f
        const val MIN_ROW_HEIGHT_DP = 40f
        const val MAX_ROW_HEIGHT_DP = 80f
        const val PADDING_DP = 7f
        const val LONG_PRESS_MS = 350L
        const val ONE_HANDED_FRACTION = 0.24f
        const val SPACE_SLIDE_STEP_DP = 18f
        const val CONTROLLER_PRESS_MS = 90L
        const val MAX_ALTERNATES = 12
        private const val POPUP_CELL_W_DP = 32f
        private const val POPUP_CELL_H_DP = 38f
        private const val POPUP_PAD_DP = 4f
        private const val POPUP_CELL_GAP_DP = 3f
        private const val POPUP_KEY_GAP_DP = 6f
        private const val POPUP_TEXT_MAX_DP = 20f
        private const val POPUP_TEXT_MIN_DP = 9f
        private const val PREVIEW_BIG_H_DP = 28f
        private const val PREVIEW_ALT_H_DP = 18f
        private const val PREVIEW_CELL_W_DP = 26f
        private const val PREVIEW_CELL_GAP_DP = 2f
        private const val PREVIEW_BIG_TEXT_DP = 18f
        private const val PREVIEW_ALT_TEXT_DP = 12f
        private const val PREVIEW_ALT_MIN_DP = 7f
        private const val PREVIEW_TEXT_INSET_DP = 3f
    }
}
