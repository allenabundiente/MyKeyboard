package com.mechboard.settings

import com.mechboard.layout.KeyCustomizationLimits
import com.mechboard.layout.KeyboardLanguages
import com.mechboard.layout.KeyCustomizations
import com.mechboard.layout.KeyRemap
import com.mechboard.layout.KeyStyle
import com.mechboard.layout.Layer
import com.mechboard.layout.LayerCustomization
import com.mechboard.input.ControllerAction
import com.mechboard.input.ControllerBindings
import com.mechboard.input.ControllerChord
import com.mechboard.input.HardwareShortcut
import com.mechboard.layout.LayoutConfig
import com.mechboard.pack.Json
import com.mechboard.pack.JsonParseException
import com.mechboard.pack.PackParser
import com.mechboard.render.BuiltinThemes
import java.util.Base64

/** Screen orientation, used as the key for saved keyboard settings. */
enum class ScreenOrientation { PORTRAIT, LANDSCAPE }

/** Keyboard layout settings saved separately for each orientation. */
data class OrientationSettings(
    val mode: String,
    val rowHeightDp: Float,
    val splitGapDp: Float,
    val oneHanded: String = SettingsLimits.ONE_HANDED_OFF,
    /** Floating panel position as a fraction (0..1) of the free space. */
    val floatingX: Float = SettingsLimits.DEFAULT_FLOATING_X,
    val floatingY: Float = SettingsLimits.DEFAULT_FLOATING_Y
)

/** Sound, haptic and theme settings shared by both orientations. */
data class KeyboardSettings(
    val themeId: String = BuiltinThemes.DEFAULT_ID,
    val soundVolume: Float = SettingsLimits.DEFAULT_SOUND_VOLUME,
    val hapticMs: Long = SettingsLimits.DEFAULT_HAPTIC_MS,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    /** Optional offline suggestions and basic autocorrect. Local only, off by default. */
    val suggestionsEnabled: Boolean = false,
    /** Adds a number row above the letters. Off by default. */
    val numberRowEnabled: Boolean = false,
    /** Legend color override for letters, symbols and words, or null for the theme color. */
    val legendColor: Int? = null,
    /** Adds an optional TAB key on the letters page. Off by default. */
    val tabKeyEnabled: Boolean = false,
    /** Key surface effect: "theme", "solid", "frosted" or "liquid". */
    val surfaceStyle: String = SettingsLimits.SURFACE_THEME,
    /** Key font style id, for example "mono_bold" or "serif_bold". */
    val keyFontId: String = SettingsLimits.DEFAULT_KEY_FONT,
    /** Tap on the space bar types a space. Slide left or right to seek. */
    val spaceSeekEnabled: Boolean = true,
    /** Play MechBoard key sounds for an external hardware keyboard. */
    val hardwareSoundEnabled: Boolean = true,
    /** Show the pressed key on the floating button for an external keyboard. */
    val showHardwareKeys: Boolean = true,
    /** Show the floating button when an external keyboard is connected. */
    val floatingButtonEnabled: Boolean = true,
    /** Draw small controller button icons on keys and in the toolbar. */
    val controllerHintsEnabled: Boolean = true,
    /** Controller mouse cursor speed multiplier (0.2 to 3.0). */
    val cursorSensitivity: Float = SettingsLimits.DEFAULT_CURSOR_SENSITIVITY,
    /** Controller mouse cursor size in dp (16 to 96). */
    val cursorSizeDp: Float = SettingsLimits.DEFAULT_CURSOR_SIZE_DP,
    /** Controller cursor autoscroll speed multiplier (0.2 to 3.0). */
    val cursorScrollSpeed: Float = SettingsLimits.DEFAULT_CURSOR_SCROLL_SPEED,
    /** Controller mouse left click in cursor mode. */
    val mouseLeftEnabled: Boolean = true,
    /** Controller mouse right click (back) in cursor mode. */
    val mouseRightEnabled: Boolean = true,
    /** Controller scroll wheel click (home) in cursor mode. */
    val mouseWheelEnabled: Boolean = true,
    /** Right click opens a context menu instead of going back. */
    val mouseRightMenu: Boolean = false,
    /** Two quick left clicks, or the double click action, send a double click. */
    val mouseDoubleEnabled: Boolean = true,
    /** Use the left joystick instead of the right joystick to move the cursor. */
    val cursorLeftStick: Boolean = false,
    /** D-pad up and down scroll the app in cursor mode. Off: they use controller bindings. */
    val cursorDpadScroll: Boolean = true,
    /** Mouse wheel scroll speed multiplier (0.2 to 3.0). */
    val mouseScrollSpeed: Float = SettingsLimits.DEFAULT_MOUSE_SCROLL_SPEED,
    /** Invert the mouse wheel scroll direction. */
    val mouseScrollInverted: Boolean = false,
    /** Swap the left and right mouse buttons. */
    val mouseButtonsSwapped: Boolean = false,
    /** Mouse side Back button goes Back. */
    val mouseSideBackEnabled: Boolean = true,
    /** Mouse side Forward button scrolls the app forward under the cursor. */
    val mouseSideForwardEnabled: Boolean = true,
    /** Time to hold the left click before a mouse drag picks up (150 to 1500 ms). */
    val mouseDragHoldMs: Long = SettingsLimits.DEFAULT_MOUSE_DRAG_HOLD_MS,
    /** Time window for two left clicks to count as a double click (120 to 720 ms). */
    val mouseDoubleClickMs: Long = SettingsLimits.DEFAULT_MOUSE_DOUBLE_CLICK_MS,
    /** Keyboard language preset: "en", "ja" or "ko". */
    val keyboardLanguage: String = SettingsLimits.DEFAULT_LANGUAGE,
    /** Use the best local prediction when a word ends. Off by default. */
    val autoWordSelection: Boolean = false,
    /** Show a local grammar hint in the suggestion bar. Off by default. */
    val grammarHighlightEnabled: Boolean = false,
    /** Show a local spelling hint in the suggestion bar. Off by default. */
    val spellingHighlightEnabled: Boolean = false,
    /** Save copied clipboard text in device-protected storage. On by default. */
    val clipboardHistoryEnabled: Boolean = true,
    /** Remove saved clipboard entries when the screen locks. Off by default. */
    val clearClipboardOnLock: Boolean = false,
    /** Japanese mode uses the kana 12-key layout instead of Latin romaji keys. Off by default. */
    val japaneseKanaLayout: Boolean = false
)

