package com.mechboard.settings

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.SeekBar
import android.widget.Spinner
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
import com.mechboard.layout.LayoutConfig
import com.mechboard.render.BuiltinThemes
import com.mechboard.render.MechKeyboardView
import kotlin.math.roundToInt

/**
 * Setup and settings screen: enable and select the keyboard, try it in a test field
 * and live preview, and change theme, sound volume, haptic strength, key height and
 * split mode. Height, split mode and split gap are saved separately per orientation.
 */
class SetupActivity : Activity(), MechKeyboardView.Listener {

    private lateinit var statusText: TextView
    private lateinit var testField: EditText
    private lateinit var previewView: MechKeyboardView
    private lateinit var controller: InputController
    private lateinit var store: SettingsStore
    private var feedback: FeedbackEngine? = null
    private var previewLayer: Layer? = null

    private lateinit var orientationLabel: TextView
    private lateinit var themeSpinner: Spinner
    private lateinit var soundLabel: TextView
    private lateinit var soundSeek: SeekBar
    private lateinit var hapticLabel: TextView
    private lateinit var hapticSeek: SeekBar
    private lateinit var heightLabel: TextView
    private lateinit var heightSeek: SeekBar
    private lateinit var splitSwitch: CheckBox
    private lateinit var gapLabel: TextView
    private lateinit var gapSeek: SeekBar
    private var loadingControls = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)
        statusText = findViewById(R.id.statusText)
        testField = findViewById(R.id.testField)
        testField.showSoftInputOnFocus = false
        val previewContainer = findViewById<FrameLayout>(R.id.previewContainer)

        store = SettingsStore(this)
        controller = InputController(EditTextBridge(testField))
        feedback = FeedbackEngine(this)
        previewView = MechKeyboardView(this)
        previewView.listener = this
        previewContainer.addView(
            previewView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        bindSettingsControls()

        val testInputType = InputTypes.CLASS_TEXT or
            InputTypes.TYPE_TEXT_FLAG_MULTI_LINE or
            InputTypes.TYPE_TEXT_FLAG_CAP_SENTENCES
        controller.onStartInput(testInputType, ImeActions.UNSPECIFIED)
        applyAllToPreview()
        syncPreview(force = true)
        loadSettingsIntoControls()

        findViewById<Button>(R.id.btnEnable).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        findViewById<Button>(R.id.btnSelect).setOnClickListener {
            getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
        }
    }

    private fun bindSettingsControls() {
        orientationLabel = findViewById(R.id.orientationLabel)
        themeSpinner = findViewById(R.id.themeSpinner)
        soundLabel = findViewById(R.id.soundLabel)
        soundSeek = findViewById(R.id.soundSeek)
        hapticLabel = findViewById(R.id.hapticLabel)
        hapticSeek = findViewById(R.id.hapticSeek)
        heightLabel = findViewById(R.id.heightLabel)
        heightSeek = findViewById(R.id.heightSeek)
        splitSwitch = findViewById(R.id.splitSwitch)
        gapLabel = findViewById(R.id.gapLabel)
        gapSeek = findViewById(R.id.gapSeek)

        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            BuiltinThemes.all.map { it.name }
        )
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        themeSpinner.adapter = adapter
        themeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingControls) return
                val theme = BuiltinThemes.all.getOrNull(position) ?: return
                store.saveTheme(theme.id)
                applySharedToPreview()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        soundSeek.setOnSeekBarChangeListener(seekListener(
            onChange = { percent ->
                store.saveSoundVolume(percent / 100f)
                feedback?.applySettings(store.keyboardSettings())
                refreshSharedLabels()
            },
            onStop = { feedback?.triggerPress("alpha") }
        ))

        hapticSeek.setOnSeekBarChangeListener(seekListener(
            onChange = { percent ->
                store.saveHapticMs(SettingsLimits.hapticMsFromPercent(percent))
                feedback?.applySettings(store.keyboardSettings())
                refreshSharedLabels()
            },
            onStop = { feedback?.triggerPress("alpha") }
        ))

        heightSeek.setOnSeekBarChangeListener(seekListener(
            onChange = { value ->
                updateOrientationSettings {
                    it.copy(rowHeightDp = SettingsLimits.MIN_ROW_HEIGHT_DP + value)
                }
                applyOrientationToPreview()
                refreshOrientationLabels()
            }
        ))

        gapSeek.setOnSeekBarChangeListener(seekListener(
            onChange = { value ->
                updateOrientationSettings { it.copy(splitGapDp = value.toFloat()) }
                applyOrientationToPreview()
                refreshOrientationLabels()
            }
        ))

        splitSwitch.setOnCheckedChangeListener { _, checked ->
            if (loadingControls) return@setOnCheckedChangeListener
            updateOrientationSettings {
                it.copy(mode = if (checked) LayoutConfig.MODE_SPLIT else LayoutConfig.MODE_WHOLE)
            }
            applyOrientationToPreview()
            refreshOrientationLabels()
        }
    }

    private fun seekListener(onChange: (Int) -> Unit, onStop: () -> Unit = {}): SeekBar.OnSeekBarChangeListener =
        object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (loadingControls || !fromUser) return
                onChange(progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                if (!loadingControls) onStop()
            }
        }

    private fun loadSettingsIntoControls() {
        loadingControls = true
        val shared = store.keyboardSettings()
        val orientation = store.currentOrientation()
        val layout = store.orientationSettings(orientation)

        val themeIndex = BuiltinThemes.all.indexOfFirst { it.id == shared.themeId }.coerceAtLeast(0)
        themeSpinner.setSelection(themeIndex)
        soundSeek.progress = (shared.soundVolume * 100f).roundToInt().coerceIn(0, 100)
        hapticSeek.progress = SettingsLimits.hapticPercentFromMs(shared.hapticMs)
        heightSeek.progress = (layout.rowHeightDp - SettingsLimits.MIN_ROW_HEIGHT_DP).roundToInt()
            .coerceIn(0, heightSeek.max)
        splitSwitch.isChecked = layout.mode == LayoutConfig.MODE_SPLIT
        gapSeek.progress = layout.splitGapDp.roundToInt().coerceIn(0, gapSeek.max)
        loadingControls = false

        refreshSharedLabels()
        refreshOrientationLabels()
    }

    private fun refreshSharedLabels() {
        val shared = store.keyboardSettings()
        soundLabel.text = "Sound volume: ${(shared.soundVolume * 100f).roundToInt()}%"
        hapticLabel.text = "Haptic strength: ${SettingsLimits.hapticPercentFromMs(shared.hapticMs)}%"
    }

    private fun refreshOrientationLabels() {
        val orientation = store.currentOrientation()
        val layout = store.orientationSettings(orientation)
        val name = if (orientation == ScreenOrientation.LANDSCAPE) "landscape" else "portrait"
        orientationLabel.text = "Saved for $name. Rotate the device to edit the other one."
        heightLabel.text = "Key height: ${layout.rowHeightDp.roundToInt()} dp"
        gapLabel.text = "Split gap: ${layout.splitGapDp.roundToInt()} dp"
    }

    private fun updateOrientationSettings(change: (OrientationSettings) -> OrientationSettings) {
        val orientation = store.currentOrientation()
        store.saveOrientationSettings(orientation, change(store.orientationSettings(orientation)))
    }

    /** Theme and feedback apply to both orientations. */
    private fun applySharedToPreview() {
        val shared = store.keyboardSettings()
        feedback?.applySettings(shared)
        previewView.setThemePalette(BuiltinThemes.byId(shared.themeId))
    }

    /** Height, split mode and split gap are read for the current orientation. */
    private fun applyOrientationToPreview() {
        val layout = store.orientationSettings()
        previewView.setRowHeightDp(layout.rowHeightDp)
        previewView.setSplitGapDp(layout.splitGapDp)
        previewView.setSplitMode(layout.mode == LayoutConfig.MODE_SPLIT)
    }

    private fun applyAllToPreview() {
        applySharedToPreview()
        applyOrientationToPreview()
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
            previewView.setLayer(BuiltinLayouts.layer(controller.profile, controller.layer))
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
