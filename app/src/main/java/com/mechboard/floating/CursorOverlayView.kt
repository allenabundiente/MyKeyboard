package com.mechboard.floating

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import com.mechboard.input.ControllerAction
import com.mechboard.input.ControllerBindings
import kotlin.math.abs
import kotlin.math.max

/**
 * Full-screen transparent accessibility overlay that draws the controller mouse
 * cursor. It takes key focus (so the right stick reaches it) but lets touches
 * pass through to the app below. Right stick moves the cursor, A clicks, B goes
 * back, and the assistive touch combo still toggles the floating button.
 *
 * A hardware keyboard key turns cursor mode off so typing starts again at once.
 */
class CursorOverlayView(
    context: Context,
    private val callbacks: Callbacks
) : View(context) {

    interface Callbacks {
        fun onCursorClick(x: Float, y: Float)
        fun onCursorBack()
        fun onExitCursorMode()
        fun onAssistiveTouchToggle()
        fun isClickableAt(x: Int, y: Int): Boolean
        fun cursorBindings(): ControllerBindings
    }

    enum class Look { MAIN, POINTER, LOADING }

    private val density = resources.displayMetrics.density
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC111318.toInt() }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF111318.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        strokeJoin = Paint.Join.ROUND
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private var cursorX = -1f
    private var cursorY = -1f
    private var wantedX = -1f
    private var wantedY = -1f
    private var sizePx = 40f * density
    private var sensitivity = 1f
    private var mainBitmap: Bitmap? = null
    private var pointerBitmap: Bitmap? = null
    private var loadingBitmap: Bitmap? = null
    private var look = Look.MAIN
    private var lastMoveTime = 0L
    private var lastHoverCheck = 0L
    private var spinDegrees = 0f
    private val held = HashSet<Int>()
    private val arrowPath = Path()
    private val rect = RectF()

    private val spinnerTick = object : Runnable {
        override fun run() {
            if (look != Look.LOADING) return
            spinDegrees = (spinDegrees + 20f) % 360f
            invalidate()
            postDelayed(this, SPIN_INTERVAL_MS)
        }
    }

    /**
     * Applies cursor settings. [startX] and [startY] keep the last position, or
     * -1 to start in the center of the screen. Bitmaps use transparent pixels.
     */
    fun configure(
        sensitivity: Float,
        sizeDp: Float,
        main: Bitmap?,
        pointer: Bitmap?,
        loading: Bitmap?,
        startX: Float = -1f,
        startY: Float = -1f
    ) {
        this.sensitivity = sensitivity.coerceIn(0.2f, 3f)
        sizePx = sizeDp.coerceIn(16f, 96f) * density
        mainBitmap = main
        pointerBitmap = pointer
        loadingBitmap = loading
        wantedX = startX
        wantedY = startY
        if (width > 0 && height > 0) placeInitial()
        invalidate()
    }

    /** Current cursor position in view pixels. */
    fun position(): Pair<Float, Float> = cursorX to cursorY

    /** Shows the loading cursor while a click is sent to the app. */
    fun showLoading() {
        if (look == Look.LOADING) return
        look = Look.LOADING
        removeCallbacks(spinnerTick)
        post(spinnerTick)
        invalidate()
    }

    /** Returns to the main or pointer cursor after a click. */
    fun finishLoading() {
        if (look != Look.LOADING) return
        removeCallbacks(spinnerTick)
        look = Look.MAIN
        lastHoverCheck = 0L
        updateHover(force = true)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        if (cursorX < 0f) placeInitial() else clampCursor()
    }

    private fun placeInitial() {
        val maxX = (width - 1).coerceAtLeast(0).toFloat()
        val maxY = (height - 1).coerceAtLeast(0).toFloat()
        cursorX = if (wantedX >= 0f) wantedX.coerceIn(0f, maxX) else width / 2f
        cursorY = if (wantedY >= 0f) wantedY.coerceIn(0f, maxY) else height / 2f
    }

    private fun clampCursor() {
        cursorX = cursorX.coerceIn(0f, (width - 1).coerceAtLeast(0).toFloat())
        cursorY = cursorY.coerceIn(0f, (height - 1).coerceAtLeast(0).toFloat())
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (!isControllerEvent(event)) return super.onGenericMotionEvent(event)
        if (event.action != MotionEvent.ACTION_MOVE) return true
        if (width <= 0 || height <= 0) return true
        val horizontal = curve(axisValue(event, MotionEvent.AXIS_Z, MotionEvent.AXIS_RX))
        val vertical = curve(axisValue(event, MotionEvent.AXIS_RZ, MotionEvent.AXIS_RY))
        if (horizontal == 0f && vertical == 0f) {
            lastMoveTime = 0L
            return true
        }
        val now = event.eventTime
        val dt = if (lastMoveTime == 0L) DEFAULT_FRAME_S else ((now - lastMoveTime) / 1000f).coerceIn(0.001f, 0.05f)
        lastMoveTime = now
        val baseSpeed = max(width, height) * BASE_SPEED_FRACTION
        val speed = baseSpeed * sensitivity
        cursorX += horizontal * speed * dt
        cursorY += vertical * speed * dt
        clampCursor()
        updateHover(force = false)
        invalidate()
        return true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!isControllerEvent(event)) {
            // A hardware keyboard key: leave cursor mode and let typing work again.
            if (event.action == KeyEvent.ACTION_DOWN) callbacks.onExitCursorMode()
            return true
        }
        val code = event.keyCode
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) held.add(code)
                val bindings = callbacks.cursorBindings()
                val action = bindings.actionForPress(code, held)
                if (action == ControllerAction.ASSISTIVE_TOUCH) {
                    if (event.repeatCount == 0) callbacks.onAssistiveTouchToggle()
                    return true
                }
                if (code == ControllerAction.KEYCODE_BUTTON_A) {
                    if (event.repeatCount == 0) {
                        showLoading()
                        callbacks.onCursorClick(cursorX, cursorY)
                    }
                    return true
                }
                if (code == ControllerAction.KEYCODE_BUTTON_B) {
                    if (event.repeatCount == 0) callbacks.onCursorBack()
                    return true
                }
                return true
            }
            KeyEvent.ACTION_UP -> {
                held.remove(code)
                return true
            }
        }
        return true
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) held.clear()
    }

    private fun updateHover(force: Boolean) {
        if (look == Look.LOADING) return
        if (cursorX < 0f) return
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastHoverCheck < HOVER_INTERVAL_MS) return
        lastHoverCheck = now
        val over = callbacks.isClickableAt(cursorX.toInt().coerceAtLeast(0), cursorY.toInt().coerceAtLeast(0))
        val next = if (over) Look.POINTER else Look.MAIN
        if (next != look) {
            look = next
            invalidate()
        }
    }

    private fun axisValue(event: MotionEvent, firstAxis: Int, secondAxis: Int): Float {
        val first = event.getAxisValue(firstAxis)
        val second = event.getAxisValue(secondAxis)
        return if (abs(second) > abs(first)) second else first
    }

    private fun curve(value: Float): Float {
        val magnitude = abs(value)
        if (magnitude < DEADZONE) return 0f
        val scaled = ((magnitude - DEADZONE) / (1f - DEADZONE)).coerceIn(0f, 1f)
        return (if (value > 0f) 1f else -1f) * scaled * scaled
    }

    private fun isControllerEvent(event: KeyEvent): Boolean {
        val source = event.source
        return (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (source and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD
    }

    private fun isControllerEvent(event: MotionEvent): Boolean {
        val source = event.source
        return (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
    }

    override fun onDraw(canvas: Canvas) {
        if (cursorX < 0f || cursorY < 0f) return
        val bitmap = when (look) {
            Look.MAIN -> mainBitmap
            Look.POINTER -> pointerBitmap
            Look.LOADING -> loadingBitmap
        }
        if (bitmap != null && !bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
            drawBitmapCursor(canvas, bitmap)
        } else {
            when (look) {
                Look.MAIN -> drawArrow(canvas, cursorX, cursorY, sizePx, 1f)
                Look.POINTER -> drawPointerHand(canvas, cursorX, cursorY, sizePx)
                Look.LOADING -> drawLoading(canvas, cursorX, cursorY, sizePx)
            }
        }
    }

    private fun drawBitmapCursor(canvas: Canvas, bitmap: Bitmap) {
        val scale = sizePx / max(bitmap.width, bitmap.height).toFloat()
        val w = bitmap.width * scale
        val h = bitmap.height * scale
        rect.set(cursorX, cursorY, cursorX + w, cursorY + h)
        canvas.drawBitmap(bitmap, null, rect, bitmapPaint)
    }

    private fun drawArrow(canvas: Canvas, x: Float, y: Float, s: Float, scale: Float) {
        val len = s * scale
        arrowPath.reset()
        arrowPath.moveTo(x, y)
        arrowPath.lineTo(x, y + len * 0.78f)
        arrowPath.lineTo(x + len * 0.21f, y + len * 0.61f)
        arrowPath.lineTo(x + len * 0.37f, y + len * 0.96f)
        arrowPath.lineTo(x + len * 0.55f, y + len * 0.88f)
        arrowPath.lineTo(x + len * 0.39f, y + len * 0.54f)
        arrowPath.lineTo(x + len * 0.68f, y + len * 0.54f)
        arrowPath.close()
        canvas.drawPath(arrowPath, shadowPaint)
        canvas.drawPath(arrowPath, fillPaint)
        canvas.drawPath(arrowPath, outlinePaint)
    }

    private fun drawPointerHand(canvas: Canvas, x: Float, y: Float, s: Float) {
        // Fallback hand pointer: finger, palm and thumb in white with a dark edge.
        val pad = 1.4f * density
        canvas.save()
        canvas.translate(pad, pad)
        drawHandShapes(canvas, x, y, s, shadowPaint)
        canvas.restore()
        drawHandShapes(canvas, x, y, s, fillPaint)
        drawHandOutline(canvas, x, y, s)
    }

    private fun drawHandShapes(canvas: Canvas, x: Float, y: Float, s: Float, paint: Paint) {
        rect.set(x + 0.40f * s, y + 0.02f * s, x + 0.56f * s, y + 0.60f * s)
        canvas.drawRoundRect(rect, s * 0.08f, s * 0.08f, paint)
        rect.set(x + 0.20f * s, y + 0.42f * s, x + 0.74f * s, y + 0.94f * s)
        canvas.drawRoundRect(rect, s * 0.17f, s * 0.17f, paint)
        rect.set(x + 0.08f * s, y + 0.50f * s, x + 0.32f * s, y + 0.80f * s)
        canvas.drawRoundRect(rect, s * 0.12f, s * 0.12f, paint)
    }

    private fun drawHandOutline(canvas: Canvas, x: Float, y: Float, s: Float) {
        rect.set(x + 0.40f * s, y + 0.02f * s, x + 0.56f * s, y + 0.60f * s)
        canvas.drawRoundRect(rect, s * 0.08f, s * 0.08f, outlinePaint)
        rect.set(x + 0.20f * s, y + 0.42f * s, x + 0.74f * s, y + 0.94f * s)
        canvas.drawRoundRect(rect, s * 0.17f, s * 0.17f, outlinePaint)
        rect.set(x + 0.08f * s, y + 0.50f * s, x + 0.32f * s, y + 0.80f * s)
        canvas.drawRoundRect(rect, s * 0.12f, s * 0.12f, outlinePaint)
    }

    private fun drawLoading(canvas: Canvas, x: Float, y: Float, s: Float) {
        val cx = x + s * 0.5f
        val cy = y + s * 0.5f
        val r = s * 0.36f
        val baseWidth = s * 0.14f
        arcPaint.strokeWidth = baseWidth + 2f * density
        arcPaint.color = 0xCC111318.toInt()
        canvas.drawArc(cx - r, cy - r, cx + r, cy + r, 0f, 360f, false, arcPaint)
        arcPaint.strokeWidth = baseWidth
        arcPaint.color = 0xFFFFFFFF.toInt()
        canvas.drawArc(cx - r, cy - r, cx + r, cy + r, spinDegrees, 270f, false, arcPaint)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(spinnerTick)
        super.onDetachedFromWindow()
    }

    private companion object {
        const val DEADZONE = 0.16f
        const val BASE_SPEED_FRACTION = 0.45f
        const val DEFAULT_FRAME_S = 0.016f
        const val HOVER_INTERVAL_MS = 160L
        const val SPIN_INTERVAL_MS = 16L
    }
}
