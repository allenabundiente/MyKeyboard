package com.mechboard.settings

import android.content.Context
import android.content.res.Configuration
import com.mechboard.input.ControllerAction
import com.mechboard.input.ControllerBindings
import com.mechboard.input.ControllerChord
import com.mechboard.input.HardwareShortcut
import com.mechboard.layout.KeyCustomizations
import com.mechboard.layout.KeyCustomizationLimits
import com.mechboard.layout.KeyboardLanguages
import com.mechboard.pack.Json
import com.mechboard.pack.PackParser
import com.mechboard.render.BuiltinThemes
import com.mechboard.render.ThemePalette
import java.io.File

/**
 * Saves MechBoard settings in SharedPreferences.
 * Only settings are stored here. No typed text is ever saved.
 */
class SettingsStore(context: Context) {
    private val appContext = context.applicationContext
    // Device-protected storage lets the keyboard read settings before the first unlock
    // (Direct Boot lock screen). Settings hold no typed text.
    private val storageContext = try {
        appContext.createDeviceProtectedStorageContext()
    } catch (_: Exception) {
        appContext
    }
    private val prefs = storageContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val smallestWidthDp = appContext.resources.configuration.smallestScreenWidthDp

    fun currentOrientation(): ScreenOrientation =
        SettingsLimits.orientationFor(
            appContext.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        )

    fun keyboardSettings(): KeyboardSettings {
        val legend = readInt(KEY_LEGEND_COLOR, 0)
        return KeyboardSettings(
            themeId = themePalette(readString(KEY_THEME)).id,
            soundVolume = SettingsLimits.soundVolume(readFloat(KEY_SOUND_VOLUME, SettingsLimits.DEFAULT_SOUND_VOLUME)),
            hapticMs = SettingsLimits.hapticMs(readInt(KEY_HAPTIC_MS, SettingsLimits.DEFAULT_HAPTIC_MS.toInt()).toLong()),
            soundEnabled = readBool(KEY_SOUND_ENABLED, true),
            hapticsEnabled = readBool(KEY_HAPTICS_ENABLED, true),
            suggestionsEnabled = readBool(KEY_SUGGESTIONS_ENABLED, false),
            numberRowEnabled = readBool(KEY_NUMBER_ROW_ENABLED, false),
            legendColor = if (legend == 0) null else (legend or 0xFF000000.toInt()),
            tabKeyEnabled = readBool(KEY_TAB_KEY_ENABLED, false),
            surfaceStyle = SettingsLimits.normalizeSurfaceStyle(readString(KEY_SURFACE_STYLE)),
            keyFontId = SettingsLimits.normalizeKeyFont(readString(KEY_KEY_FONT)),
            spaceSeekEnabled = readBool(KEY_SPACE_SEEK, true),
            hardwareSoundEnabled = readBool(KEY_HARDWARE_SOUND, true),
            showHardwareKeys = readBool(KEY_SHOW_HARDWARE_KEYS, true),
            floatingButtonEnabled = readBool(KEY_FLOATING_ENABLED, true),
            controllerHintsEnabled = readBool(KEY_CONTROLLER_HINTS, true),
            cursorSensitivity = SettingsLimits.cursorSensitivity(readFloat(KEY_CURSOR_SENSITIVITY, SettingsLimits.DEFAULT_CURSOR_SENSITIVITY)),
            cursorSizeDp = SettingsLimits.cursorSizeDp(readFloat(KEY_CURSOR_SIZE_DP, SettingsLimits.DEFAULT_CURSOR_SIZE_DP)),
            cursorScrollSpeed = SettingsLimits.cursorScrollSpeed(readFloat(KEY_CURSOR_SCROLL_SPEED, SettingsLimits.DEFAULT_CURSOR_SCROLL_SPEED)),
            mouseLeftEnabled = readBool(KEY_MOUSE_LEFT, true),
            mouseRightEnabled = readBool(KEY_MOUSE_RIGHT, true),
            mouseWheelEnabled = readBool(KEY_MOUSE_WHEEL, true),
            mouseRightMenu = readBool(KEY_MOUSE_RIGHT_MENU, false),
            mouseDoubleEnabled = readBool(KEY_MOUSE_DOUBLE, true),
            cursorLeftStick = readBool(KEY_CURSOR_LEFT_STICK, false),
            cursorDpadScroll = readBool(KEY_CURSOR_DPAD_SCROLL, true),
            mouseScrollSpeed = SettingsLimits.mouseScrollSpeed(readFloat(KEY_MOUSE_SCROLL_SPEED, SettingsLimits.DEFAULT_MOUSE_SCROLL_SPEED)),
            mouseScrollInverted = readBool(KEY_MOUSE_SCROLL_INVERTED, false),
            mouseButtonsSwapped = readBool(KEY_MOUSE_BUTTONS_SWAPPED, false),
            mouseSideBackEnabled = readBool(KEY_MOUSE_SIDE_BACK, true),
            mouseSideForwardEnabled = readBool(KEY_MOUSE_SIDE_FORWARD, true),
            mouseDragHoldMs = SettingsLimits.mouseDragHoldMs(readInt(KEY_MOUSE_DRAG_HOLD_MS, SettingsLimits.DEFAULT_MOUSE_DRAG_HOLD_MS.toInt()).toLong()),
            mouseDoubleClickMs = SettingsLimits.mouseDoubleClickMs(readInt(KEY_MOUSE_DOUBLE_CLICK_MS, SettingsLimits.DEFAULT_MOUSE_DOUBLE_CLICK_MS.toInt()).toLong()),
            keyboardLanguage = SettingsLimits.normalizeLanguage(readString(KEY_KEYBOARD_LANGUAGE)),
            autoWordSelection = readBool(KEY_AUTO_WORD_SELECTION, false),
            grammarHighlightEnabled = readBool(KEY_GRAMMAR_HIGHLIGHT, false),
            spellingHighlightEnabled = readBool(KEY_SPELLING_HIGHLIGHT, false),
            clipboardHistoryEnabled = readBool(KEY_CLIPBOARD_HISTORY, true),
            clearClipboardOnLock = readBool(KEY_CLEAR_CLIPBOARD_ON_LOCK, false),
            japaneseKanaLayout = readBool(KEY_JAPANESE_KANA_LAYOUT, false)
        )
    }

