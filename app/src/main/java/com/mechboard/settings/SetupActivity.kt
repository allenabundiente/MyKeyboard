package com.mechboard.settings

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import com.mechboard.R
import com.mechboard.emoji.EmojiPanel
import com.mechboard.feedback.FeedbackEngine
import com.mechboard.ime.MechInputMethodService
import com.mechboard.input.ImeActions
import com.mechboard.input.InputController
import com.mechboard.input.InputTypes
import com.mechboard.input.ShiftState
import com.mechboard.layout.BuiltinLayouts
import com.mechboard.layout.FieldProfile
import com.mechboard.layout.KeyCustomizationEngine
import com.mechboard.layout.KeyCustomizationLimits
import com.mechboard.layout.KeyCustomizations
import com.mechboard.layout.KeyRemap
import com.mechboard.layout.KeySpec
import com.mechboard.layout.KeyStyle
import com.mechboard.layout.Layer
import com.mechboard.layout.LayerSpec
import com.mechboard.layout.LayoutConfig
import com.mechboard.pack.PackRepository
import com.mechboard.pack.PackZip
import com.mechboard.render.BuiltinThemes
import com.mechboard.render.FloatingKeyboardPolicy
import com.mechboard.render.KeyboardToolbar
import com.mechboard.render.MechKeyboardView
import com.mechboard.render.SuggestionBar
import com.mechboard.render.ThemePalette
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlin.math.roundToInt

/**
 * Setup and settings screen: enable and select the keyboard, try it in a test field
 * and live preview, change theme, sound, haptic strength, key height and split mode,
 * and import data-only packs (.zip). Height, split mode and split gap are saved
 * separately per orientation.
 */
class SetupActivity : Activity(), MechKeyboardView.Listener {

    private lateinit var statusText: TextView
    private lateinit var testField: EditText
    private lateinit var previewView: MechKeyboardView
    private lateinit var previewToolbar: KeyboardToolbar
    private lateinit var previewContainer: FrameLayout
    private lateinit var previewStack: LinearLayout
    private lateinit var suggestionBar: SuggestionBar
    private lateinit var emojiPanel: EmojiPanel
    private var emojiSearchMode: Boolean = false
    private lateinit var controller: InputController
    private lateinit var store: SettingsStore
    private lateinit var packRepository: PackRepository
    private var activePack: PackRepository.ActivePack? = null
    private var feedback: FeedbackEngine? = null
    private var previewLayer: Layer? = null
    private var previewNumberRow: Boolean = false
    private var editMode: Boolean = false
    private var editLayer: Layer = Layer.LETTERS
    private var selectedKeyId: String? = null
    private var keyCustomizations = KeyCustomizations()
    private var loadingEditor = false
    private lateinit var editKeysButton: Button
    private lateinit var keyEditorPanel: LinearLayout
    private lateinit var keyEditHelp: TextView
    private lateinit var keyEditStatus: TextView
    private lateinit var keyLayerSpinner: Spinner
    private lateinit var keyColorSpinner: Spinner
    private lateinit var keySizeLabel: TextView
    private lateinit var keySizeSeek: SeekBar
    private lateinit var btnResetKey: Button
    private lateinit var keyActionSpinner: Spinner
    private lateinit var keyTextEdit: EditText
    private lateinit var btnKeyImage: Button
    private lateinit var btnClearKeyImage: Button
    private val keyActionChoices = listOf(
        "Action: keep original" to null,
        "Action: character" to "character",
        "Action: space" to "space",
        "Action: shift" to "shift",
        "Action: backspace" to "backspace",
        "Action: enter" to "enter",
        "Action: tab" to "tab",
        "Action: emoji" to "emoji",
        "Action: paste" to "paste",
        "Action: ctrl" to "ctrl",
        "Action: layer 123" to "layer_numbers",
        "Action: layer ABC" to "layer_letters",
        "Action: layer symbols 1" to "layer_symbols1",
        "Action: layer symbols 2" to "layer_symbols2"
    )
    private val editLayers = listOf(Layer.LETTERS, Layer.NUMBERS, Layer.SYMBOLS1, Layer.SYMBOLS2, Layer.EMOJI)
    private val legendColorChoices = listOf(
        "Legend: theme default" to null,
        "Legend: cream" to 0xFFE3DEC1.toInt(),
        "Legend: white" to 0xFFFFFFFF.toInt(),
        "Legend: dark" to 0xFF121210.toInt(),
        "Legend: orange" to 0xFFE8541A.toInt(),
        "Legend: teal" to 0xFF1CA8A3.toInt(),
        "Legend: amber" to 0xFFE5A83B.toInt(),
        "Legend: green" to 0xFF6FA85A.toInt(),
        "Legend: blue" to 0xFF4C8BE0.toInt(),
        "Legend: purple" to 0xFF8E6CD8.toInt(),
        "Legend: pink" to 0xFFE06C9F.toInt()
    )
    private var keyColorChoices: List<Pair<String, Int?>> = listOf("Color: theme default" to null)