/** Clamping and defaults for every setting. Pure Kotlin, JVM-testable. */
object SettingsLimits {
    const val MIN_ROW_HEIGHT_DP = 28f
    const val MAX_ROW_HEIGHT_DP = 110f
    const val SURFACE_THEME = "theme"
    const val SURFACE_SOLID = "solid"
    const val SURFACE_FROSTED = "frosted"
    const val SURFACE_LIQUID = "liquid"
    val SURFACE_STYLES = setOf(SURFACE_THEME, SURFACE_SOLID, SURFACE_FROSTED, SURFACE_LIQUID)
    const val DEFAULT_KEY_FONT = "mono_bold"
    val KEY_FONTS = listOf(
        "mono_bold", "mono", "sans", "sans_bold", "sans_medium",
        "condensed_bold", "serif", "serif_bold", "casual", "cursive"
    )
    /** Glass setting override. Anything unknown means "use the theme style". */
    fun normalizeSurfaceStyle(raw: String?): String =
        if (raw != null && raw in SURFACE_STYLES) raw else SURFACE_THEME

    /** Key font id. Unknown ids fall back to the classic mono bold font. */
    fun normalizeKeyFont(raw: String?): String =
        if (raw != null && raw in KEY_FONTS) raw else DEFAULT_KEY_FONT
    const val DEFAULT_PORTRAIT_ROW_HEIGHT_DP = 52f
    const val DEFAULT_LANDSCAPE_ROW_HEIGHT_DP = 48f
    const val MIN_SPLIT_GAP_DP = 0f
    const val MAX_SPLIT_GAP_DP = 160f
    const val DEFAULT_SPLIT_GAP_DP = 64f
    const val DEFAULT_SOUND_VOLUME = 0.85f
    const val DEFAULT_HAPTIC_MS = 9L
    const val MAX_HAPTIC_MS = 20L
    /** Screens at least this wide (smallest width) count as tablets: landscape defaults to split. */
    const val TABLET_SMALLEST_WIDTH_DP = 600
    const val ONE_HANDED_OFF = "off"
    const val ONE_HANDED_LEFT = "left"
    const val ONE_HANDED_RIGHT = "right"
    val ONE_HANDED_MODES = setOf(ONE_HANDED_OFF, ONE_HANDED_LEFT, ONE_HANDED_RIGHT)
    const val DEFAULT_FLOATING_X = 0.5f
    const val DEFAULT_FLOATING_Y = 1f
    const val MIN_CURSOR_SENSITIVITY = 0.2f
    const val MAX_CURSOR_SENSITIVITY = 3.0f
    const val DEFAULT_CURSOR_SENSITIVITY = 1.0f
    const val MIN_CURSOR_SIZE_DP = 16f
    const val MAX_CURSOR_SIZE_DP = 96f
    const val DEFAULT_CURSOR_SIZE_DP = 40f
    const val MIN_CURSOR_SCROLL_SPEED = 0.2f
    const val MAX_CURSOR_SCROLL_SPEED = 3.0f
    const val DEFAULT_CURSOR_SCROLL_SPEED = 1.0f
    const val MIN_MOUSE_SCROLL_SPEED = 0.2f
    const val MAX_MOUSE_SCROLL_SPEED = 3.0f
    const val DEFAULT_MOUSE_SCROLL_SPEED = 1.0f
    const val MIN_MOUSE_DRAG_HOLD_MS = 150L
    const val MAX_MOUSE_DRAG_HOLD_MS = 1500L
    const val DEFAULT_MOUSE_DRAG_HOLD_MS = 350L
    const val MIN_MOUSE_DOUBLE_CLICK_MS = 120L
    const val MAX_MOUSE_DOUBLE_CLICK_MS = 720L
    const val DEFAULT_MOUSE_DOUBLE_CLICK_MS = 320L
    const val DEFAULT_LANGUAGE = KeyboardLanguages.ENGLISH

