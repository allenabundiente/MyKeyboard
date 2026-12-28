package com.mechboard.floating

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.hardware.input.InputManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.mechboard.feedback.FeedbackEngine
import com.mechboard.ime.MechInputMethodService
import com.mechboard.input.ControllerAction
import com.mechboard.input.HardwareShortcut
import com.mechboard.input.ControllerBindings
import com.mechboard.input.ControllerKeyCapture
import com.mechboard.input.ControllerKeyTracker
import com.mechboard.pack.PackRepository
import com.mechboard.settings.KeyboardSettings
import com.mechboard.settings.SettingsStore
import com.mechboard.settings.SetupActivity
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Accessibility service for the external keyboard floating button.
 *
 * It shows a semi-transparent button when an external keyboard is connected. The button
 * opens a menu with shortcuts (Home, Back, Voice typing, Screenshot, three app shortcuts)
 * and options (hide button, typing sounds, show pressed keys). It also plays MechBoard
 * key sounds for hardware key events and shows the pressed key on the button.
 *
 * No typed text is stored or sent. Voice typing text goes only into the focused field.
 */
class FloatingButtonService : AccessibilityService() {

    private var initialized = false
    private lateinit var windowManager: WindowManager
    private lateinit var inputManager: InputManager
    private lateinit var store: SettingsStore
    private lateinit var packRepository: PackRepository
    private lateinit var feedback: FeedbackEngine

    private var buttonView: FloatingButtonView? = null
    private var buttonParams: WindowManager.LayoutParams? = null
    private var menuView: LinearLayout? = null
    private var menuParams: WindowManager.LayoutParams? = null
    private var soundToggle: TextView? = null
    private var keysToggle: TextView? = null
    private var cursorToggle: TextView? = null
    private var keyboardConnected = false
    private var controllerConnected = false
    private var cursorMode = false
    private var cursorView: CursorOverlayView? = null
    private var cursorFocusChecks = 0
    private var lastCursorX = -1f
    private var lastCursorY = -1f
    private var scrollStroke: GestureDescription.StrokeDescription? = null
    private var scrollStrokeActive = false
    private var scrollStrokeEnding = false
    private var scrollRestartAfterEnd = false
    private var scrollLastX = 0f
    private var scrollLastY = 0f
    private var scrollFingerVX = 0f
    private var scrollFingerVY = 0f
    private var scrollInputAt = 0L
    private var scrollCursorX = 0f
    private var scrollCursorY = 0f
    private var scrollStrokeVX = 0f
    private var scrollStrokeVY = 0f
    private var scrollStrokeTravelPx = 0f
    private var forwardScrollUntil = 0L
    private var forwardScrollX = 0
    private var forwardScrollY = 0
    private val forwardScrollTick = object : Runnable {
        override fun run() {
            if (SystemClock.uptimeMillis() >= forwardScrollUntil) {
                forwardScrollUntil = 0L
                scrollAtCursor(0f, 0f, forwardScrollX, forwardScrollY, 0f)
                return
            }
            scrollAtCursor(1f, 0f, forwardScrollX, forwardScrollY, store.keyboardSettings().mouseScrollSpeed)
            mainHandler.postDelayed(this, FORWARD_SCROLL_TICK_MS)
        }
    }
    private var dragStroke: GestureDescription.StrokeDescription? = null
    private var dragLastX = 0f
    private var dragLastY = 0f
    private var dragTargetX = 0f
    private var dragTargetY = 0f
    private var dragActive = false
    private var dragEnding = false
    private var dragEndingSent = false
    private var dragInFlight = false
    private var lastControllerActivity = ""
    private var lastControllerAt = 0L
    private val shortcutKeysHeld = HashSet<Int>()
    private var imeKeyboardShown = false
    private var typingPaused = false
    private var keymapCapture = false
    private val controllerKeys = ControllerKeyTracker()
    private val controllerFlush = Runnable { runControllerFlush() }
    private var loadedPackId: String? = null
    private var hasLoadedPack = false
    private var listening = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var lastMetaTapTime = 0L

    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0
    private var startY = 0
    private var dragging = false
    private var moved = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val touchSlop by lazy { ViewConfiguration.get(this).scaledTouchSlop }
    private val reshowCursor = Runnable {
        if (!initialized || !cursorMode) return@Runnable
        syncCursorOverlay()
        buttonView?.showKey(if (cursorView != null) "CURSOR ON" else "CURSOR PAUSED")
    }
    private val cursorFocusCheck = Runnable { checkCursorFocus() }
    private val cursorFocusRestore = Runnable { restoreCursorFocus() }

    private val inputDeviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = refreshKeyboardState()
        override fun onInputDeviceRemoved(deviceId: Int) {
            controllerKeys.clear()
            refreshKeyboardState()
        }

