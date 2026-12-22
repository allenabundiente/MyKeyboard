package com.mechboard.settings

import com.mechboard.layout.LayoutConfig
import com.mechboard.render.BuiltinThemes

/** Screen orientation, used as the key for saved keyboard settings. */
enum class ScreenOrientation { PORTRAIT, LANDSCAPE }

/** Keyboard layout settings saved separately for each orientation. */
data class OrientationSettings(
    val mode: String,
    val rowHeightDp: Float,
    val splitGapDp: Float
)

/** Sound, haptic and theme settings shared by both orientations. */
data class KeyboardSettings(
    val themeId: String = BuiltinThemes.DEFAULT_ID,
    val soundVolume: Float = SettingsLimits.DEFAULT_SOUND_VOLUME,
    val hapticMs: Long = SettingsLimits.DEFAULT_HAPTIC_MS,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true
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

    /** Accepts only the two known modes. Anything else falls back to the orientation default. */
    fun normalizeMode(raw: String?, orientation: ScreenOrientation, smallestWidthDp: Int): String {
        if (raw == LayoutConfig.MODE_WHOLE || raw == LayoutConfig.MODE_SPLIT) return raw
        return defaultMode(orientation, smallestWidthDp)
    }

    fun normalizeOrientationSettings(
        settings: OrientationSettings,
        orientation: ScreenOrientation,
        smallestWidthDp: Int
    ): OrientationSettings = OrientationSettings(
        mode = normalizeMode(settings.mode, orientation, smallestWidthDp),
        rowHeightDp = rowHeightDp(settings.rowHeightDp, orientation),
        splitGapDp = splitGapDp(settings.splitGapDp)
    )
}