    fun orientationSettings(orientation: ScreenOrientation = currentOrientation()): OrientationSettings {
        val prefix = keyPrefix(orientation)
        val defaults = OrientationSettings(
            mode = SettingsLimits.defaultMode(orientation, smallestWidthDp),
            rowHeightDp = SettingsLimits.defaultRowHeightDp(orientation),
            splitGapDp = SettingsLimits.DEFAULT_SPLIT_GAP_DP
        )
        val stored = OrientationSettings(
            mode = readString("${prefix}_mode") ?: defaults.mode,
            rowHeightDp = readFloat("${prefix}_height_dp", defaults.rowHeightDp),
            splitGapDp = readFloat("${prefix}_gap_dp", defaults.splitGapDp),
            oneHanded = SettingsLimits.normalizeOneHanded(readString("${prefix}_one_handed")),
            floatingX = readFloat("${prefix}_floating_x", defaults.floatingX),
            floatingY = readFloat("${prefix}_floating_y", defaults.floatingY)
        )
        return SettingsLimits.normalizeOrientationSettings(stored, orientation, smallestWidthDp)
    }

    fun saveOrientationSettings(orientation: ScreenOrientation, settings: OrientationSettings) {
        val clean = SettingsLimits.normalizeOrientationSettings(settings, orientation, smallestWidthDp)
        val prefix = keyPrefix(orientation)
        prefs.edit()
            .putString("${prefix}_mode", clean.mode)
            .putFloat("${prefix}_height_dp", clean.rowHeightDp)
            .putFloat("${prefix}_gap_dp", clean.splitGapDp)
            .putString("${prefix}_one_handed", clean.oneHanded)
            .putFloat("${prefix}_floating_x", clean.floatingX)
            .putFloat("${prefix}_floating_y", clean.floatingY)
            .apply()
    }

    /** Settings-only backup text for sharing or moving to a new phone. */
    fun exportBackup(): String = SettingsBackup.encode(
        keyboardSettings(),
        orientationSettings(ScreenOrientation.PORTRAIT),
        orientationSettings(ScreenOrientation.LANDSCAPE),
        activePackId(),
        keyCustomizations(),
        controllerBindings(),
        cursorImagesForBackup(),
        hardwareShortcutKeys()
    )