    private lateinit var orientationLabel: TextView
    private lateinit var themeSpinner: Spinner
    private lateinit var legendColorSpinner: Spinner
    private lateinit var tabKeySwitch: CheckBox
    private var themeIds: List<String> = emptyList()
    private lateinit var soundLabel: TextView
    private lateinit var soundSeek: SeekBar
    private lateinit var hapticLabel: TextView
    private lateinit var hapticSeek: SeekBar
    private lateinit var suggestionsSwitch: CheckBox
    private lateinit var heightLabel: TextView
    private lateinit var heightSeek: SeekBar
    private lateinit var modeSpinner: Spinner
    private lateinit var gapLabel: TextView
    private lateinit var gapSeek: SeekBar
    private lateinit var oneHandedSpinner: Spinner
    private var loadingControls = false

    private lateinit var packSpinner: Spinner
    private lateinit var packStatus: TextView
    private var packIds: List<String?> = listOf(null)
    private var loadingPacks = false

    private fun appVersionLabel(): String {
        val name = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (e: Exception) {
            null
        }
        return "Version ${name ?: "unknown"}"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)
        statusText = findViewById(R.id.statusText)
        findViewById<TextView>(R.id.versionText).text = appVersionLabel()
        testField = findViewById(R.id.testField)
        testField.showSoftInputOnFocus = false
        previewContainer = findViewById(R.id.previewContainer)

