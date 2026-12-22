package com.mechboard.settings

import android.app.Activity
import android.content.Intent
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
import com.mechboard.feedback.FeedbackEngine
import com.mechboard.ime.MechInputMethodService
import com.mechboard.input.ImeActions
import com.mechboard.input.InputController
import com.mechboard.input.InputTypes
import com.mechboard.layout.BuiltinLayouts
import com.mechboard.layout.KeySpec
import com.mechboard.layout.Layer
import com.mechboard.layout.LayoutConfig
import com.mechboard.pack.PackRepository
import com.mechboard.pack.PackZip
import com.mechboard.render.BuiltinThemes
import com.mechboard.render.FloatingKeyboardPolicy
import com.mechboard.render.KeyboardToolbar
import com.mechboard.render.MechKeyboardView
import com.mechboard.render.SuggestionBar
import java.io.ByteArrayOutputStream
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
    private lateinit var controller: InputController
    private lateinit var store: SettingsStore
    private lateinit var packRepository: PackRepository
    private var activePack: PackRepository.ActivePack? = null
    private var feedback: FeedbackEngine? = null
    private var previewLayer: Layer? = null
    private var previewNumberRow: Boolean = false

    private lateinit var orientationLabel: TextView
    private lateinit var themeSpinner: Spinner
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)
        statusText = findViewById(R.id.statusText)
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
        }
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
        loadPackList()
        applyActivePackToPreview()
        loadSettingsIntoControls()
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

        val themeIndex = BuiltinThemes.all.indexOfFirst { it.id == shared.themeId }.coerceAtLeast(0)
        themeSpinner.setSelection(themeIndex)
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
        val palette = activePack?.pack?.theme ?: BuiltinThemes.byId(shared.themeId)
        previewView.setThemePalette(palette)
        suggestionBar.setColors(palette.chassisBg, palette.colorsFor("alpha", "alpha").face)
        previewToolbar.setColors(
            palette.chassisBg,
            palette.colorsFor("alpha", "alpha").face,
            palette.shiftOneShot.face,
            palette.shiftOneShot.text
        )
        previewToolbar.setNumberRow(shared.numberRowEnabled)
    }

    /** Height, mode and split gap are read for the current orientation. */
    private fun applyOrientationToPreview() {
        val layout = store.orientationSettings()
        val floating = layout.mode == LayoutConfig.MODE_FLOATING
        previewView.setRowHeightDp(layout.rowHeightDp)
        previewView.setSplitGapDp(layout.splitGapDp)
        previewView.setKeyboardMode(layout.mode)
        previewView.setOneHanded(if (floating) SettingsLimits.ONE_HANDED_OFF else layout.oneHanded)
        previewToolbar.setMode(layout.mode)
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

    override fun onDestroy() {
        feedback?.release()
        feedback = null
        super.onDestroy()
    }

    private fun syncPreview(force: Boolean) {
        val showNumbers = store.keyboardSettings().numberRowEnabled
        if (force || previewLayer != controller.layer || previewNumberRow != showNumbers) {
            previewLayer = controller.layer
            previewNumberRow = showNumbers
            val pack = activePack?.pack
            val baseSpec = if (pack != null) {
                pack.layout.layer(controller.layer)
            } else {
                BuiltinLayouts.layer(controller.profile, controller.layer)
            }
            previewView.setLayer(BuiltinLayouts.numberRowLayer(controller.layer, baseSpec, showNumbers))
        }
        previewView.setShiftState(controller.shift.state)
        previewView.setEnterLabel(controller.enterLabel)
        suggestionBar.setSuggestions(controller.currentSuggestions())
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
        const val MAX_SETTINGS_BACKUP_BYTES = 64 * 1024
    }
}