    /** Keyboard language preset. Unknown values fall back to English. */
    fun normalizeLanguage(raw: String?): String = KeyboardLanguages.normalize(raw)

    /** Controller cursor speed multiplier, clamped to 0.2..3.0. */
    fun cursorSensitivity(raw: Float): Float {
        if (raw.isNaN()) return DEFAULT_CURSOR_SENSITIVITY
        return raw.coerceIn(MIN_CURSOR_SENSITIVITY, MAX_CURSOR_SENSITIVITY)
    }

    /** Controller cursor size in dp, clamped to 16..96. */
    fun cursorSizeDp(raw: Float): Float {
        if (raw.isNaN()) return DEFAULT_CURSOR_SIZE_DP
        return raw.coerceIn(MIN_CURSOR_SIZE_DP, MAX_CURSOR_SIZE_DP)
    }

    /** Controller autoscroll speed multiplier, clamped to 0.2..3.0. */
    fun cursorScrollSpeed(raw: Float): Float {
        if (raw.isNaN()) return DEFAULT_CURSOR_SCROLL_SPEED
        return raw.coerceIn(MIN_CURSOR_SCROLL_SPEED, MAX_CURSOR_SCROLL_SPEED)
    }

    /** Mouse wheel scroll speed multiplier, clamped to 0.2..3.0. */
    fun mouseScrollSpeed(raw: Float): Float {
        if (raw.isNaN()) return DEFAULT_MOUSE_SCROLL_SPEED
        return raw.coerceIn(MIN_MOUSE_SCROLL_SPEED, MAX_MOUSE_SCROLL_SPEED)
    }

    /** Mouse drag hold time in ms, clamped to 150..1500. */
    fun mouseDragHoldMs(raw: Long): Long = raw.coerceIn(MIN_MOUSE_DRAG_HOLD_MS, MAX_MOUSE_DRAG_HOLD_MS)

    /** Double-click time window in ms, clamped to 120..720. */
    fun mouseDoubleClickMs(raw: Long): Long = raw.coerceIn(MIN_MOUSE_DOUBLE_CLICK_MS, MAX_MOUSE_DOUBLE_CLICK_MS)

    /** Floating panel position fraction, clamped to 0..1. */
    fun floatingFraction(raw: Float, default: Float): Float {
        if (raw.isNaN()) return default
        return raw.coerceIn(0f, 1f)
    }

    /** Only off, left and right are accepted; anything else turns one-handed mode off. */
    fun normalizeOneHanded(raw: String?): String =
        if (raw != null && raw in ONE_HANDED_MODES) raw else ONE_HANDED_OFF

    /** Top bar cycle: off, left thumb, right thumb, then off again. */
    fun nextOneHanded(raw: String?): String = when (normalizeOneHanded(raw)) {
        ONE_HANDED_OFF -> ONE_HANDED_LEFT
        ONE_HANDED_LEFT -> ONE_HANDED_RIGHT
        else -> ONE_HANDED_OFF
    }

    fun orientationFor(isLandscape: Boolean): ScreenOrientation =
        if (isLandscape) ScreenOrientation.LANDSCAPE else ScreenOrientation.PORTRAIT

    fun defaultRowHeightDp(orientation: ScreenOrientation): Float =
        if (orientation == ScreenOrientation.LANDSCAPE) DEFAULT_LANDSCAPE_ROW_HEIGHT_DP else DEFAULT_PORTRAIT_ROW_HEIGHT_DP

    fun rowHeightDp(raw: Float, orientation: ScreenOrientation): Float {
        if (raw.isNaN()) return defaultRowHeightDp(orientation)
        return raw.coerceIn(MIN_ROW_HEIGHT_DP, MAX_ROW_HEIGHT_DP)
    }

    fun splitGapDp(raw: Float): Float {
        if (raw.isNaN()) return DEFAULT_SPLIT_GAP_DP
        return raw.coerceIn(MIN_SPLIT_GAP_DP, MAX_SPLIT_GAP_DP)
    }

    fun soundVolume(raw: Float): Float {
        if (raw.isNaN()) return DEFAULT_SOUND_VOLUME
        return raw.coerceIn(0f, 1f)
    }

    fun hapticMs(raw: Long): Long = raw.coerceIn(0L, MAX_HAPTIC_MS)

    fun hapticMsFromPercent(percent: Int): Long {
        val p = percent.coerceIn(0, 100)
        return ((p * MAX_HAPTIC_MS + 50) / 100)
    }

    fun hapticPercentFromMs(ms: Long): Int {
        return ((hapticMs(ms) * 100 + MAX_HAPTIC_MS / 2) / MAX_HAPTIC_MS).toInt()
    }

    /** Portrait defaults to whole. Landscape defaults to split only on tablets. */
    fun defaultMode(orientation: ScreenOrientation, smallestWidthDp: Int): String {
        return if (orientation == ScreenOrientation.LANDSCAPE && smallestWidthDp >= TABLET_SMALLEST_WIDTH_DP) {
            LayoutConfig.MODE_SPLIT
        } else {
            LayoutConfig.MODE_WHOLE
        }
    }

