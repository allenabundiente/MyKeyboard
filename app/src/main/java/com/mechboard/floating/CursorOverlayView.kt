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
import com.mechboard.input.ControllerKeyCapture
import com.mechboard.input.ControllerKeyTracker
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/**
 * Full-screen transparent accessibility overlay that draws the controller mouse
 * cursor. It takes key focus (so the sticks reach it) but lets touches
 * pass through to the app below. The right stick moves the cursor with a smooth
 * speed curve; a Cursor setting can use the left stick instead. A is the left
 * click (hold to drag), B is the right click (Back
 * or context menu), X is the scroll wheel click (home), Y is the double click
 * and the assistive touch combo still toggles the floating button. These
 * cursor actions and the outside toggles can be rebound in setup.
 *
 * Autoscroll works like mouse middle-click autoscroll: press the autoscroll
 * button (right stick click by default) to turn it on. Move the cursor stick in
 * a direction to scroll the app that way; a larger tilt scrolls faster and the
 * center stops. Press the left click to stop scrolling and click there. Press
 * the right click or the autoscroll button again to stop without a click.
 * D-pad up and down also scroll the app under the cursor while held; a Cursor
 * setting turns this off so D-pad up and down run their controller bindings.
 * A real Bluetooth or USB mouse also drives the cursor on Android 14 and newer:
 * movement moves the cursor, left click clicks, right click uses Back or the
 * context menu setting, the wheel click goes home, and the wheel scrolls the
 * app under the cursor. A long left hold picks up a drag; move the mouse, then
 * left click again to drop. Android 14 cancels injected gestures when a held
 * mouse moves, so the drop sends the drag as one gesture. The mouse side Back
 * button goes Back and the side Forward button scrolls the app forward. Mouse
 * scroll speed, inverted scroll, swapped left and right buttons, side-button
 * switches, drag hold time and double-click speed can be changed in MechBoard
 * setup. Autoscroll speed and button binding can also be changed there.
 *
 * A hardware keyboard typing key pauses cursor mode so typing starts again at
 * once. Device Back, Home and recent apps keys never close the cursor: the
 * cursor stays on screen like a mouse pointer. Press a controller button, or
 * close the keyboard, to get the cursor back after typing.
 */