    fun importBackup(text: String): Boolean {
        val backup = SettingsBackup.decode(text, smallestWidthDp) ?: return false
        val shared = backup.shared
        prefs.edit()
            .putString(KEY_THEME, shared.themeId)
            .putFloat(KEY_SOUND_VOLUME, shared.soundVolume)
            .putInt(KEY_HAPTIC_MS, shared.hapticMs.toInt())
            .putBoolean(KEY_SOUND_ENABLED, shared.soundEnabled)
            .putBoolean(KEY_HAPTICS_ENABLED, shared.hapticsEnabled)
            .putBoolean(KEY_SUGGESTIONS_ENABLED, shared.suggestionsEnabled)
            .putBoolean(KEY_NUMBER_ROW_ENABLED, shared.numberRowEnabled)
            .putInt(KEY_LEGEND_COLOR, shared.legendColor ?: 0)
            .putBoolean(KEY_TAB_KEY_ENABLED, shared.tabKeyEnabled)
            .putString(KEY_SURFACE_STYLE, shared.surfaceStyle)
            .putString(KEY_KEY_FONT, shared.keyFontId)
            .putBoolean(KEY_SPACE_SEEK, shared.spaceSeekEnabled)
            .putBoolean(KEY_HARDWARE_SOUND, shared.hardwareSoundEnabled)
            .putBoolean(KEY_SHOW_HARDWARE_KEYS, shared.showHardwareKeys)
            .putBoolean(KEY_FLOATING_ENABLED, shared.floatingButtonEnabled)
            .putBoolean(KEY_CONTROLLER_HINTS, shared.controllerHintsEnabled)
            .putFloat(KEY_CURSOR_SENSITIVITY, shared.cursorSensitivity)
            .putFloat(KEY_CURSOR_SIZE_DP, shared.cursorSizeDp)
            .putFloat(KEY_CURSOR_SCROLL_SPEED, shared.cursorScrollSpeed)
            .putBoolean(KEY_MOUSE_LEFT, shared.mouseLeftEnabled)
            .putBoolean(KEY_MOUSE_RIGHT, shared.mouseRightEnabled)
            .putBoolean(KEY_MOUSE_WHEEL, shared.mouseWheelEnabled)
            .putBoolean(KEY_MOUSE_RIGHT_MENU, shared.mouseRightMenu)
            .putBoolean(KEY_MOUSE_DOUBLE, shared.mouseDoubleEnabled)
            .putBoolean(KEY_CURSOR_LEFT_STICK, shared.cursorLeftStick)
            .putBoolean(KEY_CURSOR_DPAD_SCROLL, shared.cursorDpadScroll)
            .putFloat(KEY_MOUSE_SCROLL_SPEED, shared.mouseScrollSpeed)
            .putBoolean(KEY_MOUSE_SCROLL_INVERTED, shared.mouseScrollInverted)
            .putBoolean(KEY_MOUSE_BUTTONS_SWAPPED, shared.mouseButtonsSwapped)
            .putBoolean(KEY_MOUSE_SIDE_BACK, shared.mouseSideBackEnabled)
            .putBoolean(KEY_MOUSE_SIDE_FORWARD, shared.mouseSideForwardEnabled)
            .putInt(KEY_MOUSE_DRAG_HOLD_MS, shared.mouseDragHoldMs.toInt())
            .putInt(KEY_MOUSE_DOUBLE_CLICK_MS, shared.mouseDoubleClickMs.toInt())
            .putString(KEY_KEYBOARD_LANGUAGE, shared.keyboardLanguage)
            .putBoolean(KEY_AUTO_WORD_SELECTION, shared.autoWordSelection)
            .putBoolean(KEY_GRAMMAR_HIGHLIGHT, shared.grammarHighlightEnabled)
            .putBoolean(KEY_SPELLING_HIGHLIGHT, shared.spellingHighlightEnabled)
            .putBoolean(KEY_CLIPBOARD_HISTORY, shared.clipboardHistoryEnabled)
            .putBoolean(KEY_CLEAR_CLIPBOARD_ON_LOCK, shared.clearClipboardOnLock)
            .putBoolean(KEY_JAPANESE_KANA_LAYOUT, shared.japaneseKanaLayout)
            .apply()
        saveOrientationSettings(ScreenOrientation.PORTRAIT, backup.portrait)
        saveOrientationSettings(ScreenOrientation.LANDSCAPE, backup.landscape)
        saveActivePack(backup.activePackId)
        saveKeyCustomizations(backup.keyCustomizations)
        backup.controllerBindings?.let { saveControllerBindings(it) }
        backup.cursorImages?.let { saveCursorImages(it) }
        backup.hardwareShortcuts?.let { saveHardwareShortcuts(it) }
        return true
    }

