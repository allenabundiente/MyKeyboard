package com.mechboard.ime

import android.content.BroadcastReceiver
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Insets as GraphicsInsets
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import kotlin.math.abs
import com.mechboard.clipboard.ClipboardPanel
import com.mechboard.clipboard.ClipboardStore
import com.mechboard.clipboard.readClipboardText
import com.mechboard.emoji.EmojiPanel
import com.mechboard.feedback.FeedbackEngine
import com.mechboard.floating.FloatingButtonService
import com.mechboard.input.ControllerAction
import com.mechboard.input.ControllerKeyCapture
import com.mechboard.input.ControllerKeyTracker
import com.mechboard.input.CtrlCommand
import com.mechboard.input.EditorBridge
import com.mechboard.input.InputController
import com.mechboard.input.trailingWordDeletionCodePoints
import com.mechboard.layout.BuiltinLayouts
import com.mechboard.layout.FieldProfile
import com.mechboard.layout.KeyCustomizationEngine
import com.mechboard.layout.KeyCustomizations
import com.mechboard.layout.KeyAction
import com.mechboard.layout.KeySpec
import com.mechboard.layout.KeyboardLanguages
import com.mechboard.layout.Layer
import com.mechboard.layout.LayoutConfig
import com.mechboard.pack.PackRepository
import com.mechboard.render.BuiltinThemes
import com.mechboard.render.ControllerIcons
import com.mechboard.render.FloatingDragBar
import com.mechboard.render.FloatingKeyboardPolicy
import com.mechboard.render.KeyboardToolbar
import com.mechboard.render.MechKeyboardView
import com.mechboard.render.SuggestionBar
import com.mechboard.render.ThemePalette
import com.mechboard.settings.SettingsLimits
import com.mechboard.settings.SettingsStore
import com.mechboard.settings.SetupActivity

/**
 * MechBoard input method.
 * No typed text is logged or stored. The InputConnection is read only to delete the
 * right number of code points (emoji-safe backspace) and to ask for the caps mode.
 */
class MechInputMethodService : InputMethodService(), MechKeyboardView.Listener {

    private var keyboardView: MechKeyboardView? = null
    private var suggestionBar: SuggestionBar? = null
    private var toolbar: KeyboardToolbar? = null
    private var rootView: FrameLayout? = null
    private var panelView: LinearLayout? = null
    private var dragBar: FloatingDragBar? = null
    private var emojiPanel: EmojiPanel? = null
    private var clipboardPanel: ClipboardPanel? = null
    private var clipboardOpen: Boolean = false
    private var emojiSearchMode: Boolean = false
    private var pendingShortcut: PendingShortcut? = null
    private var showForCursor: Boolean = false
    private val cursorShowTimeout = Runnable { if (!isInputViewShown) showForCursor = false }