        store = SettingsStore(this)
        packRepository = PackRepository(this)
        controller = InputController(EditTextBridge(testField))
        feedback = FeedbackEngine(this)
        previewView = MechKeyboardView(this)
        previewView.listener = this
        previewToolbar = KeyboardToolbar(this)
        previewToolbar.listener = object : KeyboardToolbar.Listener {
            override fun onSettingsClicked() {
                val target = findViewById<View>(R.id.themeLabel) ?: return
                findViewById<ScrollView>(R.id.setupScroll)?.smoothScrollTo(0, target.top)
            }

            override fun onModeSelected(mode: String) {
                updateOrientationSettings { it.copy(mode = mode) }
                loadSettingsIntoControls()
                applyOrientationToPreview()
                refreshOrientationLabels()
            }

            override fun onOneHandedSelected(mode: String) {
                updateOrientationSettings { current ->
                    val clean = SettingsLimits.normalizeOneHanded(mode)
                    val nextMode = if (clean != SettingsLimits.ONE_HANDED_OFF && current.mode == LayoutConfig.MODE_FLOATING) {
                        LayoutConfig.MODE_WHOLE
                    } else {
                        current.mode
                    }
                    current.copy(mode = nextMode, oneHanded = clean)
                }
                loadSettingsIntoControls()
                applyOrientationToPreview()
                refreshOrientationLabels()
            }

            override fun onNumberRowToggled(enabled: Boolean) {
                store.saveNumberRowEnabled(enabled)
                previewToolbar.setNumberRow(enabled)
                previewLayer = null
                syncPreview(force = true)
            }
        }
        suggestionBar = SuggestionBar(this)
        suggestionBar.listener = object : SuggestionBar.Listener {
            override fun onSuggestionSelected(text: String) {
                if (controller.commitSuggestion(text)) {
                    feedback?.triggerPress("alpha")
                    syncPreview(force = false)
                }
            }
        }
        emojiPanel = EmojiPanel(this)
        emojiPanel.visibility = View.GONE
        emojiPanel.listener = object : EmojiPanel.Listener {
            override fun onEmojiSelected(text: String) {
                if (controller.insertText(text)) {
                    feedback?.triggerPress("alpha")
                    syncPreview(force = false)
                }
            }

            override fun onCloseEmojiPanel() {
                emojiSearchMode = false
                controller.showLetters()
                emojiPanel.reset()
                syncPreview(force = true)
            }

            override fun onEmojiSearchMode(active: Boolean) {
                emojiSearchMode = active
                syncPreview(force = true)
            }

            override fun onEmojiTick() {
                feedback?.triggerPress("alpha")
            }
        }
        previewStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                previewToolbar,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            addView(
                suggestionBar,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            addView(
                emojiPanel,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            addView(
                previewView,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }
        previewContainer.addView(
            previewStack,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        previewContainer.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (store.orientationSettings().mode == LayoutConfig.MODE_FLOATING) updatePreviewPanelWidth()
        }

        bindSettingsControls()
        bindPackControls()
        bindKeyEditorControls()
        keyCustomizations = store.keyCustomizations()
        loadActivePack()
        loadPackList()

        val testInputType = InputTypes.CLASS_TEXT or
            InputTypes.TYPE_TEXT_FLAG_MULTI_LINE or
            InputTypes.TYPE_TEXT_FLAG_CAP_SENTENCES
        controller.onStartInput(testInputType, ImeActions.UNSPECIFIED)
        applyActivePackToPreview()
        loadSettingsIntoControls()
        refreshPackStatus()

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
        legendColorSpinner = findViewById(R.id.legendColorSpinner)
        tabKeySwitch = findViewById(R.id.tabKeySwitch)
        soundLabel = findViewById(R.id.soundLabel)
        soundSeek = findViewById(R.id.soundSeek)
        hapticLabel = findViewById(R.id.hapticLabel)
        hapticSeek = findViewById(R.id.hapticSeek)
        suggestionsSwitch = findViewById(R.id.suggestionsSwitch)
        heightLabel = findViewById(R.id.heightLabel)
        heightSeek = findViewById(R.id.heightSeek)
        modeSpinner = findViewById(R.id.modeSpinner)
        gapLabel = findViewById(R.id.gapLabel)
        gapSeek = findViewById(R.id.gapSeek)
        oneHandedSpinner = findViewById(R.id.oneHandedSpinner)

        val oneHandedAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            listOf("One-handed: off", "One-handed: left thumb", "One-handed: right thumb")
        )
        oneHandedAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        oneHandedSpinner.adapter = oneHandedAdapter
        oneHandedSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingControls) return
                val mode = when (position) {
                    1 -> SettingsLimits.ONE_HANDED_LEFT
                    2 -> SettingsLimits.ONE_HANDED_RIGHT
                    else -> SettingsLimits.ONE_HANDED_OFF
                }
                updateOrientationSettings { it.copy(oneHanded = mode) }
                applyOrientationToPreview()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        refreshThemeSpinner()
        themeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingControls) return
                val themeId = themeIds.getOrNull(position) ?: return
                store.saveTheme(themeId)
                applySharedToPreview()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val legendAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            legendColorChoices.map { it.first }
        )
        legendAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        legendColorSpinner.adapter = legendAdapter
        legendColorSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingControls) return
                val color = legendColorChoices.getOrNull(position)?.second
                store.saveLegendColor(color)
                applySharedToPreview()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        tabKeySwitch.setOnCheckedChangeListener { _, checked ->
            if (loadingControls) return@setOnCheckedChangeListener
            store.saveTabKeyEnabled(checked)
            previewLayer = null
            syncPreview(force = true)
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

        val modeAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            listOf("Keyboard mode: normal", "Keyboard mode: split", "Keyboard mode: floating")
        )
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        modeSpinner.adapter = modeAdapter
        modeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingControls) return
                val mode = when (position) {
                    1 -> LayoutConfig.MODE_SPLIT
                    2 -> LayoutConfig.MODE_FLOATING
                    else -> LayoutConfig.MODE_WHOLE
                }
                updateOrientationSettings { it.copy(mode = mode) }
                applyOrientationToPreview()
                refreshOrientationLabels()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        suggestionsSwitch.setOnCheckedChangeListener { _, checked ->
            if (loadingControls) return@setOnCheckedChangeListener
            store.saveSuggestionsEnabled(checked)
            controller.suggestionsEnabled = checked
            syncPreview(force = false)
        }
    }

    private fun bindPackControls() {
        packSpinner = findViewById(R.id.packSpinner)
        packStatus = findViewById(R.id.packStatus)
        findViewById<Button>(R.id.btnImportPack).setOnClickListener { launchPackPicker() }
        findViewById<Button>(R.id.btnImportTheme).setOnClickListener { launchThemePicker() }
        findViewById<Button>(R.id.btnExportSettings).setOnClickListener { launchSettingsExport() }
        findViewById<Button>(R.id.btnImportSettings).setOnClickListener { launchSettingsImport() }
        packSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingPacks) return
                val chosenId = packIds.getOrNull(position)
                if (chosenId == store.activePackId()) return
                store.saveActivePack(chosenId)
                loadActivePack()
                applyActivePackToPreview()
                refreshPackStatus()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun bindKeyEditorControls() {
        editKeysButton = findViewById(R.id.btnEditKeys)
        keyEditorPanel = findViewById(R.id.keyEditorPanel)
        keyEditHelp = findViewById(R.id.keyEditHelp)
        keyEditStatus = findViewById(R.id.keyEditStatus)
        keyLayerSpinner = findViewById(R.id.keyLayerSpinner)
        keyColorSpinner = findViewById(R.id.keyColorSpinner)
        keySizeLabel = findViewById(R.id.keySizeLabel)
        keySizeSeek = findViewById(R.id.keySizeSeek)
        btnResetKey = findViewById(R.id.btnResetKey)
        keyActionSpinner = findViewById(R.id.keyActionSpinner)
        keyTextEdit = findViewById(R.id.keyTextEdit)
        btnKeyImage = findViewById(R.id.btnKeyImage)
        btnClearKeyImage = findViewById(R.id.btnClearKeyImage)
        val btnApplyKeyText = findViewById<Button>(R.id.btnApplyKeyText)
        val btnResetAll = findViewById<Button>(R.id.btnResetAllKeys)

        val layerLabels = listOf("Layer: ABC", "Layer: 123", "Layer: SYMBOLS 1", "Layer: SYMBOLS 2", "Layer: EMOJI")
        val layerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, layerLabels)
        layerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        keyLayerSpinner.adapter = layerAdapter
        keyLayerSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingEditor || !editMode) return
                val layer = editLayers.getOrNull(position) ?: return
                editLayer = layer
                selectedKeyId = null
                previewView.setEditSelectedKey(null)
                previewLayer = null
                syncPreview(force = true)
                refreshEditorControls()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val initialPalette = activePack?.pack?.theme ?: store.themePalette(store.keyboardSettings().themeId)
        keyColorChoices = buildKeyColorChoices(initialPalette)
        val colorAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, keyColorChoices.map { it.first })
        colorAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        keyColorSpinner.adapter = colorAdapter
        keyColorSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingEditor || !editMode || selectedKeyId == null) return
                val color = keyColorChoices.getOrNull(position)?.second
                updateSelectedKeyStyle({ it.copy(colorArgb = color) }, updateControls = true)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        keySizeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (loadingEditor || !fromUser || !editMode || selectedKeyId == null) return
                val scale = KeyCustomizationLimits.MIN_SIZE + progress / 100f
                updateSelectedKeyStyle({ it.copy(sizeScale = scale) }, updateControls = false)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                if (!loadingEditor) refreshEditorControls()
            }
        })

        val actionAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, keyActionChoices.map { it.first })
        actionAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        keyActionSpinner.adapter = actionAdapter
        keyActionSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingEditor || !editMode || selectedKeyId == null) return
                val action = keyActionChoices.getOrNull(position)?.second
                updateSelectedKeyRemap({ it.copy(action = action) }, updateControls = true)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnApplyKeyText.setOnClickListener {
            val keyId = selectedKeyId ?: return@setOnClickListener
            val text = keyTextEdit.text.toString().trim()
            if (text.isEmpty()) {
                keyEditStatus.text = "Type new text first, then press APPLY KEY TEXT."
                return@setOnClickListener
            }
            if (text.length > KeyCustomizationLimits.MAX_CODE) {
                keyEditStatus.text = "Key text is too long (max ${KeyCustomizationLimits.MAX_CODE} characters)."
                return@setOnClickListener
            }
            updateSelectedKeyRemap({ it.copy(code = text, label = text) }, updateControls = true)
            keyEditStatus.text = "Key $keyId now types $text."
        }

        btnKeyImage.setOnClickListener {
            if (selectedKeyId == null) return@setOnClickListener
            launchKeyImagePicker()
        }
        btnClearKeyImage.setOnClickListener {
            updateSelectedKeyStyle({ it.copy(imageName = null) }, updateControls = true)
        }

        editKeysButton.setOnClickListener { toggleEditMode() }
        btnResetKey.setOnClickListener { resetSelectedKeyStyle() }
        btnResetAll.setOnClickListener { resetAllKeyChanges() }
        refreshEditorControls()
    }

    private fun toggleEditMode() {
        editMode = !editMode
        editKeysButton.text = if (editMode) "EDIT KEYS: ON" else "EDIT KEYS: OFF"
        keyEditorPanel.visibility = if (editMode) View.VISIBLE else View.GONE
        previewView.setEditMode(editMode)
        if (editMode) {
            editLayer = controller.layer
            selectedKeyId = null
            previewView.setEditSelectedKey(null)
            loadingEditor = true
            keyLayerSpinner.setSelection(editLayers.indexOf(editLayer).coerceAtLeast(0))
            loadingEditor = false
            keyEditHelp.text = "Drag a key onto another key to swap them. Tap a key to pick color and size."
        } else {
            selectedKeyId = null
            previewView.setEditSelectedKey(null)
            keyEditHelp.text = "Turn on edit mode to drag keys and change key color or size."
        }
        previewLayer = null
        previewNumberRow = false
        syncPreview(force = true)
        refreshEditorControls()
    }

    private fun refreshEditorControls() {
        if (!::keyEditStatus.isInitialized) return
        loadingEditor = true
        val selectedId = selectedKeyId
        if (!editMode || selectedId == null) {
            keyEditStatus.text = if (editMode) {
                "Tap a key to select it. Drag a key onto another key to swap."
            } else {
                "Edit mode is off."
            }
            keyColorSpinner.setSelection(0)
            val minPercent = (KeyCustomizationLimits.MIN_SIZE * 100f).roundToInt()
            keySizeSeek.progress = (100 - minPercent).coerceIn(0, keySizeSeek.max)
            keySizeLabel.text = "Key size: 100%"
            keyActionSpinner.setSelection(0)
            keyTextEdit.setText("")
            btnResetKey.isEnabled = false
            btnKeyImage.isEnabled = false
            btnClearKeyImage.isEnabled = false
            keyTextEdit.isEnabled = false
        } else {
            val layerCustomization = keyCustomizations.layer(editLayer)
            val style = layerCustomization.styles[selectedId] ?: KeyStyle()
            val remap = layerCustomization.remaps[selectedId]
            keyEditStatus.text = "Selected key: ${findKeyLabel(editLayer, selectedId)}"
            val colorIndex = keyColorChoices.indexOfFirst { it.second == style.colorArgb }.let { if (it < 0) 0 else it }
            keyColorSpinner.setSelection(colorIndex)
            val minPercent = (KeyCustomizationLimits.MIN_SIZE * 100f).roundToInt()
            val maxPercent = (KeyCustomizationLimits.MAX_SIZE * 100f).roundToInt()
            val percent = (style.sizeScale * 100f).roundToInt().coerceIn(minPercent, maxPercent)
            keySizeSeek.progress = (percent - minPercent).coerceIn(0, keySizeSeek.max)
            keySizeLabel.text = "Key size: $percent%"
            val actionIndex = keyActionChoices.indexOfFirst { it.second == remap?.action }.let { if (it < 0) 0 else it }
            keyActionSpinner.setSelection(actionIndex)
            keyTextEdit.setText(remap?.code ?: "")
            keyTextEdit.isEnabled = true
            btnKeyImage.isEnabled = true
            btnClearKeyImage.isEnabled = style.imageName != null
            btnResetKey.isEnabled = true
        }
        loadingEditor = false
    }

    private fun updateSelectedKeyRemap(change: (KeyRemap) -> KeyRemap, updateControls: Boolean) {
        val keyId = selectedKeyId ?: return
        val layer = editLayer
        val current = keyCustomizations.layer(layer)
        val remaps = current.remaps.toMutableMap()
        val existing = remaps[keyId]
        val clean = KeyCustomizationLimits.normalize(change(existing ?: KeyRemap()))
        val unchanged = existing == clean || (existing == null && clean == null)
        if (unchanged) {
            if (updateControls) refreshEditorControls()
            return
        }
        if (clean == null) remaps.remove(keyId) else remaps[keyId] = clean
        keyCustomizations = keyCustomizations.withLayer(layer, current.copy(remaps = remaps))
        store.saveKeyCustomizations(keyCustomizations)
        previewLayer = null
        syncPreview(force = true)
        if (updateControls) refreshEditorControls()
    }

    private fun baseLayerFor(layer: Layer): LayerSpec {
        val pack = activePack?.pack
        return if (pack != null) pack.layout.layer(layer) else BuiltinLayouts.layer(controller.profile, layer)
    }

    private fun findKeyLabel(layer: Layer, keyId: String): String {
        val effective = KeyCustomizationEngine.apply(baseLayerFor(layer), keyCustomizations.layer(layer))
        for (row in effective.rows) {
            for (key in row.keys) if (key.id == keyId) return key.label
        }
        return keyId
    }

    private fun updateSelectedKeyStyle(change: (KeyStyle) -> KeyStyle, updateControls: Boolean) {
        val keyId = selectedKeyId ?: return
        val layer = editLayer
        val current = keyCustomizations.layer(layer)
        val styles = current.styles.toMutableMap()
        val existing = styles[keyId]
        val clean = KeyCustomizationLimits.normalize(change(existing ?: KeyStyle()))
        val hasStyle = clean.colorArgb != null ||
            clean.sizeScale != KeyCustomizationLimits.DEFAULT_SIZE ||
            clean.imageName != null
        val unchanged = existing == clean || (existing == null && !hasStyle)
        if (unchanged) {
            if (updateControls) refreshEditorControls()
            return
        }
        if (!hasStyle) {
            styles.remove(keyId)
        } else {
            styles[keyId] = clean
        }
        keyCustomizations = keyCustomizations.withLayer(layer, current.copy(styles = styles))
        store.saveKeyCustomizations(keyCustomizations)
        previewLayer = null
        syncPreview(force = true)
        if (updateControls) {
            refreshEditorControls()
        } else {
            keySizeLabel.text = "Key size: ${(clean.sizeScale * 100f).roundToInt()}%"
        }
    }

    private fun resetSelectedKeyStyle() {
        val keyId = selectedKeyId ?: return
        val layer = editLayer
        val current = keyCustomizations.layer(layer)
        if (!current.styles.containsKey(keyId) && !current.remaps.containsKey(keyId)) return
        val styles = current.styles.toMutableMap()
        styles.remove(keyId)
        val remaps = current.remaps.toMutableMap()
        remaps.remove(keyId)
        keyCustomizations = keyCustomizations.withLayer(layer, current.copy(styles = styles, remaps = remaps))
        store.saveKeyCustomizations(keyCustomizations)
        previewLayer = null
        syncPreview(force = true)
        refreshEditorControls()
        keyEditStatus.text = "Key reset to default."
    }

    private fun launchKeyImagePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        try {
            startActivityForResult(intent, REQUEST_KEY_IMAGE)
        } catch (_: Exception) {
            keyEditStatus.text = "No image picker found."
        }
    }

    private fun importKeyImage(uri: Uri) {
        val keyId = selectedKeyId ?: return
        val layer = editLayer
        val bitmap = decodeScaledBitmap(uri, 128)
        if (bitmap == null) {
            keyEditStatus.text = "Could not read that image."
            return
        }
        val cleanId = "${layer.name.lowercase()}_${keyId}".lowercase().replace(Regex("[^a-z0-9_]"), "_")
        val name = cleanId.take(28) + ".png"
        try {
            val dir = File(filesDir, "key_images")
            dir.mkdirs()
            File(dir, name).outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (_: Exception) {
            bitmap.recycle()
            keyEditStatus.text = "Could not save that image."
            return
        }
        bitmap.recycle()
        updateSelectedKeyStyle({ it.copy(imageName = name) }, updateControls = true)
        keyEditStatus.text = "Key image set."
    }

    private fun decodeScaledBitmap(uri: Uri, maxSize: Int): Bitmap? {
        return try {
            val bytes = contentResolver.openInputStream(uri)?.use { readLimited(it, MAX_KEY_IMAGE_BYTES + 1) }
                ?: return null
            if (bytes.size > MAX_KEY_IMAGE_BYTES) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxSize && bounds.outHeight / (sample * 2) >= maxSize) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (_: Exception) {
            null
        }
    }

    private fun resetAllKeyChanges() {
        keyCustomizations = KeyCustomizations()
        store.saveKeyCustomizations(keyCustomizations)
        selectedKeyId = null
        previewView.setEditSelectedKey(null)
        previewLayer = null
        syncPreview(force = true)
        refreshEditorControls()
    }

    private fun loadPackList() {
        loadingPacks = true
        packIds = listOf<String?>(null) + packRepository.installedIds()
        val labels = packIds.map { it ?: "Built-in default" }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, labels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        packSpinner.adapter = adapter
        val activeIndex = packIds.indexOf(store.activePackId()).coerceAtLeast(0)
        packSpinner.setSelection(activeIndex)
        loadingPacks = false
    }

    private fun loadActivePack() {
        activePack = packRepository.loadActive(store.activePackId())
    }

    private fun launchPackPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
        }
        try {
            startActivityForResult(intent, REQUEST_IMPORT_PACK)
        } catch (_: Exception) {
            packStatus.text = "Import failed: no file picker found"
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        when (requestCode) {
            REQUEST_IMPORT_PACK -> importPackFromUri(uri)
            REQUEST_EXPORT_SETTINGS -> exportSettingsToUri(uri)
            REQUEST_IMPORT_SETTINGS -> importSettingsFromUri(uri)
            REQUEST_IMPORT_THEME -> importThemeFromUri(uri)
            REQUEST_KEY_IMAGE -> importKeyImage(uri)
        }
    }

    private fun launchThemePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream"))
        }
        try {
            startActivityForResult(intent, REQUEST_IMPORT_THEME)
        } catch (_: Exception) {
            packStatus.text = "Theme import failed: no file picker found"
        }
    }

    private fun importThemeFromUri(uri: Uri) {
        val bytes = try {
            contentResolver.openInputStream(uri)?.use { readLimited(it, MAX_THEME_FILE_BYTES + 1) }
        } catch (_: Exception) {
            null
        }
        if (bytes == null || bytes.size > MAX_THEME_FILE_BYTES) {
            packStatus.text = "Theme import failed: could not read the theme file"
            return
        }
        val theme = store.importTheme(bytes.decodeToString())
        if (theme == null) {
            packStatus.text = "Theme import failed: not a valid theme file"
            return
        }
        store.saveTheme(theme.id)
        refreshThemeSpinner()
        applySharedToPreview()
        packStatus.text = "Theme imported: ${theme.name}. It is active now."
    }

    private fun refreshThemeSpinner() {
        val choices = store.themeChoices()
        themeIds = choices.map { it.first }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, choices.map { it.second })
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        val wasLoading = loadingControls
        loadingControls = true
        themeSpinner.adapter = adapter
        val currentId = store.keyboardSettings().themeId
        themeSpinner.setSelection(themeIds.indexOf(currentId).coerceAtLeast(0))
        loadingControls = wasLoading
    }

    private fun launchSettingsExport() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "mechboard-settings.json")
        }
        try {
            startActivityForResult(intent, REQUEST_EXPORT_SETTINGS)
        } catch (_: Exception) {
            packStatus.text = "Export failed: no file picker found"
        }
    }

    private fun launchSettingsImport() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain"))
        }
        try {
            startActivityForResult(intent, REQUEST_IMPORT_SETTINGS)
        } catch (_: Exception) {
            packStatus.text = "Import failed: no file picker found"
        }
    }

    private fun exportSettingsToUri(uri: Uri) {
        val ok = try {
            contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(store.exportBackup().toByteArray(Charsets.UTF_8))
            }
            true
        } catch (_: Exception) {
            false
        }
        packStatus.text = if (ok) "Settings exported. The file holds settings only." else "Export failed: could not write the file"
    }

    private fun importSettingsFromUri(uri: Uri) {
        val bytes = try {
            contentResolver.openInputStream(uri)?.use { readLimited(it, MAX_SETTINGS_BACKUP_BYTES + 1) }
        } catch (_: Exception) {
            null
        }
        if (bytes == null || bytes.size > MAX_SETTINGS_BACKUP_BYTES) {
            packStatus.text = "Import failed: could not read the settings file"
            return
        }
        val text = bytes.decodeToString()
        if (!store.importBackup(text)) {
            packStatus.text = "Import failed: not a MechBoard settings file"
            return
        }
        loadActivePack()
        keyCustomizations = store.keyCustomizations()
        previewLayer = null
        loadPackList()
        applyActivePackToPreview()
        loadSettingsIntoControls()
        refreshEditorControls()
        refreshPackStatus()
        packStatus.text = "Settings imported."
    }

    private fun importPackFromUri(uri: Uri) {
        val bytes = try {
            contentResolver.openInputStream(uri)?.use { readLimited(it, PackZip.MAX_ZIP_BYTES + 1) }
        } catch (_: Exception) {
            null
        }
        if (bytes == null) {
            packStatus.text = "Import failed: could not read the file"
            return
        }
        if (bytes.size > PackZip.MAX_ZIP_BYTES) {
            packStatus.text = "Import failed: Pack file is too big (max 4 MB)"
            return
        }
        when (val outcome = packRepository.importZip(bytes)) {
            is PackRepository.ImportOutcome.Error -> {
                packStatus.text = "Import failed: ${outcome.message}"
            }
            is PackRepository.ImportOutcome.Ok -> {
                store.saveActivePack(outcome.pack.id)
                loadActivePack()
                loadPackList()
                applyActivePackToPreview()
                packStatus.text = "Imported ${outcome.pack.name}. It is active now."
            }
        }
    }

    private fun readLimited(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun refreshPackStatus() {
        val pack = activePack?.pack
        packStatus.text = if (pack == null) {
            "Active pack: Built-in default"
        } else {
            "Active pack: ${pack.name} (v${pack.version})"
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

        refreshThemeSpinner()
        val themeIndex = themeIds.indexOf(shared.themeId).coerceAtLeast(0)
        themeSpinner.setSelection(themeIndex)
        val legendIndex = legendColorChoices.indexOfFirst { it.second == shared.legendColor }.let { if (it < 0) 0 else it }
        legendColorSpinner.setSelection(legendIndex)
        tabKeySwitch.isChecked = shared.tabKeyEnabled
        soundSeek.progress = (shared.soundVolume * 100f).roundToInt().coerceIn(0, 100)
        hapticSeek.progress = SettingsLimits.hapticPercentFromMs(shared.hapticMs)
        suggestionsSwitch.isChecked = shared.suggestionsEnabled
        controller.suggestionsEnabled = shared.suggestionsEnabled
        heightSeek.progress = (layout.rowHeightDp - SettingsLimits.MIN_ROW_HEIGHT_DP).roundToInt()
            .coerceIn(0, heightSeek.max)
        modeSpinner.setSelection(
            when (layout.mode) {
                LayoutConfig.MODE_SPLIT -> 1
                LayoutConfig.MODE_FLOATING -> 2
                else -> 0
            }
        )
        gapSeek.progress = layout.splitGapDp.roundToInt().coerceIn(0, gapSeek.max)
        oneHandedSpinner.setSelection(
            when (layout.oneHanded) {
                SettingsLimits.ONE_HANDED_LEFT -> 1
                SettingsLimits.ONE_HANDED_RIGHT -> 2
                else -> 0
            }
        )
        loadingControls = false

        refreshSharedLabels()
        refreshOrientationLabels()
        syncPreview(force = false)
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

    /** Theme and feedback apply to both orientations. A pack theme wins over the chosen theme. */
    private fun applySharedToPreview() {
        val shared = store.keyboardSettings()
        feedback?.applySettings(shared)
        val palette = activePack?.pack?.theme ?: store.themePalette(shared.themeId)
        previewView.setThemePalette(palette)
        previewView.setLegendColor(shared.legendColor)
        suggestionBar.setColors(palette.chassisBg, palette.colorsFor("alpha", "alpha").face)
        previewToolbar.setColors(
            palette.chassisBg,
            palette.colorsFor("alpha", "alpha").face,
            palette.shiftOneShot.face,
            palette.shiftOneShot.text
        )
        emojiPanel.setColors(
            palette.chassisBg,
            palette.colorsFor("alpha", "alpha").face,
            palette.shiftOneShot.face,
            palette.shiftOneShot.text
        )
        previewToolbar.setNumberRow(shared.numberRowEnabled)
        refreshKeyColorChoices(palette)
    }

    /** Key color choices come from the active theme, not from a fixed list. */
    private fun buildKeyColorChoices(palette: ThemePalette): List<Pair<String, Int?>> {
        val choices = ArrayList<Pair<String, Int?>>()
        choices.add("Color: theme default" to null)
        val seen = HashSet<Int>()
        for ((category, label) in listOf(
            "alpha" to "theme alpha",
            "modifier" to "theme modifier",
            "accent" to "theme accent",
            "space" to "theme space"
        )) {
            val face = (palette.colorsFor("", category).face or 0xFF000000.toInt())
            if (seen.add(face)) choices.add("Color: $label" to face)
        }
        return choices
    }

    private fun refreshKeyColorChoices(palette: ThemePalette) {
        val choices = buildKeyColorChoices(palette)
        if (choices == keyColorChoices) return
        keyColorChoices = choices
        if (!::keyColorSpinner.isInitialized) return
        val wasLoading = loadingEditor
        loadingEditor = true
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, choices.map { it.first })
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        keyColorSpinner.adapter = adapter
        loadingEditor = wasLoading
        if (::keyEditStatus.isInitialized) refreshEditorControls()
    }

    /** Height, mode and split gap are read for the current orientation. */
    private fun applyOrientationToPreview() {
        val layout = store.orientationSettings()
        val floating = layout.mode == LayoutConfig.MODE_FLOATING
        previewView.setRowHeightDp(layout.rowHeightDp)
        previewView.setSplitGapDp(layout.splitGapDp)
        previewView.setKeyboardMode(layout.mode)
        val appliedOneHanded = if (floating) SettingsLimits.ONE_HANDED_OFF else layout.oneHanded
        previewView.setOneHanded(appliedOneHanded)
        previewToolbar.setMode(layout.mode)
        previewToolbar.setOneHanded(appliedOneHanded)
        updatePreviewPanelWidth()
    }

    /** The live preview shows the floating panel width, centered. The real keyboard moves by drag. */
    private fun updatePreviewPanelWidth() {
        val floating = store.orientationSettings().mode == LayoutConfig.MODE_FLOATING
        val params = previewStack.layoutParams as? FrameLayout.LayoutParams ?: return
        val available = (previewContainer.width - previewContainer.paddingLeft - previewContainer.paddingRight).coerceAtLeast(0)
        val width = if (floating && available > 0) {
            FloatingKeyboardPolicy.panelWidthPx(available, resources.displayMetrics.density)
        } else {
            ViewGroup.LayoutParams.MATCH_PARENT
        }
        val gravity = if (floating) Gravity.CENTER_HORIZONTAL else Gravity.TOP or Gravity.START
        if (width > 0 && (params.width != width || params.gravity != gravity)) {
            params.width = width
            params.gravity = gravity
            previewStack.layoutParams = params
        }
    }

    private fun applyActivePackToPreview() {
        val active = activePack
        previewView.setLayoutConfig(active?.pack?.layout ?: BuiltinLayouts.defaultConfig)
        applySharedToPreview()
        feedback?.setPackSounds(active?.soundDir, active?.pack?.sounds ?: emptyMap())
        previewLayer = null
        syncPreview(force = true)
        applyOrientationToPreview()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onKeyDown(key: KeySpec) {
        if (controller.layer == Layer.EMOJI && emojiSearchMode) {
            when (key.action) {
                com.mechboard.layout.KeyAction.CHARACTER, com.mechboard.layout.KeyAction.SPACE -> {
                    val text = if (key.action == com.mechboard.layout.KeyAction.SPACE) " " else key.code ?: ""
                    if (text.isNotEmpty()) emojiPanel.appendSearch(text)
                }
                com.mechboard.layout.KeyAction.BACKSPACE -> emojiPanel.deleteSearch()
                else -> {}
            }
            return
        }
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

    override fun onPopupTick() {
        feedback?.triggerPopupTick()
    }

    override fun onSpaceSlide(direction: Int) {
        controller.moveCursor(direction)
    }

    override fun onKeyPreviewAlternates(key: KeySpec): List<String> =
        if (controller.profile == FieldProfile.PASSWORD) emptyList() else key.altCodes

    override fun onKeyEditSelected(key: KeySpec) {
        if (!editMode) return
        selectedKeyId = key.id
        previewView.setEditSelectedKey(key.id)
        refreshEditorControls()
        feedback?.triggerPopupTick()
    }

    override fun onKeyEditSwap(fromKey: KeySpec, toKey: KeySpec) {
        if (!editMode) return
        val layer = editLayer
        val base = baseLayerFor(layer)
        val current = keyCustomizations.layer(layer)
        val swapped = KeyCustomizationEngine.swappedOrder(base, current, fromKey.id, toKey.id)
        val order = if (KeyCustomizationEngine.isBaseOrder(base, swapped)) emptyList() else swapped
        keyCustomizations = keyCustomizations.withLayer(layer, current.copy(order = order))
        store.saveKeyCustomizations(keyCustomizations)
        selectedKeyId = fromKey.id
        previewView.setEditSelectedKey(fromKey.id)
        previewLayer = null
        syncPreview(force = true)
        refreshEditorControls()
        feedback?.triggerPopupTick()
    }

    override fun onDestroy() {
        feedback?.release()
        feedback = null
        super.onDestroy()
    }

    private fun syncPreview(force: Boolean) {
        val emojiOpen = !editMode && controller.layer == Layer.EMOJI
        emojiPanel.visibility = if (emojiOpen) View.VISIBLE else View.GONE
        if (emojiOpen) {
            emojiPanel.showPanel()
        } else {
            if (emojiSearchMode) emojiSearchMode = false
            if (emojiPanel.isSearchActive()) emojiPanel.reset()
        }
        suggestionBar.visibility = if (emojiOpen) View.GONE else View.VISIBLE
        previewView.visibility = if (emojiOpen && !emojiSearchMode) View.GONE else View.VISIBLE
        val layerToShow = if (editMode) editLayer else if (emojiOpen) Layer.LETTERS else controller.layer
        val showNumbers = !editMode && store.keyboardSettings().numberRowEnabled
        if (force || previewLayer != layerToShow || previewNumberRow != showNumbers) {
            previewLayer = layerToShow
            previewNumberRow = showNumbers
            val pack = activePack?.pack
            val baseSpec = if (pack != null) {
                pack.layout.layer(layerToShow)
            } else {
                BuiltinLayouts.layer(controller.profile, layerToShow)
            }
            val customized = KeyCustomizationEngine.apply(baseSpec, keyCustomizations.layer(layerToShow))
            val tabEnabled = store.keyboardSettings().tabKeyEnabled && !emojiOpen
            val withTab = BuiltinLayouts.tabKeyLayer(layerToShow, customized, tabEnabled)
            previewView.setLayer(BuiltinLayouts.numberRowLayer(layerToShow, withTab, showNumbers))
        }
        previewView.setShiftState(if (editMode) ShiftState.OFF else controller.shift.state)
        previewView.setCtrlActive(if (editMode) false else controller.ctrlActive)
        previewView.setEnterLabel(if (editMode) "Enter" else controller.enterLabel)
        suggestionBar.setSuggestions(if (editMode) emptyList() else controller.currentSuggestions())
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

    private companion object {
        const val REQUEST_IMPORT_PACK = 4001
        const val REQUEST_EXPORT_SETTINGS = 4002
        const val REQUEST_IMPORT_SETTINGS = 4003
        const val REQUEST_IMPORT_THEME = 4004
        const val REQUEST_KEY_IMAGE = 4005
        const val MAX_SETTINGS_BACKUP_BYTES = 64 * 1024
        const val MAX_THEME_FILE_BYTES = 64 * 1024
        const val MAX_KEY_IMAGE_BYTES = 2 * 1024 * 1024
    }
}