    /** Controller mode button cycle: normal, split, floating, then normal again. */
    fun nextMode(raw: String?): String = when (raw) {
        LayoutConfig.MODE_WHOLE -> LayoutConfig.MODE_SPLIT
        LayoutConfig.MODE_SPLIT -> LayoutConfig.MODE_FLOATING
        LayoutConfig.MODE_FLOATING -> LayoutConfig.MODE_WHOLE
        else -> LayoutConfig.MODE_SPLIT
    }

    /** Accepts the known modes. Anything else falls back to the orientation default. */
    fun normalizeMode(raw: String?, orientation: ScreenOrientation, smallestWidthDp: Int): String {
        if (raw == LayoutConfig.MODE_WHOLE || raw == LayoutConfig.MODE_SPLIT || raw == LayoutConfig.MODE_FLOATING) return raw
        return defaultMode(orientation, smallestWidthDp)
    }

    fun normalizeOrientationSettings(
        settings: OrientationSettings,
        orientation: ScreenOrientation,
        smallestWidthDp: Int
    ): OrientationSettings = OrientationSettings(
        mode = normalizeMode(settings.mode, orientation, smallestWidthDp),
        rowHeightDp = rowHeightDp(settings.rowHeightDp, orientation),
        splitGapDp = splitGapDp(settings.splitGapDp),
        oneHanded = normalizeOneHanded(settings.oneHanded),
        floatingX = floatingFraction(settings.floatingX, DEFAULT_FLOATING_X),
        floatingY = floatingFraction(settings.floatingY, DEFAULT_FLOATING_Y)
    )
}

/** JSON map codec for custom key order, colors and sizes. Settings only. */
object KeyCustomizationCodec {
    private val LAYER_NAMES = mapOf(
        "letters" to Layer.LETTERS,
        "numbers" to Layer.NUMBERS,
        "symbols1" to Layer.SYMBOLS1,
        "symbols2" to Layer.SYMBOLS2,
        "emoji" to Layer.EMOJI
    )
    private val COLOR_PATTERN = Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")

    fun encode(customizations: KeyCustomizations): Map<String, Any?> {
        val clean = KeyCustomizationLimits.normalize(customizations)
        val layers = LinkedHashMap<String, Any?>()
        for ((name, layer) in LAYER_NAMES) {
            val customization = clean.layers[layer] ?: continue
            val obj = LinkedHashMap<String, Any?>()
            if (customization.order.isNotEmpty()) obj["order"] = customization.order
            if (customization.styles.isNotEmpty()) {
                val styles = LinkedHashMap<String, Any?>()
                for ((id, style) in customization.styles) {
                    val item = LinkedHashMap<String, Any?>()
                    style.colorArgb?.let { item["color"] = colorHex(it) }
                    if (style.sizeScale != KeyCustomizationLimits.DEFAULT_SIZE) item["size"] = style.sizeScale
                    style.imageName?.let { item["image"] = it }
                    if (style.imageScale != KeyCustomizationLimits.DEFAULT_IMAGE_SCALE) item["imageScale"] = style.imageScale
                    style.imageTint?.let { item["imageTint"] = colorHex(it) }
                    styles[id] = item
                }
                obj["styles"] = styles
            }
            if (customization.remaps.isNotEmpty()) {
                val remaps = LinkedHashMap<String, Any?>()
                for ((id, remap) in customization.remaps) {
                    val item = LinkedHashMap<String, Any?>()
                    remap.label?.let { item["label"] = it }
                    remap.code?.let { item["code"] = it }
                    remap.action?.let { item["action"] = it }
                    remaps[id] = item
                }
                obj["remaps"] = remaps
            }
            if (obj.isNotEmpty()) layers[name] = obj
        }
        return linkedMapOf("layers" to layers)
    }