class CursorOverlayView(
    context: Context,
    private val callbacks: Callbacks
) : View(context) {

    interface Callbacks {
        fun onCursorClick(x: Float, y: Float, count: Int)
        fun onCursorBack()
        fun onCursorHome()
        fun onCursorMenu(x: Float, y: Float)
        fun onCursorDragStart(x: Float, y: Float)
        fun onCursorDragMove(x: Float, y: Float)
        fun onCursorDragEnd(x: Float, y: Float)
        fun onCursorDragCancel()
        fun onCursorActivity(label: String)
        fun onExitCursorMode()
        fun onAssistiveTouchToggle()
        fun onOpenRecentApps()
        fun onToggleCursorMode()
        fun isClickableAt(x: Int, y: Int): Boolean
        fun cursorBindings(): ControllerBindings
        fun isMouseLeftEnabled(): Boolean
        fun isMouseRightEnabled(): Boolean
        fun isMouseWheelEnabled(): Boolean
        fun isMouseDoubleEnabled(): Boolean
        fun isMouseRightMenu(): Boolean
        fun isMouseButtonsSwapped(): Boolean
        fun isMouseScrollInverted(): Boolean
        fun isMouseSideBackEnabled(): Boolean
        fun isMouseSideForwardEnabled(): Boolean
        fun mouseDragHoldMs(): Long
        fun mouseDoubleClickMs(): Long
        fun isLeftStickCursor(): Boolean
        fun isDpadScrollEnabled(): Boolean
        fun onCursorScroll(vertical: Float, horizontal: Float, x: Int, y: Int)
        fun onMouseWheelScroll(vertical: Float, horizontal: Float, x: Int, y: Int)
        fun onMouseForward(x: Int, y: Int)
        fun onAutoscrollChanged(active: Boolean)
    }

    enum class Look { MAIN, POINTER, LOADING, SCROLL }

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
    private val chevronPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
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
    private var scrollBitmap: Bitmap? = null
    private var look = Look.MAIN
    private var lastHoverCheck = 0L
    private var spinDegrees = 0f
    private var autoscroll = false
    private var targetVX = 0f
    private var targetVY = 0f
    private var velocityX = 0f
    private var velocityY = 0f
    private var scrollVX = 0f
    private var scrollVY = 0f
    private var dpadScrollY = 0
    private var mouseButtons = 0
    private var mouseLeftHeld = false
    private var mouseDragSelecting = false
    private var mouseDropPending = false
    private var mouseDragStartX = 0f
    private var mouseDragStartY = 0f
    private val mouseWheelStop = Runnable {
        callbacks.onCursorScroll(0f, 0f, cursorX.toInt(), cursorY.toInt())
    }
    private var scrollInputSent = false
    private var lastFrameTime = 0L
    private var framePosted = false
    private var leftDown = false
    private var leftCode = 0
    private var dragging = false
    private var lastClickAt = 0L
    private var lastClickX = 0f
    private var lastClickY = 0f
    private val dragHoldRunnable = Runnable { startDragIfHeld() }
    private val loadingTimeout = Runnable { finishLoading() }
    private val keys = ControllerKeyTracker()
    private val keyFlush = Runnable {
        for (single in keys.flushPendingSingles(SystemClock.uptimeMillis())) {
            handleSingleAction(single.keyCode, single.action, held = true)
        }
    }
    private val arrowPath = Path()
    private val scrollPath = Path()
    private val rect = RectF()

    private val spinnerTick = object : Runnable {
        override fun run() {
            if (look != Look.LOADING) return
            spinDegrees = (spinDegrees + 20f) % 360f
            invalidate()
            postDelayed(this, SPIN_INTERVAL_MS)
        }
    }

    /** Moves the cursor every display frame with smooth speed, or sends scroll input. */
    private val frameTick = object : Runnable {
        override fun run() {
            framePosted = false
            if (width <= 0 || height <= 0) return
            val now = SystemClock.uptimeMillis()
            val dt = ((now - lastFrameTime) / 1000f).coerceIn(0.001f, 0.05f)
            lastFrameTime = now
            if (autoscroll || dpadScrollY != 0) {
                targetVX = 0f
                targetVY = 0f
                velocityX = 0f
                velocityY = 0f
                sendScrollInput()
                if (dpadScrollY != 0 || (autoscroll && (scrollVX != 0f || scrollVY != 0f))) {
                    scheduleFrame()
                }
                return
            }
            val blend = 1f - exp(-dt / SMOOTH_TIME_S)
            velocityX += (targetVX - velocityX) * blend
            velocityY += (targetVY - velocityY) * blend
            if (targetVX == 0f && abs(velocityX) < STOP_SPEED) velocityX = 0f
            if (targetVY == 0f && abs(velocityY) < STOP_SPEED) velocityY = 0f
            if (velocityX != 0f || velocityY != 0f) {
                val maxX = (width - 1).coerceAtLeast(0).toFloat()
                val maxY = (height - 1).coerceAtLeast(0).toFloat()
                cursorX = (cursorX + velocityX * dt).coerceIn(0f, maxX)
                cursorY = (cursorY + velocityY * dt).coerceIn(0f, maxY)
                updateHover(force = false)
                if (dragging) callbacks.onCursorDragMove(cursorX, cursorY)
                invalidate()
            }
            if (targetVX != 0f || targetVY != 0f || velocityX != 0f || velocityY != 0f) {
                scheduleFrame()
            }
        }
    }

    private fun scheduleFrame() {
        if (framePosted) return
        framePosted = true
        postOnAnimation(frameTick)
    }

    /** Sends the scroll vector to the service. A zero vector stops the scroll. */
    private fun sendScrollInput() {
        val vertical: Float
        val horizontal: Float
        if (dpadScrollY != 0) {
            vertical = dpadScrollY * DPAD_SCROLL_STRENGTH
            horizontal = if (autoscroll) scrollVX else 0f
        } else {
            vertical = scrollVY
            horizontal = scrollVX
        }
        if (vertical == 0f && horizontal == 0f) {
            if (scrollInputSent) {
                scrollInputSent = false
                callbacks.onCursorScroll(0f, 0f, cursorX.toInt(), cursorY.toInt())
            }
            return
        }
        scrollInputSent = true
        callbacks.onCursorScroll(vertical, horizontal, cursorX.toInt(), cursorY.toInt())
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
        scroll: Bitmap? = null,
        startX: Float = -1f,
        startY: Float = -1f
    ) {
        this.sensitivity = sensitivity.coerceIn(0.2f, 3f)
        sizePx = sizeDp.coerceIn(16f, 96f) * density
        mainBitmap = main
        pointerBitmap = pointer
        loadingBitmap = loading
        scrollBitmap = scroll
        wantedX = startX
        wantedY = startY
        if (width > 0 && height > 0) placeInitial()
        invalidate()
    }

    /** Current cursor position in view pixels. */
    fun position(): Pair<Float, Float> = cursorX to cursorY

    /** True while autoscroll is on. */
    fun isAutoscrolling(): Boolean = autoscroll

    /** Shows the loading cursor while a click is sent to the app. */
    fun showLoading() {
        if (look == Look.LOADING) return
        look = Look.LOADING
        removeCallbacks(spinnerTick)
        removeCallbacks(loadingTimeout)
        post(spinnerTick)
        postDelayed(loadingTimeout, LOADING_TIMEOUT_MS)
        invalidate()
    }

    /** Returns to the main or pointer cursor after a click. */
    fun finishLoading() {
        removeCallbacks(loadingTimeout)
        if (look != Look.LOADING) return
        removeCallbacks(spinnerTick)
        look = if (autoscroll) Look.SCROLL else Look.MAIN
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
        val sx: Float
        val sy: Float
        if (callbacks.isLeftStickCursor()) {
            sx = event.getAxisValue(MotionEvent.AXIS_X)
            sy = event.getAxisValue(MotionEvent.AXIS_Y)
        } else {
            sx = axisValue(event, MotionEvent.AXIS_Z, MotionEvent.AXIS_RX)
            sy = axisValue(event, MotionEvent.AXIS_RZ, MotionEvent.AXIS_RY)
        }
        val curve = stickCurve(sx, sy)
        val dx = curve.first
        val dy = curve.second
        if (autoscroll) {
            // Autoscroll: the stick scrolls the page, the cursor stays in place.
            targetVX = 0f
            targetVY = 0f
            velocityX = 0f
            velocityY = 0f
            scrollVX = dx
            scrollVY = dy
            if (dx != 0f || dy != 0f) ensureFrames()
            return true
        }
        scrollVX = 0f
        scrollVY = 0f
        val speed = max(width, height) * BASE_SPEED_FRACTION * sensitivity
        targetVX = dx * speed
        targetVY = dy * speed
        ensureFrames()
        return true
    }

    private fun ensureFrames() {
        if (framePosted) return
        lastFrameTime = SystemClock.uptimeMillis()
        scheduleFrame()
    }

    /** Radial deadzone and a fine-control curve: slow near center, fast at the edge. */
    private fun stickCurve(x: Float, y: Float): Pair<Float, Float> {
        val magnitude = kotlin.math.sqrt(x * x + y * y)
        if (magnitude < DEADZONE) return 0f to 0f
        val scaled = ((magnitude - DEADZONE) / (1f - DEADZONE)).coerceIn(0f, 1f)
        val curved = scaled * scaled
        return (x / magnitude * curved) to (y / magnitude * curved)
    }

    private fun setAutoscroll(active: Boolean) {
        if (autoscroll == active) return
        if (active) cancelLeftHold()
        autoscroll = active
        targetVX = 0f
        targetVY = 0f
        velocityX = 0f
        velocityY = 0f
        scrollVX = 0f
        scrollVY = 0f
        look = if (active) Look.SCROLL else Look.MAIN
        lastHoverCheck = 0L
        if (!active) {
            updateHover(force = true)
            sendScrollInput()
        }
        invalidate()
        callbacks.onAutoscrollChanged(active)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Keymap setup owns every controller key while it waits for a binding.
        if (ControllerKeyCapture.active) return true
        if (!isControllerEvent(event)) return handleOtherKey(event)
        val code = event.keyCode
        if ((code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) &&
            callbacks.isDpadScrollEnabled()
        ) {
            return handleDpadScrollKey(event)
        }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) pressControllerButton(code)
                return true
            }
            KeyEvent.ACTION_UP -> {
                val released = keys.release(callbacks.cursorBindings(), code)
                if (released != null) handleSingleAction(code, released, held = false)
                if (leftDown && (leftCode == code || leftCode == 0)) endLeftPress()
                return true
            }
        }
        return true
    }

    /**
     * Handles a real mouse or trackpad event from the accessibility service.
     * The cursor actions are the same as for the controller: left click or hold to
     * drag, right click (Back or context menu), wheel click (home) and wheel scroll.
     */
    fun onMouseEvent(event: MotionEvent) {
        if (width <= 0 || height <= 0) return
        val location = IntArray(2)
        getLocationOnScreen(location)
        moveCursorTo(event.x - location[0], event.y - location[1])
        val action = event.actionMasked
        var buttons = event.buttonState
        if (action == MotionEvent.ACTION_BUTTON_PRESS) buttons = buttons or event.actionButton
        if (action == MotionEvent.ACTION_BUTTON_RELEASE) buttons = buttons and event.actionButton.inv()
        val swapped = callbacks.isMouseButtonsSwapped()
        val rawPressed = buttons and mouseButtons.inv()
        val rawReleased = mouseButtons and buttons.inv()
        mouseButtons = buttons
        val pressed = if (swapped) swapPrimarySecondary(rawPressed) else rawPressed
        val released = if (swapped) swapPrimarySecondary(rawReleased) else rawReleased
        if (pressed and MotionEvent.BUTTON_PRIMARY != 0) mouseLeftPress()
        if (released and MotionEvent.BUTTON_PRIMARY != 0) mouseLeftRelease()
        if (pressed and MotionEvent.BUTTON_SECONDARY != 0) {
            if (mouseDragSelecting) {
                cancelMouseDragSelection()
                callbacks.onCursorActivity("Mouse drag cancel")
            } else {
                rightClick()
            }
        }
        if (pressed and MotionEvent.BUTTON_TERTIARY != 0) {
            if (mouseDragSelecting) cancelMouseDragSelection()
            wheelClick()
        }
        if (pressed and MotionEvent.BUTTON_BACK != 0) {
            if (callbacks.isMouseSideBackEnabled()) {
                if (mouseDragSelecting) cancelMouseDragSelection()
                callbacks.onCursorBack()
                callbacks.onCursorActivity("Mouse back")
            }
        }
        if (pressed and MotionEvent.BUTTON_FORWARD != 0) {
            if (callbacks.isMouseSideForwardEnabled()) {
                if (mouseDragSelecting) cancelMouseDragSelection()
                forwardAtCursor()
            }
        }
        if (action == MotionEvent.ACTION_SCROLL && !leftDown && !dragging && !mouseDragSelecting) {
            var vertical = -event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            var horizontal = -event.getAxisValue(MotionEvent.AXIS_HSCROLL)
            if (callbacks.isMouseScrollInverted()) {
                vertical = -vertical
                horizontal = -horizontal
            }
            if (vertical != 0f || horizontal != 0f) {
                callbacks.onMouseWheelScroll(
                    vertical.coerceIn(-1f, 1f), horizontal.coerceIn(-1f, 1f),
                    cursorX.toInt(), cursorY.toInt()
                )
                callbacks.onCursorActivity("Mouse wheel scroll")
                removeCallbacks(mouseWheelStop)
                postDelayed(mouseWheelStop, MOUSE_WHEEL_SCROLL_MS)
            }
        }
    }

    /** Swaps the primary and secondary mouse button bits when the buttons are swapped. */
    private fun swapPrimarySecondary(mask: Int): Int {
        var out = mask and (MotionEvent.BUTTON_PRIMARY or MotionEvent.BUTTON_SECONDARY).inv()
        if (mask and MotionEvent.BUTTON_PRIMARY != 0) out = out or MotionEvent.BUTTON_SECONDARY
        if (mask and MotionEvent.BUTTON_SECONDARY != 0) out = out or MotionEvent.BUTTON_PRIMARY
        return out
    }

    /** Side Forward button: scrolls the app forward under the cursor for a short burst. */
    private fun forwardAtCursor() {
        if (autoscroll) setAutoscroll(false)
        removeCallbacks(mouseWheelStop)
        callbacks.onMouseForward(cursorX.toInt(), cursorY.toInt())
        callbacks.onCursorActivity("Mouse forward")
        postDelayed(mouseWheelStop, MOUSE_FORWARD_SCROLL_MS)
    }

    /** Moves the cursor to a mouse pointer position in view coordinates. */
    private fun moveCursorTo(x: Float, y: Float) {
        val maxX = (width - 1).coerceAtLeast(0).toFloat()
        val maxY = (height - 1).coerceAtLeast(0).toFloat()
        val nextX = x.coerceIn(0f, maxX)
        val nextY = y.coerceIn(0f, maxY)
        if (nextX == cursorX && nextY == cursorY) return
        cursorX = nextX
        cursorY = nextY
        targetVX = 0f
        targetVY = 0f
        velocityX = 0f
        velocityY = 0f
        updateHover(force = false)
        if (dragging) callbacks.onCursorDragMove(cursorX, cursorY)
        invalidate()
    }

    /**
     * Left mouse button. A short press clicks. Hold it for the drag hold time to
     * pick up a drag; then release, move the mouse and left click again to drop.
     * Android 14 cancels injected touch gestures when a held mouse moves, so
     * the drop dispatches the drag as one gesture after the second click.
     */
    private fun mouseLeftPress() {
        if (!callbacks.isMouseLeftEnabled()) return
        if (autoscroll) {
            setAutoscroll(false)
            clickAtCursor()
            return
        }
        if (mouseDragSelecting) {
            mouseDropPending = true
            mouseLeftHeld = true
            return
        }
        if (leftDown) return
        leftDown = true
        leftCode = MOUSE_POINTER_CODE
        mouseLeftHeld = true
        removeCallbacks(dragHoldRunnable)
        postDelayed(dragHoldRunnable, callbacks.mouseDragHoldMs().coerceAtLeast(1L))
    }

    private fun mouseLeftRelease() {
        if (mouseDragSelecting) {
            mouseLeftHeld = false
            if (mouseDropPending) {
                mouseDropPending = false
                finishMouseDragDrop()
            }
            return
        }
        if (!mouseLeftHeld) return
        mouseLeftHeld = false
        if (leftCode == MOUSE_POINTER_CODE) endLeftPress()
    }

    private fun finishMouseDragDrop() {
        if (!mouseDragSelecting) return
        val startX = mouseDragStartX
        val startY = mouseDragStartY
        mouseDragSelecting = false
        mouseDropPending = false
        leftDown = false
        leftCode = 0
        removeCallbacks(dragHoldRunnable)
        dragging = true
        callbacks.onCursorDragStart(startX, startY)
        callbacks.onCursorDragMove(cursorX, cursorY)
        dragging = false
        callbacks.onCursorDragEnd(cursorX, cursorY)
        callbacks.onCursorActivity("Left drop")
        lastHoverCheck = 0L
        updateHover(force = true)
        invalidate()
    }

    private fun cancelMouseDragSelection() {
        if (!mouseDragSelecting) return
        mouseDragSelecting = false
        mouseDropPending = false
        leftDown = false
        leftCode = 0
        mouseLeftHeld = false
        removeCallbacks(dragHoldRunnable)
        finishLoading()
        invalidate()
    }

    /** True when a key event comes from a mouse, for example a mouse side button. */
    private fun isMouseKey(event: KeyEvent): Boolean =
        (event.source and InputDevice.SOURCE_MOUSE) != 0 ||
            event.device?.supportsSource(InputDevice.SOURCE_MOUSE) == true

    /** D-pad up and down scroll the app under the cursor while held. */
    private fun handleDpadScrollKey(event: KeyEvent): Boolean {
        val dir = if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) 1 else -1
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    dpadScrollY = dir
                    ensureFrames()
                }
            }
            KeyEvent.ACTION_UP -> {
                if (dpadScrollY == dir) dpadScrollY = 0
                sendScrollInput()
            }
        }
        return true
    }

    /**
     * Non-controller keys. Device Back, Home and recent apps act as usual and
     * never close the cursor. A typing key pauses cursor mode until the keyboard
     * closes or a controller button is pressed again.
     */
    private fun handleOtherKey(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_BACK -> {
                if (down) {
                    if (!isMouseKey(event) || callbacks.isMouseSideBackEnabled()) callbacks.onCursorBack()
                }
                return true
            }
            KeyEvent.KEYCODE_FORWARD -> {
                if (down) {
                    if (!isMouseKey(event) || callbacks.isMouseSideForwardEnabled()) forwardAtCursor()
                }
                return true
            }
            KeyEvent.KEYCODE_HOME -> {
                if (down) callbacks.onCursorHome()
                return true
            }
            KeyEvent.KEYCODE_APP_SWITCH -> {
                if (down) callbacks.onOpenRecentApps()
                return true
            }
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_CAMERA,
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_SEARCH,
            KeyEvent.KEYCODE_ASSIST -> return false
        }
        if (down) callbacks.onExitCursorMode()
        return true
    }

    /** Resolves a new controller button press. Combo members wait for their partner. */
    private fun pressControllerButton(code: Int) {
        val bindings = callbacks.cursorBindings()
        val action = keys.press(bindings, code, SystemClock.uptimeMillis(), ControllerAction.outsidePreference)
        if (action != null) {
            if (action == ControllerAction.MOUSE_LEFT) {
                leftPress(code)
                return
            }
            if (runAction(action)) return
        }
        if (action == null && keys.hasPending()) {
            removeCallbacks(keyFlush)
            postDelayed(keyFlush, ControllerKeyTracker.COMBO_WINDOW_MS)
        }
        // A combo member waits for its partner. Its single action runs on release or after the window.
        if (bindings.isComboMember(code)) return
        runRawCursorAction(code)
    }

    /**
     * Runs the single action of a button that was pressed alone and did not
     * start a combo. [held] is true when the combo window ended while the button
     * was still down. A left mouse press waits for release to click or drag.
     */
    private fun handleSingleAction(code: Int, action: ControllerAction, held: Boolean) {
        if (action == ControllerAction.MOUSE_LEFT) {
            if (held) leftPress(code) else clickAtCursor()
            return
        }
        if (runAction(action)) return
        runRawCursorAction(code)
    }

    /** Default mouse buttons for the shared controller buttons A and B. */
    private fun runRawCursorAction(code: Int) {
        when (code) {
            ControllerAction.KEYCODE_BUTTON_A -> leftPress(code)
            ControllerAction.KEYCODE_BUTTON_B -> rightClick()
        }
    }

    /** Starts a left click hold. A short press clicks; a long hold starts a drag. */
    private fun leftPress(code: Int) {
        if (!callbacks.isMouseLeftEnabled()) return
        if (autoscroll) {
            setAutoscroll(false)
            clickAtCursor()
            return
        }
        leftDown = true
        leftCode = code
        removeCallbacks(dragHoldRunnable)
        postDelayed(dragHoldRunnable, callbacks.mouseDragHoldMs().coerceAtLeast(1L))
    }

    private fun startDragIfHeld() {
        if (!leftDown || dragging || autoscroll) return
        if (leftCode == MOUSE_POINTER_CODE) {
            if (!mouseLeftHeld) return
            leftDown = false
            leftCode = 0
            mouseDragSelecting = true
            mouseDropPending = false
            mouseDragStartX = cursorX
            mouseDragStartY = cursorY
            lastClickAt = 0L
            showLoading()
            removeCallbacks(loadingTimeout)
            callbacks.onCursorActivity("Mouse drag pick")
            invalidate()
            return
        }
        dragging = true
        lastClickAt = 0L
        callbacks.onCursorDragStart(cursorX, cursorY)
        callbacks.onCursorActivity("Left drag")
        invalidate()
    }

    /** Ends a left click hold: a click on a short press, a drop after a drag. */
    private fun endLeftPress() {
        if (!leftDown) return
        leftDown = false
        leftCode = 0
        removeCallbacks(dragHoldRunnable)
        if (dragging) {
            dragging = false
            callbacks.onCursorDragEnd(cursorX, cursorY)
            callbacks.onCursorActivity("Left drop")
            lastHoverCheck = 0L
            updateHover(force = true)
            invalidate()
        } else {
            clickAtCursor()
        }
    }

    /** Clicks at the cursor. A second click in the window becomes a double click. */
    private fun clickAtCursor() {
        val now = SystemClock.uptimeMillis()
        val near = abs(cursorX - lastClickX) <= DOUBLE_CLICK_SLOP_DP * density &&
            abs(cursorY - lastClickY) <= DOUBLE_CLICK_SLOP_DP * density
        val double = callbacks.isMouseDoubleEnabled() &&
            lastClickAt != 0L && now - lastClickAt <= callbacks.mouseDoubleClickMs() && near
        if (double) {
            lastClickAt = 0L
            performDoubleClick()
        } else {
            lastClickAt = now
            lastClickX = cursorX
            lastClickY = cursorY
            showLoading()
            callbacks.onCursorClick(cursorX, cursorY, 1)
            callbacks.onCursorActivity("Left click")
        }
    }

    /** Double click action: two quick taps at the cursor. */
    private fun performDoubleClick() {
        if (!callbacks.isMouseDoubleEnabled()) return
        lastClickAt = 0L
        showLoading()
        callbacks.onCursorClick(cursorX, cursorY, 2)
        callbacks.onCursorActivity("Double click")
    }

    /** Opens the context menu (long press) at the cursor. */
    private fun contextMenu() {
        showLoading()
        callbacks.onCursorMenu(cursorX, cursorY)
        callbacks.onCursorActivity("Context menu")
    }

    /** Right click: stop autoscroll, open a context menu, or go back. */
    private fun rightClick() {
        if (!callbacks.isMouseRightEnabled()) return
        if (autoscroll) {
            setAutoscroll(false)
            return
        }
        if (callbacks.isMouseRightMenu()) {
            contextMenu()
        } else {
            callbacks.onCursorBack()
            callbacks.onCursorActivity("Right click (back)")
        }
    }

    /** Scroll wheel click: stop autoscroll and go to the home screen. */
    private fun wheelClick() {
        if (!callbacks.isMouseWheelEnabled()) return
        if (autoscroll) setAutoscroll(false)
        callbacks.onCursorHome()
        callbacks.onCursorActivity("Wheel click (home)")
    }

    /** Drops a held left press or drag and tells the service to cancel it. */
    private fun cancelLeftHold() {
        removeCallbacks(dragHoldRunnable)
        leftDown = false
        leftCode = 0
        mouseLeftHeld = false
        val selecting = mouseDragSelecting
        mouseDragSelecting = false
        mouseDropPending = false
        if (selecting) finishLoading()
        if (dragging) {
            dragging = false
            callbacks.onCursorDragCancel()
            invalidate()
        }
    }

    /** Runs cursor actions that need the service. True when handled. */
    private fun runAction(action: ControllerAction): Boolean = when (action) {
        ControllerAction.ASSISTIVE_TOUCH -> {
            callbacks.onAssistiveTouchToggle()
            true
        }
        ControllerAction.CURSOR_SCROLL -> {
            setAutoscroll(!autoscroll)
            true
        }
        ControllerAction.RECENT_APPS -> {
            callbacks.onOpenRecentApps()
            true
        }
        ControllerAction.CURSOR_TOGGLE -> {
            callbacks.onToggleCursorMode()
            true
        }
        ControllerAction.MOUSE_RIGHT -> {
            rightClick()
            true
        }
        ControllerAction.MOUSE_WHEEL -> {
            wheelClick()
            true
        }
        ControllerAction.MOUSE_DOUBLE -> {
            if (autoscroll) {
                setAutoscroll(false)
            } else {
                performDoubleClick()
            }
            true
        }
        ControllerAction.MOUSE_MENU -> {
            if (autoscroll) setAutoscroll(false)
            contextMenu()
            true
        }
        else -> false
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) {
            removeCallbacks(keyFlush)
            keys.clear()
            cancelLeftHold()
            lastClickAt = 0L
            targetVX = 0f
            targetVY = 0f
            velocityX = 0f
            velocityY = 0f
            scrollVX = 0f
            scrollVY = 0f
            dpadScrollY = 0
            mouseButtons = 0
            removeCallbacks(mouseWheelStop)
            callbacks.onCursorScroll(0f, 0f, cursorX.toInt(), cursorY.toInt())
            sendScrollInput()
        }
    }

    private fun updateHover(force: Boolean) {
        if (look == Look.LOADING || autoscroll || dragging) return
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

    private fun isControllerEvent(event: KeyEvent): Boolean {
        if (ControllerAction.isControllerButtonCode(event.keyCode)) return true
        val source = event.source
        return (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (source and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD
    }

    private fun isControllerEvent(event: MotionEvent): Boolean {
        val source = event.source
        return (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (source and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD
    }

    override fun onDraw(canvas: Canvas) {
        if (cursorX < 0f || cursorY < 0f) return
        val drawLook = if (dragging) Look.POINTER else look
        val bitmap = when (drawLook) {
            Look.MAIN -> mainBitmap
            Look.POINTER -> pointerBitmap
            Look.LOADING -> loadingBitmap
            Look.SCROLL -> scrollBitmap
        }
        if (bitmap != null && !bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
            drawBitmapCursor(canvas, bitmap)
        } else {
            when (drawLook) {
                Look.MAIN -> drawArrow(canvas, cursorX, cursorY, sizePx, 1f)
                Look.POINTER -> drawPointerHand(canvas, cursorX, cursorY, sizePx)
                Look.LOADING -> drawLoading(canvas, cursorX, cursorY, sizePx)
                Look.SCROLL -> drawAutoscroll(canvas, cursorX, cursorY, sizePx)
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

    /** Fallback autoscroll icon: an up chevron and a down chevron, white with a dark edge. */
    private fun drawAutoscroll(canvas: Canvas, x: Float, y: Float, s: Float) {
        val cx = x + s * 0.5f
        val half = s * 0.28f
        val drop = s * 0.22f
        val top = y + s * 0.22f
        val bottom = y + s * 0.78f
        scrollPath.reset()
        scrollPath.moveTo(cx - half, top + drop)
        scrollPath.lineTo(cx, top)
        scrollPath.lineTo(cx + half, top + drop)
        scrollPath.moveTo(cx - half, bottom - drop)
        scrollPath.lineTo(cx, bottom)
        scrollPath.lineTo(cx + half, bottom - drop)
        chevronPaint.strokeWidth = s * 0.14f + 2.4f * density
        chevronPaint.color = 0xCC111318.toInt()
        canvas.drawPath(scrollPath, chevronPaint)
        chevronPaint.strokeWidth = s * 0.14f
        chevronPaint.color = 0xFFFFFFFF.toInt()
        canvas.drawPath(scrollPath, chevronPaint)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(keyFlush)
        removeCallbacks(spinnerTick)
        removeCallbacks(loadingTimeout)
        removeCallbacks(frameTick)
        removeCallbacks(dragHoldRunnable)
        removeCallbacks(mouseWheelStop)
        framePosted = false
        leftDown = false
        leftCode = 0
        mouseLeftHeld = false
        mouseButtons = 0
        mouseDragSelecting = false
        mouseDropPending = false
        dragging = false
        dpadScrollY = 0
        scrollInputSent = false
        keys.clear()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val DEADZONE = 0.16f
        const val BASE_SPEED_FRACTION = 0.45f
        const val SMOOTH_TIME_S = 0.045f
        const val STOP_SPEED = 8f
        const val HOVER_INTERVAL_MS = 160L
        const val SPIN_INTERVAL_MS = 16L
        const val LOADING_TIMEOUT_MS = 1500L
        const val DOUBLE_CLICK_SLOP_DP = 24f
        const val DPAD_SCROLL_STRENGTH = 0.7f
        const val MOUSE_POINTER_CODE = -1
        const val MOUSE_WHEEL_SCROLL_MS = 120L
        const val MOUSE_FORWARD_SCROLL_MS = 500L
    }
}