    /** Custom cursor PNG files for the settings backup, keyed by slot. */
    private fun cursorImagesForBackup(): Map<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        val dir = File(appContext.filesDir, CURSOR_DIR)
        for (slot in CURSOR_SLOTS) {
            val name = cursorImage(slot) ?: continue
            try {
                val file = File(dir, name)
                if (!file.isFile) continue
                val length = file.length()
                if (length <= 0L || length > SettingsBackup.MAX_CURSOR_IMAGE_BYTES) continue
                out[slot] = file.readBytes()
            } catch (_: Exception) {
            }
        }
        return out
    }

    /** Restores custom cursor PNG files. Slots missing from [images] are cleared. */
    private fun saveCursorImages(images: Map<String, ByteArray>) {
        val dir = File(appContext.filesDir, CURSOR_DIR)
        for (slot in CURSOR_SLOTS) {
            val name = "$slot.png"
            val file = File(dir, name)
            val bytes = images[slot]
            if (bytes == null || bytes.isEmpty() || bytes.size > SettingsBackup.MAX_CURSOR_IMAGE_BYTES) {
                try {
                    if (file.exists()) file.delete()
                } catch (_: Exception) {
                }
                prefs.edit().remove("cursor_image_$slot").apply()
            } else {
                try {
                    dir.mkdirs()
                    file.writeBytes(bytes)
                    prefs.edit().putString("cursor_image_$slot", name).apply()
                } catch (_: Exception) {
                    // Keep the previous image and setting if the file cannot be written.
                }
            }
        }
    }

    fun saveTheme(themeId: String) {
        val clean = when {
            BuiltinThemes.builtinOrNull(themeId) != null -> themeId
            CUSTOM_THEME_ID.matches(themeId) && customThemes().containsKey(themeId) -> themeId
            else -> BuiltinThemes.DEFAULT_ID
        }
        prefs.edit().putString(KEY_THEME, clean).apply()
    }

    /** Legend color for letters, symbols and words, or null for the theme color. */
    fun saveLegendColor(color: Int?) {
        prefs.edit().putInt(KEY_LEGEND_COLOR, color?.let { it or 0xFF000000.toInt() } ?: 0).apply()
    }

    /** Optional TAB key on the letters page. */
    fun saveTabKeyEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TAB_KEY_ENABLED, enabled).apply()
    }

    /** Glass effect override for the keys: theme, solid, frosted or liquid. */
    fun saveSurfaceStyle(style: String) {
        prefs.edit().putString(KEY_SURFACE_STYLE, SettingsLimits.normalizeSurfaceStyle(style)).apply()
    }

    /** Key label font style id. */
    fun saveKeyFont(fontId: String) {
        prefs.edit().putString(KEY_KEY_FONT, SettingsLimits.normalizeKeyFont(fontId)).apply()
    }

    /** Space bar tap types a space and a slide moves the cursor. */
    fun saveSpaceSeekEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPACE_SEEK, enabled).apply()
    }

    /** Play MechBoard key sounds for an external keyboard. */
    fun saveHardwareSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HARDWARE_SOUND, enabled).apply()
    }

    /** Show pressed external keyboard keys on the floating button. */
    fun saveShowHardwareKeys(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_HARDWARE_KEYS, enabled).apply()
    }

    /** Show the floating button when an external keyboard is connected. */
    fun saveFloatingButtonEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FLOATING_ENABLED, enabled).apply()
    }

    /** Show controller button hints on keys and in the toolbar. */
    fun saveControllerHintsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONTROLLER_HINTS, enabled).apply()
    }

    /** Controller mouse cursor speed multiplier (0.2 to 3.0). */
    fun saveCursorSensitivity(value: Float) {
        prefs.edit().putFloat(KEY_CURSOR_SENSITIVITY, SettingsLimits.cursorSensitivity(value)).apply()
    }

    /** Controller mouse cursor size in dp (16 to 96). */
    fun saveCursorSizeDp(value: Float) {
        prefs.edit().putFloat(KEY_CURSOR_SIZE_DP, SettingsLimits.cursorSizeDp(value)).apply()
    }

    /** Controller autoscroll speed multiplier (0.2 to 3.0). */
    fun saveCursorScrollSpeed(value: Float) {
        prefs.edit().putFloat(KEY_CURSOR_SCROLL_SPEED, SettingsLimits.cursorScrollSpeed(value)).apply()
    }

    /** Standalone toggles for the controller mouse buttons in cursor mode. */
    fun saveMouseLeftEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOUSE_LEFT, enabled).apply()
    }

    fun saveMouseRightEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOUSE_RIGHT, enabled).apply()
    }

    fun saveMouseWheelEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOUSE_WHEEL, enabled).apply()
    }

    /** Right click opens a context menu instead of Back. */
    fun saveMouseRightMenu(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOUSE_RIGHT_MENU, enabled).apply()
    }

    /** Double click in cursor mode. */
    fun saveMouseDoubleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOUSE_DOUBLE, enabled).apply()
    }

    /** Mouse wheel scroll speed multiplier (0.2 to 3.0). */
    fun saveMouseScrollSpeed(value: Float) {
        prefs.edit().putFloat(KEY_MOUSE_SCROLL_SPEED, SettingsLimits.mouseScrollSpeed(value)).apply()
    }

    /** Invert the mouse wheel scroll direction. */
    fun saveMouseScrollInverted(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOUSE_SCROLL_INVERTED, enabled).apply()
    }

    /** Swap the left and right mouse buttons. */
    fun saveMouseButtonsSwapped(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOUSE_BUTTONS_SWAPPED, enabled).apply()
    }

    /** Mouse side Back button goes Back. */
    fun saveMouseSideBackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOUSE_SIDE_BACK, enabled).apply()
    }

    /** Mouse side Forward button scrolls the app forward. */
    fun saveMouseSideForwardEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOUSE_SIDE_FORWARD, enabled).apply()
    }

    /** Mouse drag hold time in ms (150 to 1500). */
    fun saveMouseDragHoldMs(value: Long) {
        prefs.edit().putInt(KEY_MOUSE_DRAG_HOLD_MS, SettingsLimits.mouseDragHoldMs(value).toInt()).apply()
    }

    /** Double-click time window in ms (120 to 720). */
    fun saveMouseDoubleClickMs(value: Long) {
        prefs.edit().putInt(KEY_MOUSE_DOUBLE_CLICK_MS, SettingsLimits.mouseDoubleClickMs(value).toInt()).apply()
    }

    /** Use the left joystick instead of the right joystick to move the cursor. */
    fun saveCursorLeftStick(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CURSOR_LEFT_STICK, enabled).apply()
    }

    /** D-pad up and down scroll the app in cursor mode. Off: they use controller bindings. */
    fun saveCursorDpadScroll(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CURSOR_DPAD_SCROLL, enabled).apply()
    }

    /** Cursor mode is remembered across service restarts and reboots. */
    fun cursorModeOn(): Boolean = readBool(KEY_CURSOR_ON, false)

    fun saveCursorModeOn(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CURSOR_ON, enabled).apply()
    }

    /** Custom transparent PNG name for a cursor state: main, pointer, loading or scroll. */
    fun cursorImage(slot: String): String? {
        if (slot !in CURSOR_SLOTS) return null
        val name = readString("cursor_image_$slot") ?: return null
        return if (CURSOR_IMAGE_PATTERN.matches(name)) name else null
    }

    /** Saves or clears the custom PNG name for a cursor state. */
    fun saveCursorImage(slot: String, name: String?) {
        if (slot !in CURSOR_SLOTS) return
        if (name == null || !CURSOR_IMAGE_PATTERN.matches(name)) {
            prefs.edit().remove("cursor_image_$slot").apply()
        } else {
            prefs.edit().putString("cursor_image_$slot", name).apply()
        }
    }

    /** Controller button bindings. Missing or bad values fall back to the defaults. */
    fun controllerBindings(): ControllerBindings {
        val out = LinkedHashMap<ControllerAction, ControllerChord>()
        for (action in ControllerAction.entries) {
            val fallback = ControllerAction.defaults[action] ?: ControllerChord.NONE
            val first = readInt(controllerKey(action), fallback.first)
            val second = readInt(controllerKeySecond(action), fallback.second)
            out[action] = when {
                first <= 0 -> ControllerChord.NONE
                second > 0 && second != first -> ControllerChord(first, second)
                else -> ControllerChord.single(first)
            }
        }
        val bindings = ControllerBindings(out)
        return if (bindings.isValid()) bindings else ControllerBindings.defaults()
    }

    fun saveControllerBindings(bindings: ControllerBindings) {
        val editor = prefs.edit()
        for (action in ControllerAction.entries) {
            val chord = bindings.chord(action)
            editor.putInt(controllerKey(action), chord.first)
            editor.putInt(controllerKeySecond(action), chord.second)
        }
        editor.apply()
    }

    fun resetControllerBindings() {
        val editor = prefs.edit()
        for (action in ControllerAction.entries) {
            editor.remove(controllerKey(action))
            editor.remove(controllerKeySecond(action))
        }
        editor.apply()
    }

    private fun controllerKey(action: ControllerAction): String = "controller_${action.prefKey}"

    private fun controllerKeySecond(action: ControllerAction): String = "controller_${action.prefKey}_2"

    /** Keys for the Meta + Alt hardware keyboard shortcuts. Bad values use the defaults. */
    fun hardwareShortcutKeys(): Map<HardwareShortcut, Int> {
        val out = LinkedHashMap<HardwareShortcut, Int>()
        for (action in HardwareShortcut.entries) {
            val saved = readInt(shortcutKey(action), action.defaultKeyCode)
            out[action] = if (HardwareShortcut.isBindableKey(saved)) saved else action.defaultKeyCode
        }
        return out
    }

    fun saveHardwareShortcut(action: HardwareShortcut, keyCode: Int) {
        if (!HardwareShortcut.isBindableKey(keyCode)) return
        prefs.edit().putInt(shortcutKey(action), keyCode).apply()
    }

    fun saveHardwareShortcuts(shortcuts: Map<HardwareShortcut, Int>) {
        val editor = prefs.edit()
        for (action in HardwareShortcut.entries) {
            val code = shortcuts[action]?.takeIf { HardwareShortcut.isBindableKey(it) } ?: action.defaultKeyCode
            editor.putInt(shortcutKey(action), code)
        }
        editor.apply()
    }

    fun resetHardwareShortcuts() {
        val editor = prefs.edit()
        for (action in HardwareShortcut.entries) editor.remove(shortcutKey(action))
        editor.apply()
    }

    private fun shortcutKey(action: HardwareShortcut): String = "shortcut_${action.prefKey}"

    /** Floating button position on screen in pixels, or null for the default spot. */
    fun floatingButtonPosition(): Pair<Int, Int>? {
        val x = readInt(KEY_FLOATING_BUTTON_X, Int.MIN_VALUE)
        val y = readInt(KEY_FLOATING_BUTTON_Y, Int.MIN_VALUE)
        if (x == Int.MIN_VALUE || y == Int.MIN_VALUE) return null
        return x to y
    }

    fun saveFloatingButtonPosition(x: Int, y: Int) {
        prefs.edit().putInt(KEY_FLOATING_BUTTON_X, x).putInt(KEY_FLOATING_BUTTON_Y, y).apply()
    }

    /** One of the three floating menu app shortcuts as (package, label), or null. */
    fun floatingShortcut(index: Int): Pair<String, String>? {
        if (index !in 1..3) return null
        val pkg = readString("floating_app_${index}_package") ?: return null
        if (pkg.length > 128 || !PACKAGE_PATTERN.matches(pkg)) return null
        val label = readString("floating_app_${index}_label")?.trim()?.take(60)
        return pkg to (if (label.isNullOrBlank()) pkg else label)
    }

    /** Saves or clears one floating menu app shortcut. Settings only, no typed text. */
    fun saveFloatingShortcut(index: Int, packageName: String?, label: String?) {
        if (index !in 1..3) return
        val editor = prefs.edit()
        if (packageName == null || packageName.length > 128 || !PACKAGE_PATTERN.matches(packageName)) {
            editor.remove("floating_app_${index}_package").remove("floating_app_${index}_label")
        } else {
            val cleanLabel = (label ?: packageName).trim().take(60).ifBlank { packageName }
            editor.putString("floating_app_${index}_package", packageName)
                .putString("floating_app_${index}_label", cleanLabel)
        }
        editor.apply()
    }

    /** App look: builtin color and glass theme id for the settings screen. */
    fun appThemeId(): String = AppUiThemes.byId(readString(KEY_UI_THEME)).id

    fun saveAppTheme(id: String) {
        prefs.edit().putString(KEY_UI_THEME, AppUiThemes.byId(id).id).apply()
    }

    /** File name of the app background image under files/app_backgrounds, or null. */
    fun appBackgroundImage(): String? {
        val name = readString(KEY_UI_BACKGROUND) ?: return null
        return if (APP_IMAGE_PATTERN.matches(name)) name else null
    }

    fun saveAppBackgroundImage(name: String?) {
        if (name == null || !APP_IMAGE_PATTERN.matches(name)) {
            prefs.edit().remove(KEY_UI_BACKGROUND).apply()
        } else {
            prefs.edit().putString(KEY_UI_BACKGROUND, name).apply()
        }
    }

    fun saveSoundVolume(volume: Float) {
        prefs.edit().putFloat(KEY_SOUND_VOLUME, SettingsLimits.soundVolume(volume)).apply()
    }

    fun saveHapticMs(ms: Long) {
        prefs.edit().putInt(KEY_HAPTIC_MS, SettingsLimits.hapticMs(ms).toInt()).apply()
    }

    /** Optional offline suggestions and autocorrect. Flipping this never stores typed text. */
    fun saveSuggestionsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SUGGESTIONS_ENABLED, enabled).apply()
    }

    /** Keyboard language preset: English, Japanese or Korean. */
    fun saveKeyboardLanguage(language: String) {
        prefs.edit().putString(KEY_KEYBOARD_LANGUAGE, KeyboardLanguages.normalize(language)).apply()
    }

    /** Use the best local prediction when a word ends. */
    fun saveAutoWordSelection(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_WORD_SELECTION, enabled).apply()
    }

    /** Show a local grammar hint in the suggestion bar. */
    fun saveGrammarHighlight(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GRAMMAR_HIGHLIGHT, enabled).apply()
    }

    /** Show a local spelling hint in the suggestion bar. */
    fun saveSpellingHighlight(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPELLING_HIGHLIGHT, enabled).apply()
    }

    /** Save copied clipboard text in device-protected storage. */
    fun saveClipboardHistoryEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CLIPBOARD_HISTORY, enabled).apply()
    }

    /** Remove saved clipboard entries when the screen locks. */
    fun saveClearClipboardOnLock(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CLEAR_CLIPBOARD_ON_LOCK, enabled).apply()
    }

    /** Japanese mode uses the kana 12-key layout instead of Latin romaji keys. */
    fun saveJapaneseKanaLayout(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_JAPANESE_KANA_LAYOUT, enabled).apply()
    }

    /**
     * Local counts for picked Japanese candidates. Only built-in words are kept.
     * Typed text is never stored.
     */
    fun japaneseRanking(): Map<String, Int> {
        val raw = readString(KEY_JAPANESE_RANKING) ?: return emptyMap()
        return try {
            val obj = Json.parse(raw) as? Map<*, *> ?: return emptyMap()
            val out = LinkedHashMap<String, Int>()
            for ((key, value) in obj) {
                val word = key as? String ?: continue
                val count = (value as? Double)?.toInt() ?: continue
                out[word] = count
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveJapaneseRanking(counts: Map<String, Int>) {
        if (counts.isEmpty()) {
            prefs.edit().remove(KEY_JAPANESE_RANKING).apply()
        } else {
            prefs.edit().putString(KEY_JAPANESE_RANKING, Json.write(counts)).apply()
        }
    }

    fun clearJapaneseRanking() {
        prefs.edit().remove(KEY_JAPANESE_RANKING).apply()
    }

    /** Number row above the letters. A setting only; no typed text is stored. */
    fun saveNumberRowEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NUMBER_ROW_ENABLED, enabled).apply()
    }

    /** Custom key order, colors, images and remaps. No typed text is stored. */
    fun keyCustomizations(): KeyCustomizations {
        val raw = readString(KEY_KEY_CUSTOMIZATIONS) ?: return KeyCustomizations()
        return try {
            com.mechboard.settings.KeyCustomizationCodec.decode(Json.parse(raw))
        } catch (_: Exception) {
            KeyCustomizations()
        }
    }

    fun saveKeyCustomizations(customizations: KeyCustomizations) {
        val clean = KeyCustomizationLimits.normalize(customizations)
        prefs.edit().putString(KEY_KEY_CUSTOMIZATIONS, Json.write(com.mechboard.settings.KeyCustomizationCodec.encode(clean))).apply()
    }

    /** Id of the active imported pack, or null for the built-in default. */
    fun activePackId(): String? = readString(KEY_ACTIVE_PACK)

    fun saveActivePack(packId: String?) {
        if (packId == null) {
            prefs.edit().remove(KEY_ACTIVE_PACK).apply()
        } else {
            prefs.edit().putString(KEY_ACTIVE_PACK, packId).apply()
        }
    }

    /** Raw theme JSON files imported by the user, keyed by theme id. */
    fun customThemes(): Map<String, String> {
        val raw = readString(KEY_CUSTOM_THEMES) ?: return emptyMap()
        return try {
            val parsed = Json.parse(raw) as? Map<*, *> ?: return emptyMap()
            val out = LinkedHashMap<String, String>()
            for ((key, value) in parsed) {
                val id = key as? String ?: continue
                val json = value as? String ?: continue
                if (CUSTOM_THEME_ID.matches(id)) out[id] = json
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun saveCustomThemes(themes: Map<String, String>) {
        prefs.edit().putString(KEY_CUSTOM_THEMES, Json.write(themes)).apply()
    }

    /**
     * Imports a theme JSON file. Returns the saved theme, or null when the file is not
     * a valid theme. A new id is made from the theme name; an existing theme with the
     * same name is replaced.
     */
    fun importTheme(themeJson: String): ThemePalette? {
        if (themeJson.toByteArray(Charsets.UTF_8).size > MAX_THEME_BYTES) return null
        val parsed = PackParser.parseThemeWithId(themeJson, "custom_preview") ?: return null
        val slug = buildString {
            for (ch in parsed.name.lowercase()) {
                if (ch in 'a'..'z' || ch in '0'..'9') append(ch)
                if (length >= 16) break
            }
        }.ifEmpty { "theme" }
        val themes = customThemes().toMutableMap()
        var id = "custom_$slug"
        var n = 2
        while (themes.containsKey(id)) {
            val existing = PackParser.parseThemeWithId(themes.getValue(id), id)
            if (existing != null && existing.name == parsed.name) break
            id = "custom_${slug}_$n"
            n++
        }
        val theme = parsed.copy(id = id, name = parsed.name)
        themes[id] = themeJson
        saveCustomThemes(themes)
        return theme
    }

    /** Resolves a builtin or imported theme. Unknown ids fall back to Cassette Terminal. */
    fun themePalette(themeId: String?): ThemePalette {
        BuiltinThemes.builtinOrNull(themeId)?.let { return it }
        if (themeId != null && CUSTOM_THEME_ID.matches(themeId)) {
            val json = customThemes()[themeId] ?: return BuiltinThemes.cassette
            PackParser.parseThemeWithId(json, themeId)?.let { return it }
        }
        return BuiltinThemes.cassette
    }

    /** Spinner choices: every builtin theme, then imported themes. */
    fun themeChoices(): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        for (theme in BuiltinThemes.all) out.add(theme.id to theme.name)
        for ((id, json) in customThemes()) {
            val theme = PackParser.parseThemeWithId(json, id) ?: continue
            out.add(id to "${theme.name} (imported)")
        }
        return out
    }

    private fun keyPrefix(orientation: ScreenOrientation): String =
        if (orientation == ScreenOrientation.LANDSCAPE) "landscape" else "portrait"

    private fun readString(key: String): String? = try {
        prefs.getString(key, null)
    } catch (_: ClassCastException) {
        null
    }

    private fun readFloat(key: String, default: Float): Float = try {
        prefs.getFloat(key, default)
    } catch (_: ClassCastException) {
        try {
            prefs.getInt(key, default.toInt()).toFloat()
        } catch (_: ClassCastException) {
            default
        }
    }

    private fun readInt(key: String, default: Int): Int = try {
        prefs.getInt(key, default)
    } catch (_: ClassCastException) {
        try {
            prefs.getFloat(key, default.toFloat()).toInt()
        } catch (_: ClassCastException) {
            default
        }
    }

    private fun readBool(key: String, default: Boolean): Boolean = try {
        prefs.getBoolean(key, default)
    } catch (_: ClassCastException) {
        default
    }

    private companion object {
        const val PREFS_NAME = "mechboard_settings"
        const val KEY_THEME = "theme"
        const val KEY_SOUND_VOLUME = "sound_volume"
        const val KEY_HAPTIC_MS = "haptic_ms"
        const val KEY_SOUND_ENABLED = "sound_enabled"
        const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        const val KEY_SUGGESTIONS_ENABLED = "suggestions_enabled"
        const val KEY_NUMBER_ROW_ENABLED = "number_row_enabled"
        const val KEY_ACTIVE_PACK = "active_pack"
        const val KEY_KEY_CUSTOMIZATIONS = "key_customizations"
        const val KEY_LEGEND_COLOR = "legend_color"
        const val KEY_TAB_KEY_ENABLED = "tab_key_enabled"
        const val KEY_SURFACE_STYLE = "surface_style"
        const val KEY_KEY_FONT = "key_font"
        const val KEY_SPACE_SEEK = "space_seek"
        const val KEY_HARDWARE_SOUND = "hardware_sound_enabled"
        const val KEY_SHOW_HARDWARE_KEYS = "show_hardware_keys"
        const val KEY_FLOATING_ENABLED = "floating_button_enabled"
        const val KEY_CONTROLLER_HINTS = "controller_hints_enabled"
        const val KEY_CURSOR_SENSITIVITY = "cursor_sensitivity"
        const val KEY_CURSOR_SIZE_DP = "cursor_size_dp"
        const val KEY_CURSOR_SCROLL_SPEED = "cursor_scroll_speed"
        const val KEY_MOUSE_LEFT = "mouse_left_enabled"
        const val KEY_MOUSE_RIGHT = "mouse_right_enabled"
        const val KEY_MOUSE_WHEEL = "mouse_wheel_enabled"
        const val KEY_MOUSE_RIGHT_MENU = "mouse_right_menu"
        const val KEY_MOUSE_DOUBLE = "mouse_double_enabled"
        const val KEY_CURSOR_LEFT_STICK = "cursor_left_stick"
        const val KEY_CURSOR_DPAD_SCROLL = "cursor_dpad_scroll"
        const val KEY_MOUSE_SCROLL_SPEED = "mouse_scroll_speed"
        const val KEY_MOUSE_SCROLL_INVERTED = "mouse_scroll_inverted"
        const val KEY_MOUSE_BUTTONS_SWAPPED = "mouse_buttons_swapped"
        const val KEY_MOUSE_SIDE_BACK = "mouse_side_back_enabled"
        const val KEY_MOUSE_SIDE_FORWARD = "mouse_side_forward_enabled"
        const val KEY_MOUSE_DRAG_HOLD_MS = "mouse_drag_hold_ms"
        const val KEY_MOUSE_DOUBLE_CLICK_MS = "mouse_double_click_ms"
        const val KEY_KEYBOARD_LANGUAGE = "keyboard_language"
        const val KEY_AUTO_WORD_SELECTION = "auto_word_selection"
        const val KEY_GRAMMAR_HIGHLIGHT = "grammar_highlight"
        const val KEY_SPELLING_HIGHLIGHT = "spelling_highlight"
        const val KEY_CLIPBOARD_HISTORY = "clipboard_history_enabled"
        const val KEY_CLEAR_CLIPBOARD_ON_LOCK = "clear_clipboard_on_lock"
        const val KEY_JAPANESE_KANA_LAYOUT = "japanese_kana_layout"
        const val KEY_JAPANESE_RANKING = "japanese_ranking"
        const val KEY_CURSOR_ON = "cursor_mode_on"
        const val CURSOR_DIR = "cursor"
        val CURSOR_SLOTS = listOf("main", "pointer", "loading", "scroll")
        val CURSOR_IMAGE_PATTERN = Regex("^[a-z0-9_]{1,32}\\.png$")
        const val KEY_FLOATING_BUTTON_X = "floating_button_x"
        const val KEY_FLOATING_BUTTON_Y = "floating_button_y"
        val PACKAGE_PATTERN = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")
        const val KEY_UI_THEME = "ui_theme"
        const val KEY_UI_BACKGROUND = "ui_background"
        val APP_IMAGE_PATTERN = Regex("^[a-z0-9_]{1,32}\\.png$")
        const val KEY_CUSTOM_THEMES = "custom_themes"
        const val MAX_THEME_BYTES = 64 * 1024
        val CUSTOM_THEME_ID = Regex("^custom_[a-z0-9_]{1,24}$")
    }
}
