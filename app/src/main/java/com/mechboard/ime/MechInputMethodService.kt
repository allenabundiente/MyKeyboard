package com.mechboard.ime

import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Insets as GraphicsInsets
import android.graphics.drawable.ColorDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.view.inputmethod.EditorInfo
import com.mechboard.feedback.FeedbackEngine
import com.mechboard.input.EditorBridge
import com.mechboard.input.InputController
import com.mechboard.layout.BuiltinLayouts
import com.mechboard.layout.FieldProfile
import com.mechboard.layout.KeyAction
import com.mechboard.layout.KeySpec
import com.mechboard.layout.Layer
import com.mechboard.layout.LayoutConfig
import com.mechboard.pack.PackRepository
import com.mechboard.render.BuiltinThemes
import com.mechboard.render.KeyboardToolbar
import com.mechboard.render.MechKeyboardView
import com.mechboard.render.SuggestionBar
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
    private var numberRowEnabled: Boolean = false
    private var feedback: FeedbackEngine? = null
    private lateinit var settingsStore: SettingsStore
    private lateinit var packRepository: PackRepository
    private var activePack: PackRepository.ActivePack? = null
    private lateinit var controller: InputController
    private var currentLayer: Layer = Layer.LETTERS
    private var currentProfile: FieldProfile = FieldProfile.TEXT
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
        settingsStore = SettingsStore(this)
        packRepository = PackRepository(this)
        feedback = FeedbackEngine(this)
        feedback?.applySettings(settingsStore.keyboardSettings())
    }

    override fun onCreateInputView(): View {
        window?.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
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

            override fun onModeSelected(mode: String) {
                val orientation = settingsStore.currentOrientation()
                val current = settingsStore.orientationSettings(orientation)
                settingsStore.saveOrientationSettings(orientation, current.copy(mode = mode))
                keyboardView?.let { applyViewSettings(it, forceLayer = true) }
            }

            override fun onNumberRowToggled(enabled: Boolean) {
                settingsStore.saveNumberRowEnabled(enabled)
                keyboardView?.let { applyViewSettings(it, forceLayer = true) }
            }
        }
        // Keep keys clear of the navigation bar, status bar area and display cutouts.
        view.setOnApplyWindowInsetsListener { v, insets ->
            val bars = systemBarInsets(insets)
            view.setSystemInsets(bars.left, bars.right, bars.bottom)
            insets
        }
        val bar = SuggestionBar(this)
        bar.listener = object : SuggestionBar.Listener {
            override fun onSuggestionSelected(text: String) {
                if (!::controller.isInitialized) return
                if (controller.commitSuggestion(text)) {
                    feedback?.triggerPress("alpha")
                    syncView(forceLayer = false)
                }
            }
        }
        suggestionBar = bar
        toolbar = topBar
        keyboardView = view
        applyViewSettings(view, forceLayer = true)
        view.post { view.requestApplyInsets() }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        return container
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
        keyboardView?.let { view ->
            applyViewSettings(view, forceLayer = true)
            view.requestApplyInsets()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        keyboardView?.let { view ->
            applyViewSettings(view, forceLayer = false)
            view.requestApplyInsets()
        }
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
        numberRowEnabled = shared.numberRowEnabled
        activePack = packRepository.loadActive(settingsStore.activePackId())
        val pack = activePack?.pack
        view.setLayoutConfig(pack?.layout ?: BuiltinLayouts.defaultConfig)
        val palette = pack?.theme ?: BuiltinThemes.byId(shared.themeId)
        view.setThemePalette(palette)
        suggestionBar?.setColors(palette.chassisBg, palette.colorsFor("alpha", "alpha").face)
        toolbar?.setColors(
            palette.chassisBg,
            palette.colorsFor("alpha", "alpha").face,
            palette.shiftOneShot.face,
            palette.shiftOneShot.text
        )
        feedback?.setPackSounds(activePack?.soundDir, pack?.sounds ?: emptyMap())
        val orientation = settingsStore.orientationSettings()
        view.setRowHeightDp(orientation.rowHeightDp)
        view.setSplitGapDp(orientation.splitGapDp)
        view.setKeyboardMode(orientation.mode)
        view.setOneHanded(orientation.oneHanded)
        toolbar?.setMode(orientation.mode)
        toolbar?.setNumberRow(shared.numberRowEnabled)
        syncView(forceLayer)
    }

    private fun syncView(forceLayer: Boolean) {
        val view = keyboardView ?: return
        if (forceLayer || currentLayer != controller.layer || currentProfile != controller.profile) {
            currentLayer = controller.layer
            currentProfile = controller.profile
            val pack = activePack?.pack
            val baseSpec = if (pack != null) {
                pack.layout.layer(currentLayer)
            } else {
                BuiltinLayouts.layer(currentProfile, currentLayer)
            }
            val spec = BuiltinLayouts.numberRowLayer(currentLayer, baseSpec, numberRowEnabled)
            view.setLayer(spec)
        }
        view.setShiftState(controller.shift.state)
        view.setEnterLabel(controller.enterLabel)
        suggestionBar?.setSuggestions(controller.currentSuggestions())
    }

    private fun systemBarInsets(insets: WindowInsets): GraphicsInsets {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        }
        @Suppress("DEPRECATION")
        return GraphicsInsets.of(
            insets.systemWindowInsetLeft,
            0,
            insets.systemWindowInsetRight,
            insets.systemWindowInsetBottom
        )
    }

    override fun onDestroy() {
        stopBackspaceRepeat()
        keyboardView = null
        suggestionBar = null
        toolbar = null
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
    }
}