        override fun onInputDeviceChanged(deviceId: Int) {
            controllerKeys.clear()
            refreshKeyboardState()
        }
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            buttonView?.showSticky("LISTEN")
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {}

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            listening = false
            buttonView?.showKey(if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) "MIC OFF" else "VOICE ERR")
        }

        override fun onResults(results: Bundle?) {
            listening = false
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
            if (text.isNullOrEmpty()) {
                buttonView?.showKey("NO TEXT")
                return
            }
            val inserted = insertSpokenText(text)
            buttonView?.showKey(if (inserted) "OK" else "NO FIELD")
        }

        override fun onPartialResults(partialResults: Bundle?) {}

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        initialize()
        instance = this
        refreshKeyboardState()
        if (cursorMode) {
            mainHandler.post {
                if (!cursorMode) return@post
                syncCursorOverlay()
                buttonView?.showKey(if (cursorView != null) "CURSOR ON" else "CURSOR PAUSED")
            }
        }
    }

    /**
     * Real mouse events reach the cursor overlay on Android 14 and newer. The
     * service takes the mouse while the cursor is shown, and gives it back to
     * the system when the cursor hides (for example while the keyboard is open).
     */
    override fun onMotionEvent(event: MotionEvent) {
        if (Build.VERSION.SDK_INT < 34) return
        if (!event.isFromSource(InputDevice.SOURCE_MOUSE)) return
        if (!cursorMode || cursorPaused()) return
        cursorView?.onMouseEvent(event)
    }

    /** Turns mouse capture on or off while the cursor overlay is shown or hidden. */
    private fun updateMouseCapture(active: Boolean, force: Boolean = false) {
        if (Build.VERSION.SDK_INT < 34) return
        try {
            val info = serviceInfo ?: return
            val sources = if (active) InputDevice.SOURCE_MOUSE else 0
            if (!force && info.motionEventSources == sources) return
            info.motionEventSources = sources
            setServiceInfo(info)
        } catch (_: Exception) {
        }
    }

    private fun initialize() {
        if (initialized) return
        windowManager = getSystemService(WindowManager::class.java) ?: return
        inputManager = getSystemService(InputManager::class.java) ?: return
        store = SettingsStore(this)
        packRepository = PackRepository(this)
        feedback = FeedbackEngine(this)
        initialized = true
        refreshFeedback(store.keyboardSettings())
        inputManager.registerInputDeviceListener(inputDeviceListener, mainHandler)
        keyboardConnected = FloatingKeyboardDetector.hasExternalKeyboard(this)
        controllerConnected = FloatingKeyboardDetector.hasController(this)
        imeKeyboardShown = MechInputMethodService.keyboardShown
        // Remember cursor mode across accessibility service restarts and reboots.
        cursorMode = store.cursorModeOn()
    }

    /** Called by the setup screen after a floating button setting changes. */
    fun refreshAll() {
        if (!initialized) return
        // Keep a keyboard or controller that we already saw from an event, even if
        // the input device list does not name it (some NearLink keyboards).
        if (!keyboardConnected) keyboardConnected = FloatingKeyboardDetector.hasExternalKeyboard(this)
        if (!controllerConnected) controllerConnected = FloatingKeyboardDetector.hasController(this)
        refreshVisibility()
        reloadCursorLook()
    }

    /** Applies changed cursor settings and images to the visible cursor overlay. */
    private fun reloadCursorLook() {
        val view = cursorView ?: return
        val shared = store.keyboardSettings()
        val pos = view.position()
        view.configure(
            sensitivity = shared.cursorSensitivity,
            sizeDp = shared.cursorSizeDp,
            main = loadCursorBitmap(CURSOR_SLOT_MAIN),
            pointer = loadCursorBitmap(CURSOR_SLOT_POINTER),
            loading = loadCursorBitmap(CURSOR_SLOT_LOADING),
            scroll = loadCursorBitmap(CURSOR_SLOT_SCROLL),
            startX = pos.first,
            startY = pos.second
        )
    }

    private fun refreshKeyboardState() {
        if (!initialized) return
        keyboardConnected = FloatingKeyboardDetector.hasExternalKeyboard(this)
        controllerConnected = controllerConnected || FloatingKeyboardDetector.hasController(this)
        refreshVisibility()
    }

    /** Opens the recent apps screen. Works while the keyboard is open or closed. */
    fun openRecentApps(): Boolean = try {
        performGlobalAction(GLOBAL_ACTION_RECENTS)
    } catch (_: Exception) {
        false
    }

    /**
     * Called by the IME when its window opens or closes. Cursor mode pauses
     * while the keyboard is shown, so keys and controller bindings work normally.
     * The cursor returns when the keyboard closes.
     */
    fun onKeyboardVisibilityChanged(shown: Boolean) {
        if (!initialized) return
        if (imeKeyboardShown == shown) return
        imeKeyboardShown = shown
        controllerKeys.clear()
        typingPaused = false
        if (!cursorMode) return
        if (shown) {
            mainHandler.removeCallbacks(reshowCursor)
            syncCursorOverlay()
            buttonView?.showKey(if (cursorView != null) "CURSOR ON" else "CURSOR PAUSED")
        } else {
            // The keyboard window may still be hiding. Add the cursor back after it
            // is gone, so the cursor window takes key focus again.
            mainHandler.removeCallbacks(reshowCursor)
            mainHandler.postDelayed(reshowCursor, CURSOR_RESHOW_DELAY_MS)
        }
    }

    private fun refreshVisibility() {
        val shared = store.keyboardSettings()
        if (shared.floatingButtonEnabled && (keyboardConnected || controllerConnected)) {
            showButton()
        } else {
            removeButton()
        }
    }

    /** Shows or hides the floating assistive touch button. Works outside the keyboard. */
    fun toggleAssistiveTouch() {
        if (!initialized) return
        val next = !store.keyboardSettings().floatingButtonEnabled
        store.saveFloatingButtonEnabled(next)
        if (next) {
            if (!controllerConnected) controllerConnected = FloatingKeyboardDetector.hasController(this)
            if (!keyboardConnected) {
                keyboardConnected = FloatingKeyboardDetector.hasExternalKeyboard(this) || MechInputMethodService.keyboardShown
            }
            refreshVisibility()
            buttonView?.showKey("SHOWN")
        } else {
            removeButton()
            try {
                Toast.makeText(this, "Assistive touch hidden. Use the combo again or open MechBoard to show it.", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
            }
        }
    }

    private fun refreshFeedback(shared: KeyboardSettings) {
        feedback.applySettings(shared)
        val packId = store.activePackId()
        if (!hasLoadedPack || packId != loadedPackId) {
            val active = packRepository.loadActive(packId)
            feedback.setPackSounds(active?.soundDir, active?.pack?.sounds ?: emptyMap())
            loadedPackId = packId
            hasLoadedPack = true
        }
    }

    private fun showButton() {
        if (buttonView != null) {
            clampButtonPosition()
            return
        }
        val size = dp(BUTTON_DP)
        val bounds = screenBounds()
        val saved = store.floatingButtonPosition()
        val defaultX = bounds.right - size - dp(8f)
        val defaultY = bounds.top + ((bounds.height() - size) * 0.38f).toInt()
        val x = (saved?.first ?: defaultX).coerceIn(bounds.left, maxOf(bounds.left, bounds.right - size))
        val y = (saved?.second ?: defaultY).coerceIn(bounds.top, maxOf(bounds.top, bounds.bottom - size))
        val view = FloatingButtonView(this)
        val lp = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }
        view.setOnTouchListener { v, event -> handleButtonTouch(v, event) }
        try {
            windowManager.addView(view, lp)
        } catch (_: Exception) {
            return
        }
        buttonView = view
        buttonParams = lp
    }

    private fun removeButton() {
        hideMenu()
        // Cursor mode is separate from the assistive touch button. It stays on
        // until the user turns it off, or the service stops.
        val view = buttonView ?: return
        buttonView = null
        buttonParams = null
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
    }

    private fun clampButtonPosition() {
        val view = buttonView ?: return
        val lp = buttonParams ?: return
        val size = dp(BUTTON_DP)
        val bounds = screenBounds()
        val nx = lp.x.coerceIn(bounds.left, maxOf(bounds.left, bounds.right - size))
        val ny = lp.y.coerceIn(bounds.top, maxOf(bounds.top, bounds.bottom - size))
        if (nx != lp.x || ny != lp.y) {
            lp.x = nx
            lp.y = ny
            try {
                windowManager.updateViewLayout(view, lp)
            } catch (_: Exception) {
            }
        }
    }

    private fun handleButtonTouch(view: View, event: MotionEvent): Boolean {
        val lp = buttonParams ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                startX = lp.x
                startY = lp.y
                dragging = true
                moved = false
                buttonView?.tapPulse()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging) return true
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    moved = true
                    hideMenu()
                }
                if (moved) {
                    val size = dp(BUTTON_DP)
                    val bounds = screenBounds()
                    lp.x = (startX + dx.toInt()).coerceIn(bounds.left, maxOf(bounds.left, bounds.right - size))
                    lp.y = (startY + dy.toInt()).coerceIn(bounds.top, maxOf(bounds.top, bounds.bottom - size))
                    try {
                        windowManager.updateViewLayout(view, lp)
                    } catch (_: Exception) {
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!dragging) return true
                dragging = false
                if (moved) {
                    store.saveFloatingButtonPosition(lp.x, lp.y)
                } else {
                    toggleMenu()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
        }
        return false
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!initialized) return false
        if (isControllerEvent(event)) return handleControllerKey(event)
        if (event.action == KeyEvent.ACTION_UP && shortcutKeysHeld.remove(event.keyCode)) return true
        if (event.action != KeyEvent.ACTION_DOWN) return false
        if (event.deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD) return false
        if (handleKeyboardShortcut(event)) return true
        val shared = store.keyboardSettings()
        if (buttonView == null || !shared.floatingButtonEnabled) {
            // Hidden button: double-press the Windows/Meta key to show it again.
            if (event.keyCode == KeyEvent.KEYCODE_META_LEFT || event.keyCode == KeyEvent.KEYCODE_META_RIGHT) {
                if (event.repeatCount == 0) {
                    val previous = lastMetaTapTime
                    lastMetaTapTime = event.eventTime
                    if (previous != 0L && event.eventTime - previous <= DOUBLE_META_MS) {
                        lastMetaTapTime = 0L
                        store.saveFloatingButtonEnabled(true)
                        keyboardConnected = true
                        refreshVisibility()
                        buttonView?.showKey("SHOWN")
                    }
                }
                return false
            }
            lastMetaTapTime = 0L
            if (!shared.floatingButtonEnabled) return false
        }
        // Fallback: a key event from the external keyboard also proves it is connected.
        keyboardConnected = true
        if (buttonView == null) {
            refreshVisibility()
            if (buttonView == null) return false
        }
        val label = keyLabel(event) ?: return false
        if (shared.hardwareSoundEnabled) {
            refreshFeedback(shared)
            feedback.triggerHardwarePress(categoryFor(event))
        }
        if (shared.showHardwareKeys) buttonView?.showKey(label)
        return false
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!initialized) return
        hideMenu()
        mainHandler.post { clampButtonPosition() }
    }

    private fun isControllerEvent(event: KeyEvent): Boolean {
        if (ControllerAction.isControllerButtonCode(event.keyCode)) return true
        val source = event.source
        return (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
    }

    /**
     * Global shortcuts on an external hardware keyboard. They work even when
     * the floating button is hidden. Each shortcut uses Meta + Alt plus one
     * key, and the key can be changed in MechBoard setup.
     */
    private fun handleKeyboardShortcut(event: KeyEvent): Boolean {
        if (!event.isMetaPressed || !event.isAltPressed) return false
        val keys = store.hardwareShortcutKeys()
        val shortcut = HardwareShortcut.entries.firstOrNull { keys[it] == event.keyCode } ?: return false
        if (event.repeatCount > 0) return true
        shortcutKeysHeld.add(event.keyCode)
        runKeyboardShortcut(shortcut)
        return true
    }

    private fun runKeyboardShortcut(shortcut: HardwareShortcut) {
        when (shortcut) {
            HardwareShortcut.ASSISTIVE_TOUCH -> {
                toggleAssistiveTouch()
                recordActivity("Keyboard: assistive touch")
            }
            HardwareShortcut.CURSOR_MODE -> {
                toggleCursorMode()
                buttonView?.showKey(if (cursorMode) "CURSOR ON" else "CURSOR OFF")
                recordActivity("Keyboard: cursor mode ${if (cursorMode) "on" else "off"}")
            }
            HardwareShortcut.EMOJI -> runImeShortcut("EMOJI", "emoji") { it.openEmojiFromShortcut() }
            HardwareShortcut.VOICE -> {
                startVoiceTyping()
                recordActivity("Keyboard: voice typing")
            }
            HardwareShortcut.BACK -> {
                performGlobalBack()
                recordActivity("Keyboard: Back")
            }
            HardwareShortcut.HOME -> {
                performGlobalAction(GLOBAL_ACTION_HOME)
                recordActivity("Keyboard: Home")
            }
            HardwareShortcut.RECENTS -> {
                openRecentApps()
                recordActivity("Keyboard: recent apps")
            }
            HardwareShortcut.KEYBOARD_MODE -> runImeShortcut("MODE", "keyboard mode") { it.switchKeyboardModeFromShortcut() }
            HardwareShortcut.SCREENSHOT -> {
                takeScreenshot()
                recordActivity("Keyboard: screenshot")
            }
        }
    }

    /** Runs an action that needs the MechBoard keyboard service. */
    private fun runImeShortcut(okLabel: String, label: String, action: (MechInputMethodService) -> Boolean) {
        val ime = MechInputMethodService.instance
        val ok = ime != null && try {
            action(ime)
        } catch (_: Exception) {
            false
        }
        buttonView?.showKey(if (ok) okLabel else "KEYBOARD OFF")
        recordActivity("Keyboard: $label")
    }

    private fun recordActivity(label: String) {
        lastControllerActivity = label
        lastControllerAt = SystemClock.uptimeMillis()
    }

    /**
     * Controller keys outside the keyboard: controller use shows the assistive
     * touch, and the outside trigger bindings (assistive touch, cursor mode and
     * recent apps) work even when the assistive touch button is hidden. Keyboard
     * actions never run outside the keyboard. Other controller input still goes
     * to the app or game. While the keyboard is shown the IME handles controller
     * bindings; while cursor mode is on the cursor overlay does; while keymap
     * setup waits for a button, nothing else handles controller keys.
     */
    private fun handleControllerKey(event: KeyEvent): Boolean {
        if (ControllerKeyCapture.active) return false
        val code = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN
        val up = event.action == KeyEvent.ACTION_UP
        if (!down && !up) return false
        val freshPress = down && event.repeatCount == 0
        // The IME handles controller bindings while its keyboard is shown.
        if (MechInputMethodService.keyboardShown) return false
        if (cursorMode) {
            // The cursor overlay handles controller buttons while it is shown.
            // A controller button brings the cursor back after hardware keyboard typing.
            if (typingPaused && freshPress && !keymapCapture) {
                typingPaused = false
                syncCursorOverlay()
                if (cursorView != null) buttonView?.showKey("CURSOR ON")
                return true
            }
            return false
        }
        val bindings = store.controllerBindings()
        var action: ControllerAction? = null
        if (freshPress) {
            action = controllerKeys.press(bindings, code, SystemClock.uptimeMillis(), ControllerAction.outsidePreference)
            if (action == null && controllerKeys.hasPending()) scheduleControllerFlush()
        }
        if (up) {
            val released = controllerKeys.release(bindings, code)
            if (released != null) {
                recordActivity("Button ${keyCodeName(code)}: ${released.label}")
                runOutsideAction(released)
            }
        }
        if (!controllerConnected) {
            controllerConnected = true
            refreshVisibility()
        }
        if (down) {
            if (action != null) {
                recordActivity("Button ${keyCodeName(code)}: ${action.label}")
                if (runOutsideAction(action)) return true
            }
            // Combo members wait for their partner and never reach the app alone.
            return bindings.isComboMember(code)
        }
        // Key up: consume keys that belong to a combo or to a handled button.
        return bindings.isComboMember(code) || isOutsideAction(bindings.actionFor(code, ControllerAction.outsidePreference))
    }

    /** Runs actions that also work when the keyboard is closed. True when handled. */
    private fun runOutsideAction(action: ControllerAction?): Boolean = when (action) {
        ControllerAction.ASSISTIVE_TOUCH -> {
            toggleAssistiveTouch()
            true
        }
        ControllerAction.RECENT_APPS -> {
            openRecentApps()
            true
        }
        ControllerAction.CURSOR_TOGGLE -> {
            toggleCursorMode()
            true
        }
        else -> false
    }

    private fun isOutsideAction(action: ControllerAction?): Boolean =
        action == ControllerAction.ASSISTIVE_TOUCH || action == ControllerAction.RECENT_APPS ||
            action == ControllerAction.CURSOR_TOGGLE

    private fun scheduleControllerFlush() {
        mainHandler.removeCallbacks(controllerFlush)
        mainHandler.postDelayed(controllerFlush, ControllerKeyTracker.COMBO_WINDOW_MS)
    }

    private fun runControllerFlush() {
        if (MechInputMethodService.keyboardShown || cursorMode || ControllerKeyCapture.active) return
        for (action in controllerKeys.flushPending(SystemClock.uptimeMillis())) {
            runOutsideAction(action)
        }
    }

    /**
     * Called by the setup screen when it starts or stops waiting for a controller
     * button. Keymap setup pauses the cursor overlay and all outside triggers.
     */
    fun onKeymapCaptureChanged(active: Boolean) {
        if (!initialized) return
        keymapCapture = active
        if (active) {
            mainHandler.removeCallbacks(controllerFlush)
            controllerKeys.clear()
        }
        syncCursorOverlay()
    }

    /** True while cursor mode is on, even if the assistive touch button is hidden. */
    fun isCursorModeOn(): Boolean = cursorMode

    /**
     * Turns cursor mode on or off from outside this service, for example from the
     * setup screen or the keyboard. It does not need the assistive touch button.
     * Returns false when the service is not running.
     */
    fun toggleCursorModeExternal(): Boolean {
        if (!initialized) return false
        toggleCursorMode()
        return true
    }

    /** True while cursor mode is on but paused for a keyboard, text typing or keymap setup. */
    private fun cursorPaused(): Boolean = imeKeyboardShown || typingPaused || keymapCapture || ControllerKeyCapture.active

    private fun syncCursorOverlay() {
        if (cursorMode && !cursorPaused()) {
            if (cursorView == null) showCursorOverlay()
        } else {
            if (cursorView != null) removeCursorOverlay()
        }
        cursorToggle?.text = cursorModeLabel(cursorMode)
    }

    private fun setCursorMode(enabled: Boolean) {
        if (enabled == cursorMode) {
            cursorToggle?.text = cursorModeLabel(enabled)
            return
        }
        cursorMode = enabled
        store.saveCursorModeOn(enabled)
        if (enabled) {
            typingPaused = false
            imeKeyboardShown = MechInputMethodService.keyboardShown
        } else {
            typingPaused = false
        }
        syncCursorOverlay()
        if (enabled) {
            buttonView?.showKey(if (cursorView != null) "CURSOR ON" else "CURSOR PAUSED")
        } else {
            buttonView?.showKey("CURSOR OFF")
        }
    }

    private fun toggleCursorMode() {
        setCursorMode(!cursorMode)
    }

    private fun cursorModeLabel(on: Boolean): String = "Cursor mode: " + when {
        !on -> "OFF"
        cursorPaused() -> "ON (paused)"
        else -> "ON"
    }

    private fun showCursorOverlay() {
        if (cursorView != null) return
        val shared = store.keyboardSettings()
        val view = CursorOverlayView(this, cursorCallbacks)
        view.configure(
            sensitivity = shared.cursorSensitivity,
            sizeDp = shared.cursorSizeDp,
            main = loadCursorBitmap(CURSOR_SLOT_MAIN),
            pointer = loadCursorBitmap(CURSOR_SLOT_POINTER),
            loading = loadCursorBitmap(CURSOR_SLOT_LOADING),
            scroll = loadCursorBitmap(CURSOR_SLOT_SCROLL),
            startX = lastCursorX,
            startY = lastCursorY
        )
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "MechBoard cursor"
        }
        try {
            windowManager.addView(view, lp)
        } catch (_: Exception) {
            cursorMode = false
            store.saveCursorModeOn(false)
            return
        }
        cursorView = view
        updateMouseCapture(true)
        view.postDelayed({
            if (cursorView === view) updateMouseCapture(true, force = true)
        }, MOUSE_CAPTURE_RETRY_MS)
        controllerKeys.clear()
        // Take key focus so controller input works at once. Check it a few times:
        // when the keyboard closes, focus can go to the app window instead.
        view.isFocusable = true
        view.isFocusableInTouchMode = true
        view.requestFocus()
        view.post { if (cursorView === view) view.requestFocus() }
        cursorFocusChecks = 0
        mainHandler.removeCallbacks(cursorFocusCheck)
        mainHandler.removeCallbacks(cursorFocusRestore)
        mainHandler.postDelayed(cursorFocusCheck, CURSOR_FOCUS_RETRY_MS)
    }

    /** Makes sure the cursor window has key focus after it is added back. */
    private fun checkCursorFocus() {
        val view = cursorView ?: return
        if (cursorPaused()) return
        cursorFocusChecks++
        if (!view.hasWindowFocus()) {
            val params = view.layoutParams as? WindowManager.LayoutParams
            if (params != null && params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE == 0) {
                // Drop focus for a moment, then take it again: the window manager
                // moves key focus to the cursor even when another window kept it.
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                try {
                    windowManager.updateViewLayout(view, params)
                    view.clearFocus()
                    mainHandler.removeCallbacks(cursorFocusRestore)
                    mainHandler.postDelayed(cursorFocusRestore, CURSOR_FOCUS_RELEASE_MS)
                } catch (_: Exception) {
                }
            }
        }
        if (cursorFocusChecks < CURSOR_FOCUS_CHECKS) {
            mainHandler.removeCallbacks(cursorFocusCheck)
            mainHandler.postDelayed(cursorFocusCheck, CURSOR_FOCUS_RETRY_MS)
        }
    }

    /** Gives focus back to the cursor window after [checkCursorFocus] dropped it. */
    private fun restoreCursorFocus() {
        val view = cursorView ?: return
        if (cursorPaused()) return
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        try {
            windowManager.updateViewLayout(view, params)
            view.isFocusable = true
            view.isFocusableInTouchMode = true
            view.requestFocus()
        } catch (_: Exception) {
        }
    }

    private fun removeCursorOverlay() {
        val view = cursorView ?: return
        stopForwardScroll()
        updateMouseCapture(false)
        cancelCursorDrag()
        cancelScrollStroke()
        mainHandler.removeCallbacks(cursorFocusCheck)
        mainHandler.removeCallbacks(cursorFocusRestore)
        cursorFocusChecks = 0
        cursorView = null
        val pos = view.position()
        if (pos.first >= 0f && pos.second >= 0f) {
            lastCursorX = pos.first
            lastCursorY = pos.second
        }
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
        controllerKeys.clear()
    }

    private fun loadCursorBitmap(slot: String): Bitmap? {
        val name = store.cursorImage(slot) ?: return null
        return try {
            val file = File(File(filesDir, CURSOR_DIR), name)
            if (!file.isFile) null else BitmapFactory.decodeFile(file.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    /** Sends one tap, or two taps for a double click. [showKeyboard] opens the keyboard on a text field. */
    private fun dispatchCursorClicks(x: Float, y: Float, count: Int, showKeyboard: Boolean = false) {
        dispatchTap(x, y, count.coerceIn(1, 2), showKeyboard)
    }

    private fun dispatchTap(x: Float, y: Float, remaining: Int, showKeyboard: Boolean) {
        val path = Path().apply { moveTo(x.coerceAtLeast(0f), y.coerceAtLeast(0f)) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, CURSOR_CLICK_MS))
            .build()
        val callback = object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (remaining > 1) {
                    mainHandler.postDelayed({ dispatchTap(x, y, remaining - 1, showKeyboard) }, DOUBLE_TAP_GAP_MS)
                } else {
                    cursorView?.finishLoading()
                    if (showKeyboard) showKeyboardAfterTextFieldClick()
                }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                cursorView?.finishLoading()
            }
        }
        val sent = try {
            dispatchGesture(gesture, callback, mainHandler)
        } catch (_: Exception) {
            false
        }
        if (!sent) cursorView?.finishLoading()
    }

    /** True when the screen point is on a text input: password, search, email and so on. */
    private fun isEditableAtScreen(x: Int, y: Int): Boolean {
        val root = activeAppRoot() ?: return false
        return hasEditableNode(root, x, y, 0)
    }

    private fun hasEditableNode(node: AccessibilityNodeInfo, x: Int, y: Int, depth: Int): Boolean {
        if (depth > 24) return false
        val bounds = Rect()
        try {
            node.getBoundsInScreen(bounds)
        } catch (_: Exception) {
            return false
        }
        if (!bounds.contains(x, y)) return false
        if (isEditableNode(node)) return true
        val count = try {
            node.childCount
        } catch (_: Exception) {
            0
        }
        for (i in 0 until count) {
            val child = try {
                node.getChild(i)
            } catch (_: Exception) {
                null
            } ?: continue
            if (hasEditableNode(child, x, y, depth + 1)) return true
        }
        return false
    }

    /** Text inputs report isEditable; some custom fields only show EditText in the class name. */
    private fun isEditableNode(node: AccessibilityNodeInfo): Boolean {
        return try {
            if (node.isEditable) return true
            val name = node.className?.toString() ?: return false
            name.contains("EditText") || name.contains("AutoCompleteTextView") || name.contains("SearchAutoComplete")
        } catch (_: Exception) {
            false
        }
    }

    /** Lets MechBoard show the keyboard when the clicked text field gets focus. */
    private fun prepareKeyboardForTextField() {
        try {
            MechInputMethodService.instance?.prepareKeyboardFromCursor()
        } catch (_: Exception) {
        }
    }

    /** Shows MechBoard after the cursor clicked a text field. */
    private fun showKeyboardAfterTextFieldClick() {
        mainHandler.postDelayed({
            val ime = MechInputMethodService.instance ?: return@postDelayed
            if (ime.showKeyboardFromCursor()) recordActivity("Keyboard shown for text field")
        }, TEXT_FIELD_KEYBOARD_DELAY_MS)
    }

    /** Long press at the cursor opens the context menu under it. */
    private fun dispatchCursorMenu(x: Float, y: Float) {
        val path = Path().apply { moveTo(x.coerceAtLeast(0f), y.coerceAtLeast(0f)) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, LONG_PRESS_MS))
            .build()
        val callback = object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                cursorView?.finishLoading()
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                cursorView?.finishLoading()
            }
        }
        val sent = try {
            dispatchGesture(gesture, callback, mainHandler)
        } catch (_: Exception) {
            false
        }
        if (!sent) cursorView?.finishLoading()
    }

    /**
     * Drag gesture: dispatch a down stroke and keep it alive with continued
     * strokes until the left click is released. Each segment follows the cursor.
     * Segments are short and only sent when the cursor moved a whole pixel, so
     * Android 14 does not cancel the open stroke while the pointer moves.
     */
    private fun startCursorDrag(x: Float, y: Float) {
        if (dragActive) cancelCursorDrag()
        dragActive = true
        dragEnding = false
        dragEndingSent = false
        dragInFlight = true
        dragLastX = x
        dragLastY = y
        dragTargetX = x
        dragTargetY = y
        val path = Path().apply { moveTo(x.coerceAtLeast(0f), y.coerceAtLeast(0f)) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, DRAG_SEGMENT_MS, true)
        dragStroke = stroke
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val sent = try {
            dispatchGesture(gesture, dragCallback, mainHandler)
        } catch (_: Exception) {
            false
        }
        if (!sent) {
            dragActive = false
            dragInFlight = false
            dragStroke = null
        }
    }

    private val dragCallback = object : GestureResultCallback() {
        override fun onCompleted(gestureDescription: GestureDescription?) {
            dragInFlight = false
            if (!dragActive) return
            if (dragEndingSent) {
                finishCursorDrag()
                return
            }
            if (dragEnding) {
                if (!dispatchDragEnd()) finishCursorDrag()
                return
            }
            if (dragTargetMoved() && !dispatchDragSegment()) finishCursorDrag()
        }

        override fun onCancelled(gestureDescription: GestureDescription?) {
            dragInFlight = false
            finishCursorDrag()
        }
    }

    private fun dragTargetMoved(): Boolean =
        Math.round(dragTargetX) != Math.round(dragLastX) ||
            Math.round(dragTargetY) != Math.round(dragLastY)

    private fun dispatchDragSegment(): Boolean {
        if (!dragActive || dragInFlight || dragEnding) return true
        if (!dragTargetMoved()) return true
        val base = dragStroke ?: return false
        val path = Path().apply {
            moveTo(dragLastX, dragLastY)
            lineTo(dragTargetX, dragTargetY)
        }
        val next = try {
            base.continueStroke(path, 0L, DRAG_SEGMENT_MS, true)
        } catch (_: Exception) {
            null
        } ?: return false
        dragStroke = next
        dragLastX = dragTargetX
        dragLastY = dragTargetY
        val ok = sendDragGesture(next)
        return ok
    }

    private fun dispatchDragEnd(): Boolean {
        if (!dragActive || dragInFlight || dragEndingSent) return true
        val base = dragStroke ?: return false
        var endX = dragTargetX
        var endY = dragTargetY
        // Gesture paths round to whole pixels. An empty continuation sends no
        // event, and Android 14 cancels it, so nudge one pixel when still.
        if (Math.round(endX) == Math.round(dragLastX) &&
            Math.round(endY) == Math.round(dragLastY)
        ) {
            endX += 1f
        }
        val path = Path().apply {
            moveTo(dragLastX, dragLastY)
            lineTo(endX, endY)
        }
        val next = try {
            base.continueStroke(path, 0L, DRAG_END_MS, false)
        } catch (_: Exception) {
            null
        } ?: return false
        dragStroke = next
        dragLastX = endX
        dragLastY = endY
        dragEndingSent = true
        val ok = sendDragGesture(next)
        return ok
    }

    private fun sendDragGesture(stroke: GestureDescription.StrokeDescription): Boolean {
        dragInFlight = true
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val ok = try {
            dispatchGesture(gesture, dragCallback, mainHandler)
        } catch (_: Exception) {
            false
        }
        if (!ok) dragInFlight = false
        return ok
    }

    private fun updateCursorDrag(x: Float, y: Float) {
        dragTargetX = x
        dragTargetY = y
        if (dragActive && !dragEnding && !dragInFlight && dragTargetMoved()) {
            if (!dispatchDragSegment()) finishCursorDrag()
        }
    }

    private fun endCursorDrag(x: Float, y: Float) {
        dragTargetX = x
        dragTargetY = y
        if (!dragActive) return
        dragEnding = true
        if (!dragInFlight && !dragEndingSent) {
            if (!dispatchDragEnd()) finishCursorDrag()
        }
    }

    private fun finishCursorDrag() {
        dragActive = false
        dragEnding = false
        dragEndingSent = false
        dragInFlight = false
        dragStroke = null
        cursorView?.finishLoading()
    }

    private fun cancelCursorDrag() {
        dragActive = false
        dragEnding = false
        dragEndingSent = false
        dragInFlight = false
        dragStroke = null
    }

    private fun cursorScreenPoint(x: Float, y: Float): Pair<Float, Float> {
        val location = IntArray(2)
        cursorView?.getLocationOnScreen(location)
        return (location[0] + x) to (location[1] + y)
    }

    /**
     * Sends Back to the app below. The cursor overlay keeps key focus, so a
     * normal global Back would come back to the overlay. Drop its focus for a
     * moment, send Back, then give the focus back to the cursor.
     */
    private fun performGlobalBack() {
        val view = cursorView
        val params = view?.layoutParams as? WindowManager.LayoutParams
        if (view == null || params == null) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            return
        }
        val oldFlags = params.flags
        params.flags = oldFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val updated = try {
            windowManager.updateViewLayout(view, params)
            true
        } catch (_: Exception) {
            false
        }
        if (!updated) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            return
        }
        view.clearFocus()
        mainHandler.postDelayed({
            performGlobalAction(GLOBAL_ACTION_BACK)
            mainHandler.postDelayed({
                val current = cursorView
                if (current === view) {
                    val currentParams = current.layoutParams as? WindowManager.LayoutParams
                    if (currentParams != null) {
                        currentParams.flags = oldFlags
                        try {
                            windowManager.updateViewLayout(current, currentParams)
                        } catch (_: Exception) {
                        }
                    }
                }
            }, BACK_FOCUS_RESTORE_MS)
        }, BACK_FOCUS_RELEASE_MS)
    }

    /** Text for the in-app diagnostics screen. */
    fun diagnosticsText(): String {
        val last = if (lastControllerActivity.isEmpty()) {
            "none yet"
        } else {
            val seconds = ((SystemClock.uptimeMillis() - lastControllerAt) / 1000L).coerceAtLeast(0L)
            "$lastControllerActivity (${seconds}s ago)"
        }
        val pause = when {
            imeKeyboardShown -> "keyboard shown"
            typingPaused -> "hardware typing"
            keymapCapture || ControllerKeyCapture.active -> "keymap setup"
            else -> "none"
        }
        return buildString {
            append("Floating button service: on\n")
            append("Cursor mode: ").append(cursorModeLabel(cursorMode)).append('\n')
            append("Cursor overlay: ").append(if (cursorView != null) "shown" else "hidden").append('\n')
            append("Mouse controls: ").append(mouseControlsStatus()).append('\n')
            val mouse = store.keyboardSettings()
            append("Mouse settings: scroll speed ").append((mouse.mouseScrollSpeed * 100f).roundToInt()).append('%')
            if (mouse.mouseScrollInverted) append(", scroll inverted")
            if (mouse.mouseButtonsSwapped) append(", left and right swapped")
            append(", drag hold ").append(mouse.mouseDragHoldMs).append(" ms")
            append(", double click ").append(mouse.mouseDoubleClickMs).append(" ms\n")
            append("Mouse side buttons: Back ").append(if (mouse.mouseSideBackEnabled) "on" else "off")
            append(", Forward ").append(if (mouse.mouseSideForwardEnabled) "on (scrolls forward)" else "off").append('\n')
            append("Cursor pause: ").append(pause).append('\n')
            append("Cursor stick: ").append(if (store.keyboardSettings().cursorLeftStick) "left joystick" else "right joystick").append('\n')
            append("D-pad scroll in cursor mode: ").append(if (store.keyboardSettings().cursorDpadScroll) "on" else "off (controller bindings)").append('\n')
            append("Controller connected: ").append(if (controllerConnected) "yes" else "no").append('\n')
            append("External keyboard connected: ").append(if (keyboardConnected) "yes" else "no").append('\n')
            append("Last controller or shortcut action: ").append(last)
        }
    }

    private fun mouseControlsStatus(): String = when {
        Build.VERSION.SDK_INT < 34 -> "system pointer only (cursor mouse controls need Android 14)"
        cursorView != null -> "cursor actions (mouse captured while cursor is shown)"
        else -> "system pointer while cursor is hidden"
    }

    /**
     * Scroll input from the cursor overlay, like mouse middle-click autoscroll.
     * [vertical] is -1 (up) to 1 (down) and [horizontal] is -1 (left) to 1
     * (right). A bigger value scrolls faster and zero stops. The app scrolls
     * under the cursor through one continuous touch drag.
     */
    private fun scrollAtCursor(vertical: Float, horizontal: Float, x: Int, y: Int, speedSetting: Float) {
        if (vertical == 0f && horizontal == 0f) {
            stopScrollInput()
            return
        }
        val view = cursorView ?: return
        val w = view.width.toFloat()
        val h = view.height.toFloat()
        if (w <= 0f || h <= 0f) return
        val useVertical = abs(vertical) >= abs(horizontal)
        val amount = (if (useVertical) abs(vertical) else abs(horizontal)).coerceIn(0f, 1f)
        if (amount < SCROLL_INPUT_DEADZONE) {
            stopScrollInput()
            return
        }
        val screenSize = if (useVertical) h else w
        val speed = amount * speedSetting * SCROLL_BASE_FRACTION * screenSize
        // The finger moves opposite to the scroll direction.
        scrollFingerVX = if (useVertical) 0f else (if (horizontal > 0f) -speed else speed)
        scrollFingerVY = if (useVertical) (if (vertical > 0f) -speed else speed) else 0f
        scrollCursorX = x.toFloat()
        scrollCursorY = y.toFloat()
        scrollInputAt = SystemClock.uptimeMillis()
        if (!scrollStrokeActive) startScrollStroke(restart = false)
    }

    /** Side Forward button: scrolls the app forward under the cursor for a short burst. */
    private fun startForwardScroll(x: Int, y: Int) {
        forwardScrollX = x
        forwardScrollY = y
        forwardScrollUntil = SystemClock.uptimeMillis() + MOUSE_FORWARD_SCROLL_MS
        mainHandler.removeCallbacks(forwardScrollTick)
        forwardScrollTick.run()
    }

    private fun stopForwardScroll() {
        mainHandler.removeCallbacks(forwardScrollTick)
        forwardScrollUntil = 0L
    }

    /** True while the cursor overlay still sends a scroll input. */
    private fun scrollInputActive(): Boolean =
        scrollInputAt != 0L && SystemClock.uptimeMillis() - scrollInputAt <= SCROLL_IDLE_MS

    /** Stops scrolling after the current touch segment. */
    private fun stopScrollInput() {
        scrollFingerVX = 0f
        scrollFingerVY = 0f
        scrollInputAt = 0L
    }

    /** Minimum drag distance in one stroke. Below it the app can treat the drag as a tap. */
    private fun scrollMinTravelPx(): Float = dp(SCROLL_MIN_TRAVEL_DP).toFloat()

    /** True while a short drag still needs a little more travel before it can end. */
    private fun needsScrollTail(): Boolean =
        scrollStrokeTravelPx < scrollMinTravelPx() && (scrollStrokeVX != 0f || scrollStrokeVY != 0f)

    /**
     * Safe area for the scroll drag: inside the app area and away from the
     * screen edges. The status bar, navigation bar and cutouts stay clear, so
     * the drag never lands on a system bar or a side Back gesture.
     */
    private fun scrollSafeBounds(): FloatArray? {
        val view = cursorView ?: return null
        if (view.width <= 0 || view.height <= 0) return null
        val usable = screenBounds()
        val left = usable.left.toFloat()
        val top = usable.top.toFloat()
        val width = usable.width().toFloat()
        val height = usable.height().toFloat()
        if (width < 2f || height < 2f) return null
        return floatArrayOf(
            left + width * SCROLL_SAFE_MIN_FRACTION,
            top + height * SCROLL_SAFE_MIN_FRACTION,
            left + width * SCROLL_SAFE_MAX_FRACTION,
            top + height * SCROLL_SAFE_MAX_FRACTION
        )
    }

    /** Keeps the drag start at least [inset] from the edge the finger moves toward. */
    private fun scrollStartAxis(pos: Float, fingerVelocity: Float, min: Float, max: Float, inset: Float): Float {
        var p = pos.coerceIn(min, max)
        if (max - min <= inset * 2f) return p
        if (fingerVelocity < 0f) {
            if (p - min < inset) p = min + inset
        } else if (fingerVelocity > 0f) {
            if (max - p < inset) p = max - inset
        }
        return p
    }

    /** Starts the continuous drag that scrolls the app. [restart] starts at the far edge. */
    private fun startScrollStroke(restart: Boolean) {
        val bounds = scrollSafeBounds() ?: return
        val cursor = cursorScreenPoint(scrollCursorX, scrollCursorY)
        val cursorXIn = cursor.first.coerceIn(bounds[0], bounds[2])
        val cursorYIn = cursor.second.coerceIn(bounds[1], bounds[3])
        // When the cursor sits on a system bar, the drag starts in the app area.
        val inset = dp(SCROLL_START_INSET_DP).toFloat()
        val vertical = abs(scrollFingerVY) >= abs(scrollFingerVX)
        var startX = cursorXIn
        var startY = cursorYIn
        if (restart) {
            // Start a little inside the far edge, not on the edge itself: the edge
            // can sit on an app top bar (no scroll) or become a tap.
            if (vertical) startY = if (scrollFingerVY < 0f) bounds[3] - inset else bounds[1] + inset
            else startX = if (scrollFingerVX < 0f) bounds[2] - inset else bounds[0] + inset
        } else {
            // Keep the drag start inside the content: nudge it just enough to get
            // room before the edge the finger moves toward. A start at the edge
            // moves nothing and can become a tap.
            if (vertical) startY = scrollStartAxis(startY, scrollFingerVY, bounds[1], bounds[3], inset)
            else startX = scrollStartAxis(startX, scrollFingerVX, bounds[0], bounds[2], inset)
        }
        scrollLastX = startX
        scrollLastY = startY
        scrollStrokeVX = 0f
        scrollStrokeVY = 0f
        scrollStrokeTravelPx = 0f
        val path = Path().apply { moveTo(scrollLastX, scrollLastY) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, SCROLL_TOUCH_DOWN_MS, true)
        scrollStroke = stroke
        scrollStrokeActive = true
        scrollStrokeEnding = false
        scrollRestartAfterEnd = false
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val sent = try {
            dispatchGesture(gesture, scrollCallback, mainHandler)
        } catch (_: Exception) {
            false
        }
        if (!sent) resetScrollStrokeState()
    }

    private val scrollCallback = object : GestureResultCallback() {
        override fun onCompleted(gestureDescription: GestureDescription?) {
            if (!scrollStrokeActive) return
            if (scrollStrokeEnding) {
                val restart = scrollRestartAfterEnd
                val active = scrollInputActive()
                resetScrollStrokeState()
                if (active) startScrollStroke(restart = restart)
                return
            }
            if (!scrollInputActive() && !needsScrollTail()) {
                endScrollStroke(restart = false)
                return
            }
            if (scrollRestartAfterEnd) {
                endScrollStroke(restart = true)
                return
            }
            if (!dispatchScrollSegment()) resetScrollStrokeState()
        }

        override fun onCancelled(gestureDescription: GestureDescription?) {
            resetScrollStrokeState()
        }
    }

    /** Moves the scroll drag one segment. True when a gesture was sent or ended. */
    private fun dispatchScrollSegment(): Boolean {
        val base = scrollStroke ?: return false
        val bounds = scrollSafeBounds() ?: return false
        val step = SCROLL_SEGMENT_MS / 1000f
        var fingerVX = scrollFingerVX
        var fingerVY = scrollFingerVY
        if (fingerVX == 0f && fingerVY == 0f) {
            // After a stop, finish a short drag so it never becomes a tap.
            if (!needsScrollTail()) return false
            val stored = hypot(scrollStrokeVX, scrollStrokeVY)
            val boost = if (stored > 0f) maxOf(1f, SCROLL_TAIL_MIN_SPEED_PX / stored) else 1f
            fingerVX = scrollStrokeVX * boost
            fingerVY = scrollStrokeVY * boost
        }
        val rawX = scrollLastX + fingerVX * step
        val rawY = scrollLastY + fingerVY * step
        val nextX = rawX.coerceIn(bounds[0], bounds[2])
        val nextY = rawY.coerceIn(bounds[1], bounds[3])
        val hitEdge = nextX != rawX || nextY != rawY
        if (abs(nextX - scrollLastX) < SCROLL_MIN_STEP_PX && abs(nextY - scrollLastY) < SCROLL_MIN_STEP_PX) {
            // The finger is at the edge: lift and start again from the other side.
            endScrollStroke(restart = hitEdge)
            return true
        }
        scrollStrokeVX = fingerVX
        scrollStrokeVY = fingerVY
        scrollStrokeTravelPx += hypot(nextX - scrollLastX, nextY - scrollLastY)
        val path = Path().apply {
            moveTo(scrollLastX, scrollLastY)
            lineTo(nextX, nextY)
        }
        val next = try {
            base.continueStroke(path, 0L, SCROLL_SEGMENT_MS, true)
        } catch (_: Exception) {
            null
        } ?: return false
        scrollStroke = next
        scrollLastX = nextX
        scrollLastY = nextY
        if (hitEdge) scrollRestartAfterEnd = true
        val gesture = GestureDescription.Builder().addStroke(next).build()
        return try {
            dispatchGesture(gesture, scrollCallback, mainHandler)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Ends the scroll drag. A tiny last move stops the finger without a fling.
     * [restart] starts a new drag from the other screen edge for a long scroll.
     */
    private fun endScrollStroke(restart: Boolean) {
        scrollStrokeEnding = true
        scrollRestartAfterEnd = restart
        val base = scrollStroke
        if (base == null) {
            val active = scrollInputActive()
            resetScrollStrokeState()
            if (restart && active) startScrollStroke(restart = true)
            return
        }
        val path = Path().apply {
            moveTo(scrollLastX, scrollLastY)
            lineTo(scrollLastX + SCROLL_MIN_STEP_PX, scrollLastY)
        }
        val last = try {
            base.continueStroke(path, 0L, SCROLL_END_MS, false)
        } catch (_: Exception) {
            null
        }
        if (last == null) {
            val active = scrollInputActive()
            resetScrollStrokeState()
            if (restart && active) startScrollStroke(restart = true)
            return
        }
        scrollStroke = last
        val gesture = GestureDescription.Builder().addStroke(last).build()
        val sent = try {
            dispatchGesture(gesture, scrollCallback, mainHandler)
        } catch (_: Exception) {
            false
        }
        if (!sent) {
            val active = scrollInputActive()
            resetScrollStrokeState()
            if (restart && active) startScrollStroke(restart = true)
        }
    }

    private fun resetScrollStrokeState() {
        scrollStroke = null
        scrollStrokeActive = false
        scrollStrokeEnding = false
        scrollRestartAfterEnd = false
        scrollStrokeVX = 0f
        scrollStrokeVY = 0f
        scrollStrokeTravelPx = 0f
    }

    /** Ends a scroll drag now, for example when the cursor overlay is removed. */
    private fun cancelScrollStroke() {
        stopScrollInput()
        scrollRestartAfterEnd = false
        if (scrollStrokeActive && !scrollStrokeEnding) {
            endScrollStroke(restart = false)
        } else if (!scrollStrokeActive) {
            resetScrollStrokeState()
        }
    }

    private fun isClickableAtScreen(x: Int, y: Int): Boolean {
        val root = activeAppRoot() ?: return false
        return hasClickableNode(root, x, y, 0)
    }

    /** The app window under the cursor overlay, for pointer cursor detection. */
    private fun activeAppRoot(): AccessibilityNodeInfo? {
        return try {
            val appWindow = windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            appWindow?.root ?: rootInActiveWindow
        } catch (_: Exception) {
            null
        }
    }

    private fun hasClickableNode(node: AccessibilityNodeInfo, x: Int, y: Int, depth: Int): Boolean {
        if (depth > 24) return false
        val bounds = Rect()
        try {
            node.getBoundsInScreen(bounds)
        } catch (_: Exception) {
            return false
        }
        if (!bounds.contains(x, y)) return false
        if (node.isClickable) return true
        val count = try {
            node.childCount
        } catch (_: Exception) {
            0
        }
        for (i in 0 until count) {
            val child = try {
                node.getChild(i)
            } catch (_: Exception) {
                null
            } ?: continue
            if (hasClickableNode(child, x, y, depth + 1)) return true
        }
        return false
    }

    private val cursorCallbacks = object : CursorOverlayView.Callbacks {
        override fun onCursorClick(x: Float, y: Float, count: Int) {
            val point = cursorScreenPoint(x, y)
            val textField = count == 1 && isEditableAtScreen(point.first.toInt(), point.second.toInt())
            if (textField) prepareKeyboardForTextField()
            dispatchCursorClicks(point.first, point.second, count, textField)
        }

        override fun onCursorMenu(x: Float, y: Float) {
            val point = cursorScreenPoint(x, y)
            dispatchCursorMenu(point.first, point.second)
        }

        override fun onCursorDragStart(x: Float, y: Float) {
            val point = cursorScreenPoint(x, y)
            startCursorDrag(point.first, point.second)
        }

        override fun onCursorDragMove(x: Float, y: Float) {
            val point = cursorScreenPoint(x, y)
            updateCursorDrag(point.first, point.second)
        }

        override fun onCursorDragEnd(x: Float, y: Float) {
            val point = cursorScreenPoint(x, y)
            endCursorDrag(point.first, point.second)
        }

        override fun onCursorDragCancel() {
            cancelCursorDrag()
        }

        override fun onCursorActivity(label: String) {
            recordActivity(label)
        }

        override fun onCursorBack() {
            performGlobalBack()
        }

        override fun onCursorHome() {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }

        override fun onExitCursorMode() {
            if (!cursorMode) return
            mainHandler.post {
                if (!cursorMode) return@post
                // A hardware keyboard key pauses the cursor. The next controller
                // button, or closing the keyboard, brings it back.
                cancelCursorDrag()
                typingPaused = true
                syncCursorOverlay()
                buttonView?.showKey("CURSOR PAUSED")
            }
        }

        override fun onAssistiveTouchToggle() {
            toggleAssistiveTouch()
        }

        override fun onOpenRecentApps() {
            openRecentApps()
        }

        override fun onToggleCursorMode() {
            toggleCursorMode()
        }

        override fun isClickableAt(x: Int, y: Int): Boolean {
            val location = IntArray(2)
            cursorView?.getLocationOnScreen(location)
            return isClickableAtScreen(location[0] + x, location[1] + y)
        }

        override fun cursorBindings(): ControllerBindings = store.controllerBindings()

        override fun isMouseLeftEnabled(): Boolean = store.keyboardSettings().mouseLeftEnabled

        override fun isMouseRightEnabled(): Boolean = store.keyboardSettings().mouseRightEnabled

        override fun isMouseWheelEnabled(): Boolean = store.keyboardSettings().mouseWheelEnabled

        override fun isMouseDoubleEnabled(): Boolean = store.keyboardSettings().mouseDoubleEnabled

        override fun isMouseRightMenu(): Boolean = store.keyboardSettings().mouseRightMenu

        override fun isMouseButtonsSwapped(): Boolean = store.keyboardSettings().mouseButtonsSwapped

        override fun isMouseScrollInverted(): Boolean = store.keyboardSettings().mouseScrollInverted

        override fun isMouseSideBackEnabled(): Boolean = store.keyboardSettings().mouseSideBackEnabled

        override fun isMouseSideForwardEnabled(): Boolean = store.keyboardSettings().mouseSideForwardEnabled

        override fun mouseDragHoldMs(): Long = store.keyboardSettings().mouseDragHoldMs

        override fun mouseDoubleClickMs(): Long = store.keyboardSettings().mouseDoubleClickMs

        override fun isLeftStickCursor(): Boolean = store.keyboardSettings().cursorLeftStick

        override fun isDpadScrollEnabled(): Boolean = store.keyboardSettings().cursorDpadScroll

        override fun onCursorScroll(vertical: Float, horizontal: Float, x: Int, y: Int) {
            if (vertical == 0f && horizontal == 0f) stopForwardScroll()
            scrollAtCursor(vertical, horizontal, x, y, store.keyboardSettings().cursorScrollSpeed)
        }

        override fun onMouseWheelScroll(vertical: Float, horizontal: Float, x: Int, y: Int) {
            stopForwardScroll()
            scrollAtCursor(vertical, horizontal, x, y, store.keyboardSettings().mouseScrollSpeed)
        }

        override fun onMouseForward(x: Int, y: Int) {
            startForwardScroll(x, y)
        }

        override fun onAutoscrollChanged(active: Boolean) {
            if (!active) stopScrollInput()
            buttonView?.showKey(if (active) "SCROLL ON" else "SCROLL OFF")
        }
    }

    /** Friendly name for a controller button code, for diagnostics. */
    private fun keyCodeName(code: Int): String = when (code) {
        ControllerAction.KEYCODE_BUTTON_A -> "A"
        ControllerAction.KEYCODE_BUTTON_B -> "B"
        ControllerAction.KEYCODE_BUTTON_X -> "X"
        ControllerAction.KEYCODE_BUTTON_Y -> "Y"
        ControllerAction.KEYCODE_BUTTON_L1 -> "L1"
        ControllerAction.KEYCODE_BUTTON_R1 -> "R1"
        ControllerAction.KEYCODE_BUTTON_L2 -> "L2"
        ControllerAction.KEYCODE_BUTTON_R2 -> "R2"
        ControllerAction.KEYCODE_BUTTON_THUMBL -> "L3"
        ControllerAction.KEYCODE_BUTTON_THUMBR -> "R3"
        ControllerAction.KEYCODE_BUTTON_START -> "START"
        ControllerAction.KEYCODE_BUTTON_SELECT -> "SELECT"
        ControllerAction.KEYCODE_BUTTON_MODE -> "MODE"
        else -> "KEY $code"
    }

    private fun keyLabel(event: KeyEvent): String? {
        val code = event.keyCode
        when (code) {
            KeyEvent.KEYCODE_SPACE -> return "SPACE"
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> return "ENTER"
            KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_FORWARD_DEL -> return "DEL"
            KeyEvent.KEYCODE_TAB -> return "TAB"
            KeyEvent.KEYCODE_ESCAPE -> return "ESC"
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> return "SHIFT"
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> return "CTRL"
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> return "ALT"
            KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT -> return "META"
            KeyEvent.KEYCODE_CAPS_LOCK -> return "CAPS"
            KeyEvent.KEYCODE_DPAD_LEFT -> return "←"
            KeyEvent.KEYCODE_DPAD_RIGHT -> return "→"
            KeyEvent.KEYCODE_DPAD_UP -> return "↑"
            KeyEvent.KEYCODE_DPAD_DOWN -> return "↓"
        }
        if (isSystemKey(code)) return null
        if (code in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) {
            return ('A' + (code - KeyEvent.KEYCODE_A)).toString()
        }
        var unicode = event.getUnicodeChar(event.metaState)
        if (unicode == 0) unicode = event.getUnicodeChar()
        if (unicode != 0) {
            val ch = unicode.toChar()
            if (!Character.isISOControl(ch) && !Character.isWhitespace(ch)) {
                return ch.toString().uppercase()
            }
        }
        return null
    }

    private fun isSystemKey(code: Int): Boolean = when (code) {
        KeyEvent.KEYCODE_POWER,
        KeyEvent.KEYCODE_VOLUME_UP,
        KeyEvent.KEYCODE_VOLUME_DOWN,
        KeyEvent.KEYCODE_VOLUME_MUTE,
        KeyEvent.KEYCODE_CAMERA,
        KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_MEDIA_STOP,
        KeyEvent.KEYCODE_MEDIA_RECORD,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
        KeyEvent.KEYCODE_MEDIA_REWIND,
        KeyEvent.KEYCODE_MEDIA_CLOSE,
        KeyEvent.KEYCODE_MEDIA_EJECT,
        KeyEvent.KEYCODE_BRIGHTNESS_UP,
        KeyEvent.KEYCODE_BRIGHTNESS_DOWN,
        KeyEvent.KEYCODE_HOME,
        KeyEvent.KEYCODE_BACK,
        KeyEvent.KEYCODE_MENU,
        KeyEvent.KEYCODE_SEARCH,
        KeyEvent.KEYCODE_APP_SWITCH,
        KeyEvent.KEYCODE_SYSRQ,
        KeyEvent.KEYCODE_SLEEP,
        KeyEvent.KEYCODE_WAKEUP -> true
        else -> false
    }

    private fun categoryFor(event: KeyEvent): String = when (event.keyCode) {
        KeyEvent.KEYCODE_SPACE -> "space"
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> "accent"
        KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
        KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT,
        KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT,
        KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT,
        KeyEvent.KEYCODE_CAPS_LOCK, KeyEvent.KEYCODE_TAB,
        KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_FORWARD_DEL -> "modifier"
        else -> "alpha"
    }

    private fun toggleMenu() {
        if (menuView != null) hideMenu() else showMenu()
    }

    private fun showMenu() {
        if (menuView != null) return
        val view = buildMenu()
        val width = dp(MENU_WIDTH_DP)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val height = view.measuredHeight
        val bounds = screenBounds()
        val size = dp(BUTTON_DP)
        val bx = buttonParams?.x ?: bounds.left
        val by = buttonParams?.y ?: bounds.top
        val margin = dp(8f)
        var x = bx - width - margin
        if (x < bounds.left) x = bx + size + margin
        x = x.coerceIn(bounds.left, maxOf(bounds.left, bounds.right - width))
        val y = by.coerceIn(bounds.top, maxOf(bounds.top, bounds.bottom - height))
        val lp = WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }
        try {
            windowManager.addView(view, lp)
        } catch (_: Exception) {
            return
        }
        menuView = view
        menuParams = lp
    }

    private fun hideMenu() {
        val view = menuView ?: return
        menuView = null
        menuParams = null
        soundToggle = null
        keysToggle = null
        cursorToggle = null
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
    }

    private fun buildMenu(): LinearLayout {
        val shared = store.keyboardSettings()
        val root = MenuRoot(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20f).toFloat()
                setColor(0xE6141620.toInt())
                setStroke(dp(1f).coerceAtLeast(1), 0x66FFFFFF)
            }
        }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        addCell(row1, "HOME") {
            hideMenu()
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
        addCell(row1, "BACK") {
            hideMenu()
            performGlobalBack()
        }
        addCell(row1, "VOICE") { startVoiceTyping() }
        addCell(row1, "SHOT") { takeScreenshot() }
        root.addView(row1, rowParams())

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        addCell(row2, appCellLabel(1)) { launchShortcut(1) }
        addCell(row2, appCellLabel(2)) { launchShortcut(2) }
        addCell(row2, appCellLabel(3)) { launchShortcut(3) }
        addCell(row2, "CLOSE") { hideMenu() }
        root.addView(row2, rowParams())

        val sound = optionButton(soundToggleLabel(shared.hardwareSoundEnabled)) { toggleHardwareSound() }
        soundToggle = sound
        root.addView(sound, optionParams())
        val keys = optionButton(keysToggleLabel(shared.showHardwareKeys)) { toggleShowKeys() }
        keysToggle = keys
        root.addView(keys, optionParams())
        val cursor = optionButton(cursorModeLabel(cursorMode)) { toggleCursorMode() }
        cursorToggle = cursor
        root.addView(cursor, optionParams())
        root.addView(optionButton("Hide button") { hideButton() }, optionParams())
        return root
    }

    private fun addCell(row: LinearLayout, text: String, onClick: () -> Unit) {
        val params = LinearLayout.LayoutParams(0, dp(48f), 1f)
        if (row.childCount > 0) params.marginStart = dp(6f)
        row.addView(menuCell(text, onClick), params)
    }

    private fun menuCell(text: String, onClick: () -> Unit): TextView {
        val view = TextView(this)
        view.text = text
        view.gravity = Gravity.CENTER
        view.setTextColor(0xFFF2F5FF.toInt())
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        view.typeface = Typeface.MONOSPACE
        view.maxLines = 2
        view.ellipsize = TextUtils.TruncateAt.END
        view.setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
        view.background = menuCellBackground()
        view.isClickable = true
        view.isFocusable = false
        view.setOnClickListener { onClick() }
        return view
    }

    private fun menuCellBackground(): Drawable {
        val base = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(13f).toFloat()
            setColor(0x3DFFFFFF)
            setStroke(dp(1f).coerceAtLeast(1), 0x80FFFFFF.toInt())
        }
        return RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), base, null)
    }

    private fun optionButton(text: String, onClick: () -> Unit): TextView {
        val view = menuCell(text, onClick)
        view.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        view.maxLines = 1
        view.setPadding(dp(12f), dp(9f), dp(12f), dp(9f))
        return view
    }

    private fun rowParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6f) }

    private fun optionParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6f) }

    private fun appCellLabel(index: Int): String {
        val shortcut = store.floatingShortcut(index) ?: return "APP $index\nnot set"
        val name = shortcut.second.ifBlank { shortcut.first }
        return "APP $index\n${name.take(9)}"
    }

    private fun toggleHardwareSound() {
        val next = !store.keyboardSettings().hardwareSoundEnabled
        store.saveHardwareSoundEnabled(next)
        soundToggle?.text = soundToggleLabel(next)
    }

    private fun toggleShowKeys() {
        val next = !store.keyboardSettings().showHardwareKeys
        store.saveShowHardwareKeys(next)
        keysToggle?.text = keysToggleLabel(next)
        if (!next) buttonView?.clearLabel()
    }

    private fun hideButton() {
        store.saveFloatingButtonEnabled(false)
        removeButton()
        try {
            Toast.makeText(this, "Floating button hidden. Open MechBoard to show it again.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
        }
    }

    private fun soundToggleLabel(on: Boolean): String = "Typing sounds: ${if (on) "ON" else "OFF"}"

    private fun keysToggleLabel(on: Boolean): String = "Show pressed keys: ${if (on) "ON" else "OFF"}"

    private fun startVoiceTyping() {
        hideMenu()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            buttonView?.showKey("MIC OFF")
            openSetup(SetupActivity.EXTRA_REQUEST_MIC)
            return
        }
        if (listening) {
            listening = false
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
            buttonView?.showKey("STOP")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            buttonView?.showKey("NO VOICE")
            return
        }
        var recognizer = speechRecognizer
        if (recognizer == null) {
            recognizer = try {
                SpeechRecognizer.createSpeechRecognizer(this)
            } catch (_: Exception) {
                null
            }
            if (recognizer == null) {
                buttonView?.showKey("NO VOICE")
                return
            }
            speechRecognizer = recognizer
        }
        recognizer.setRecognitionListener(recognitionListener)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        listening = true
        buttonView?.showSticky("LISTEN")
        try {
            recognizer.startListening(intent)
        } catch (_: Exception) {
            listening = false
            buttonView?.showKey("VOICE ERR")
        }
    }

    /** Puts spoken text into the focused field at the cursor. */
    private fun insertSpokenText(text: String): Boolean {
        if (text.isEmpty()) return false
        val focused = try {
            rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        } catch (_: Exception) {
            null
        }
        if (focused != null && focused.isEditable) {
            val existing = focused.text?.toString() ?: ""
            val selStart = focused.textSelectionStart
            val selEnd = focused.textSelectionEnd
            val start = if (selStart >= 0 && selEnd >= 0) {
                minOf(selStart, selEnd).coerceIn(0, existing.length)
            } else {
                existing.length
            }
            val end = if (selStart >= 0 && selEnd >= 0) {
                maxOf(selStart, selEnd).coerceIn(0, existing.length)
            } else {
                existing.length
            }
            val newText = existing.substring(0, start) + text + existing.substring(end)
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start + text.length)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, start + text.length)
            }
            try {
                if (focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return true
            } catch (_: Exception) {
            }
        }
        // Fallback for fields that reject SET_TEXT: paste at the cursor.
        return try {
            val clipboard = getSystemService(ClipboardManager::class.java) ?: return false
            clipboard.setPrimaryClip(ClipData.newPlainText("MechBoard voice", text))
            val target = focused ?: rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            target?.performAction(AccessibilityNodeInfo.ACTION_PASTE) == true
        } catch (_: Exception) {
            false
        }
    }

    private fun launchShortcut(index: Int) {
        hideMenu()
        val shortcut = store.floatingShortcut(index)
        if (shortcut == null) {
            buttonView?.showKey("SET APP")
            openSetup()
            return
        }
        val launch = try {
            packageManager.getLaunchIntentForPackage(shortcut.first)
        } catch (_: Exception) {
            null
        }
        if (launch == null) {
            buttonView?.showKey("NO APP")
            return
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            startActivity(launch)
        } catch (_: Exception) {
            buttonView?.showKey("NO APP")
        }
    }

    private fun takeScreenshot() {
        hideMenu()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            buttonView?.showKey("NO SHOT")
            return
        }
        val ok = try {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } catch (_: Exception) {
            false
        }
        buttonView?.showKey(if (ok) "SHOT" else "NO SHOT")
    }

    private fun openSetup(extraKey: String? = null) {
        val intent = Intent(this, SetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (extraKey != null) intent.putExtra(extraKey, true)
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun screenBounds(): Rect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val b = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            return Rect(b.left + insets.left, b.top + insets.top, b.right - insets.right, b.bottom - insets.bottom)
        }
        val dm = resources.displayMetrics
        val top = systemDimen("status_bar_height", dp(24f))
        val nav = systemDimen("navigation_bar_height", 0)
        return Rect(0, top, dm.widthPixels, (dm.heightPixels - nav).coerceAtLeast(top + 1))
    }

    private fun systemDimen(name: String, fallback: Int): Int {
        val id = resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else fallback
    }

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        if (initialized) {
            cursorMode = false
            removeButton()
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (initialized) {
            try {
                inputManager.unregisterInputDeviceListener(inputDeviceListener)
            } catch (_: Exception) {
            }
            try {
                speechRecognizer?.destroy()
            } catch (_: Exception) {
            }
            speechRecognizer = null
            listening = false
            cursorMode = false
            removeCursorOverlay()
            removeButton()
            feedback.release()
            initialized = false
        }
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** Menu root that closes the menu on a touch outside the card. */
    private inner class MenuRoot(context: Context) : LinearLayout(context) {
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (ev.action == MotionEvent.ACTION_OUTSIDE) {
                hideMenu()
                return true
            }
            return super.dispatchTouchEvent(ev)
        }
    }

    companion object {
        @Volatile
        var instance: FloatingButtonService? = null
            private set

        private const val BUTTON_DP = 58f
        private const val MENU_WIDTH_DP = 252f
        private const val DOUBLE_META_MS = 700L
        private const val CURSOR_DIR = "cursor"
        private const val CURSOR_SLOT_MAIN = "main"
        private const val CURSOR_SLOT_POINTER = "pointer"
        private const val CURSOR_SLOT_LOADING = "loading"
        private const val CURSOR_SLOT_SCROLL = "scroll"
        private const val CURSOR_CLICK_MS = 60L
        private const val DOUBLE_TAP_GAP_MS = 80L
        private const val TEXT_FIELD_KEYBOARD_DELAY_MS = 120L
        private const val BACK_FOCUS_RELEASE_MS = 90L
        private const val BACK_FOCUS_RESTORE_MS = 220L
        private const val CURSOR_RESHOW_DELAY_MS = 80L
        private const val CURSOR_FOCUS_RETRY_MS = 150L
        private const val CURSOR_FOCUS_RELEASE_MS = 60L
        private         const val CURSOR_FOCUS_CHECKS = 8
        const val MOUSE_CAPTURE_RETRY_MS = 400L
        private const val LONG_PRESS_MS = 650L
        private const val DRAG_SEGMENT_MS = 1L
        private const val DRAG_END_MS = 150L
        private const val SCROLL_INPUT_DEADZONE = 0.05f
        private const val SCROLL_BASE_FRACTION = 0.7f
        private const val SCROLL_SEGMENT_MS = 80L
        private const val SCROLL_TOUCH_DOWN_MS = 20L
        private const val SCROLL_END_MS = 20L
        private const val SCROLL_IDLE_MS = 60L
        private const val SCROLL_MIN_STEP_PX = 0.05f
        private const val SCROLL_MIN_TRAVEL_DP = 24f
        private const val SCROLL_START_INSET_DP = 32f
        private const val SCROLL_TAIL_MIN_SPEED_PX = 240f
        private const val SCROLL_SAFE_MIN_FRACTION = 0.08f
        private const val SCROLL_SAFE_MAX_FRACTION = 0.92f
        private const val MOUSE_FORWARD_SCROLL_MS = 500L
        private const val FORWARD_SCROLL_TICK_MS = 50L
    }
}