    fun decode(value: Any?): KeyCustomizations {
        val root = value as? Map<*, *> ?: return KeyCustomizations()
        val layersObj = root["layers"] as? Map<*, *> ?: return KeyCustomizations()
        val layers = LinkedHashMap<Layer, LayerCustomization>()
        for ((name, layerValue) in layersObj) {
            val layer = LAYER_NAMES[name as? String] ?: continue
            val obj = layerValue as? Map<*, *> ?: continue
            val order = (obj["order"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            val styles = LinkedHashMap<String, KeyStyle>()
            val stylesObj = obj["styles"] as? Map<*, *>
            if (stylesObj != null) {
                for ((keyId, styleValue) in stylesObj) {
                    val id = keyId as? String ?: continue
                    val styleObj = styleValue as? Map<*, *> ?: continue
                    val color = parseColor(styleObj["color"] as? String)
                    val size = (styleObj["size"] as? Double)?.toFloat() ?: KeyCustomizationLimits.DEFAULT_SIZE
                    val image = KeyCustomizationLimits.imageName(styleObj["image"] as? String)
                    val imageScale = (styleObj["imageScale"] as? Double)?.toFloat()
                        ?: KeyCustomizationLimits.DEFAULT_IMAGE_SCALE
                    val imageTint = parseColor(styleObj["imageTint"] as? String)
                    styles[id] = KeyStyle(color, size, image, imageScale, imageTint)
                }
            }
            val remaps = LinkedHashMap<String, KeyRemap>()
            val remapsObj = obj["remaps"] as? Map<*, *>
            if (remapsObj != null) {
                for ((keyId, remapValue) in remapsObj) {
                    val id = keyId as? String ?: continue
                    val remapObj = remapValue as? Map<*, *> ?: continue
                    val remap = KeyRemap(
                        remapObj["label"] as? String,
                        remapObj["code"] as? String,
                        remapObj["action"] as? String
                    )
                    KeyCustomizationLimits.normalize(remap)?.let { remaps[id] = it }
                }
            }
            val clean = KeyCustomizationLimits.normalize(LayerCustomization(order, styles, remaps))
            if (clean.order.isNotEmpty() || clean.styles.isNotEmpty() || clean.remaps.isNotEmpty()) {
                layers[layer] = clean
            }
        }
        return KeyCustomizations(layers)
    }

    private fun colorHex(color: Int): String {
        val full = color or 0xFF000000.toInt()
        return "#" + Integer.toHexString(full).padStart(8, '0').uppercase()
    }

    private fun parseColor(text: String?): Int? {
        val s = text ?: return null
        if (!COLOR_PATTERN.matches(s)) return null
        val hex = s.substring(1)
        val parsed = hex.toLongOrNull(16) ?: return null
        return if (hex.length == 6) (0xFF000000L or parsed).toInt() else parsed.toInt()
    }
}

/** Plain-text settings backup. It holds settings only, never typed text. */
object SettingsBackup {
    const val VERSION = 1
    private const val MAX_BYTES = 2 * 1024 * 1024
    const val MAX_CURSOR_IMAGE_BYTES = 256 * 1024
    val CURSOR_SLOTS = listOf("main", "pointer", "loading", "scroll")
    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    )
    private val CUSTOM_THEME_ID = Regex("^custom_[a-z0-9_]{1,24}$")

    data class Backup(
        val shared: KeyboardSettings,
        val portrait: OrientationSettings,
        val landscape: OrientationSettings,
        val activePackId: String?,
        val keyCustomizations: KeyCustomizations = KeyCustomizations(),
        val controllerBindings: ControllerBindings? = null,
        /** Custom cursor PNG files per slot, or null in old backups that have no such field. */
        val cursorImages: Map<String, ByteArray>? = null,
        /** Remappable Meta + Alt shortcut keys, or null in old backups. */
        val hardwareShortcuts: Map<HardwareShortcut, Int>? = null
    )

    fun encode(
        shared: KeyboardSettings,
        portrait: OrientationSettings,
        landscape: OrientationSettings,
        activePackId: String?,
        keyCustomizations: KeyCustomizations = KeyCustomizations(),
        controllerBindings: ControllerBindings = ControllerBindings.defaults(),
        cursorImages: Map<String, ByteArray> = emptyMap(),
        hardwareShortcuts: Map<HardwareShortcut, Int> = HardwareShortcut.defaults
    ): String {
        val root = LinkedHashMap<String, Any?>()
        root["version"] = VERSION
        root["theme"] = shared.themeId
        root["soundVolume"] = shared.soundVolume
        root["hapticMs"] = shared.hapticMs
        root["soundEnabled"] = shared.soundEnabled
        root["hapticsEnabled"] = shared.hapticsEnabled
        root["suggestionsEnabled"] = shared.suggestionsEnabled
        root["numberRowEnabled"] = shared.numberRowEnabled
        root["tabKeyEnabled"] = shared.tabKeyEnabled
        root["surfaceStyle"] = shared.surfaceStyle
        root["keyFontId"] = shared.keyFontId
        root["spaceSeekEnabled"] = shared.spaceSeekEnabled
        root["hardwareSoundEnabled"] = shared.hardwareSoundEnabled
        root["showHardwareKeys"] = shared.showHardwareKeys
        root["floatingButtonEnabled"] = shared.floatingButtonEnabled
        root["controllerHintsEnabled"] = shared.controllerHintsEnabled
        root["cursorSensitivity"] = shared.cursorSensitivity
        root["cursorSizeDp"] = shared.cursorSizeDp
        root["cursorScrollSpeed"] = shared.cursorScrollSpeed
        root["mouseLeftEnabled"] = shared.mouseLeftEnabled
        root["mouseRightEnabled"] = shared.mouseRightEnabled
        root["mouseWheelEnabled"] = shared.mouseWheelEnabled
        root["mouseRightMenu"] = shared.mouseRightMenu
        root["mouseDoubleEnabled"] = shared.mouseDoubleEnabled
        root["cursorLeftStick"] = shared.cursorLeftStick
        root["cursorDpadScroll"] = shared.cursorDpadScroll
        root["mouseScrollSpeed"] = shared.mouseScrollSpeed
        root["mouseScrollInverted"] = shared.mouseScrollInverted
        root["mouseButtonsSwapped"] = shared.mouseButtonsSwapped
        root["mouseSideBackEnabled"] = shared.mouseSideBackEnabled
        root["mouseSideForwardEnabled"] = shared.mouseSideForwardEnabled
        root["mouseDragHoldMs"] = shared.mouseDragHoldMs
        root["mouseDoubleClickMs"] = shared.mouseDoubleClickMs
        root["keyboardLanguage"] = shared.keyboardLanguage
        root["autoWordSelection"] = shared.autoWordSelection
        root["grammarHighlightEnabled"] = shared.grammarHighlightEnabled
        root["spellingHighlightEnabled"] = shared.spellingHighlightEnabled
        root["clipboardHistoryEnabled"] = shared.clipboardHistoryEnabled
        root["clearClipboardOnLock"] = shared.clearClipboardOnLock
        root["japaneseKanaLayout"] = shared.japaneseKanaLayout
        root["legendColor"] = shared.legendColor?.let { colorHex(it) }
        root["activePack"] = activePackId
        root["portrait"] = orientationMap(portrait)
        root["landscape"] = orientationMap(landscape)
        root["keyCustomizations"] = KeyCustomizationCodec.encode(keyCustomizations)
        root["controllerBindings"] = bindingsMap(controllerBindings)
        root["cursorImages"] = cursorImagesMap(cursorImages)
        root["hardwareShortcuts"] = shortcutsMap(hardwareShortcuts)
        return Json.write(root)
    }

    /** Hardware shortcut keys per action. Bad keys fall back to the defaults. */
    private fun shortcutsMap(shortcuts: Map<HardwareShortcut, Int>): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        for (action in HardwareShortcut.entries) {
            val key = shortcuts[action]?.takeIf { HardwareShortcut.isBindableKey(it) } ?: action.defaultKeyCode
            out[action.prefKey] = key
        }
        return out
    }