    private enum class PendingShortcut { EMOJI, KEYBOARD_MODE }
    private var tabKeyEnabled: Boolean = false
    private val barInsets = Rect()
    private var keyboardMode: String = LayoutConfig.MODE_WHOLE
    private var floatingX: Float = FloatingKeyboardPolicy.DEFAULT_X_FRACTION
    private var floatingY: Float = FloatingKeyboardPolicy.DEFAULT_Y_FRACTION
    private var floatingDragging: Boolean = false
    private var floatingDragStartX: Float = 0f
    private var floatingDragStartY: Float = 0f
    private var floatingDragAccumX: Float = 0f
    private var floatingDragAccumY: Float = 0f
    private var fullWindowLayoutApplied: Boolean = false
    private var inputViewAttached: Boolean = false
    private var dockedWindowHeight: Int = Int.MIN_VALUE
    private var dockedInputAreaHeight: Int = Int.MIN_VALUE
    private var dockedInputAreaGravity: Int = Int.MIN_VALUE
    private var numberRowEnabled: Boolean = false
    private var activeOneHanded: String = SettingsLimits.ONE_HANDED_OFF
    private var keyCustomizations: KeyCustomizations = KeyCustomizations()
    private var feedback: FeedbackEngine? = null
    private lateinit var settingsStore: SettingsStore
    private lateinit var packRepository: PackRepository
    private var activePack: PackRepository.ActivePack? = null
    private lateinit var controller: InputController
    private var currentLayer: Layer = Layer.LETTERS
    private var currentProfile: FieldProfile = FieldProfile.TEXT
    private var currentLanguage: String = KeyboardLanguages.ENGLISH
    private var kanaLayoutEnabled: Boolean = false
    private var currentKanaLayout: Boolean = false
    private var clipboardStore: ClipboardStore? = null
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (settingsStore.keyboardSettings().clipboardHistoryEnabled) {
            clipboardStore?.add(readClipboardText(this))
        }
    }
    /** Clears saved clipboard entries on screen lock when the user turns that on. */
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_SCREEN_OFF) return
            if (!::settingsStore.isInitialized) return
            if (!settingsStore.keyboardSettings().clearClipboardOnLock) return
            clipboardStore?.clear()
            clipboardPanel?.setItems(emptyList())
        }
    }
    private val repeatHandler = Handler(Looper.getMainLooper())
    private var backspaceHeld = false
    private var navStickX: Int = 0
    private var navStickY: Int = 0
    private var navStickRepeatAt: Long = 0L
    private var lastFocusMoveMs: Long = 0L
    private var seekStickX: Int = 0
    private var seekStickRepeatAt: Long = 0L
    private val controllerKeys = ControllerKeyTracker()
    private val controllerFlush = object : Runnable {
        override fun run() {
            if (!isInputViewShown || ControllerKeyCapture.active) return
            for (action in controllerKeys.flushPending(SystemClock.uptimeMillis())) {
                handleControllerAction(action)
            }
        }
    }
    // Controller sense: hints show only after a controller is used, and hide on touch.
    private var controllerHintsVisible: Boolean = false

    private val backspaceRepeater = object : Runnable {
        override fun run() {
            if (!backspaceHeld) return
            controller.repeatBackspace()
            repeatHandler.postDelayed(this, InputController.BACKSPACE_REPEAT_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        controller = InputController(AndroidEditorBridge())
        settingsStore = SettingsStore(this)
        controller.japaneseRanking.restore(settingsStore.japaneseRanking())
        packRepository = PackRepository(this)
        feedback = FeedbackEngine(this)
        feedback?.applySettings(settingsStore.keyboardSettings())
        clipboardStore = ClipboardStore(this)
        try {
            getSystemService(ClipboardManager::class.java)?.addPrimaryClipChangedListener(clipListener)
        } catch (_: Exception) {
        }
        try {
            val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenOffReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(screenOffReceiver, filter)
            }
        } catch (_: Exception) {
        }
    }

    /** Opens or closes the clipboard modal. Password fields never show copied text. */
    private fun openClipboardPanel() {
        if (!::controller.isInitialized || controller.profile == FieldProfile.PASSWORD) return
        if (clipboardOpen) {
            clipboardOpen = false
            syncView(forceLayer = false)
            return
        }
        if (settingsStore.keyboardSettings().clipboardHistoryEnabled) {
            clipboardStore?.add(readClipboardText(this))
        }
        clipboardPanel?.setItems(clipboardStore?.items() ?: emptyList())
        clipboardOpen = true
        syncView(forceLayer = false)
        feedback?.triggerPress("modifier")
    }

    override fun onCreateInputView(): View {
        inputViewAttached = false
        window?.window?.let { makeWindowTransparent(it, null, null) }
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
        }
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val handle = FloatingDragBar(this)
        handle.listener = object : FloatingDragBar.Listener {
            override fun onDragStart() {
                startFloatingDrag()
            }

            override fun onDrag(dx: Float, dy: Float) {
                dragFloatingPanel(dx, dy)
            }

            override fun onDragEnd() {
                endFloatingDrag()
            }
        }
        val view = MechKeyboardView(this)
        view.listener = this
        val topBar = KeyboardToolbar(this)
        topBar.listener = object : KeyboardToolbar.Listener {
            override fun onSettingsClicked() {
                val intent = Intent(this@MechInputMethodService, SetupActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    startActivity(intent)
                } catch (_: Exception) {
                }
            }

            override fun onClipboardClicked() {
                openClipboardPanel()
            }

            override fun onLanguageClicked() {
                val next = KeyboardLanguages.next(settingsStore.keyboardSettings().keyboardLanguage)
                settingsStore.saveKeyboardLanguage(next)
                keyboardView?.let { applyViewSettings(it, forceLayer = true) }
            }

            override fun onModeSelected(mode: String) {
                val orientation = settingsStore.currentOrientation()
                val current = settingsStore.orientationSettings(orientation)
                settingsStore.saveOrientationSettings(orientation, current.copy(mode = mode))
                keyboardView?.let { applyViewSettings(it, forceLayer = true) }
            }

            override fun onOneHandedSelected(mode: String) {
                val orientation = settingsStore.currentOrientation()
                val current = settingsStore.orientationSettings(orientation)
                val clean = SettingsLimits.normalizeOneHanded(mode)
                // One-handed keys need a docked keyboard. Leave floating mode when a side is picked.
                val nextMode = if (clean != SettingsLimits.ONE_HANDED_OFF && current.mode == LayoutConfig.MODE_FLOATING) {
                    LayoutConfig.MODE_WHOLE
                } else {
                    current.mode
                }
                settingsStore.saveOrientationSettings(
                    orientation,
                    current.copy(mode = nextMode, oneHanded = clean)
                )
                keyboardView?.let { applyViewSettings(it, forceLayer = true) }
            }

            override fun onNumberRowToggled(enabled: Boolean) {
                settingsStore.saveNumberRowEnabled(enabled)
                keyboardView?.let { applyViewSettings(it, forceLayer = true) }
            }
        }
        val emoji = EmojiPanel(this)
        emoji.visibility = View.GONE
        emoji.listener = object : EmojiPanel.Listener {
            override fun onEmojiSelected(text: String) {
                if (!::controller.isInitialized) return
                if (controller.insertText(text)) {
                    feedback?.triggerPress("alpha")
                    syncView(forceLayer = false)
                }
            }

            override fun onCloseEmojiPanel() {
                emojiSearchMode = false
                if (::controller.isInitialized) controller.showLetters()
                syncView(forceLayer = true)
            }

            override fun onEmojiSearchMode(active: Boolean) {
                emojiSearchMode = active
                syncView(forceLayer = true)
            }

            override fun onEmojiTick() {
                feedback?.triggerPress("alpha")
            }
        }
        val clip = ClipboardPanel(this)
        clip.visibility = View.GONE
        clip.listener = object : ClipboardPanel.Listener {
            override fun onClipSelected(text: String) {
                if (!::controller.isInitialized || controller.profile == FieldProfile.PASSWORD) return
                if (controller.insertText(text)) {
                    feedback?.triggerPress("alpha")
                    clipboardOpen = false
                    syncView(forceLayer = false)
                }
            }

            override fun onClipRemoved(text: String) {
                clipboardStore?.remove(text)
                clipboardPanel?.setItems(clipboardStore?.items() ?: emptyList())
                feedback?.triggerPress("modifier")
            }

            override fun onCloseClipboard() {
                clipboardOpen = false
                syncView(forceLayer = true)
            }

            override fun onClearClipboard() {
                clipboardStore?.clear()
                clipboardPanel?.setItems(emptyList())
                feedback?.triggerPress("modifier")
            }
        }
        val bar = SuggestionBar(this)
        bar.listener = object : SuggestionBar.Listener {
            override fun onSuggestionSelected(text: String) {
                if (!::controller.isInitialized) return
                if (controller.commitSuggestion(text)) {
                    settingsStore.saveJapaneseRanking(controller.japaneseRanking.counts())
                    feedback?.triggerPress("alpha")
                    syncView(forceLayer = false)
                }
            }

            override fun onHintClicked() {
                if (!::controller.isInitialized) return
                if (controller.applyHintFix()) {
                    feedback?.triggerPress("alpha")
                    syncView(forceLayer = false)
                }
            }
        }
        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = systemBarInsets(insets)
            barInsets.set(bars.left, bars.top, bars.right, bars.bottom)
            applyKeyboardInsets()
            if (keyboardMode == LayoutConfig.MODE_FLOATING) {
                updateFloatingPanelWidth()
                positionFloatingPanel()
            }
            insets
        }
        suggestionBar = bar
        toolbar = topBar
        keyboardView = view
        rootView = root
        panelView = panel
        dragBar = handle
        emojiPanel = emoji
        clipboardPanel = clip
        panel.addView(handle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        panel.addView(topBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        panel.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        panel.addView(emoji, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        panel.addView(clip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        panel.addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(panel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.START
        })
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (keyboardMode == LayoutConfig.MODE_FLOATING) {
                updateFloatingPanelWidth()
                positionFloatingPanel()
            } else if (activeOneHanded != SettingsLimits.ONE_HANDED_OFF) {
                updateOneHandedPanel()
            }
        }
        panel.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (keyboardMode == LayoutConfig.MODE_FLOATING) positionFloatingPanel()
        }
        applyViewSettings(view, forceLayer = true)
        root.post { root.requestApplyInsets() }
        return root
    }

    override fun setInputView(view: View) {
        super.setInputView(view)
        inputViewAttached = true
        // The system has just set its own docked window layout. Record it fresh
        // before floating mode changes the window and inputArea heights.
        dockedWindowHeight = Int.MIN_VALUE
        dockedInputAreaHeight = Int.MIN_VALUE
        dockedInputAreaGravity = Int.MIN_VALUE
        applyFloatingWindowLayout(force = true)
    }

    override fun updateFullscreenMode() {
        super.updateFullscreenMode()
        if (fullWindowLayoutApplied) applyFloatingWindowLayout(force = true)
    }

    /**
     * Floating mode uses a full-height transparent IME window. The app keeps its
     * full height and only the keyboard panel receives touches; touches outside the
     * panel go to the app behind it. No overlay permission is needed.
     */
    override fun onComputeInsets(outInsets: InputMethodService.Insets) {
        super.onComputeInsets(outInsets)
        if (keyboardMode != LayoutConfig.MODE_FLOATING) return
        val win = window?.window ?: return
        val decorHeight = win.decorView.height
                outInsets.touchableInsets = InputMethodService.Insets.TOUCHABLE_INSETS_REGION
        val panel = panelView
        if (panel == null || panel.visibility != View.VISIBLE || panel.width <= 0 || panel.height <= 0) {
            outInsets.contentTopInsets = decorHeight
            outInsets.visibleTopInsets = decorHeight
            outInsets.touchableRegion.setEmpty()
            return
        }
        val location = IntArray(2)
        panel.getLocationInWindow(location)
        val panelTop = location[1].coerceIn(0, decorHeight)
        // When the panel is in the lower half, report its top edge as the visible
        // content edge. Apps then resize or pan, so the focused field and the typing
        // area stay above the floating keys. When the panel floats in the upper
        // half, keep the app at full height so it is not squeezed to nothing.
        val contentTop = if (panelTop >= decorHeight / 2) panelTop else decorHeight
        outInsets.contentTopInsets = contentTop
        outInsets.visibleTopInsets = contentTop
        outInsets.touchableRegion.set(
            location[0], location[1],
            location[0] + panel.width, location[1] + panel.height
        )
    }

    /** Never use the fullscreen extract view: the retro keyboard stays visible in landscape. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    private fun updateKeyboardShown(shown: Boolean) {
        keyboardShown = shown
        FloatingButtonService.instance?.onKeyboardVisibilityChanged(shown)
    }

    override fun onWindowShown() {
        super.onWindowShown()
        updateKeyboardShown(true)
        val win = window?.window
        if (win != null) {
            makeWindowTransparent(win, win.findViewById(android.R.id.inputArea), rootView)
        }
    }

    override fun onWindowHidden() {
        updateKeyboardShown(false)
        showForCursor = false
        repeatHandler.removeCallbacks(cursorShowTimeout)
        controllerKeys.clear()
        super.onWindowHidden()
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        updateKeyboardShown(true)
        clipboardOpen = false
        stopBackspaceRepeat()
        controllerKeys.clear()
        controllerHintsVisible = false
        navStickX = 0
        navStickY = 0
        seekStickX = 0
        val win = window?.window
        if (win != null) {
            makeWindowTransparent(win, win.findViewById(android.R.id.inputArea), rootView)
        }
        if (keyboardMode != LayoutConfig.MODE_FLOATING) resetDockedSnapshot()
        val cursorCaps = try {
            currentInputConnection?.getCursorCapsMode(info.inputType)
        } catch (_: Exception) {
            null
        } ?: -1
        controller.onStartInput(info.inputType, info.imeOptions, cursorCaps)
        keyboardView?.let { view ->
            applyViewSettings(view, forceLayer = true)
            view.requestApplyInsets()
            rootView?.requestApplyInsets()
        }
        applyPendingShortcut()
    }

    /**
     * Opens the emoji panel from a hardware keyboard shortcut. If the keyboard
     * is hidden, it asks the system to show it and opens the panel after that.
     * Returns false only when the system refused to show the keyboard.
     */
    fun openEmojiFromShortcut(): Boolean = runShortcutAction(PendingShortcut.EMOJI)

    /** Switches keyboard mode (normal, split, floating) from a hardware shortcut. */
    fun switchKeyboardModeFromShortcut(): Boolean = runShortcutAction(PendingShortcut.KEYBOARD_MODE)

    /**
     * Tells MechBoard that the cursor clicked a text field. The keyboard may
     * then show even when an external hardware keyboard is connected.
     */
    fun prepareKeyboardFromCursor() {
        if (!::controller.isInitialized) return
        showForCursor = true
        repeatHandler.removeCallbacks(cursorShowTimeout)
        repeatHandler.postDelayed(cursorShowTimeout, CURSOR_SHOW_TIMEOUT_MS)
    }

    /** Shows the keyboard after the cursor clicked a text field. */
    fun showKeyboardFromCursor(): Boolean {
        if (!::controller.isInitialized) return false
        prepareKeyboardFromCursor()
        if (isInputViewShown) return true
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) requestShowSelf(0)
            showWindow(true)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** With a hardware keyboard the soft keyboard can stay hidden; a cursor field click allows it. */
    override fun onEvaluateInputViewShown(): Boolean = showForCursor || super.onEvaluateInputViewShown()

    private fun runShortcutAction(action: PendingShortcut): Boolean {
        if (!::controller.isInitialized) return false
        if (isInputViewShown) {
            applyShortcutAction(action)
            return true
        }
        pendingShortcut = action
        val requested = try {
            showWindow(true)
            true
        } catch (_: Exception) {
            false
        }
        if (!requested) {
            pendingShortcut = null
            return false
        }
        repeatHandler.postDelayed({
            if (pendingShortcut == action) pendingShortcut = null
        }, SHORTCUT_SHOW_TIMEOUT_MS)
        return true
    }

    private fun applyPendingShortcut() {
        val action = pendingShortcut ?: return
        pendingShortcut = null
        applyShortcutAction(action)
    }

    private fun applyShortcutAction(action: PendingShortcut) {
        when (action) {
            PendingShortcut.EMOJI -> {
                if (controller.layer != Layer.EMOJI) {
                    controller.handleKey(
                        KeySpec(id = "ctrl_emoji", label = ": )", action = KeyAction.EMOJI, category = "modifier"),
                        SystemClock.uptimeMillis()
                    )
                } else {
                    emojiSearchMode = false
                }
                feedback?.triggerPress("modifier")
                syncView(forceLayer = true)
            }
            PendingShortcut.KEYBOARD_MODE -> {
                cycleKeyboardMode()
                feedback?.triggerPress("modifier")
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Docked window sizes from the old orientation are no longer valid.
        resetDockedSnapshot()
        keyboardView?.let { view ->
            applyViewSettings(view, forceLayer = false)
            view.requestApplyInsets()
            rootView?.requestApplyInsets()
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        updateKeyboardShown(false)
        showForCursor = false
        stopBackspaceRepeat()
        keyboardView?.clearKeyFocus()
        emojiPanel?.clearSelection()
        navStickX = 0
        navStickY = 0
        seekStickX = 0
        controllerKeys.clear()
        repeatHandler.removeCallbacks(controllerFlush)
        super.onFinishInputView(finishingInput)
    }

    override fun onKeyboardTouch() {
        hideControllerHints()
    }

    private fun markControllerUsed() {
        if (controllerHintsVisible) return
        controllerHintsVisible = true
        updateControllerHintViews()
    }

    private fun hideControllerHints() {
        if (!controllerHintsVisible) return
        controllerHintsVisible = false
        updateControllerHintViews()
    }

    /** Applies the hint icons for the current controller sense state. */
    private fun updateControllerHintViews() {
        val bindings = settingsStore.controllerBindings()
        val show = settingsStore.keyboardSettings().controllerHintsEnabled && controllerHintsVisible
        keyboardView?.setControllerHints(
            if (show) ControllerIcons.keyHints(bindings) else emptyMap(),
            if (show) ControllerIcons.iconFor(bindings, ControllerAction.NAV_PRESS) else null,
            show
        )
        toolbar?.setControllerModeHint(
            if (show) ControllerIcons.iconFor(bindings, ControllerAction.MODE_SELECT) else null
        )
    }

    private fun isControllerEvent(event: KeyEvent): Boolean {
        if (ControllerAction.isControllerButtonCode(event.keyCode)) return true
        val source = event.source
        return (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (source and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD
    }

    /** True for controller motion events, including left stick and D-pad hat axes. */
    private fun isControllerMotion(event: MotionEvent): Boolean {
        val source = event.source
        return (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (source and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD
    }

    private fun navigationDirection(keyCode: Int): Pair<Int, Int> = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_LEFT -> -1 to 0
        KeyEvent.KEYCODE_DPAD_RIGHT -> 1 to 0
        KeyEvent.KEYCODE_DPAD_UP -> 0 to -1
        KeyEvent.KEYCODE_DPAD_DOWN -> 0 to 1
        else -> 0 to 0
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!isInputViewShown || !isControllerEvent(event)) return super.onKeyDown(keyCode, event)
        // Keymap setup owns controller keys while it waits for a binding.
        if (ControllerKeyCapture.active) return super.onKeyDown(keyCode, event)
        markControllerUsed()
        if (keyCode in ControllerAction.navigationKeyCodes) {
            val (dx, dy) = navigationDirection(keyCode)
            navigateFocus(dx, dy, event.repeatCount > 0)
            return true
        }
        val bindings = settingsStore.controllerBindings()
        if (event.repeatCount == 0) {
            val action = controllerKeys.press(
                bindings,
                keyCode,
                SystemClock.uptimeMillis(),
                ControllerAction.keyboardPreference
            )
            if (action != null) {
                handleControllerAction(action)
                return true
            }
            // The button waits for its combo partner or for its single action
            // after the combo window. Release or the flush timer runs it.
            if (controllerKeys.hasPending()) {
                repeatHandler.removeCallbacks(controllerFlush)
                repeatHandler.postDelayed(controllerFlush, ControllerKeyTracker.COMBO_WINDOW_MS)
                return true
            }
            if (bindings.isComboMember(keyCode)) return true
            return super.onKeyDown(keyCode, event)
        }
        // Guard holds on toggle and submit actions. Delete repeats while held.
        val single = bindings.actionFor(keyCode, ControllerAction.keyboardPreference)
        if (single == ControllerAction.DELETE) {
            handleControllerAction(single)
            return true
        }
        if (single != null || bindings.isComboMember(keyCode)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val bindings = settingsStore.controllerBindings()
        val controllerEvent = isControllerEvent(event)
        if (controllerEvent) {
            if (ControllerKeyCapture.active) {
                controllerKeys.clear()
                return super.onKeyUp(keyCode, event)
            }
            val released = controllerKeys.release(bindings, keyCode)
            if (released != null && isInputViewShown) handleControllerAction(released)
        }
        if (!isInputViewShown || !controllerEvent) return super.onKeyUp(keyCode, event)
        // Consume the key up for handled buttons so the app below does not get it.
        if (keyCode in ControllerAction.navigationKeyCodes) return true
        if (bindings.actionFor(keyCode, ControllerAction.keyboardPreference) != null || bindings.isComboMember(keyCode)) return true
        return super.onKeyUp(keyCode, event)
    }

    /**
     * Left stick and D-pad hat axes move the key highlight. The right stick seeks
     * in the text: tilt it left or right to move the cursor. A held stick repeats
     * after a short delay, like a held D-pad button.
     */
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (!isInputViewShown || !isControllerMotion(event)) return super.onGenericMotionEvent(event)
        if (event.action != MotionEvent.ACTION_MOVE) return super.onGenericMotionEvent(event)
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val stickX = event.getAxisValue(MotionEvent.AXIS_X)
        val stickY = event.getAxisValue(MotionEvent.AXIS_Y)
        val x = when {
            abs(hatX) > HAT_THRESHOLD -> hatX
            abs(stickX) > STICK_THRESHOLD -> stickX
            else -> 0f
        }
        val y = when {
            abs(hatY) > HAT_THRESHOLD -> hatY
            abs(stickY) > STICK_THRESHOLD -> stickY
            else -> 0f
        }
        val dirX = when {
            abs(x) > abs(y) && x < 0f -> -1
            abs(x) > abs(y) && x > 0f -> 1
            else -> 0
        }
        val dirY = when {
            abs(y) >= abs(x) && y < 0f -> -1
            abs(y) >= abs(x) && y > 0f -> 1
            else -> 0
        }
        val rightX = event.getAxisValue(MotionEvent.AXIS_Z)
        val seekDir = when {
            rightX > STICK_THRESHOLD -> 1
            rightX < -STICK_THRESHOLD -> -1
            else -> 0
        }
        if (dirX != 0 || dirY != 0 || seekDir != 0) markControllerUsed()
        val now = SystemClock.uptimeMillis()
        if (dirX != navStickX || dirY != navStickY) {
            navStickX = dirX
            navStickY = dirY
            if (dirX != 0 || dirY != 0) {
                navigateFocus(dirX, dirY, repeated = false)
                navStickRepeatAt = now + STICK_REPEAT_DELAY_MS
            }
        } else if ((dirX != 0 || dirY != 0) && now >= navStickRepeatAt) {
            navigateFocus(dirX, dirY, repeated = true)
            navStickRepeatAt = now + STICK_REPEAT_INTERVAL_MS
        }
        if (seekDir != seekStickX) {
            seekStickX = seekDir
            if (seekDir != 0) {
                seekCursor(seekDir)
                seekStickRepeatAt = now + SEEK_REPEAT_DELAY_MS
            }
        } else if (seekDir != 0 && now >= seekStickRepeatAt) {
            seekCursor(seekDir)
            seekStickRepeatAt = now + SEEK_REPEAT_INTERVAL_MS
        }
        return true
    }

    private fun seekCursor(direction: Int) {
        if (controller.layer == Layer.EMOJI && emojiSearchMode) return
        controller.moveCursor(direction)
        feedback?.triggerPopupTick()
    }

    private fun navigateFocus(dx: Int, dy: Int, repeated: Boolean) {
        if (dx == 0 && dy == 0) return
        val now = SystemClock.uptimeMillis()
        val minGap = if (repeated) FOCUS_REPEAT_MIN_MS else FOCUS_MOVE_MIN_MS
        if (now - lastFocusMoveMs < minGap) return
        lastFocusMoveMs = now
        if (controller.layer == Layer.EMOJI && !emojiSearchMode) {
            emojiPanel?.moveSelection(dx, dy)
        } else {
            keyboardView?.moveFocus(dx, dy)
        }
        feedback?.triggerPopupTick()
    }

    private fun handleControllerAction(action: ControllerAction) {
        if (!::controller.isInitialized) return
        // Outside triggers (toggles, autoscroll and mouse buttons) never run
        // while the keyboard is shown. Only keyboard actions run while typing.
        if (!action.worksInKeyboard) return
        val now = SystemClock.uptimeMillis()
        if (controller.layer == Layer.EMOJI && emojiSearchMode) {
            when (action) {
                ControllerAction.NAV_PRESS -> {
                    keyboardView?.activateFocusedKey()
                    return
                }
                ControllerAction.DELETE -> {
                    emojiPanel?.deleteSearch()
                    return
                }
                ControllerAction.SPACE -> {
                    emojiPanel?.appendSearch(" ")
                    return
                }
                ControllerAction.EMOJI, ControllerAction.SEND -> {
                    emojiSearchMode = false
                    controller.showLetters()
                    syncView(forceLayer = true)
                    return
                }
                else -> return
            }
        }
        when (action) {
            ControllerAction.SEND -> {
                controller.handleKey(
                    KeySpec(id = "ctrl_send", label = "Send", action = KeyAction.ENTER, category = "accent"),
                    now
                )
                feedback?.triggerPress("accent")
            }
            ControllerAction.NAV_PRESS -> {
                if (controller.layer == Layer.EMOJI && emojiPanel != null && !emojiSearchMode) {
                    emojiPanel?.activateSelection()
                } else {
                    keyboardView?.activateFocusedKey()
                }
            }
            ControllerAction.MODE_SELECT -> {
                cycleKeyboardMode()
                feedback?.triggerPress("modifier")
            }
            ControllerAction.DELETE -> {
                controller.backspace()
                feedback?.triggerPress("modifier")
            }
            ControllerAction.EMOJI -> {
                if (controller.layer == Layer.EMOJI) {
                    emojiSearchMode = false
                    controller.showLetters()
                } else {
                    controller.handleKey(
                        KeySpec(id = "ctrl_emoji", label = ": )", action = KeyAction.EMOJI, category = "modifier"),
                        now
                    )
                }
                feedback?.triggerPress("modifier")
            }
            ControllerAction.SPACE -> {
                controller.handleKey(
                    KeySpec(id = "space_l", label = "SPACE", code = " ", action = KeyAction.SPACE, category = "space"),
                    now
                )
                feedback?.triggerPress("space")
            }
            ControllerAction.SHIFT -> {
                controller.handleKey(
                    KeySpec(id = "shift", label = "SHIFT", action = KeyAction.SHIFT, category = "modifier"),
                    now
                )
                feedback?.triggerPress("modifier")
            }
            ControllerAction.LAYER_SWITCH -> {
                val toNumbers = controller.layer == Layer.LETTERS
                controller.handleKey(
                    KeySpec(
                        id = "ctrl_layer",
                        label = if (toNumbers) "123" else "ABC",
                        action = if (toNumbers) KeyAction.LAYER_NUMBERS else KeyAction.LAYER_LETTERS,
                        category = "modifier"
                    ),
                    now
                )
                feedback?.triggerPress("modifier")
            }
            ControllerAction.CURSOR_LEFT -> {
                controller.moveCursor(-1)
                feedback?.triggerPopupTick()
            }
            ControllerAction.CURSOR_RIGHT -> {
                controller.moveCursor(1)
                feedback?.triggerPopupTick()
            }
            ControllerAction.NUMBER_ROW -> {
                val next = !numberRowEnabled
                numberRowEnabled = next
                settingsStore.saveNumberRowEnabled(next)
                toolbar?.setNumberRow(next)
                feedback?.triggerPress("modifier")
                keyboardView?.let { applyViewSettings(it, forceLayer = true) }
                return
            }
            ControllerAction.EXIT_KEYBOARD -> {
                keyboardView?.clearKeyFocus()
                requestHideSelf(0)
                return
            }
            ControllerAction.RECENT_APPS -> {
                FloatingButtonService.instance?.openRecentApps()
                feedback?.triggerPress("modifier")
                return
            }
            ControllerAction.SELECT_ALL -> runCtrlCommand(CtrlCommand.SELECT_ALL)
            ControllerAction.COPY -> runCtrlCommand(CtrlCommand.COPY)
            ControllerAction.CUT -> runCtrlCommand(CtrlCommand.CUT)
            ControllerAction.PASTE -> runCtrlCommand(CtrlCommand.PASTE)
            ControllerAction.UNDO -> runCtrlCommand(CtrlCommand.UNDO)
            ControllerAction.REDO -> runCtrlCommand(CtrlCommand.REDO)
            ControllerAction.DELETE_WORD -> runCtrlCommand(CtrlCommand.DELETE_WORD)
            ControllerAction.TAB -> {
                controller.handleKey(
                    KeySpec(id = "ctrl_tab", label = "Tab", action = KeyAction.TAB, category = "modifier"),
                    now
                )
                feedback?.triggerPress("modifier")
            }
            ControllerAction.ASSISTIVE_TOUCH,
            ControllerAction.CURSOR_SCROLL,
            ControllerAction.CURSOR_TOGGLE,
            ControllerAction.MOUSE_LEFT,
            ControllerAction.MOUSE_RIGHT,
            ControllerAction.MOUSE_WHEEL,
            ControllerAction.MOUSE_DOUBLE,
            ControllerAction.MOUSE_MENU -> return
        }
        syncView(forceLayer = action == ControllerAction.EMOJI)
    }

    private fun runCtrlCommand(command: CtrlCommand) {
        if (controller.performCommand(command)) feedback?.triggerPress("modifier")
    }

    /** Controller mode button: normal, split, floating, then normal again. */
    private fun cycleKeyboardMode() {
        val orientation = settingsStore.currentOrientation()
        val current = settingsStore.orientationSettings(orientation)
        val next = SettingsLimits.nextMode(current.mode)
        settingsStore.saveOrientationSettings(orientation, current.copy(mode = next))
        keyboardView?.clearKeyFocus()
        keyboardView?.let { applyViewSettings(it, forceLayer = true) }
    }

    override fun onKeyDown(key: KeySpec) {
        if (!::controller.isInitialized) return
        // While the emoji search is open, typed keys edit the search text, not the editor.
        if (controller.layer == Layer.EMOJI && emojiSearchMode) {
            val panel = emojiPanel ?: return
            when (key.action) {
                KeyAction.CHARACTER, KeyAction.SPACE -> {
                    val text = if (key.action == KeyAction.SPACE) " " else key.code ?: ""
                    if (text.isNotEmpty()) panel.appendSearch(text)
                }
                KeyAction.BACKSPACE -> panel.deleteSearch()
                else -> {}
            }
            return
        }
        val ctrlWasActive = controller.ctrlActive
        controller.handleKey(key, SystemClock.uptimeMillis())
        feedback?.triggerPress(key.category)
        if (key.action == KeyAction.BACKSPACE) {
            if (ctrlWasActive) stopBackspaceRepeat() else startBackspaceRepeat()
        }
        syncView(forceLayer = false)
    }

    override fun onKeyUp(key: KeySpec) {
        if (key.action == KeyAction.BACKSPACE) stopBackspaceRepeat()
    }

    override fun onSpaceTap(key: KeySpec) {
        // Space fires on release so a slide can seek in the text instead of typing.
        onKeyDown(key)
    }

    override fun onKeyLongPress(key: KeySpec): List<String> = controller.alternatesFor(key)

    override fun onKeyPreviewAlternates(key: KeySpec): List<String> =
        if (!::controller.isInitialized || controller.profile == FieldProfile.PASSWORD) emptyList() else key.altCodes

    override fun onAlternateSelected(key: KeySpec, text: String) {
        if (!::controller.isInitialized) return
        if (controller.commitAlternate(key, text)) {
            feedback?.triggerPress(key.category)
            syncView(forceLayer = false)
        }
    }

    override fun onPopupTick() {
        feedback?.triggerPopupTick()
    }

    override fun onSpaceSlide(direction: Int) {
        if (::controller.isInitialized) controller.moveCursor(direction)
    }

    private fun startBackspaceRepeat() {
        stopBackspaceRepeat()
        backspaceHeld = true
        repeatHandler.postDelayed(backspaceRepeater, InputController.BACKSPACE_REPEAT_DELAY_MS)
    }

    private fun stopBackspaceRepeat() {
        backspaceHeld = false
        repeatHandler.removeCallbacks(backspaceRepeater)
    }

    /** Reads saved settings and the active pack, then applies theme, size and split mode. */
    private fun applyViewSettings(view: MechKeyboardView, forceLayer: Boolean) {
        val shared = settingsStore.keyboardSettings()
        feedback?.applySettings(shared)
        controller.suggestionsEnabled = shared.suggestionsEnabled
        controller.setLanguage(shared.keyboardLanguage)
        controller.autoWordSelection = shared.autoWordSelection
        controller.grammarHighlightEnabled = shared.grammarHighlightEnabled
        controller.spellingHighlightEnabled = shared.spellingHighlightEnabled
        numberRowEnabled = shared.numberRowEnabled
        tabKeyEnabled = shared.tabKeyEnabled
        kanaLayoutEnabled = shared.japaneseKanaLayout
        activePack = packRepository.loadActive(settingsStore.activePackId())
        keyCustomizations = settingsStore.keyCustomizations()
        val pack = activePack?.pack
        view.setLayoutConfig(pack?.layout ?: BuiltinLayouts.defaultConfig)
        val palette = pack?.theme ?: settingsStore.themePalette(shared.themeId)
        view.setThemePalette(palette)
        view.setLegendColor(shared.legendColor)
        suggestionBar?.setColors(palette.chassisBg, palette.colorsFor("alpha", "alpha").face)
        toolbar?.setColors(
            palette.chassisBg,
            palette.colorsFor("alpha", "alpha").face,
            palette.shiftOneShot.face,
            palette.shiftOneShot.text
        )
        emojiPanel?.setColors(
            palette.chassisBg,
            palette.colorsFor("alpha", "alpha").face,
            palette.shiftOneShot.face,
            palette.shiftOneShot.text
        )
        clipboardPanel?.setColors(
            palette.chassisBg,
            palette.colorsFor("alpha", "alpha").face
        )
        feedback?.setPackSounds(activePack?.soundDir, pack?.sounds ?: emptyMap())
        val orientation = settingsStore.orientationSettings()
        keyboardMode = orientation.mode
        val floating = keyboardMode == LayoutConfig.MODE_FLOATING
        floatingX = orientation.floatingX
        floatingY = orientation.floatingY
        view.setRowHeightDp(orientation.rowHeightDp)
        view.setSplitGapDp(orientation.splitGapDp)
        view.setKeyboardMode(keyboardMode)
        val appliedOneHanded = if (floating) SettingsLimits.ONE_HANDED_OFF else orientation.oneHanded
        activeOneHanded = appliedOneHanded
        // One-handed mode narrows the panel and moves it to a side, so the unused
        // side stays clear instead of showing a black keyboard background.
        view.setOneHanded(SettingsLimits.ONE_HANDED_OFF)
        view.setSurfaceStyle(shared.surfaceStyle)
        view.setKeyFont(shared.keyFontId)
        view.setSpaceSeekEnabled(shared.spaceSeekEnabled)
        view.setChassisBorderVisible(!floating)
        toolbar?.setMode(keyboardMode)
        toolbar?.setOneHanded(appliedOneHanded)
        toolbar?.setNumberRow(shared.numberRowEnabled)
        toolbar?.setLanguage(shared.keyboardLanguage)
        val controllerBindings = settingsStore.controllerBindings()
        val showHints = shared.controllerHintsEnabled && controllerHintsVisible
        view.setControllerHints(
            if (showHints) ControllerIcons.keyHints(controllerBindings) else emptyMap(),
            if (showHints) ControllerIcons.iconFor(controllerBindings, ControllerAction.NAV_PRESS) else null,
            showHints
        )
        toolbar?.setControllerModeHint(
            if (showHints) {
                ControllerIcons.iconFor(controllerBindings, ControllerAction.MODE_SELECT)
            } else {
                null
            }
        )
        dragBar?.setColors(palette.chassisBg, palette.colorsFor("alpha", "alpha").face)
        applyPanelAppearance(palette, floating)
        applyPanelLayout(force = true)
        applyKeyboardInsets()
        syncView(forceLayer)
        rootView?.requestApplyInsets()
    }

    /** Clears the saved docked window sizes. The next floating switch records them fresh. */
    private fun resetDockedSnapshot() {
        dockedWindowHeight = Int.MIN_VALUE
        dockedInputAreaHeight = Int.MIN_VALUE
        dockedInputAreaGravity = Int.MIN_VALUE
    }

    /**
     * Moves the IME window between wrapped docked height and full-height floating mode.
     * Docked sizes are recorded once when floating starts and restored exactly when
     * floating ends. Missing values fall back to WRAP_CONTENT.
     */
    private fun applyFloatingWindowLayout(force: Boolean) {
        if (!inputViewAttached) return
        val floating = keyboardMode == LayoutConfig.MODE_FLOATING
        if (!force && floating == fullWindowLayoutApplied) return
        fullWindowLayoutApplied = floating
        val win = window?.window ?: return
        val inputArea = win.findViewById<View>(android.R.id.inputArea)
        val root = rootView
        val panel = panelView
        makeWindowTransparent(win, inputArea, root)
        val attrs = win.attributes
        val areaParams = inputArea?.layoutParams
        if (floating) {
            if (dockedWindowHeight == Int.MIN_VALUE) dockedWindowHeight = attrs.height
            if (areaParams != null && dockedInputAreaHeight == Int.MIN_VALUE) dockedInputAreaHeight = areaParams.height
            if (areaParams is FrameLayout.LayoutParams && dockedInputAreaGravity == Int.MIN_VALUE) {
                dockedInputAreaGravity = areaParams.gravity
            }
            if (attrs.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                attrs.height = ViewGroup.LayoutParams.MATCH_PARENT
                win.setAttributes(attrs)
            }
            if (areaParams != null) {
                areaParams.height = ViewGroup.LayoutParams.MATCH_PARENT
                if (areaParams is FrameLayout.LayoutParams) areaParams.gravity = Gravity.BOTTOM
                inputArea?.layoutParams = areaParams
            }
            if (root != null) {
                val params = root.layoutParams
                if (params != null && params.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                    params.height = ViewGroup.LayoutParams.MATCH_PARENT
                    root.layoutParams = params
                }
            }
        } else {
            val savedWindow = dockedWindowHeight
            val windowHeight = if (savedWindow != Int.MIN_VALUE && savedWindow != ViewGroup.LayoutParams.MATCH_PARENT) {
                savedWindow
            } else {
                ViewGroup.LayoutParams.WRAP_CONTENT
            }
            if (attrs.height != windowHeight) {
                attrs.height = windowHeight
                win.setAttributes(attrs)
            }
            val savedArea = dockedInputAreaHeight
            val areaHeight = if (savedArea != Int.MIN_VALUE && savedArea != ViewGroup.LayoutParams.MATCH_PARENT) {
                savedArea
            } else {
                ViewGroup.LayoutParams.WRAP_CONTENT
            }
            if (areaParams != null) {
                if (areaParams.height != areaHeight || areaParams is FrameLayout.LayoutParams) {
                    areaParams.height = areaHeight
                    if (areaParams is FrameLayout.LayoutParams) {
                        areaParams.gravity = if (dockedInputAreaGravity != Int.MIN_VALUE) dockedInputAreaGravity else Gravity.BOTTOM
                    }
                    inputArea?.layoutParams = areaParams
                }
            }
            if (root != null) {
                val params = root.layoutParams
                if (params != null && params.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
                    params.height = ViewGroup.LayoutParams.WRAP_CONTENT
                    root.layoutParams = params
                }
            }
            // Docked width is set again by applyPanelLayout (full width or one-handed).
            val lp = panel?.layoutParams as? FrameLayout.LayoutParams
            if (lp != null && lp.gravity != (Gravity.TOP or Gravity.START)) {
                lp.gravity = Gravity.TOP or Gravity.START
                panel.layoutParams = lp
            }
        }
        root?.requestLayout()
        panel?.requestLayout()
        inputArea?.requestLayout()
        refreshFloatingInsets()
    }

    /**
     * Keeps the IME window clear behind the keyboard. In floating mode this is
     * needed so only the movable panel paints on top of the app.
     */
    private fun makeWindowTransparent(win: Window, inputArea: View?, root: View?) {
        win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        win.setDimAmount(0f)
        val attrs = win.attributes
        var changed = false
        if (attrs.format != PixelFormat.TRANSLUCENT) {
            attrs.format = PixelFormat.TRANSLUCENT
            changed = true
        }
        if (attrs.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) {
            attrs.flags = attrs.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND.inv()
            changed = true
        }
        if (attrs.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL == 0) {
            attrs.flags = attrs.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            changed = true
        }
        if (changed) win.setAttributes(attrs)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            win.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            win.setBackgroundBlurRadius(0)
        }
        win.decorView.setBackgroundColor(Color.TRANSPARENT)
        inputArea?.setBackgroundColor(Color.TRANSPARENT)
        root?.setBackgroundColor(Color.TRANSPARENT)
        // Some system IME layouts put an opaque background on an internal container.
        // Clear those too, then stop at our own root so the keyboard keeps its colors.
        clearFrameworkBackgrounds(win.decorView, root)
    }

    private fun clearFrameworkBackgrounds(view: View, keep: View?) {
        if (view === keep) return
        if (view is ViewGroup) {
            view.setBackgroundColor(Color.TRANSPARENT)
            for (i in 0 until view.childCount) {
                clearFrameworkBackgrounds(view.getChildAt(i), keep)
            }
        }
    }

    /** Asks the system to recompute the IME insets after the floating panel moves. */
    private fun refreshFloatingInsets() {
        if (keyboardMode != LayoutConfig.MODE_FLOATING) return
        rootView?.requestApplyInsets()
        window?.window?.decorView?.let {
            it.requestLayout()
            it.requestApplyInsets()
        }
    }

    /** Sets the panel width, drag handle and position for the current mode. */
    private fun applyPanelLayout(force: Boolean) {
        val root = rootView ?: return
        val panel = panelView ?: return
        val floating = keyboardMode == LayoutConfig.MODE_FLOATING
        val lp = panel.layoutParams as? FrameLayout.LayoutParams
        if (lp != null) {
            var changed = false
            val desiredWidth = panelWidthFor(root)
            // MATCH_PARENT is -1, so only real pixel widths need the > 0 guard.
            if ((desiredWidth == ViewGroup.LayoutParams.MATCH_PARENT || desiredWidth > 0) && lp.width != desiredWidth) {
                lp.width = desiredWidth
                changed = true
            }
            val gravity = Gravity.TOP or Gravity.START
            if (lp.gravity != gravity) {
                lp.gravity = gravity
                changed = true
            }
            if (changed) panel.layoutParams = lp
        }
        val handle = dragBar
        if (handle != null) {
            val visibility = if (floating) View.VISIBLE else View.GONE
            if (handle.visibility != visibility) handle.visibility = visibility
        }
        panel.clipToOutline = floating
        applyFloatingWindowLayout(force)
        positionPanelForMode()
        root.requestLayout()
        root.requestApplyInsets()
    }

    /** Full docked width, narrower one-handed width, or the floating panel width. */
    private fun panelWidthFor(root: View): Int {
        val available = availablePanelWidth(root)
        return when {
            keyboardMode == LayoutConfig.MODE_FLOATING ->
                FloatingKeyboardPolicy.panelWidthPx(available, resources.displayMetrics.density)
            activeOneHanded == SettingsLimits.ONE_HANDED_LEFT || activeOneHanded == SettingsLimits.ONE_HANDED_RIGHT ->
                (available - oneHandedShiftPx(available)).coerceAtLeast(1)
            else -> ViewGroup.LayoutParams.MATCH_PARENT
        }
    }

    private fun oneHandedShiftPx(available: Int): Int =
        (available * MechKeyboardView.ONE_HANDED_FRACTION).toInt().coerceAtLeast(0)

    /** Places the panel: floating anywhere, one-handed on a side, normal full width. */
    private fun positionPanelForMode() {
        val root = rootView ?: return
        val panel = panelView ?: return
        if (keyboardMode == LayoutConfig.MODE_FLOATING) {
            positionFloatingPanel()
            return
        }
        val shift = oneHandedShiftPx(availablePanelWidth(root))
        panel.translationX = barInsets.left.toFloat() + when (activeOneHanded) {
            SettingsLimits.ONE_HANDED_RIGHT -> shift.toFloat()
            else -> 0f
        }
        panel.translationY = 0f
    }

    private fun updateOneHandedPanel() {
        val root = rootView ?: return
        val panel = panelView ?: return
        if (keyboardMode == LayoutConfig.MODE_FLOATING) return
        val lp = panel.layoutParams as? FrameLayout.LayoutParams ?: return
        val desired = panelWidthFor(root)
        if (desired > 0 && lp.width != desired) {
            lp.width = desired
            panel.layoutParams = lp
        }
        positionPanelForMode()
    }

    private fun applyPanelAppearance(palette: ThemePalette, floating: Boolean) {
        val panel = panelView ?: return
        if (!floating) {
            panel.background = null
            return
        }
        val density = resources.displayMetrics.density
        val shape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 10f * density
            setColor(palette.chassisBg)
            setStroke((1.25f * density).toInt().coerceAtLeast(1), palette.chassisBorder)
        }
        panel.background = shape
        panel.clipToOutline = true
    }

    private fun availablePanelWidth(root: View): Int {
        val width = root.width - barInsets.left - barInsets.right
        return if (width > 0) width else resources.displayMetrics.widthPixels
    }

    private fun updateFloatingPanelWidth() {
        val root = rootView ?: return
        val panel = panelView ?: return
        if (keyboardMode != LayoutConfig.MODE_FLOATING) return
        val lp = panel.layoutParams as? FrameLayout.LayoutParams ?: return
        val desired = FloatingKeyboardPolicy.panelWidthPx(availablePanelWidth(root), resources.displayMetrics.density)
        if (desired > 0 && lp.width != desired) {
            lp.width = desired
            panel.layoutParams = lp
        }
    }

    private fun applyKeyboardInsets() {
        val view = keyboardView ?: return
        if (keyboardMode == LayoutConfig.MODE_FLOATING) {
            view.setSystemInsets(0, 0, 0)
        } else {
            // The panel itself stays clear of left and right insets, so keys only
            // need the bottom inset above the navigation bar.
            view.setSystemInsets(0, 0, barInsets.bottom)
        }
    }

    private fun positionFloatingPanel() {
        val root = rootView ?: return
        val panel = panelView ?: return
        if (keyboardMode != LayoutConfig.MODE_FLOATING) {
            panel.translationX = 0f
            panel.translationY = 0f
            return
        }
        if (floatingDragging) return
        val freeWidth = (root.width - barInsets.left - barInsets.right - panel.width).coerceAtLeast(0).toFloat()
        val freeHeight = (root.height - barInsets.top - barInsets.bottom - panel.height).coerceAtLeast(0).toFloat()
        panel.translationX = barInsets.left + FloatingKeyboardPolicy.offsetX(floatingX, freeWidth)
        panel.translationY = barInsets.top + FloatingKeyboardPolicy.offsetY(floatingY, freeHeight)
    }

    private fun startFloatingDrag() {
        val panel = panelView ?: return
        if (keyboardMode != LayoutConfig.MODE_FLOATING) return
        floatingDragging = true
        floatingDragAccumX = 0f
        floatingDragAccumY = 0f
        floatingDragStartX = panel.translationX - barInsets.left
        floatingDragStartY = panel.translationY - barInsets.top
    }

    private fun dragFloatingPanel(dx: Float, dy: Float) {
        val root = rootView ?: return
        val panel = panelView ?: return
        if (!floatingDragging || keyboardMode != LayoutConfig.MODE_FLOATING) return
        // The drag bar sends small per-event deltas. Add them up so the panel
        // follows the finger smoothly from the start position.
        if (dx.isNaN() || dy.isNaN()) return
        floatingDragAccumX += dx
        floatingDragAccumY += dy
        val freeWidth = (root.width - barInsets.left - barInsets.right - panel.width).coerceAtLeast(0).toFloat()
        val freeHeight = (root.height - barInsets.top - barInsets.bottom - panel.height).coerceAtLeast(0).toFloat()
        val x = FloatingKeyboardPolicy.dragged(floatingDragStartX, floatingDragAccumX, freeWidth)
        val y = FloatingKeyboardPolicy.dragged(floatingDragStartY, floatingDragAccumY, freeHeight)
        panel.translationX = barInsets.left + x
        panel.translationY = barInsets.top + y
        floatingX = FloatingKeyboardPolicy.fractionOf(x, freeWidth)
        floatingY = FloatingKeyboardPolicy.fractionOf(y, freeHeight)
        // Do not request new window insets on every move: that causes layout
        // passes while the finger moves and makes the panel shake. Update once
        // when the drag ends.
    }

    private fun endFloatingDrag() {
        if (!floatingDragging) return
        floatingDragging = false
        val orientation = settingsStore.currentOrientation()
        val current = settingsStore.orientationSettings(orientation)
        if (current.floatingX != floatingX || current.floatingY != floatingY) {
            settingsStore.saveOrientationSettings(
                orientation,
                current.copy(floatingX = floatingX, floatingY = floatingY)
            )
        }
        positionFloatingPanel()
        refreshFloatingInsets()
    }

    private fun syncView(forceLayer: Boolean) {
        val view = keyboardView ?: return
        val emojiOpen = controller.layer == Layer.EMOJI && emojiPanel != null
        if (emojiOpen) clipboardOpen = false
        val clip = clipboardPanel
        val clipOpen = clipboardOpen && clip != null
        if (clip != null) clip.visibility = if (clipOpen) View.VISIBLE else View.GONE
        val panel = emojiPanel
        if (panel != null) {
            panel.visibility = if (emojiOpen) View.VISIBLE else View.GONE
            if (emojiOpen) panel.showPanel()
        }
        view.visibility = if ((emojiOpen && !emojiSearchMode) || clipOpen) View.GONE else View.VISIBLE
        val visualLayer = if (emojiOpen) Layer.LETTERS else controller.layer
        val language = KeyboardLanguages.normalize(controller.language)
        if (forceLayer || currentLayer != visualLayer || currentProfile != controller.profile ||
            currentLanguage != language || currentKanaLayout != kanaLayoutEnabled
        ) {
            currentLayer = visualLayer
            currentProfile = controller.profile
            currentLanguage = language
            currentKanaLayout = kanaLayoutEnabled
            val pack = activePack?.pack
            val baseSpec = if (pack != null) {
                pack.layout.layer(visualLayer)
            } else {
                BuiltinLayouts.layer(language, currentProfile, visualLayer, kanaLayoutEnabled)
            }
            val customized = KeyCustomizationEngine.apply(baseSpec, keyCustomizations.layer(visualLayer))
            val withTab = BuiltinLayouts.tabKeyLayer(visualLayer, customized, tabKeyEnabled && !emojiOpen)
            val spec = BuiltinLayouts.numberRowLayer(visualLayer, withTab, numberRowEnabled)
            view.setLayer(spec)
        }
        view.setShiftState(controller.shift.state)
        view.setCtrlActive(controller.ctrlActive)
        view.setEnterLabel(controller.enterLabel)
        val bar = suggestionBar
        if (bar != null) {
            if (emojiOpen || clipOpen) {
                bar.setSuggestions(emptyList())
                bar.setHints(null, null)
                bar.visibility = View.GONE
            } else {
                bar.setSuggestions(controller.currentSuggestions())
                bar.setHints(controller.spellingHint(), controller.grammarHint())
            }
        }
    }

    private fun systemBarInsets(insets: WindowInsets): GraphicsInsets {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        }
        @Suppress("DEPRECATION")
        return GraphicsInsets.of(
            insets.systemWindowInsetLeft,
            insets.systemWindowInsetTop,
            insets.systemWindowInsetRight,
            insets.systemWindowInsetBottom
        )
    }

    override fun onDestroy() {
        try {
            getSystemService(ClipboardManager::class.java)?.removePrimaryClipChangedListener(clipListener)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (_: Exception) {
        }
        updateKeyboardShown(false)
        showForCursor = false
        repeatHandler.removeCallbacks(cursorShowTimeout)
        stopBackspaceRepeat()
        pendingShortcut = null
        if (instance === this) instance = null
        keyboardView = null
        suggestionBar = null
        toolbar = null
        rootView = null
        panelView = null
        dragBar = null
        emojiPanel = null
        clipboardPanel = null
        clipboardStore = null
        clipboardOpen = false
        emojiSearchMode = false
        feedback?.release()
        feedback = null
        super.onDestroy()
    }

    companion object {
        /** True while the keyboard window is visible, so the accessibility service knows. */
        @Volatile
        var keyboardShown: Boolean = false
            private set

        /** The running keyboard service, so hardware shortcuts can open panels. */
        @Volatile
        var instance: MechInputMethodService? = null
            private set

        private const val SHORTCUT_SHOW_TIMEOUT_MS = 1500L
        private const val CURSOR_SHOW_TIMEOUT_MS = 2500L

        private const val STICK_THRESHOLD = 0.6f
        private const val HAT_THRESHOLD = 0.5f
        private const val FOCUS_MOVE_MIN_MS = 40L
        private const val FOCUS_REPEAT_MIN_MS = 110L
        private const val STICK_REPEAT_DELAY_MS = 380L
        private const val STICK_REPEAT_INTERVAL_MS = 150L
        private const val SEEK_REPEAT_DELAY_MS = 380L
        private const val SEEK_REPEAT_INTERVAL_MS = 70L
    }

    private inner class AndroidEditorBridge : EditorBridge {
        override fun commitText(text: String) {
            currentInputConnection?.commitText(text, 1)
        }

        override fun hasSelection(): Boolean {
            val selected = currentInputConnection?.getSelectedText(0) ?: return false
            return selected.isNotEmpty()
        }

        override fun deleteSelection() {
            currentInputConnection?.commitText("", 1)
        }

        override fun deleteBackwardCodePoints(codePoints: Int) {
            val ic = currentInputConnection ?: return
            if (codePoints <= 0) return
            if (ic.deleteSurroundingTextInCodePoints(codePoints, 0)) return
            // Fallback for apps that do not implement code point deletion.
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
        }

        override fun textBeforeCursor(maxChars: Int): CharSequence? =
            currentInputConnection?.getTextBeforeCursor(maxChars, 0)

        override fun performEditorAction(action: Int) {
            currentInputConnection?.performEditorAction(action)
        }

        override fun sendEnterKey(): Boolean {
            val ic = currentInputConnection ?: return false
            val now = SystemClock.uptimeMillis()
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0))
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER, 0))
            return true
        }

        override fun pasteFromClipboard() {
            val cm = getSystemService(ClipboardManager::class.java) ?: return
            val clip = try {
                cm.primaryClip
            } catch (_: Exception) {
                null
            } ?: return
            if (clip.itemCount <= 0) return
            val text = try {
                clip.getItemAt(0).coerceToText(this@MechInputMethodService)?.toString()
            } catch (_: Exception) {
                null
            }
            if (text.isNullOrEmpty()) return
            currentInputConnection?.commitText(text, 1)
        }

        override fun moveCursorBy(direction: Int) {
            val ic = currentInputConnection ?: return
            val code = if (direction < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }

        override fun setComposingText(text: String) {
            currentInputConnection?.setComposingText(text, 1)
        }

        override fun finishComposingText() {
            currentInputConnection?.finishComposingText()
        }

        override fun performCtrlCommand(command: CtrlCommand) {
            val ic = currentInputConnection ?: return
            when (command) {
                CtrlCommand.SELECT_ALL -> if (!ic.performContextMenuAction(android.R.id.selectAll)) {
                    sendCtrlKey(ic, KeyEvent.KEYCODE_A)
                }
                CtrlCommand.COPY -> if (!ic.performContextMenuAction(android.R.id.copy)) {
                    sendCtrlKey(ic, KeyEvent.KEYCODE_C)
                }
                CtrlCommand.CUT -> if (!ic.performContextMenuAction(android.R.id.cut)) {
                    sendCtrlKey(ic, KeyEvent.KEYCODE_X)
                }
                CtrlCommand.PASTE -> if (!ic.performContextMenuAction(android.R.id.paste)) {
                    pasteFromClipboard()
                }
                CtrlCommand.UNDO -> if (!ic.performContextMenuAction(android.R.id.undo)) {
                    sendCtrlKey(ic, KeyEvent.KEYCODE_Z)
                }
                CtrlCommand.REDO -> if (!ic.performContextMenuAction(android.R.id.redo)) {
                    sendCtrlKey(ic, KeyEvent.KEYCODE_Y)
                }
                CtrlCommand.DELETE_WORD -> {
                    val selected = ic.getSelectedText(0)
                    if (!selected.isNullOrEmpty()) {
                        ic.commitText("", 1)
                        return
                    }
                    val before = ic.getTextBeforeCursor(128, 0)?.toString() ?: return
                    val count = trailingWordDeletionCodePoints(before)
                    if (count <= 0) return
                    if (!ic.deleteSurroundingTextInCodePoints(count, 0)) {
                        repeat(count) {
                            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
                            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
                        }
                    }
                }
            }
        }

        private fun sendCtrlKey(ic: InputConnection, keyCode: Int) {
            val now = SystemClock.uptimeMillis()
            val meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
        }
    }
}
