package com.mechboard.settings

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import com.mechboard.R
import com.mechboard.feedback.FeedbackEngine
import com.mechboard.ime.MechInputMethodService
import com.mechboard.input.ImeActions
import com.mechboard.input.InputController
import com.mechboard.input.InputTypes
import com.mechboard.layout.BuiltinLayouts
import com.mechboard.layout.KeySpec
import com.mechboard.layout.Layer
import com.mechboard.render.BuiltinTheme
import com.mechboard.render.MechKeyboardView

/** Setup screen: enable the keyboard, pick it, and try it in a test field and live preview. */
class SetupActivity : Activity(), MechKeyboardView.Listener {

    private lateinit var statusText: TextView
    private lateinit var testField: EditText
    private lateinit var previewView: MechKeyboardView
    private lateinit var controller: InputController
    private var feedback: FeedbackEngine? = null
    private var previewLayer: Layer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)
        statusText = findViewById(R.id.statusText)
        testField = findViewById(R.id.testField)
        testField.showSoftInputOnFocus = false
        val previewContainer = findViewById<FrameLayout>(R.id.previewContainer)

        controller = InputController(EditTextBridge(testField))
        feedback = FeedbackEngine(this)
        previewView = MechKeyboardView(this)
        previewView.listener = this
        previewView.setThemePalette(BuiltinTheme.default)
        previewView.setLayoutConfig(BuiltinLayouts.defaultConfig)
        previewView.setSplitMode(false)
        previewContainer.addView(
            previewView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        val testInputType = InputTypes.CLASS_TEXT or
            InputTypes.TYPE_TEXT_FLAG_MULTI_LINE or
            InputTypes.TYPE_TEXT_FLAG_CAP_SENTENCES
        controller.onStartInput(testInputType, ImeActions.UNSPECIFIED)
        syncPreview(force = true)

        findViewById<Button>(R.id.btnEnable).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        findViewById<Button>(R.id.btnSelect).setOnClickListener {
            getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onKeyDown(key: KeySpec) {
        controller.handleKey(key, SystemClock.uptimeMillis())
        feedback?.triggerPress(key.category)
        syncPreview(force = false)
    }

    override fun onKeyUp(key: KeySpec) {
        // No hold-to-repeat in the setup preview.
    }

    override fun onKeyLongPress(key: KeySpec): List<String> = controller.alternatesFor(key)

    override fun onAlternateSelected(key: KeySpec, text: String) {
        if (controller.commitAlternate(key, text)) {
            feedback?.triggerPress(key.category)
            syncPreview(force = false)
        }
    }

    override fun onDestroy() {
        feedback?.release()
        feedback = null
        super.onDestroy()
    }

    private fun syncPreview(force: Boolean) {
        if (force || previewLayer != controller.layer) {
            previewLayer = controller.layer
            previewView.setLayer(BuiltinLayouts.layer(controller.layer))
        }
        previewView.setShiftState(controller.shift.state)
        previewView.setEnterLabel(controller.enterLabel)
    }

    private fun refreshStatus() {
        val enabled = isImeEnabled()
        val selected = isImeSelected()
        statusText.text = buildString {
            append(if (enabled) "Enabled: yes" else "Enabled: no, press step 1")
            append('\n')
            append(if (selected) "Active: MechBoard" else "Active: another keyboard")
        }
        statusText.setTextColor(if (enabled && selected) 0xFF1CA8A3.toInt() else 0xFFE8541A.toInt())
    }

    private fun isImeEnabled(): Boolean {
        val imm = getSystemService(InputMethodManager::class.java) ?: return false
        return imm.enabledInputMethodList.any { it.packageName == packageName }
    }

    private fun isImeSelected(): Boolean {
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        return current == "$packageName/${MechInputMethodService::class.java.name}"
    }
}