    /** Reads saved hardware shortcut keys. Null when the backup has no such field. */
    private fun decodeShortcuts(value: Any?): Map<HardwareShortcut, Int>? {
        val obj = value as? Map<*, *> ?: return null
        val byPref = HardwareShortcut.entries.associateBy { it.prefKey }
        val parsed = LinkedHashMap<HardwareShortcut, Int>()
        for ((rawKey, rawCode) in obj) {
            val name = rawKey as? String ?: continue
            val action = byPref[name] ?: continue
            val code = (rawCode as? Double)?.toInt() ?: continue
            if (!HardwareShortcut.isBindableKey(code)) continue
            parsed[action] = code
        }
        if (parsed.isEmpty()) return null
        val out = LinkedHashMap<HardwareShortcut, Int>()
        for (action in HardwareShortcut.entries) {
            out[action] = parsed[action] ?: action.defaultKeyCode
        }
        return out
    }

    /** Custom cursor PNG files as Base64 text. Bad slots and non-PNG data are skipped. */
    private fun cursorImagesMap(images: Map<String, ByteArray>): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        for (slot in CURSOR_SLOTS) {
            val bytes = images[slot] ?: continue
            if (bytes.isEmpty() || bytes.size > MAX_CURSOR_IMAGE_BYTES || !isPng(bytes)) continue
            out[slot] = Base64.getEncoder().encodeToString(bytes)
        }
        return out
    }

    /** Reads custom cursor PNG files. Null when the backup has no cursorImages field. */
    private fun decodeCursorImages(value: Any?): Map<String, ByteArray>? {
        val obj = value as? Map<*, *> ?: return null
        val out = LinkedHashMap<String, ByteArray>()
        for (slot in CURSOR_SLOTS) {
            val raw = obj[slot] as? String ?: continue
            val bytes = try {
                Base64.getDecoder().decode(raw)
            } catch (_: Exception) {
                continue
            }
            if (bytes.isEmpty() || bytes.size > MAX_CURSOR_IMAGE_BYTES || !isPng(bytes)) continue
            out[slot] = bytes
        }
        return out
    }

    private fun isPng(bytes: ByteArray): Boolean {
        if (bytes.size < PNG_SIGNATURE.size) return false
        for (i in PNG_SIGNATURE.indices) {
            if (bytes[i] != PNG_SIGNATURE[i]) return false
        }
        return true
    }

    private fun bindingsMap(bindings: ControllerBindings): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        for (action in ControllerAction.entries) {
            val chord = bindings.chord(action)
            out[action.prefKey] = listOf(chord.first, chord.second)
        }
        return out
    }

    /** Reads saved controller bindings. Missing actions keep their defaults. */
    private fun decodeBindings(value: Any?): ControllerBindings? {
        val obj = value as? Map<*, *> ?: return null
        val byPref = ControllerAction.entries.associateBy { it.prefKey }
        val parsed = LinkedHashMap<ControllerAction, ControllerChord>()
        for ((rawKey, rawChord) in obj) {
            val key = rawKey as? String ?: continue
            val action = byPref[key] ?: continue
            val pair = rawChord as? List<*> ?: continue
            val first = (pair.getOrNull(0) as? Double)?.toInt() ?: 0
            val second = (pair.getOrNull(1) as? Double)?.toInt() ?: 0
            if (first < 0 || second < 0 || first > 300 || second > 300) continue
            parsed[action] = if (first <= 0) ControllerChord.NONE else ControllerChord.combo(first, second)
        }
        if (parsed.isEmpty()) return null
        val merged = LinkedHashMap<ControllerAction, ControllerChord>()
        for (action in ControllerAction.entries) {
            merged[action] = parsed[action] ?: ControllerAction.defaults[action] ?: ControllerChord.NONE
        }
        val bindings = ControllerBindings(merged)
        return if (bindings.isValid()) bindings else null
    }

    private fun colorHex(color: Int): String {
        val full = color or 0xFF000000.toInt()
        return "#" + Integer.toHexString(full).padStart(8, '0').uppercase()
    }

    private fun orientationMap(s: OrientationSettings): Map<String, Any?> = linkedMapOf(
        "mode" to s.mode,
        "rowHeightDp" to s.rowHeightDp,
        "splitGapDp" to s.splitGapDp,
        "oneHanded" to s.oneHanded,
        "floatingX" to s.floatingX,
        "floatingY" to s.floatingY
    )

    /** Returns null for bad input; every value is clamped to the normal limits. */
    fun decode(text: String, smallestWidthDp: Int): Backup? {
        if (text.toByteArray(Charsets.UTF_8).size > MAX_BYTES) return null
        val root = try {
            Json.parse(text)
        } catch (_: JsonParseException) {
            return null
        }
        val obj = root as? Map<*, *> ?: return null
        val version = (obj["version"] as? Double)?.toInt() ?: return null
        if (version != VERSION) return null
        val rawThemeId = obj["theme"] as? String
        val themeId = BuiltinThemes.builtinOrNull(rawThemeId)?.id
            ?: rawThemeId?.takeIf { CUSTOM_THEME_ID.matches(it) }
            ?: BuiltinThemes.DEFAULT_ID
        val volume = SettingsLimits.soundVolume((obj["soundVolume"] as? Double)?.toFloat() ?: SettingsLimits.DEFAULT_SOUND_VOLUME)
        val hapticMs = SettingsLimits.hapticMs((obj["hapticMs"] as? Double)?.toLong() ?: SettingsLimits.DEFAULT_HAPTIC_MS)
        val soundEnabled = obj["soundEnabled"] as? Boolean ?: true
        val hapticsEnabled = obj["hapticsEnabled"] as? Boolean ?: true
        val suggestionsEnabled = obj["suggestionsEnabled"] as? Boolean ?: false
        val numberRowEnabled = obj["numberRowEnabled"] as? Boolean ?: false
        val tabKeyEnabled = obj["tabKeyEnabled"] as? Boolean ?: false
        val surfaceStyle = SettingsLimits.normalizeSurfaceStyle(obj["surfaceStyle"] as? String)
        val keyFontId = SettingsLimits.normalizeKeyFont(obj["keyFontId"] as? String)
        val spaceSeekEnabled = obj["spaceSeekEnabled"] as? Boolean ?: true
        val hardwareSoundEnabled = obj["hardwareSoundEnabled"] as? Boolean ?: true
        val showHardwareKeys = obj["showHardwareKeys"] as? Boolean ?: true
        val floatingButtonEnabled = obj["floatingButtonEnabled"] as? Boolean ?: true
        val controllerHintsEnabled = obj["controllerHintsEnabled"] as? Boolean ?: true
        val cursorSensitivity = SettingsLimits.cursorSensitivity(
            (obj["cursorSensitivity"] as? Double)?.toFloat() ?: SettingsLimits.DEFAULT_CURSOR_SENSITIVITY
        )
        val cursorSizeDp = SettingsLimits.cursorSizeDp(
            (obj["cursorSizeDp"] as? Double)?.toFloat() ?: SettingsLimits.DEFAULT_CURSOR_SIZE_DP
        )
        val cursorScrollSpeed = SettingsLimits.cursorScrollSpeed(
            (obj["cursorScrollSpeed"] as? Double)?.toFloat() ?: SettingsLimits.DEFAULT_CURSOR_SCROLL_SPEED
        )
        val mouseLeftEnabled = obj["mouseLeftEnabled"] as? Boolean ?: true
        val mouseRightEnabled = obj["mouseRightEnabled"] as? Boolean ?: true
        val mouseWheelEnabled = obj["mouseWheelEnabled"] as? Boolean ?: true
        val mouseRightMenu = obj["mouseRightMenu"] as? Boolean ?: false
        val mouseDoubleEnabled = obj["mouseDoubleEnabled"] as? Boolean ?: true
        val cursorLeftStick = obj["cursorLeftStick"] as? Boolean ?: false
        val cursorDpadScroll = obj["cursorDpadScroll"] as? Boolean ?: true
        val mouseScrollSpeed = SettingsLimits.mouseScrollSpeed(
            (obj["mouseScrollSpeed"] as? Double)?.toFloat() ?: SettingsLimits.DEFAULT_MOUSE_SCROLL_SPEED
        )
        val mouseScrollInverted = obj["mouseScrollInverted"] as? Boolean ?: false
        val mouseButtonsSwapped = obj["mouseButtonsSwapped"] as? Boolean ?: false
        val mouseSideBackEnabled = obj["mouseSideBackEnabled"] as? Boolean ?: true
        val mouseSideForwardEnabled = obj["mouseSideForwardEnabled"] as? Boolean ?: true
        val mouseDragHoldMs = SettingsLimits.mouseDragHoldMs(
            (obj["mouseDragHoldMs"] as? Double)?.toLong() ?: SettingsLimits.DEFAULT_MOUSE_DRAG_HOLD_MS
        )
        val mouseDoubleClickMs = SettingsLimits.mouseDoubleClickMs(
            (obj["mouseDoubleClickMs"] as? Double)?.toLong() ?: SettingsLimits.DEFAULT_MOUSE_DOUBLE_CLICK_MS
        )
        val keyboardLanguage = SettingsLimits.normalizeLanguage(obj["keyboardLanguage"] as? String)
        val autoWordSelection = obj["autoWordSelection"] as? Boolean ?: false
        val grammarHighlightEnabled = obj["grammarHighlightEnabled"] as? Boolean ?: false
        val spellingHighlightEnabled = obj["spellingHighlightEnabled"] as? Boolean ?: false
        val clipboardHistoryEnabled = obj["clipboardHistoryEnabled"] as? Boolean ?: true
        val clearClipboardOnLock = obj["clearClipboardOnLock"] as? Boolean ?: false
        val japaneseKanaLayout = obj["japaneseKanaLayout"] as? Boolean ?: false
        val legendColor = PackParser.parseColor(obj["legendColor"])?.let { it or 0xFF000000.toInt() }
        val packRaw = obj["activePack"] as? String
        val activePack = packRaw?.takeIf { Regex("^[a-z0-9_]{1,32}$").matches(it) }
        val shared = KeyboardSettings(
            themeId,
            volume,
            hapticMs,
            soundEnabled,
            hapticsEnabled,
            suggestionsEnabled,
            numberRowEnabled,
            legendColor,
            tabKeyEnabled,
            surfaceStyle,
            keyFontId,
            spaceSeekEnabled,
            hardwareSoundEnabled,
            showHardwareKeys,
            floatingButtonEnabled,
            controllerHintsEnabled,
            cursorSensitivity,
            cursorSizeDp,
            cursorScrollSpeed,
            mouseLeftEnabled,
            mouseRightEnabled,
            mouseWheelEnabled,
            mouseRightMenu,
            mouseDoubleEnabled,
            cursorLeftStick,
            cursorDpadScroll,
            mouseScrollSpeed,
            mouseScrollInverted,
            mouseButtonsSwapped,
            mouseSideBackEnabled,
            mouseSideForwardEnabled,
            mouseDragHoldMs,
            mouseDoubleClickMs,
            keyboardLanguage,
            autoWordSelection,
            grammarHighlightEnabled,
            spellingHighlightEnabled,
            clipboardHistoryEnabled,
            clearClipboardOnLock,
            japaneseKanaLayout
        )
        val portrait = decodeOrientation(obj["portrait"], ScreenOrientation.PORTRAIT, smallestWidthDp)
            ?: OrientationSettings(
                mode = SettingsLimits.defaultMode(ScreenOrientation.PORTRAIT, smallestWidthDp),
                rowHeightDp = SettingsLimits.defaultRowHeightDp(ScreenOrientation.PORTRAIT),
                splitGapDp = SettingsLimits.DEFAULT_SPLIT_GAP_DP
            )
        val landscape = decodeOrientation(obj["landscape"], ScreenOrientation.LANDSCAPE, smallestWidthDp)
            ?: OrientationSettings(
                mode = SettingsLimits.defaultMode(ScreenOrientation.LANDSCAPE, smallestWidthDp),
                rowHeightDp = SettingsLimits.defaultRowHeightDp(ScreenOrientation.LANDSCAPE),
                splitGapDp = SettingsLimits.DEFAULT_SPLIT_GAP_DP
            )
        val keyCustomizations = KeyCustomizationCodec.decode(obj["keyCustomizations"])
        val controllerBindings = decodeBindings(obj["controllerBindings"])
        val cursorImages = decodeCursorImages(obj["cursorImages"])
        val hardwareShortcuts = decodeShortcuts(obj["hardwareShortcuts"])
        return Backup(shared, portrait, landscape, activePack, keyCustomizations, controllerBindings, cursorImages, hardwareShortcuts)
    }

    private fun decodeOrientation(value: Any?, orientation: ScreenOrientation, smallestWidthDp: Int): OrientationSettings? {
        val obj = value as? Map<*, *> ?: return null
        val raw = OrientationSettings(
            mode = obj["mode"] as? String ?: "",
            rowHeightDp = (obj["rowHeightDp"] as? Double)?.toFloat() ?: SettingsLimits.defaultRowHeightDp(orientation),
            splitGapDp = (obj["splitGapDp"] as? Double)?.toFloat() ?: SettingsLimits.DEFAULT_SPLIT_GAP_DP,
            oneHanded = SettingsLimits.normalizeOneHanded(obj["oneHanded"] as? String),
            floatingX = (obj["floatingX"] as? Double)?.toFloat() ?: SettingsLimits.DEFAULT_FLOATING_X,
            floatingY = (obj["floatingY"] as? Double)?.toFloat() ?: SettingsLimits.DEFAULT_FLOATING_Y
        )
        return SettingsLimits.normalizeOrientationSettings(raw, orientation, smallestWidthDp)
    }
}
