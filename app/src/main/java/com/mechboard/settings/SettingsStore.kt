package com.mechboard.settings

import android.content.Context
import android.content.res.Configuration
import com.mechboard.layout.KeyCustomizations
import com.mechboard.pack.Json
import com.mechboard.render.BuiltinThemes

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

    fun keyboardSettings(): KeyboardSettings = KeyboardSettings(
        themeId = BuiltinThemes.byId(prefs.getString(KEY_THEME, null)).id,
        soundVolume = SettingsLimits.soundVolume(readFloat(KEY_SOUND_VOLUME, SettingsLimits.DEFAULT_SOUND_VOLUME)),
        hapticMs = SettingsLimits.hapticMs(readInt(KEY_HAPTIC_MS, SettingsLimits.DEFAULT_HAPTIC_MS.toInt()).toLong()),
        soundEnabled = readBool(KEY_SOUND_ENABLED, true),
        hapticsEnabled = readBool(KEY_HAPTICS_ENABLED, true),
        suggestionsEnabled = readBool(KEY_SUGGESTIONS_ENABLED, false),
        numberRowEnabled = readBool(KEY_NUMBER_ROW_ENABLED, false)
    )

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
        keyCustomizations()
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
            .apply()
        saveOrientationSettings(ScreenOrientation.PORTRAIT, backup.portrait)
        saveOrientationSettings(ScreenOrientation.LANDSCAPE, backup.landscape)
        saveActivePack(backup.activePackId)
        saveKeyCustomizations(backup.keyCustomizations)
        return true
    }

    fun saveTheme(themeId: String) {
        prefs.edit().putString(KEY_THEME, BuiltinThemes.byId(themeId).id).apply()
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

    /** Number row above the letters. A setting only; no typed text is stored. */
    fun saveNumberRowEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NUMBER_ROW_ENABLED, enabled).apply()
    }

    /** Custom key order, colors and sizes. No typed text is stored. */
    fun keyCustomizations(): KeyCustomizations {
        val raw = readString(KEY_KEY_CUSTOMIZATIONS) ?: return KeyCustomizations()
        return try {
            KeyCustomizationCodec.decode(Json.parse(raw))
        } catch (_: Exception) {
            KeyCustomizations()
        }
    }

    fun saveKeyCustomizations(customizations: KeyCustomizations) {
        val clean = com.mechboard.layout.KeyCustomizationLimits.normalize(customizations)
        prefs.edit().putString(KEY_KEY_CUSTOMIZATIONS, Json.write(KeyCustomizationCodec.encode(clean))).apply()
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
    }
}
