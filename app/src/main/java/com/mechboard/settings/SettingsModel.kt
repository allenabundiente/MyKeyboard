package com.mechboard.settings

import com.mechboard.layout.LayoutConfig
import com.mechboard.pack.Json
import com.mechboard.pack.JsonParseException
import com.mechboard.render.BuiltinThemes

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
    val numberRowEnabled: Boolean = false
)

/** Clamping and defaults for every setting. Pure Kotlin, JVM-testable. */
object SettingsLimits {
    const val MIN_ROW_HEIGHT_DP = 40f
    const val MAX_ROW_HEIGHT_DP = 80f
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

    /** Floating panel position fraction, clamped to 0..1. */
    fun floatingFraction(raw: Float, default: Float): Float {
        if (raw.isNaN()) return default
        return raw.coerceIn(0f, 1f)
    }

    /** Only off, left and right are accepted; anything else turns one-handed mode off. */
    fun normalizeOneHanded(raw: String?): String =
        if (raw != null && raw in ONE_HANDED_MODES) raw else ONE_HANDED_OFF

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

/** Plain-text settings backup. It holds settings only, never typed text. */
object SettingsBackup {
    const val VERSION = 1
    private const val MAX_BYTES = 64 * 1024

    data class Backup(
        val shared: KeyboardSettings,
        val portrait: OrientationSettings,
        val landscape: OrientationSettings,
        val activePackId: String?
    )

    fun encode(
        shared: KeyboardSettings,
        portrait: OrientationSettings,
        landscape: OrientationSettings,
        activePackId: String?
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
        root["activePack"] = activePackId
        root["portrait"] = orientationMap(portrait)
        root["landscape"] = orientationMap(landscape)
        return Json.write(root)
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
        val themeId = BuiltinThemes.byId(obj["theme"] as? String).id
        val volume = SettingsLimits.soundVolume((obj["soundVolume"] as? Double)?.toFloat() ?: SettingsLimits.DEFAULT_SOUND_VOLUME)
        val hapticMs = SettingsLimits.hapticMs((obj["hapticMs"] as? Double)?.toLong() ?: SettingsLimits.DEFAULT_HAPTIC_MS)
        val soundEnabled = obj["soundEnabled"] as? Boolean ?: true
        val hapticsEnabled = obj["hapticsEnabled"] as? Boolean ?: true
        val suggestionsEnabled = obj["suggestionsEnabled"] as? Boolean ?: false
        val numberRowEnabled = obj["numberRowEnabled"] as? Boolean ?: false
        val packRaw = obj["activePack"] as? String
        val activePack = packRaw?.takeIf { Regex("^[a-z0-9_]{1,32}$").matches(it) }
        val shared = KeyboardSettings(themeId, volume, hapticMs, soundEnabled, hapticsEnabled, suggestionsEnabled, numberRowEnabled)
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
        return Backup(shared, portrait, landscape, activePack)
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
