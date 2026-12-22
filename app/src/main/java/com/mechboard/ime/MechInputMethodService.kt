package com.mechboard.ime

import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import com.mechboard.feedback.FeedbackEngine
import com.mechboard.input.EditorBridge
import com.mechboard.input.InputController
import com.mechboard.layout.BuiltinLayouts
import com.mechboard.layout.KeyAction
import com.mechboard.layout.KeySpec
import com.mechboard.layout.Layer
import com.mechboard.render.BuiltinTheme
import com.mechboard.render.MechKeyboardView

/**
 * MechBoard input method.
 * No typed text is logged or stored. The InputConnection is read only to delete the
 * right number of code points (emoji-safe backspace) and to ask for the caps mode.
 */
class MechInputMethodService : InputMethodService(), MechKeyboardView.Listener {

    private var keyboardView: MechKeyboardView? = null
    private var feedback: FeedbackEngine? = null
    private lateinit var controller: InputController
    private var currentLayer: Layer = Layer.LETTERS
    private val repeatHandler = Handler(Looper.getMainLooper())
    private var backspaceHeld = false

    private val backspaceRepeater = object : Runnable {
        override fun run() {
            if (!backspaceHeld) return
            controller.repeatBackspace()
            repeatHandler.postDelayed(this, InputController.BACKSPACE_REPEAT_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        controller = InputController(AndroidEditorBridge())
        feedback = FeedbackEngine(this)
    }

    override fun onCreateInputView(): View {
        val view = MechKeyboardView(this)
        view.listener = this
        view.setThemePalette(BuiltinTheme.default)
        view.setLayoutConfig(BuiltinLayouts.defaultConfig)
        view.setSplitMode(false)
        currentLayer = controller.layer
        view.setLayer(BuiltinLayouts.layer(currentLayer))
        view.setShiftState(controller.shift.state)
        view.setEnterLabel(controller.enterLabel)
        keyboardView = view
        return view
    }

    /** Never use the fullscreen extract view: the retro keyboard stays visible in landscape. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        stopBackspaceRepeat()
        val cursorCaps = try {
            currentInputConnection?.getCursorCapsMode(info.inputType)
        } catch (_: Exception) {
            null
        } ?: -1
        controller.onStartInput(info.inputType, info.imeOptions, cursorCaps)
        currentLayer = controller.layer
        syncView(forceLayer = true)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        stopBackspaceRepeat()
        super.onFinishInputView(finishingInput)
    }

    override fun onKeyDown(key: KeySpec) {
        if (!::controller.isInitialized) return
        controller.handleKey(key, SystemClock.uptimeMillis())
        feedback?.triggerPress(key.category)
        if (key.action == KeyAction.BACKSPACE) startBackspaceRepeat()
        syncView(forceLayer = false)
    }

    override fun onKeyUp(key: KeySpec) {
        if (key.action == KeyAction.BACKSPACE) stopBackspaceRepeat()
    }

    override fun onKeyLongPress(key: KeySpec): List<String> = controller.alternatesFor(key)

    override fun onAlternateSelected(key: KeySpec, text: String) {
        if (!::controller.isInitialized) return
        if (controller.commitAlternate(key, text)) {
            feedback?.triggerPress(key.category)
            syncView(forceLayer = false)
        }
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

    private fun syncView(forceLayer: Boolean) {
        val view = keyboardView ?: return
        if (forceLayer || currentLayer != controller.layer) {
            currentLayer = controller.layer
            view.setLayer(BuiltinLayouts.layer(currentLayer))
        }
        view.setShiftState(controller.shift.state)
        view.setEnterLabel(controller.enterLabel)
    }

    override fun onDestroy() {
        stopBackspaceRepeat()
        keyboardView = null
        feedback?.release()
        feedback = null
        super.onDestroy()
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
    }
}
