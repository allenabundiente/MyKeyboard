package com.mechboard.settings

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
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
import com.mechboard.clipboard.ClipboardPanel
import com.mechboard.clipboard.ClipboardStore
import com.mechboard.clipboard.readClipboardText
import com.mechboard.emoji.EmojiPanel
import com.mechboard.feedback.FeedbackEngine
import com.mechboard.floating.FloatingButtonService
import com.mechboard.floating.FloatingKeyboardDetector
import com.mechboard.ime.MechInputMethodService
import com.mechboard.input.ActionScope
import com.mechboard.input.ControllerAction
import com.mechboard.input.ControllerBindings
import com.mechboard.input.ControllerChord
import com.mechboard.input.ControllerKeyCapture
import com.mechboard.input.HardwareShortcut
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
import com.mechboard.layout.KeyboardLanguages
import com.mechboard.layout.Layer
import com.mechboard.layout.LayerSpec
import com.mechboard.layout.LayoutConfig
import com.mechboard.pack.PackRepository
import com.mechboard.pack.PackZip
import com.mechboard.render.BuiltinThemes
import com.mechboard.render.ControllerIcons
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
    private lateinit var clipboardPanel: ClipboardPanel
    private lateinit var clipboardStore: ClipboardStore
    private var clipboardOpen: Boolean = false
    private var previewLanguage: String = KeyboardLanguages.ENGLISH
    private var previewKanaLayout: Boolean = false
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
    private lateinit var keyImageSizeLabel: TextView
    private lateinit var keyImageSizeSeek: SeekBar
    private lateinit var keyImageTintSpinner: Spinner
    private val keyFontChoices = listOf(
        "Font: Mono bold (classic)" to "mono_bold",
        "Font: Mono" to "mono",
        "Font: Sans" to "sans",
        "Font: Sans bold" to "sans_bold",
        "Font: Sans medium" to "sans_medium",
        "Font: Condensed bold" to "condensed_bold",
        "Font: Serif" to "serif",
        "Font: Serif bold" to "serif_bold",
        "Font: Casual" to "casual",
        "Font: Cursive" to "cursive"
    )
    private val surfaceChoices = listOf(
        "Key surface: theme default" to SettingsLimits.SURFACE_THEME,
        "Key surface: solid" to SettingsLimits.SURFACE_SOLID,
        "Key surface: frosted glass" to SettingsLimits.SURFACE_FROSTED,
        "Key surface: liquid glass" to SettingsLimits.SURFACE_LIQUID
    )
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
    private var keyImageTintChoices: List<Pair<String, Int?>> = listOf("Image color: original" to null)

    private lateinit var appBackdrop: AppBackdropView
    private lateinit var appWindow: LinearLayout
    private lateinit var sidebarBar: LinearLayout
    private lateinit var navScroll: ScrollView
    private lateinit var navList: LinearLayout
    private lateinit var sectionTitle: TextView
    private val sectionPanels = LinkedHashMap<Int, LinearLayout>()
    private val navItems = LinkedHashMap<Int, LinearLayout>()
    private val sectionTexts = LinkedHashMap<Int, String>()
    private var currentSection = 0
    private lateinit var btnCursorToggle: Button
    private lateinit var setupContent: LinearLayout
    private var appTheme: AppUiTheme = AppUiThemes.byId(null)
    private val originalTextColors = java.util.IdentityHashMap<TextView, Int>()
    private lateinit var appThemeSpinner: Spinner
    private lateinit var appBackgroundStatus: TextView
    private lateinit var keyFontSpinner: Spinner
    private lateinit var surfaceSpinner: Spinner
    private lateinit var spaceSeekSwitch: CheckBox
    private lateinit var floatingStatus: TextView
    private lateinit var floatingEnabledSwitch: CheckBox
    private lateinit var controllerStatus: TextView
    private lateinit var controllerRows: LinearLayout
    private lateinit var controllerHintsSwitch: CheckBox
    private lateinit var cursorStatus: TextView
    private var leftStickSwitch: CheckBox? = null
    private lateinit var diagnosticsText: TextView
    private val diagnosticsHandler = Handler(Looper.getMainLooper())
    private val diagnosticsRunnable = object : Runnable {
        override fun run() {
            if (isFinishing) return
            refreshDiagnostics()
            diagnosticsHandler.postDelayed(this, 500L)
        }
    }
    private lateinit var cursorSensitivityLabel: TextView
    private lateinit var cursorSensitivitySeek: SeekBar
    private lateinit var cursorSizeLabel: TextView
    private lateinit var cursorSizeSeek: SeekBar
    private lateinit var cursorScrollLabel: TextView
    private lateinit var cursorScrollSeek: SeekBar
    private lateinit var mouseScrollLabel: TextView
    private lateinit var mouseScrollSeek: SeekBar
    private lateinit var mouseDragHoldLabel: TextView
    private lateinit var mouseDragHoldSeek: SeekBar
    private lateinit var mouseDoubleClickLabel: TextView
    private lateinit var mouseDoubleClickSeek: SeekBar
    private val controllerButtons = LinkedHashMap<ControllerAction, Button>()
    private var controllerListening: ControllerAction? = null
    private var controllerListeningCombo = false
    private var controllerComboFirst = 0
    private var swallowBackUp = false
    private lateinit var shortcutRows: LinearLayout
    private lateinit var shortcutStatus: TextView
    private val shortcutButtons = LinkedHashMap<HardwareShortcut, Button>()
    private var shortcutListening: HardwareShortcut? = null
    private var swallowShortcutKeyUp = false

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
    private lateinit var languageSpinner: Spinner
    private lateinit var autoWordSwitch: CheckBox
    private lateinit var grammarSwitch: CheckBox
    private lateinit var spellingSwitch: CheckBox
    private lateinit var clipboardHistorySwitch: CheckBox
    private lateinit var clearClipboardSwitch: CheckBox
    private lateinit var kanaLayoutSwitch: CheckBox
    private lateinit var resetRankingButton: Button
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
        appBackdrop = findViewById(R.id.appBackdrop)
        bindNavigation()
        setupContent = findViewById(R.id.setupContent)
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
                selectSection(R.id.sectionLook)
            }

            override fun onClipboardClicked() {
                toggleClipboardPreview()
            }

            override fun onLanguageClicked() {
                val next = KeyboardLanguages.next(store.keyboardSettings().keyboardLanguage)
                store.saveKeyboardLanguage(next)
                controller.setLanguage(next)
                previewToolbar.setLanguage(next)
                loadingControls = true
                languageSpinner.setSelection(
                    when (KeyboardLanguages.normalize(next)) {
                        KeyboardLanguages.JAPANESE -> 1
                        KeyboardLanguages.KOREAN -> 2
                        else -> 0
                    }
                )
                loadingControls = false
                previewLayer = null
                syncPreview(force = true)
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
                    store.saveJapaneseRanking(controller.japaneseRanking.counts())
                    feedback?.triggerPress("alpha")
                    syncPreview(force = false)
                }
            }

            override fun onHintClicked() {
                if (controller.applyHintFix()) {
                    feedback?.triggerPress("alpha")
                    syncPreview(force = false)
                }
            }
        }
        clipboardStore = ClipboardStore(this)
        clipboardPanel = ClipboardPanel(this)
        clipboardPanel.visibility = View.GONE
        clipboardPanel.listener = object : ClipboardPanel.Listener {
            override fun onClipSelected(text: String) {
                if (controller.profile == FieldProfile.PASSWORD) return
                if (controller.insertText(text)) {
                    feedback?.triggerPress("alpha")
                    clipboardOpen = false
                    syncPreview(force = false)
                }
            }

            override fun onClipRemoved(text: String) {
                clipboardStore.remove(text)
                clipboardPanel.setItems(clipboardStore.items())
                feedback?.triggerPress("modifier")
            }

            override fun onCloseClipboard() {
                clipboardOpen = false
                syncPreview(force = true)
            }

            override fun onClearClipboard() {
                clipboardStore.clear()
                clipboardPanel.setItems(emptyList())
                feedback?.triggerPress("modifier")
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
                clipboardPanel,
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
            updatePreviewPanelWidth()
        }

        bindSettingsControls()
        bindPackControls()
        bindKeyEditorControls()
        bindFloatingControls()
        bindControllerControls()
        bindCursorControls()
        bindChangelogControls()
        bindDiagnosticsControls()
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
        applyAppUiTheme()

        findViewById<Button>(R.id.btnEnable).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        findViewById<Button>(R.id.btnSelect).setOnClickListener {
            getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
        }
        if (intent?.getBooleanExtra(EXTRA_REQUEST_MIC, false) == true) {
            requestMicPermission()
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
        languageSpinner = findViewById(R.id.languageSpinner)
        autoWordSwitch = findViewById(R.id.autoWordSwitch)
        grammarSwitch = findViewById(R.id.grammarHighlightSwitch)
        spellingSwitch = findViewById(R.id.spellingHighlightSwitch)
        clipboardHistorySwitch = findViewById(R.id.clipboardHistorySwitch)
        clearClipboardSwitch = findViewById(R.id.clearClipboardOnLockSwitch)
        kanaLayoutSwitch = findViewById(R.id.kanaLayoutSwitch)
        resetRankingButton = findViewById(R.id.resetJapaneseRankingButton)
        heightLabel = findViewById(R.id.heightLabel)
        heightSeek = findViewById(R.id.heightSeek)
        modeSpinner = findViewById(R.id.modeSpinner)
        gapLabel = findViewById(R.id.gapLabel)
        gapSeek = findViewById(R.id.gapSeek)
        oneHandedSpinner = findViewById(R.id.oneHandedSpinner)
        keyFontSpinner = findViewById(R.id.keyFontSpinner)
        surfaceSpinner = findViewById(R.id.surfaceSpinner)
        spaceSeekSwitch = findViewById(R.id.spaceSeekSwitch)
        appThemeSpinner = findViewById(R.id.appThemeSpinner)
        appBackgroundStatus = findViewById(R.id.appBackgroundStatus)

        appThemeSpinner.adapter = themedAdapter(AppUiThemes.choices().map { it.second })
        appThemeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingControls) return
                val theme = AppUiThemes.all.getOrNull(position) ?: return
                if (theme.id == store.appThemeId()) return
                store.saveAppTheme(theme.id)
                applyAppUiTheme()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        findViewById<Button>(R.id.btnAppBackground).setOnClickListener { launchAppBackgroundPicker() }
        findViewById<Button>(R.id.btnClearAppBackground).setOnClickListener {
            store.saveAppBackgroundImage(null)
            applyAppUiTheme()
        }

        keyFontSpinner.adapter = themedAdapter(keyFontChoices.map { it.first })
        keyFontSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingControls) return
                val fontId = keyFontChoices.getOrNull(position)?.second ?: return
                store.saveKeyFont(fontId)
                applySharedToPreview()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        surfaceSpinner.adapter = themedAdapter(surfaceChoices.map { it.first })
        surfaceSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingControls) return
                val style = surfaceChoices.getOrNull(position)?.second ?: return
                store.saveSurfaceStyle(style)
                applySharedToPreview()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spaceSeekSwitch.setOnCheckedChangeListener { _, checked ->
            if (loadingControls) return@setOnCheckedChangeListener
            store.saveSpaceSeekEnabled(checked)
            previewView.setSpaceSeekEnabled(checked)
        }

        oneHandedSpinner.adapter = themedAdapter(
            listOf("One-handed: off", "One-handed: left thumb", "One-handed: right thumb")
        )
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

        legendColorSpinner.adapter = themedAdapter(legendColorChoices.map { it.first })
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

        modeSpinner.adapter = themedAdapter(
            listOf("Keyboard mode: normal", "Keyboard mode: split", "Keyboard mode: floating")
        )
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

        languageSpinner.adapter = themedAdapter(
            listOf("Language: English", "Language: 日本語 (Japanese)", "Language: 한국어 (Korean)")
        )
        languageSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingControls) return
                val language = when (position) {
                    1 -> KeyboardLanguages.JAPANESE
                    2 -> KeyboardLanguages.KOREAN
                    else -> KeyboardLanguages.ENGLISH
                }
                store.saveKeyboardLanguage(language)
                controller.setLanguage(language)
                previewToolbar.setLanguage(language)
                previewLayer = null
                syncPreview(force = true)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        autoWordSwitch.setOnCheckedChangeListener { _, checked ->
            if (loadingControls) return@setOnCheckedChangeListener
            store.saveAutoWordSelection(checked)
            controller.autoWordSelection = checked
            syncPreview(force = false)
        }

        grammarSwitch.setOnCheckedChangeListener { _, checked ->
            if (loadingControls) return@setOnCheckedChangeListener
            store.saveGrammarHighlight(checked)
            controller.grammarHighlightEnabled = checked
            syncPreview(force = false)
        }

        spellingSwitch.setOnCheckedChangeListener { _, checked ->
            if (loadingControls) return@setOnCheckedChangeListener
            store.saveSpellingHighlight(checked)
            controller.spellingHighlightEnabled = checked
            syncPreview(force = false)
        }

        kanaLayoutSwitch.setOnCheckedChangeListener { _, checked ->
            if (loadingControls) return@setOnCheckedChangeListener
            store.saveJapaneseKanaLayout(checked)
            previewLayer = null
            syncPreview(force = true)
        }

        resetRankingButton.setOnClickListener {
            store.clearJapaneseRanking()
            controller.japaneseRanking.clear()
            controller.japaneseRanking.restore(store.japaneseRanking())
            syncPreview(force = false)
        }

        clipboardHistorySwitch.setOnCheckedChangeListener { _, checked ->
            if (loadingControls) return@setOnCheckedChangeListener
            store.saveClipboardHistoryEnabled(checked)
            if (!checked) {
                clipboardStore.clear()
                clipboardPanel.setItems(emptyList())
            }
        }

        clearClipboardSwitch.setOnCheckedChangeListener { _, checked ->
            if (loadingControls) return@setOnCheckedChangeListener
            store.saveClearClipboardOnLock(checked)
        }
    }

    /** Opens or closes the clipboard modal in the live preview. */
    private fun toggleClipboardPreview() {
        if (editMode || controller.profile == FieldProfile.PASSWORD) return
        if (clipboardOpen) {
            clipboardOpen = false
            syncPreview(force = false)
            return
        }
        if (store.keyboardSettings().clipboardHistoryEnabled) {
            clipboardStore.add(readClipboardText(this))
        }
        clipboardPanel.setItems(clipboardStore.items())
        clipboardOpen = true
        syncPreview(force = false)
        feedback?.triggerPress("modifier")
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
        keyLayerSpinner.adapter = themedAdapter(layerLabels)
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
        keyImageTintChoices = buildKeyImageTintChoices(initialPalette)
        keyColorSpinner.adapter = themedAdapter(keyColorChoices.map { it.first })
        keyImageSizeLabel = findViewById(R.id.keyImageSizeLabel)
        keyImageSizeSeek = findViewById(R.id.keyImageSizeSeek)
        keyImageTintSpinner = findViewById(R.id.keyImageTintSpinner)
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

        keyImageTintSpinner.adapter = themedAdapter(keyImageTintChoices.map { it.first })
        keyImageTintSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (loadingEditor || !editMode || selectedKeyId == null) return
                val tint = keyImageTintChoices.getOrNull(position)?.second
                updateSelectedKeyStyle({ it.copy(imageTint = tint) }, updateControls = true)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        keyImageSizeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (loadingEditor || !fromUser || !editMode || selectedKeyId == null) return
                val scale = KeyCustomizationLimits.MIN_IMAGE_SCALE + progress / 100f
                updateSelectedKeyStyle({ it.copy(imageScale = scale) }, updateControls = false)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                if (!loadingEditor) refreshEditorControls()
            }
        })

        keyActionSpinner.adapter = themedAdapter(keyActionChoices.map { it.first })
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
            keyEditHelp.text = "Drag a key onto another key to swap them. Tap a key to pick color, size, image, font or action."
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
            keyImageSizeSeek.progress = 0
            keyImageSizeLabel.text = "Image size: 100%"
            keyImageTintSpinner.setSelection(0)
            keyImageSizeSeek.isEnabled = false
            keyImageTintSpinner.isEnabled = false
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
            val minImagePercent = (KeyCustomizationLimits.MIN_IMAGE_SCALE * 100f).roundToInt()
            val maxImagePercent = (KeyCustomizationLimits.MAX_IMAGE_SCALE * 100f).roundToInt()
            val imagePercent = (style.imageScale * 100f).roundToInt().coerceIn(minImagePercent, maxImagePercent)
            keyImageSizeSeek.progress = (imagePercent - minImagePercent).coerceIn(0, keyImageSizeSeek.max)
            keyImageSizeLabel.text = "Image size: $imagePercent%"
            val tintIndex = keyImageTintChoices.indexOfFirst { it.second == style.imageTint }.let { if (it < 0) 0 else it }
            keyImageTintSpinner.setSelection(tintIndex)
            keyImageSizeSeek.isEnabled = style.imageName != null
            keyImageTintSpinner.isEnabled = style.imageName != null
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
        return if (pack != null) {
            pack.layout.layer(layer)
        } else {
            BuiltinLayouts.layer(controller.language, controller.profile, layer)
        }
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
        val hasStyle = KeyCustomizationLimits.hasStyle(clean)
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
            keyImageSizeLabel.text = "Image size: ${(clean.imageScale * 100f).roundToInt()}%"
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
        keyEditStatus.text = "Key image set. Use image size and image color below to adjust it."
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
        packSpinner.adapter = themedAdapter(labels)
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
            REQUEST_APP_BACKGROUND -> importAppBackground(uri)
            REQUEST_CURSOR_MAIN -> importCursorImage(CURSOR_SLOT_MAIN, uri)
            REQUEST_CURSOR_POINTER -> importCursorImage(CURSOR_SLOT_POINTER, uri)
            REQUEST_CURSOR_LOADING -> importCursorImage(CURSOR_SLOT_LOADING, uri)
            REQUEST_CURSOR_SCROLL -> importCursorImage(CURSOR_SLOT_SCROLL, uri)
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
        val wasLoading = loadingControls
        loadingControls = true
        themeSpinner.adapter = themedAdapter(choices.map { it.second })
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
        refreshCursorLabels()
        controllerHintsSwitch.isChecked = store.keyboardSettings().controllerHintsEnabled
        refreshControllerButtons()
        refreshShortcutButtons()
        refreshEditorControls()
        refreshPackStatus()
        FloatingButtonService.instance?.refreshAll()
        refreshFloatingStatus()
        refreshFloatingAppButtons()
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
        val uiThemeIndex = AppUiThemes.all.indexOfFirst { it.id == store.appThemeId() }.coerceAtLeast(0)
        appThemeSpinner.setSelection(uiThemeIndex)
        val fontIndex = keyFontChoices.indexOfFirst { it.second == shared.keyFontId }.let { if (it < 0) 0 else it }
        keyFontSpinner.setSelection(fontIndex)
        val surfaceIndex = surfaceChoices.indexOfFirst { it.second == shared.surfaceStyle }.let { if (it < 0) 0 else it }
        surfaceSpinner.setSelection(surfaceIndex)
        spaceSeekSwitch.isChecked = shared.spaceSeekEnabled
        floatingEnabledSwitch.isChecked = shared.floatingButtonEnabled
        tabKeySwitch.isChecked = shared.tabKeyEnabled
        soundSeek.progress = (shared.soundVolume * 100f).roundToInt().coerceIn(0, 100)
        hapticSeek.progress = SettingsLimits.hapticPercentFromMs(shared.hapticMs)
        suggestionsSwitch.isChecked = shared.suggestionsEnabled
        controller.suggestionsEnabled = shared.suggestionsEnabled
        languageSpinner.setSelection(
            when (KeyboardLanguages.normalize(shared.keyboardLanguage)) {
                KeyboardLanguages.JAPANESE -> 1
                KeyboardLanguages.KOREAN -> 2
                else -> 0
            }
        )
        controller.setLanguage(shared.keyboardLanguage)
        previewToolbar.setLanguage(shared.keyboardLanguage)
        autoWordSwitch.isChecked = shared.autoWordSelection
        controller.autoWordSelection = shared.autoWordSelection
        grammarSwitch.isChecked = shared.grammarHighlightEnabled
        controller.grammarHighlightEnabled = shared.grammarHighlightEnabled
        spellingSwitch.isChecked = shared.spellingHighlightEnabled
        controller.spellingHighlightEnabled = shared.spellingHighlightEnabled
        clipboardHistorySwitch.isChecked = shared.clipboardHistoryEnabled
        clearClipboardSwitch.isChecked = shared.clearClipboardOnLock
        kanaLayoutSwitch.isChecked = shared.japaneseKanaLayout
        controller.japaneseRanking.restore(store.japaneseRanking())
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
        previewView.setSurfaceStyle(shared.surfaceStyle)
        previewView.setKeyFont(shared.keyFontId)
        previewView.setSpaceSeekEnabled(shared.spaceSeekEnabled)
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
        clipboardPanel.setColors(
            palette.chassisBg,
            palette.colorsFor("alpha", "alpha").face
        )
        previewToolbar.setNumberRow(shared.numberRowEnabled)
        previewToolbar.setLanguage(shared.keyboardLanguage)
        val bindings = store.controllerBindings()
        val hintsOn = shared.controllerHintsEnabled
        // The preview shows hints at once so changes are easy to see. The real
        // keyboard shows them only after controller use (controller sense).
        previewView.setControllerHints(
            if (hintsOn) ControllerIcons.keyHints(bindings) else emptyMap(),
            if (hintsOn) ControllerIcons.iconFor(bindings, ControllerAction.NAV_PRESS) else null,
            hintsOn
        )
        previewToolbar.setControllerModeHint(
            if (hintsOn) ControllerIcons.iconFor(bindings, ControllerAction.MODE_SELECT) else null
        )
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

    /** Image tint choices come from the theme colors plus white and ink. */
    private fun buildKeyImageTintChoices(palette: ThemePalette): List<Pair<String, Int?>> {
        val choices = ArrayList<Pair<String, Int?>>()
        choices.add("Image color: original" to null)
        choices.add("Image color: white" to 0xFFFFFFFF.toInt())
        choices.add("Image color: ink" to 0xFF151515.toInt())
        val seen = HashSet<Int>()
        for ((category, label) in listOf(
            "alpha" to "theme alpha",
            "modifier" to "theme modifier",
            "accent" to "theme accent",
            "space" to "theme space"
        )) {
            val face = (palette.colorsFor("", category).face or 0xFF000000.toInt())
            if (seen.add(face)) choices.add("Image color: $label" to face)
        }
        return choices
    }

    private fun refreshKeyColorChoices(palette: ThemePalette) {
        val choices = buildKeyColorChoices(palette)
        val tintChoices = buildKeyImageTintChoices(palette)
        val colorsChanged = choices != keyColorChoices
        val tintsChanged = tintChoices != keyImageTintChoices
        if (!colorsChanged && !tintsChanged) return
        keyColorChoices = choices
        keyImageTintChoices = tintChoices
        if (!::keyColorSpinner.isInitialized) return
        val wasLoading = loadingEditor
        loadingEditor = true
        if (colorsChanged) keyColorSpinner.adapter = themedAdapter(choices.map { it.first })
        if (tintsChanged && ::keyImageTintSpinner.isInitialized) {
            keyImageTintSpinner.adapter = themedAdapter(tintChoices.map { it.first })
        }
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
        previewView.setOneHanded(SettingsLimits.ONE_HANDED_OFF)
        previewToolbar.setMode(layout.mode)
        previewToolbar.setOneHanded(appliedOneHanded)
        updatePreviewPanelWidth()
    }

    /** The live preview shows the floating panel width or the one-handed side panel. */
    private fun updatePreviewPanelWidth() {
        if (!::previewStack.isInitialized || !::previewContainer.isInitialized) return
        val layout = store.orientationSettings()
        val floating = layout.mode == LayoutConfig.MODE_FLOATING
        val oneHanded = if (floating) SettingsLimits.ONE_HANDED_OFF else layout.oneHanded
        val params = previewStack.layoutParams as? FrameLayout.LayoutParams ?: return
        val available = (previewContainer.width - previewContainer.paddingLeft - previewContainer.paddingRight).coerceAtLeast(0)
        val width = when {
            floating && available > 0 -> FloatingKeyboardPolicy.panelWidthPx(available, resources.displayMetrics.density)
            oneHanded != SettingsLimits.ONE_HANDED_OFF && available > 0 ->
                (available - (available * MechKeyboardView.ONE_HANDED_FRACTION).toInt()).coerceAtLeast(1)
            else -> ViewGroup.LayoutParams.MATCH_PARENT
        }
        val gravity = when {
            floating -> Gravity.CENTER_HORIZONTAL
            oneHanded == SettingsLimits.ONE_HANDED_RIGHT -> Gravity.END or Gravity.TOP
            oneHanded == SettingsLimits.ONE_HANDED_LEFT -> Gravity.START or Gravity.TOP
            else -> Gravity.TOP or Gravity.START
        }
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
        syncFloatingEnabledSwitch()
        refreshFloatingStatus()
        refreshFloatingAppButtons()
        if (controllerListening == null) refreshControllerButtons()
        if (shortcutListening == null) refreshShortcutButtons()
        refreshCursorModeButton()
        refreshCursorLabels()
        if (currentSection == R.id.sectionDiagnostics) startDiagnosticsUpdates()
        FloatingButtonService.instance?.refreshAll()
    }

    /** Builds the left navigation rail. Each row switches the right content panel. */
    private fun bindNavigation() {
        appWindow = findViewById(R.id.appWindow)
        sidebarBar = findViewById(R.id.sidebarBar)
        navScroll = findViewById(R.id.navScroll)
        navList = findViewById(R.id.navList)
        sectionTitle = findViewById(R.id.sectionTitle)
        val sections = listOf(
            NavSection(R.id.sectionSetup, "⚙", "Setup", "MechBoard"),
            NavSection(R.id.sectionLook, "◐", "App look", "App look"),
            NavSection(R.id.sectionFloating, "◎", "Assistive touch", "Assistive touch"),
            NavSection(R.id.sectionController, "✦", "Controller", "Controller keymap"),
            NavSection(R.id.sectionCursor, "➤", "Cursor", "Cursor mode"),
            NavSection(R.id.sectionTest, "✎", "Test fields", "Test fields"),
            NavSection(R.id.sectionPreview, "▣", "Preview", "Live preview"),
            NavSection(R.id.sectionSettings, "☰", "Keyboard", "Keyboard settings"),
            NavSection(R.id.sectionPacks, "⇄", "Packs", "Packs and backup"),
            NavSection(R.id.sectionChangelog, "▤", "Changelog", "Changelog"),
            NavSection(R.id.sectionDiagnostics, "✚", "Diagnostics", "Diagnostics")
        )
        val density = resources.displayMetrics.density
        navList.removeAllViews()
        sectionPanels.clear()
        navItems.clear()
        sectionTexts.clear()
        for (section in sections) {
            val panel = findViewById<LinearLayout>(section.id)
            sectionPanels[section.id] = panel
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((10 * density).toInt(), (9 * density).toInt(), (10 * density).toInt(), (9 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (3 * density).toInt() }
                isClickable = true
                isFocusable = true
                setOnClickListener { selectSection(section.id) }
            }
            val icon = TextView(this).apply {
                text = section.icon
                textSize = 14f
                typeface = Typeface.MONOSPACE
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams((26 * density).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            val label = TextView(this).apply {
                text = section.label
                textSize = 13f
                typeface = Typeface.MONOSPACE
                maxLines = 1
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (8 * density).toInt()
                }
            }
            row.addView(icon)
            row.addView(label)
            navList.addView(row)
            navItems[section.id] = row
            sectionTexts[section.id] = section.title
        }
        val compact = resources.configuration.screenWidthDp < 600
        sidebarBar.layoutParams = (sidebarBar.layoutParams as LinearLayout.LayoutParams).apply {
            width = ((if (compact) 132 else 184) * density).toInt()
        }
        if (compact) {
            val lp = appWindow.layoutParams as FrameLayout.LayoutParams
            val margin = (8 * density).toInt()
            lp.setMargins(margin, margin, margin, margin)
            appWindow.layoutParams = lp
        }
        selectSection(R.id.sectionSetup)
    }

    private data class NavSection(val id: Int, val icon: String, val label: String, val title: String)

    /** Switches the content panel and highlights the active navigation row. */
    private fun selectSection(id: Int) {
        if (!sectionPanels.containsKey(id)) return
        currentSection = id
        for ((sectionId, panel) in sectionPanels) {
            panel.visibility = if (sectionId == id) View.VISIBLE else View.GONE
        }
        if (shortcutListening != null) {
            shortcutListening = null
            refreshShortcutButtons()
        }
        sectionTexts[id]?.let { sectionTitle.text = it }
        refreshNavStyles()
        if (id == R.id.sectionDiagnostics) startDiagnosticsUpdates() else stopDiagnosticsUpdates()
        findViewById<ScrollView>(R.id.setupScroll)?.scrollTo(0, 0)
    }

    /** Applies the active pill outline and text colors from the app theme. */
    private fun refreshNavStyles() {
        if (navItems.isEmpty()) return
        val density = resources.displayMetrics.density
        for ((id, row) in navItems) {
            val active = id == currentSection
            row.background = if (active) {
                GradientDrawable().apply {
                    cornerRadius = 12f * density
                    setColor(AppGlass.withAlpha(appTheme.accent, 52))
                    setStroke((1.6f * density).toInt().coerceAtLeast(1), appTheme.accent)
                }
            } else {
                null
            }
            val icon = row.getChildAt(0) as? TextView
            val label = row.getChildAt(1) as? TextView
            icon?.setTextColor(if (active) appTheme.accent else appTheme.muted)
            label?.setTextColor(if (active) appTheme.text else appTheme.muted)
            label?.setTypeface(Typeface.MONOSPACE, if (active) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    /** Keeps the switch in sync when Hide button was pressed on the floating menu. */
    private fun syncFloatingEnabledSwitch() {
        if (!::floatingEnabledSwitch.isInitialized) return
        val enabled = store.keyboardSettings().floatingButtonEnabled
        if (floatingEnabledSwitch.isChecked == enabled) return
        val wasLoading = loadingControls
        loadingControls = true
        floatingEnabledSwitch.isChecked = enabled
        loadingControls = wasLoading
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_MIC) refreshFloatingStatus()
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

    override fun onSpaceTap(key: KeySpec) {
        onKeyDown(key)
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

    override fun onPause() {
        if (controllerListening != null) cancelControllerRebind("")
        if (shortcutListening != null) {
            shortcutListening = null
            refreshShortcutButtons()
        }
        stopDiagnosticsUpdates()
        super.onPause()
    }

    override fun onDestroy() {
        stopDiagnosticsUpdates()
        shortcutListening = null
        endControllerCapture()
        feedback?.release()
        feedback = null
        super.onDestroy()
    }

    private fun syncPreview(force: Boolean) {
        val emojiOpen = !editMode && controller.layer == Layer.EMOJI
        if (emojiOpen) clipboardOpen = false
        val clipOpen = !editMode && clipboardOpen
        clipboardPanel.visibility = if (clipOpen) View.VISIBLE else View.GONE
        emojiPanel.visibility = if (emojiOpen) View.VISIBLE else View.GONE
        if (emojiOpen) {
            emojiPanel.showPanel()
        } else {
            if (emojiSearchMode) emojiSearchMode = false
            if (emojiPanel.isSearchActive()) emojiPanel.reset()
        }
        suggestionBar.visibility = if (emojiOpen || clipOpen) View.GONE else View.VISIBLE
        previewView.visibility = if ((emojiOpen && !emojiSearchMode) || clipOpen) View.GONE else View.VISIBLE
        val layerToShow = if (editMode) editLayer else if (emojiOpen) Layer.LETTERS else controller.layer
        val showNumbers = !editMode && store.keyboardSettings().numberRowEnabled
        val language = KeyboardLanguages.normalize(controller.language)
        val kanaLayout = store.keyboardSettings().japaneseKanaLayout
        if (force || previewLayer != layerToShow || previewNumberRow != showNumbers ||
            previewLanguage != language || previewKanaLayout != kanaLayout
        ) {
            previewLayer = layerToShow
            previewNumberRow = showNumbers
            previewLanguage = language
            previewKanaLayout = kanaLayout
            val pack = activePack?.pack
            val baseSpec = if (pack != null) {
                pack.layout.layer(layerToShow)
            } else {
                BuiltinLayouts.layer(language, controller.profile, layerToShow, kanaLayout)
            }
            val customized = KeyCustomizationEngine.apply(baseSpec, keyCustomizations.layer(layerToShow))
            val tabEnabled = store.keyboardSettings().tabKeyEnabled && !emojiOpen
            val withTab = BuiltinLayouts.tabKeyLayer(layerToShow, customized, tabEnabled)
            previewView.setLayer(BuiltinLayouts.numberRowLayer(layerToShow, withTab, showNumbers))
        }
        previewView.setShiftState(if (editMode) ShiftState.OFF else controller.shift.state)
        previewView.setCtrlActive(if (editMode) false else controller.ctrlActive)
        previewView.setEnterLabel(if (editMode) "Enter" else controller.enterLabel)
        val hideBar = editMode || clipOpen
        suggestionBar.setSuggestions(if (hideBar) emptyList() else controller.currentSuggestions())
        suggestionBar.setHints(
            if (hideBar) null else controller.spellingHint(),
            if (hideBar) null else controller.grammarHint()
        )
    }

    private inner class AppSpinnerAdapter(items: List<String>) :
        ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
        init {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = super.getView(position, convertView, parent) as TextView
            view.setTextColor(appTheme.text)
            return view
        }

        override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = super.getDropDownView(position, convertView, parent) as TextView
            view.setTextColor(appTheme.text)
            return view
        }
    }

    private fun themedAdapter(items: List<String>): ArrayAdapter<String> = AppSpinnerAdapter(items)

    /** Applies the chosen app color theme, liquid glass backdrop and photo background. */
    private fun applyAppUiTheme() {
        appTheme = AppUiThemes.byId(store.appThemeId())
        val bitmap = loadAppBackgroundBitmap(store.appBackgroundImage())
        appBackdrop.setTheme(appTheme, bitmap)
        window.statusBarColor = appTheme.bgTop
        window.navigationBarColor = appTheme.bgBottom
        styleView(setupContent)
        previewContainer.background = AppGlass.panel(this, appTheme)
        keyEditorPanel.background = AppGlass.panel(this, appTheme)
        appBackgroundStatus.text = if (store.appBackgroundImage() == null) {
            "App background: theme gradient. Pick an image for a frosted photo look."
        } else {
            "App background: custom frosted image. It stays on this device."
        }
        appWindow.background = AppGlass.panel(this, appTheme, 22f)
        sidebarBar.background = GradientDrawable().apply {
            orientation = GradientDrawable.Orientation.TOP_BOTTOM
            colors = intArrayOf(
                AppGlass.withAlpha(appTheme.bgTop, 170),
                AppGlass.withAlpha(appTheme.bgBottom, 205)
            )
            val r = 22f * resources.displayMetrics.density
            cornerRadii = floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
        }
        findViewById<TextView>(R.id.versionText).setTextColor(appTheme.muted)
        sectionTitle.setTextColor(appTheme.text)
        refreshNavStyles()
        refreshCursorModeButton()
        refreshStatus()
    }

    /** Styles controls with translucent glass shapes. Keyboard preview widgets are skipped. */
    private fun styleView(view: View) {
        if (view === previewContainer) return
        when (view) {
            is CheckBox -> {
                view.setTextColor(appTheme.text)
                view.buttonTintList = ColorStateList.valueOf(appTheme.accent)
            }
            is Button -> {
                view.background = AppGlass.button(this, appTheme)
                view.setTextColor(appTheme.text)
            }
            is EditText -> {
                view.background = AppGlass.input(this, appTheme)
                view.setTextColor(appTheme.text)
                view.setHintTextColor(appTheme.muted)
            }
            is Spinner -> {
                view.background = AppGlass.spinner(this, appTheme)
                view.setPopupBackgroundDrawable(AppGlass.popup(this, appTheme))
                for (i in 0 until view.childCount) {
                    (view.getChildAt(i) as? TextView)?.setTextColor(appTheme.text)
                }
            }
            is SeekBar -> {
                view.progressTintList = ColorStateList.valueOf(appTheme.accent)
                view.thumbTintList = ColorStateList.valueOf(appTheme.accent2)
                view.progressBackgroundTintList = ColorStateList.valueOf(AppGlass.withAlpha(appTheme.text, 45))
            }
            is TextView -> {
                val original = originalTextColors.getOrPut(view) { view.currentTextColor }
                val mapped = when (original) {
                    0xFFE3DEC1.toInt() -> appTheme.text
                    0xFF9C967B.toInt() -> appTheme.muted
                    0xFF1CA8A3.toInt() -> appTheme.accent
                    0xFFE8541A.toInt() -> appTheme.accent2
                    else -> original
                }
                view.setTextColor(mapped)
            }
            is ViewGroup -> {
                for (i in 0 until view.childCount) styleView(view.getChildAt(i))
            }
        }
    }

    private fun loadAppBackgroundBitmap(name: String?): Bitmap? {
        if (name == null) return null
        return try {
            val file = File(File(filesDir, "app_backgrounds"), name)
            if (!file.isFile) null else BitmapFactory.decodeFile(file.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    private fun launchAppBackgroundPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        try {
            startActivityForResult(intent, REQUEST_APP_BACKGROUND)
        } catch (_: Exception) {
            appBackgroundStatus.text = "No image picker found."
        }
    }

    private fun importAppBackground(uri: Uri) {
        val source = decodeScaledBitmap(uri, 480)
        if (source == null) {
            appBackgroundStatus.text = "Could not read that image."
            return
        }
        val blurred = boxBlur(source, 7)
        var ok = true
        try {
            val dir = File(filesDir, "app_backgrounds")
            dir.mkdirs()
            File(dir, APP_BACKGROUND_NAME).outputStream().use { out ->
                blurred.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (_: Exception) {
            ok = false
        } finally {
            if (blurred !== source) blurred.recycle()
            source.recycle()
        }
        if (!ok) {
            appBackgroundStatus.text = "Could not save that image."
            return
        }
        store.saveAppBackgroundImage(APP_BACKGROUND_NAME)
        applyAppUiTheme()
    }

    /** Box blur for the app background photo. Keeps memory small on phones. */
    private fun boxBlur(source: Bitmap, radius: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0 || radius <= 0) return source.copy(Bitmap.Config.ARGB_8888, false)
        val input = IntArray(w * h)
        source.getPixels(input, 0, w, 0, 0, w, h)
        val temp = IntArray(w * h)
        val output = IntArray(w * h)
        blurAxis(input, temp, w, h, radius, horizontal = true)
        blurAxis(temp, output, w, h, radius, horizontal = false)
        return Bitmap.createBitmap(output, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun blurAxis(input: IntArray, output: IntArray, w: Int, h: Int, radius: Int, horizontal: Boolean) {
        val len = if (horizontal) w else h
        val lines = if (horizontal) h else w
        val window = radius * 2 + 1
        for (line in 0 until lines) {
            var aR = 0
            var aG = 0
            var aB = 0
            for (i in -radius..radius) {
                val pos = i.coerceIn(0, len - 1)
                val idx = if (horizontal) line * w + pos else pos * w + line
                val p = input[idx]
                aR += (p shr 16) and 0xFF
                aG += (p shr 8) and 0xFF
                aB += p and 0xFF
            }
            for (i in 0 until len) {
                val outIdx = if (horizontal) line * w + i else i * w + line
                output[outIdx] = (0xFF shl 24) or ((aR / window) shl 16) or ((aG / window) shl 8) or (aB / window)
                val oldPos = (i - radius).coerceIn(0, len - 1)
                val newPos = (i + radius + 1).coerceIn(0, len - 1)
                val oldIdx = if (horizontal) line * w + oldPos else oldPos * w + line
                val newIdx = if (horizontal) line * w + newPos else newPos * w + line
                val old = input[oldIdx]
                val new = input[newIdx]
                aR += ((new shr 16) and 0xFF) - ((old shr 16) and 0xFF)
                aG += ((new shr 8) and 0xFF) - ((old shr 8) and 0xFF)
                aB += (new and 0xFF) - (old and 0xFF)
            }
        }
    }

    private fun bindFloatingControls() {
        floatingStatus = findViewById(R.id.floatingStatus)
        floatingEnabledSwitch = findViewById(R.id.floatingEnabledSwitch)
        findViewById<Button>(R.id.btnFloatingAccessibility).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: Exception) {
            }
        }
        floatingEnabledSwitch.setOnCheckedChangeListener { _, checked ->
            if (loadingControls) return@setOnCheckedChangeListener
            store.saveFloatingButtonEnabled(checked)
            FloatingButtonService.instance?.refreshAll()
            refreshFloatingStatus()
        }
        findViewById<Button>(R.id.btnFloatingApp1).setOnClickListener { showAppPicker(1) }
        findViewById<Button>(R.id.btnFloatingApp2).setOnClickListener { showAppPicker(2) }
        findViewById<Button>(R.id.btnFloatingApp3).setOnClickListener { showAppPicker(3) }
        findViewById<Button>(R.id.btnMicPermission).setOnClickListener { requestMicPermission() }
        refreshFloatingAppButtons()
        refreshFloatingStatus()
    }

    private fun isFloatingServiceEnabled(): Boolean {
        val expected = ComponentName(this, FloatingButtonService::class.java)
        val enabled = try {
            Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        } catch (_: Exception) {
            null
        } ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it.trim()) == expected }
    }

    private fun refreshFloatingStatus() {
        if (!::floatingStatus.isInitialized) return
        val serviceOn = isFloatingServiceEnabled()
        val micOn = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val keyboardOn = FloatingKeyboardDetector.hasExternalKeyboard(this)
        val controllerOn = FloatingKeyboardDetector.hasController(this)
        val enabled = store.keyboardSettings().floatingButtonEnabled
        floatingStatus.text = buildString {
            append(if (serviceOn) "Floating button service: ON" else "Floating button service: OFF. Press the button above and turn on MechBoard floating button.")
            append('\n')
            append(if (keyboardOn) "External keyboard: connected" else "External keyboard: not connected")
            append('\n')
            append(if (controllerOn) "Game controller: connected (assistive touch and cursor mode ready)" else "Game controller: not connected")
            append('\n')
            append(
                if (enabled) "Button setting: ON"
                else "Button setting: hidden (turn on the switch above, or press the Windows/Meta key twice on the keyboard)"
            )
            append('\n')
            append(if (micOn) "Microphone: allowed (voice typing ready)" else "Microphone: not allowed (voice typing needs it)")
        }
        val micButton = findViewById<Button>(R.id.btnMicPermission)
        micButton.isEnabled = !micOn
        micButton.text = if (micOn) "MICROPHONE: ALLOWED" else "ALLOW MICROPHONE FOR VOICE TYPING"
    }

    private fun requestMicPermission() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            refreshFloatingStatus()
            return
        }
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
    }

    private fun refreshFloatingAppButtons() {
        if (!::floatingStatus.isInitialized) return
        val buttons = listOf(
            R.id.btnFloatingApp1 to 1,
            R.id.btnFloatingApp2 to 2,
            R.id.btnFloatingApp3 to 3
        )
        for ((id, index) in buttons) {
            val shortcut = store.floatingShortcut(index)
            val label = shortcut?.second?.takeIf { it.isNotBlank() } ?: shortcut?.first ?: "NOT SET"
            findViewById<Button>(id).text = "FLOATING APP SHORTCUT $index: ${label.take(24)}"
        }
    }

    private fun showAppPicker(index: Int) {
        val resolved = try {
            packageManager.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                0
            )
        } catch (_: Exception) {
            emptyList()
        }
        val apps = LinkedHashMap<String, String>()
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == packageName) continue
            if (!apps.containsKey(pkg)) {
                val label = try {
                    info.loadLabel(packageManager).toString()
                } catch (_: Exception) {
                    pkg
                }
                apps[pkg] = label
            }
        }
        val sorted = apps.entries.sortedBy { it.value.lowercase() }
        val labels = ArrayList<String>()
        labels.add("No app (clear shortcut)")
        for (entry in sorted) labels.add(entry.value)
        AlertDialog.Builder(this)
            .setTitle("Floating shortcut $index: pick an app")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == 0) {
                    store.saveFloatingShortcut(index, null, null)
                } else {
                    val entry = sorted.getOrNull(which - 1) ?: return@setItems
                    store.saveFloatingShortcut(index, entry.key, entry.value)
                }
                refreshFloatingAppButtons()
            }
            .show()
    }

    private fun bindControllerControls() {
        controllerStatus = findViewById(R.id.controllerStatus)
        controllerRows = findViewById(R.id.controllerRows)
        controllerHintsSwitch = findViewById(R.id.controllerHintsSwitch)
        controllerRows.removeAllViews()
        controllerButtons.clear()
        val density = resources.displayMetrics.density
        fun addHeader(text: String) {
            controllerRows.addView(TextView(this).apply {
                this.text = text
                textSize = 11f
                typeface = Typeface.MONOSPACE
                setTextColor(0xFF1CA8A3.toInt())
                setPadding(0, (10 * density).toInt(), 0, (2 * density).toInt())
            })
        }
        fun addRow(action: ControllerAction) {
            val button = Button(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * density).toInt() }
                typeface = Typeface.MONOSPACE
                text = action.label
            }
            button.setOnClickListener { showControllerActionDialog(action) }
            controllerRows.addView(button)
            controllerButtons[action] = button
        }
        addHeader("KEYBOARD KEYMAP")
        for (action in ControllerAction.entries.filter { it.scope != ActionScope.OUTSIDE }) addRow(action)
        addHeader("OUTSIDE TRIGGERS (KEYBOARD CLOSED)")
        for (action in ControllerAction.entries.filter { it.scope == ActionScope.OUTSIDE }) addRow(action)
        controllerHintsSwitch.isChecked = store.keyboardSettings().controllerHintsEnabled
        controllerHintsSwitch.setOnCheckedChangeListener { _, checked ->
            store.saveControllerHintsEnabled(checked)
            applySharedToPreview()
        }
        findViewById<Button>(R.id.btnCtrlReset).setOnClickListener {
            store.resetControllerBindings()
            cancelControllerRebind("")
            applySharedToPreview()
            controllerStatus.text = "Controller bindings reset to defaults."
        }
        refreshControllerButtons()
        controllerStatus.text = "Tap a row to bind a button or combo."
        bindShortcutControls()
    }

    /** Hardware keyboard shortcuts: Meta + Alt plus a remappable key. */
    private fun bindShortcutControls() {
        shortcutRows = findViewById(R.id.shortcutRows)
        shortcutStatus = findViewById(R.id.shortcutStatus)
        shortcutRows.removeAllViews()
        shortcutButtons.clear()
        val density = resources.displayMetrics.density
        for (action in HardwareShortcut.entries) {
            val button = Button(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * density).toInt() }
                typeface = Typeface.MONOSPACE
                text = action.label
            }
            button.setOnClickListener { startShortcutRebind(action) }
            shortcutRows.addView(button)
            shortcutButtons[action] = button
        }
        findViewById<Button>(R.id.btnShortcutReset).setOnClickListener {
            store.resetHardwareShortcuts()
            shortcutListening = null
            refreshShortcutButtons()
            shortcutStatus.text = "Keyboard shortcuts reset to defaults."
        }
        refreshShortcutButtons()
        shortcutStatus.text = "Tap a shortcut row, then press a key. Meta + Alt + that key runs it. Shortcuts work when the floating button is hidden."
    }

    private fun shortcutKeyName(keyCode: Int): String = "META + ALT + ${controllerKeyName(keyCode)}"

    private fun refreshShortcutButtons() {
        if (!::shortcutStatus.isInitialized) return
        val keys = store.hardwareShortcutKeys()
        val listening = shortcutListening
        for ((action, button) in shortcutButtons) {
            button.text = when {
                action == listening -> "${action.label.uppercase()}: press a key... (Back cancels)"
                else -> "${action.label.uppercase()}: ${shortcutKeyName(keys[action] ?: action.defaultKeyCode)}"
            }
        }
    }

    private fun startShortcutRebind(action: HardwareShortcut) {
        if (controllerListening != null) {
            controllerStatus.text = "Finish or cancel the current bind first."
            return
        }
        shortcutListening = action
        refreshShortcutButtons()
        shortcutStatus.text = "Press a key for ${action.label}. Meta + Alt + that key runs it. Back cancels."
    }

    private fun isShortcutModifierKey(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
        KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT,
        KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT,
        KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT,
        KeyEvent.KEYCODE_CAPS_LOCK, KeyEvent.KEYCODE_NUM_LOCK, KeyEvent.KEYCODE_SCROLL_LOCK -> true
        else -> false
    }

    /** Controller mouse cursor: speed, size and custom transparent PNG looks. */
    private fun bindCursorControls() {
        cursorStatus = findViewById(R.id.cursorStatus)
        btnCursorToggle = findViewById(R.id.btnCursorToggle)
        btnCursorToggle.setOnClickListener {
            val service = FloatingButtonService.instance
            if (service == null) {
                cursorStatus.text = "Cursor mode needs the MechBoard floating button accessibility service. Turn it on in Assistive touch first."
            } else {
                service.toggleCursorModeExternal()
            }
            refreshCursorModeButton()
            refreshCursorLabels()
        }
        cursorSensitivityLabel = findViewById(R.id.cursorSensitivityLabel)
        cursorSensitivitySeek = findViewById(R.id.cursorSensitivitySeek)
        cursorSizeLabel = findViewById(R.id.cursorSizeLabel)
        cursorSizeSeek = findViewById(R.id.cursorSizeSeek)
        cursorScrollLabel = findViewById(R.id.cursorScrollLabel)
        cursorScrollSeek = findViewById(R.id.cursorScrollSeek)
        val shared = store.keyboardSettings()
        findViewById<CheckBox>(R.id.mouseLeftSwitch).apply {
            isChecked = shared.mouseLeftEnabled
            setOnCheckedChangeListener { _, checked -> store.saveMouseLeftEnabled(checked) }
        }
        findViewById<CheckBox>(R.id.mouseRightSwitch).apply {
            isChecked = shared.mouseRightEnabled
            setOnCheckedChangeListener { _, checked -> store.saveMouseRightEnabled(checked) }
        }
        findViewById<CheckBox>(R.id.mouseWheelSwitch).apply {
            isChecked = shared.mouseWheelEnabled
            setOnCheckedChangeListener { _, checked -> store.saveMouseWheelEnabled(checked) }
        }
        findViewById<CheckBox>(R.id.mouseRightMenuSwitch).apply {
            isChecked = shared.mouseRightMenu
            setOnCheckedChangeListener { _, checked -> store.saveMouseRightMenu(checked) }
        }
        findViewById<CheckBox>(R.id.mouseDoubleSwitch).apply {
            isChecked = shared.mouseDoubleEnabled
            setOnCheckedChangeListener { _, checked -> store.saveMouseDoubleEnabled(checked) }
        }
        findViewById<CheckBox>(R.id.mouseScrollInvertSwitch).apply {
            isChecked = shared.mouseScrollInverted
            setOnCheckedChangeListener { _, checked -> store.saveMouseScrollInverted(checked) }
        }
        findViewById<CheckBox>(R.id.mouseButtonsSwapSwitch).apply {
            isChecked = shared.mouseButtonsSwapped
            setOnCheckedChangeListener { _, checked -> store.saveMouseButtonsSwapped(checked) }
        }
        findViewById<CheckBox>(R.id.mouseSideBackSwitch).apply {
            isChecked = shared.mouseSideBackEnabled
            setOnCheckedChangeListener { _, checked -> store.saveMouseSideBackEnabled(checked) }
        }
        findViewById<CheckBox>(R.id.mouseSideForwardSwitch).apply {
            isChecked = shared.mouseSideForwardEnabled
            setOnCheckedChangeListener { _, checked -> store.saveMouseSideForwardEnabled(checked) }
        }
        leftStickSwitch = findViewById<CheckBox>(R.id.leftStickCursorSwitch).apply {
            isChecked = shared.cursorLeftStick
            setOnCheckedChangeListener { _, checked -> store.saveCursorLeftStick(checked) }
        }
        findViewById<CheckBox>(R.id.dpadScrollSwitch).apply {
            isChecked = shared.cursorDpadScroll
            setOnCheckedChangeListener { _, checked -> store.saveCursorDpadScroll(checked) }
        }
        cursorSensitivitySeek.max = CURSOR_SENSITIVITY_STEPS
        cursorSensitivitySeek.progress = ((shared.cursorSensitivity - SettingsLimits.MIN_CURSOR_SENSITIVITY) / CURSOR_SENSITIVITY_STEP).roundToInt()
        cursorSizeSeek.max = (SettingsLimits.MAX_CURSOR_SIZE_DP - SettingsLimits.MIN_CURSOR_SIZE_DP).roundToInt()
        cursorSizeSeek.progress = (shared.cursorSizeDp - SettingsLimits.MIN_CURSOR_SIZE_DP).roundToInt()
        cursorScrollSeek.max = CURSOR_SCROLL_STEPS
        cursorScrollSeek.progress = ((shared.cursorScrollSpeed - SettingsLimits.MIN_CURSOR_SCROLL_SPEED) / CURSOR_SCROLL_STEP).roundToInt()
        mouseScrollLabel = findViewById(R.id.mouseScrollLabel)
        mouseScrollSeek = findViewById(R.id.mouseScrollSeek)
        mouseDragHoldLabel = findViewById(R.id.mouseDragHoldLabel)
        mouseDragHoldSeek = findViewById(R.id.mouseDragHoldSeek)
        mouseDoubleClickLabel = findViewById(R.id.mouseDoubleClickLabel)
        mouseDoubleClickSeek = findViewById(R.id.mouseDoubleClickSeek)
        mouseScrollSeek.max = MOUSE_SCROLL_STEPS
        mouseScrollSeek.progress = ((shared.mouseScrollSpeed - SettingsLimits.MIN_MOUSE_SCROLL_SPEED) / MOUSE_SCROLL_STEP).roundToInt()
        mouseDragHoldSeek.max = ((SettingsLimits.MAX_MOUSE_DRAG_HOLD_MS - SettingsLimits.MIN_MOUSE_DRAG_HOLD_MS) / MOUSE_DRAG_HOLD_STEP).toInt()
        mouseDragHoldSeek.progress = ((shared.mouseDragHoldMs - SettingsLimits.MIN_MOUSE_DRAG_HOLD_MS) / MOUSE_DRAG_HOLD_STEP).toInt()
        mouseDoubleClickSeek.max = ((SettingsLimits.MAX_MOUSE_DOUBLE_CLICK_MS - SettingsLimits.MIN_MOUSE_DOUBLE_CLICK_MS) / MOUSE_DOUBLE_CLICK_STEP).toInt()
        mouseDoubleClickSeek.progress = ((shared.mouseDoubleClickMs - SettingsLimits.MIN_MOUSE_DOUBLE_CLICK_MS) / MOUSE_DOUBLE_CLICK_STEP).toInt()
        cursorSensitivitySeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                store.saveCursorSensitivity(SettingsLimits.MIN_CURSOR_SENSITIVITY + progress * CURSOR_SENSITIVITY_STEP)
                refreshCursorLabels()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}

            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        cursorSizeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                store.saveCursorSizeDp(SettingsLimits.MIN_CURSOR_SIZE_DP + progress)
                refreshCursorLabels()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}

            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        cursorScrollSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                store.saveCursorScrollSpeed(SettingsLimits.MIN_CURSOR_SCROLL_SPEED + progress * CURSOR_SCROLL_STEP)
                refreshCursorLabels()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}

            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        mouseScrollSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                store.saveMouseScrollSpeed(SettingsLimits.MIN_MOUSE_SCROLL_SPEED + progress * MOUSE_SCROLL_STEP)
                refreshCursorLabels()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}

            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        mouseDragHoldSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                store.saveMouseDragHoldMs(SettingsLimits.MIN_MOUSE_DRAG_HOLD_MS + progress * MOUSE_DRAG_HOLD_STEP)
                refreshCursorLabels()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}

            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        mouseDoubleClickSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                store.saveMouseDoubleClickMs(SettingsLimits.MIN_MOUSE_DOUBLE_CLICK_MS + progress * MOUSE_DOUBLE_CLICK_STEP)
                refreshCursorLabels()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}

            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        findViewById<Button>(R.id.btnCursorMain).setOnClickListener { launchCursorPicker(REQUEST_CURSOR_MAIN) }
        findViewById<Button>(R.id.btnCursorPointer).setOnClickListener { launchCursorPicker(REQUEST_CURSOR_POINTER) }
        findViewById<Button>(R.id.btnCursorLoading).setOnClickListener { launchCursorPicker(REQUEST_CURSOR_LOADING) }
        findViewById<Button>(R.id.btnCursorScroll).setOnClickListener { launchCursorPicker(REQUEST_CURSOR_SCROLL) }
        findViewById<Button>(R.id.btnCursorClear).setOnClickListener {
            for (slot in CURSOR_SLOTS) {
                store.saveCursorImage(slot, null)
                try {
                    File(File(filesDir, CURSOR_DIR), "$slot.png").delete()
                } catch (_: Exception) {
                }
            }
            refreshCursorLabels()
        }
        refreshCursorLabels()
        refreshCursorModeButton()
    }

    /** Builds the in-app changelog, newest release first, from the first build to now. */
    private fun bindChangelogControls() {
        val list = findViewById<LinearLayout>(R.id.changelogList)
        list.removeAllViews()
        val density = resources.displayMetrics.density
        for ((index, release) in Changelog.releases.withIndex()) {
            val header = TextView(this).apply {
                text = "v${release.version}  ·  ${release.date}"
                textSize = 15f
                typeface = Typeface.MONOSPACE
                setTextColor(0xFF1CA8A3.toInt())
                setPadding(0, (if (index == 0) 0 else 18 * density).toInt(), 0, (4 * density).toInt())
            }
            list.addView(header)
            for (change in release.changes) {
                val item = TextView(this).apply {
                    text = "• $change"
                    textSize = 13f
                    typeface = Typeface.MONOSPACE
                    setTextColor(0xFF9C967B.toInt())
                    setLineSpacing(0f, 1.15f)
                    setPadding((2 * density).toInt(), (1 * density).toInt(), 0, (1 * density).toInt())
                }
                list.addView(item)
            }
        }
    }

    /** Builds the diagnostics screen with live service state and shortcut help. */
    private fun bindDiagnosticsControls() {
        diagnosticsText = findViewById(R.id.diagnosticsText)
        findViewById<Button>(R.id.btnDiagAccessibility).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: Exception) {
            }
        }
        findViewById<Button>(R.id.btnDiagKeyboard).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            } catch (_: Exception) {
            }
        }
        findViewById<Button>(R.id.btnDiagRefresh).setOnClickListener { refreshDiagnostics() }
        refreshDiagnostics()
    }

    private fun startDiagnosticsUpdates() {
        if (!::diagnosticsText.isInitialized) return
        stopDiagnosticsUpdates()
        refreshDiagnostics()
        diagnosticsHandler.postDelayed(diagnosticsRunnable, 500L)
    }

    private fun stopDiagnosticsUpdates() {
        diagnosticsHandler.removeCallbacksAndMessages(null)
    }

    private fun refreshDiagnostics() {
        if (!::diagnosticsText.isInitialized) return
        val service = FloatingButtonService.instance
        diagnosticsText.text = buildString {
            append("Setup input: ")
            append(if (ControllerKeyCapture.active) "waiting for controller button (other triggers paused)" else "normal")
            append('\n')
            append("MechBoard keyboard shown: ").append(if (MechInputMethodService.keyboardShown) "yes" else "no").append('\n')
            if (service == null) {
                append("Floating button service: off\n")
                append("Cursor mode and controller triggers need the accessibility service.")
            } else {
                append(service.diagnosticsText())
            }
            append("\n\nHardware keyboard shortcuts (Meta + Alt)\n")
            val shortcutKeys = store.hardwareShortcutKeys()
            for (action in HardwareShortcut.entries) {
                val code = shortcutKeys[action] ?: action.defaultKeyCode
                append(controllerKeyName(code)).append(": ").append(action.label).append('\n')
            }
            val mouse = store.keyboardSettings()
            append("\nController mouse cursor\n")
            append("Hold left click ").append(mouse.mouseDragHoldMs).append(" ms to drag; release to drop.\n")
            append("Two left clicks within ").append(mouse.mouseDoubleClickMs).append(" ms make a double click.\n")
            append("Right click: Back, or a context menu when enabled in Cursor.\n")
            append("Scroll wheel click: Home.\n")
            append("Left click on a text field opens the keyboard; the cursor hides while the keyboard is open.\n")
            append("Real Bluetooth or USB mouse (Android 14 and newer): move to position the cursor, left click to click, right click for Back or the menu, wheel click for Home, wheel to scroll. To drag: hold left for ").append(mouse.mouseDragHoldMs).append(" ms, release, move, then left click to drop.\n")
            append("Mouse side buttons: Back ").append(if (mouse.mouseSideBackEnabled) "goes Back" else "off")
            append("; Forward ").append(if (mouse.mouseSideForwardEnabled) "scrolls the app forward (Android has no system Forward)" else "off").append(".\n")
            append("Mouse scroll speed ").append((mouse.mouseScrollSpeed * 100f).roundToInt()).append("%")
            if (mouse.mouseScrollInverted) append(", scroll inverted")
            if (mouse.mouseButtonsSwapped) append(", left and right buttons swapped")
            append(".\n")
            val stick = if (store.keyboardSettings().cursorLeftStick) "left joystick" else "right joystick"
            append("Cursor stick: ").append(stick).append(".\n")
            append("Autoscroll: press the autoscroll button, then push the cursor stick in the scroll direction. A larger tilt scrolls faster; the center stops.\n")
            if (store.keyboardSettings().cursorDpadScroll) {
                append("D-pad up and down scroll the app in cursor mode.")
            } else {
                append("D-pad up and down use their controller key bindings in cursor mode.")
            }
        }
    }

    /** Updates the cursor mode button. Cursor mode works with assistive touch hidden. */
    private fun refreshCursorModeButton() {
        if (!::btnCursorToggle.isInitialized) return
        val on = FloatingButtonService.instance?.isCursorModeOn() == true
        btnCursorToggle.text = if (on) {
            "CURSOR MODE: ON (TAP TO TURN OFF)"
        } else {
            "CURSOR MODE: OFF (TAP TO TURN ON)"
        }
    }

    private fun refreshCursorLabels() {
        if (!::cursorStatus.isInitialized) return
        val shared = store.keyboardSettings()
        cursorSensitivityLabel.text = "Cursor speed: ${(shared.cursorSensitivity * 100f).roundToInt()}%"
        cursorSizeLabel.text = "Cursor size: ${shared.cursorSizeDp.roundToInt()} dp"
        cursorScrollLabel.text = "Autoscroll speed: ${(shared.cursorScrollSpeed * 100f).roundToInt()}%"
        mouseScrollLabel.text = "Mouse scroll speed: ${(shared.mouseScrollSpeed * 100f).roundToInt()}%"
        mouseDragHoldLabel.text = "Drag hold time: ${shared.mouseDragHoldMs} ms"
        mouseDoubleClickLabel.text = "Double-click speed: ${shared.mouseDoubleClickMs} ms"
        leftStickSwitch?.let { if (it.isChecked != shared.cursorLeftStick) it.isChecked = shared.cursorLeftStick }
        val service = FloatingButtonService.instance
        cursorStatus.text = when {
            service == null -> "Needs the floating button accessibility service."
            service.isCursorModeOn() -> "Cursor mode: ON"
            else -> "Cursor mode: OFF"
        }
    }

    private fun launchCursorPicker(requestCode: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        try {
            startActivityForResult(intent, requestCode)
        } catch (_: Exception) {
            cursorStatus.text = "No image picker found."
        }
    }

    /** Saves a transparent PNG for a cursor state: main, pointer or loading. */
    private fun importCursorImage(slot: String, uri: Uri) {
        val bitmap = decodeScaledBitmap(uri, 128)
        if (bitmap == null) {
            cursorStatus.text = "Could not read that image."
            return
        }
        val name = "$slot.png"
        var ok = true
        try {
            val dir = File(filesDir, CURSOR_DIR)
            dir.mkdirs()
            File(dir, name).outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (_: Exception) {
            ok = false
        } finally {
            bitmap.recycle()
        }
        if (!ok) {
            cursorStatus.text = "Could not save that image."
            return
        }
        store.saveCursorImage(slot, name)
        refreshCursorLabels()
    }

    /** Row options: bind one button, bind a two-button combo, or remove the binding. */
    private fun showControllerActionDialog(action: ControllerAction) {
        if (controllerListening != null) {
            controllerStatus.text = "Finish or cancel the current bind first."
            return
        }
        val bound = store.controllerBindings().chord(action).isBound
        val items = if (bound) {
            arrayOf("Set one button", "Set two-button combo", "Remove binding")
        } else {
            arrayOf("Set one button", "Set two-button combo")
        }
        AlertDialog.Builder(this)
            .setTitle(action.label)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> startControllerRebind(action, combo = false)
                    1 -> startControllerRebind(action, combo = true)
                    else -> removeControllerBinding(action)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun removeControllerBinding(action: ControllerAction) {
        store.saveControllerBindings(store.controllerBindings().withoutBinding(action))
        cancelControllerRebind("")
        applySharedToPreview()
        controllerStatus.text = "Removed the binding for ${action.label}."
    }

    private fun cancelControllerRebind(message: String) {
        endControllerCapture()
        refreshControllerButtons()
        if (message.isNotEmpty()) controllerStatus.text = message
    }

    /** Releases the keymap capture gate so outside triggers and cursor work again. */
    private fun endControllerCapture() {
        if (controllerListening == null && !ControllerKeyCapture.active) return
        ControllerKeyCapture.active = false
        controllerListening = null
        controllerListeningCombo = false
        controllerComboFirst = 0
        FloatingButtonService.instance?.onKeymapCaptureChanged(false)
    }

    private fun controllerEvent(event: KeyEvent): Boolean {
        if (ControllerAction.isControllerButtonCode(event.keyCode)) return true
        val source = event.source
        return (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (source and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD
    }

    private fun controllerKeyName(code: Int): String = when {
        code <= 0 -> "not set"
        code == ControllerAction.KEYCODE_BUTTON_A -> "A"
        code == ControllerAction.KEYCODE_BUTTON_B -> "B"
        code == ControllerAction.KEYCODE_BUTTON_X -> "X"
        code == ControllerAction.KEYCODE_BUTTON_Y -> "Y"
        code == ControllerAction.KEYCODE_BUTTON_L1 -> "L1 / LB"
        code == ControllerAction.KEYCODE_BUTTON_R1 -> "R1 / RB"
        code == ControllerAction.KEYCODE_BUTTON_L2 -> "L2 / LT"
        code == ControllerAction.KEYCODE_BUTTON_R2 -> "R2 / RT"
        code == ControllerAction.KEYCODE_BUTTON_THUMBL -> "Left stick click"
        code == ControllerAction.KEYCODE_BUTTON_THUMBR -> "Right stick click"
        code == ControllerAction.KEYCODE_BUTTON_START -> "Start / Menu"
        code == ControllerAction.KEYCODE_BUTTON_SELECT -> "Select / View"
        code == ControllerAction.KEYCODE_BUTTON_MODE -> "Mode"
        else -> try {
            KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")
        } catch (_: Exception) {
            "KEYCODE_$code"
        }
    }

    private fun controllerChordName(chord: ControllerChord): String = when {
        !chord.isBound -> "not set"
        chord.isCombo -> "${controllerKeyName(chord.first)} + ${controllerKeyName(chord.second)}"
        else -> controllerKeyName(chord.first)
    }

    private fun refreshControllerButtons() {
        if (!::controllerStatus.isInitialized) return
        val bindings = store.controllerBindings()
        val listening = controllerListening
        for ((action, button) in controllerButtons) {
            button.text = when {
                action == listening && controllerListeningCombo && controllerComboFirst > 0 ->
                    "${action.label.uppercase()}: ${controllerKeyName(controllerComboFirst)} + press second button..."
                action == listening && controllerListeningCombo ->
                    "${action.label.uppercase()}: press the first button..."
                action == listening ->
                    "${action.label.uppercase()}: press a controller button..."
                else ->
                    "${action.label.uppercase()}: ${controllerChordName(bindings.chord(action))}"
            }
        }
    }

    private fun startControllerRebind(action: ControllerAction, combo: Boolean = false) {
        if (shortcutListening != null) {
            shortcutListening = null
            refreshShortcutButtons()
        }
        controllerListening = action
        controllerListeningCombo = combo
        controllerComboFirst = 0
        ControllerKeyCapture.active = true
        FloatingButtonService.instance?.onKeymapCaptureChanged(true)
        refreshControllerButtons()
        controllerStatus.text = if (combo) {
            "Press two buttons for ${action.label}. Back cancels."
        } else {
            "Press a button for ${action.label}. Back cancels."
        }
    }

    private fun saveControllerChord(action: ControllerAction, chord: ControllerChord) {
        val before = store.controllerBindings()
        val updated = before.withChord(action, chord)
        store.saveControllerBindings(updated)
        endControllerCapture()
        refreshControllerButtons()
        applySharedToPreview()
        val message = "Bound ${action.label} to ${controllerChordName(updated.chord(action))}."
        var reuseNote = ""
        for (entry in ControllerAction.entries) {
            if (entry == action) continue
            if (before.chord(entry) == updated.chord(entry)) continue
            reuseNote = " ${entry.label} keeps its button."
            break
        }
        controllerStatus.text = message + reuseNote
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (swallowShortcutKeyUp) {
            if (event.action == KeyEvent.ACTION_UP) swallowShortcutKeyUp = false
            return true
        }
        val shortcut = shortcutListening
        if (shortcut != null) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    swallowShortcutKeyUp = true
                    shortcutListening = null
                    refreshShortcutButtons()
                    shortcutStatus.text = "Shortcut bind canceled."
                    return true
                }
                if (isShortcutModifierKey(event.keyCode)) return true
                if (!HardwareShortcut.isBindableKey(event.keyCode)) {
                    shortcutStatus.text = "Use another key."
                    return true
                }
                val usedBy = store.hardwareShortcutKeys().entries.firstOrNull {
                    it.key != shortcut && it.value == event.keyCode
                }
                if (usedBy != null) {
                    shortcutStatus.text = "${shortcutKeyName(event.keyCode)} is already used for ${usedBy.key.label}."
                    return true
                }
                store.saveHardwareShortcut(shortcut, event.keyCode)
                swallowShortcutKeyUp = true
                shortcutListening = null
                refreshShortcutButtons()
                shortcutStatus.text = "Bound ${shortcut.label} to ${shortcutKeyName(event.keyCode)}."
                return true
            }
            return true
        }
        val listening = controllerListening
        if (listening != null) {
            val fromController = controllerEvent(event)
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && !fromController) {
                    swallowBackUp = true
                    cancelControllerRebind("Rebind canceled.")
                    return true
                }
                // D-pad up and down can be bound for cursor mode; left and right stay fixed.
                if (fromController && event.keyCode in ControllerAction.navigationKeyCodes &&
                    event.keyCode != KeyEvent.KEYCODE_DPAD_UP && event.keyCode != KeyEvent.KEYCODE_DPAD_DOWN
                ) {
                    controllerStatus.text = "Use another controller button."
                    return true
                }
                if (fromController) {
                    if (controllerListeningCombo) {
                        if (controllerComboFirst == 0) {
                            controllerComboFirst = event.keyCode
                            refreshControllerButtons()
                            controllerStatus.text = "First button: ${controllerKeyName(event.keyCode)}. Press the second button. Press Back to cancel."
                            return true
                        }
                        if (event.keyCode == controllerComboFirst) {
                            controllerStatus.text = "Press a different second button. Press Back to cancel."
                            return true
                        }
                        saveControllerChord(listening, ControllerChord.combo(controllerComboFirst, event.keyCode))
                        return true
                    }
                    saveControllerChord(listening, ControllerChord.single(event.keyCode))
                    return true
                }
            }
            // Swallow controller events while listening so they do not click buttons.
            if (fromController) return true
        }
        if (swallowBackUp && event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) swallowBackUp = false
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun refreshStatus() {
        val enabled = isImeEnabled()
        val selected = isImeSelected()
        statusText.text = buildString {
            append(if (enabled) "Enabled: yes" else "Enabled: no, press step 1")
            append('\n')
            append(if (selected) "Active: MechBoard" else "Active: another keyboard")
        }
        statusText.setTextColor(if (enabled && selected) appTheme.accent else appTheme.accent2)
    }

    private fun isImeEnabled(): Boolean {
        val imm = getSystemService(InputMethodManager::class.java) ?: return false
        return imm.enabledInputMethodList.any { it.packageName == packageName }
    }

    private fun isImeSelected(): Boolean {
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        return current == "$packageName/${MechInputMethodService::class.java.name}"
    }

    companion object {
        const val EXTRA_REQUEST_MIC = "request_mic"
        const val REQUEST_MIC = 4007
        const val REQUEST_IMPORT_PACK = 4001
        const val REQUEST_EXPORT_SETTINGS = 4002
        const val REQUEST_IMPORT_SETTINGS = 4003
        const val REQUEST_IMPORT_THEME = 4004
        const val REQUEST_KEY_IMAGE = 4005
        const val REQUEST_APP_BACKGROUND = 4006
        const val REQUEST_CURSOR_MAIN = 4008
        const val REQUEST_CURSOR_POINTER = 4009
        const val REQUEST_CURSOR_LOADING = 4010
        const val REQUEST_CURSOR_SCROLL = 4011
        const val CURSOR_DIR = "cursor"
        const val CURSOR_SLOT_MAIN = "main"
        const val CURSOR_SLOT_POINTER = "pointer"
        const val CURSOR_SLOT_LOADING = "loading"
        const val CURSOR_SLOT_SCROLL = "scroll"
        val CURSOR_SLOTS = listOf(CURSOR_SLOT_MAIN, CURSOR_SLOT_POINTER, CURSOR_SLOT_LOADING, CURSOR_SLOT_SCROLL)
        const val CURSOR_SENSITIVITY_STEP = 0.1f
        const val CURSOR_SENSITIVITY_STEPS = 28
        const val CURSOR_SCROLL_STEP = 0.1f
        const val CURSOR_SCROLL_STEPS = 28
        const val MOUSE_SCROLL_STEP = 0.1f
        const val MOUSE_SCROLL_STEPS = 28
        const val MOUSE_DRAG_HOLD_STEP = 50L
        const val MOUSE_DOUBLE_CLICK_STEP = 20L
        const val APP_BACKGROUND_NAME = "app_background.png"
        const val MAX_SETTINGS_BACKUP_BYTES = 2 * 1024 * 1024
        const val MAX_THEME_FILE_BYTES = 64 * 1024
        const val MAX_KEY_IMAGE_BYTES = 2 * 1024 * 1024
    }
}
