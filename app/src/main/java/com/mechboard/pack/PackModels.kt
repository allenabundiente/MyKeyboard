package com.mechboard.pack

import com.mechboard.layout.BuiltinLayouts
import com.mechboard.layout.KeyAction
import com.mechboard.layout.KeySpec
import com.mechboard.layout.Layer
import com.mechboard.layout.LayerSpec
import com.mechboard.layout.LayoutConfig
import com.mechboard.layout.Limits
import com.mechboard.layout.RowSpec
import com.mechboard.render.BuiltinThemes
import com.mechboard.render.KeyColors
import com.mechboard.render.ThemePalette

/** A valid, fully checked pack. Packs are data only: layouts, colors and sound names. */
data class PackInfo(
    val id: String,
    val name: String,
    val version: Int,
    val layout: LayoutConfig,
    val theme: ThemePalette?,
    val sounds: Map<String, String>
)

sealed interface PackResult {
    data class Ok(val pack: PackInfo) : PackResult
    data class Error(val message: String) : PackResult
}

/**
 * Reads pack.json, optional theme.json and optional sounds.json.
 * Every value is checked and clamped. Any bad layout value rejects the pack, so the
 * caller can fall back to the built-in default. A bad theme or sound mapping is ignored.
 */
object PackParser {
    const val PACK_FILE = "pack.json"
    const val THEME_FILE = "theme.json"
    const val SOUNDS_FILE = "sounds.json"
    const val MAX_JSON_BYTES = 256 * 1024

    private val ID_PATTERN = Regex("^[a-z0-9_]{1,32}$")
    private val KEY_ID_PATTERN = Regex("^[A-Za-z0-9_]{1,32}$")
    private val SOUND_PATH_PATTERN = Regex("^sounds/[A-Za-z0-9_]{1,32}\\.(wav|ogg)$")
    private val COLOR_PATTERN = Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")
    private val CATEGORIES = setOf("alpha", "modifier", "accent", "space")
    private val LAYER_NAMES = mapOf(
        "letters" to Layer.LETTERS,
        "numbers" to Layer.NUMBERS,
        "symbols1" to Layer.SYMBOLS1,
        "symbols2" to Layer.SYMBOLS2
    )
    private val SOUND_CATEGORIES = setOf("alpha", "modifier", "accent", "space")

    fun parse(files: Map<String, ByteArray>): PackResult {
        val packBytes = files[PACK_FILE] ?: return PackResult.Error("Pack has no pack.json")
        if (packBytes.size > MAX_JSON_BYTES) return PackResult.Error("pack.json is too big")
        val themeText = files[THEME_FILE]?.let {
            if (it.size > MAX_JSON_BYTES) return PackResult.Error("theme.json is too big")
            it.decodeToString()
        }
        val soundsText = files[SOUNDS_FILE]?.let {
            if (it.size > MAX_JSON_BYTES) return PackResult.Error("sounds.json is too big")
            it.decodeToString()
        }
        return parseText(packBytes.decodeToString(), themeText, soundsText, files.keys)
    }

    fun parseText(
        packText: String,
        themeText: String? = null,
        soundsText: String? = null,
        availableFiles: Set<String> = emptySet()
    ): PackResult {
        if (packText.toByteArray(Charsets.UTF_8).size > MAX_JSON_BYTES) return PackResult.Error("pack.json is too big")
        val root = try {
            Json.parse(packText)
        } catch (e: JsonParseException) {
            return PackResult.Error("pack.json is not valid JSON: ${e.message}")
        }
        val pack = try {
            parsePack(root)
        } catch (e: PackError) {
            return PackResult.Error(e.message ?: "Invalid pack")
        }
        val theme = themeText?.let { parseTheme(it, pack.id) }
        val sounds = soundsText?.let { parseSounds(it, availableFiles) } ?: emptyMap()
        return PackResult.Ok(pack.copy(theme = theme, sounds = sounds))
    }

    private class PackError(message: String) : Exception(message)

    private fun fail(message: String): Nothing = throw PackError(message)

    @Suppress("UNCHECKED_CAST")
    private fun asObject(value: Any?, what: String): Map<String, Any?> =
        value as? Map<String, Any?> ?: fail("$what must be a JSON object")

    private fun parsePack(rootAny: Any?): PackInfo {
        val root = asObject(rootAny, "Pack root")
        val id = root["id"] as? String ?: fail("Pack id is missing")
        if (!ID_PATTERN.matches(id)) fail("Pack id must be 1 to 32 lowercase letters, digits or _")
        val rawName = (root["name"] as? String)?.trim() ?: fail("Pack name is missing")
        if (rawName.isEmpty() || rawName.length > 48) fail("Pack name must be 1 to 48 characters")
        val version = intOrNull(root["version"]) ?: 1
        if (version < 1 || version > 1_000_000) fail("Pack version is out of range")

        val layoutObj = asObject(root["layout"], "layout")
        val layersObj = asObject(layoutObj["layers"], "layout.layers")
        val layers = BuiltinLayouts.defaultConfig.layers.toMutableMap()
        var anyLayer = false
        for ((name, layerValue) in layersObj) {
            val layer = LAYER_NAMES[name] ?: continue
            layers[layer] = parseLayer(layerValue, name)
            anyLayer = true
        }
        if (!anyLayer || !layersObj.containsKey("letters")) fail("Pack layout needs a letters layer")

        val defaultConfig = BuiltinLayouts.defaultConfig
        val config = LayoutConfig(
            id = "pack_$id",
            mode = LayoutConfig.MODE_WHOLE,
            splitGapDp = Limits.splitGapDp(floatOr(layoutObj["splitGapDp"], defaultConfig.splitGapDp)),
            rowGapDp = Limits.rowGapDp(floatOr(layoutObj["rowGapDp"], defaultConfig.rowGapDp)),
            keyGapDp = Limits.keyGapDp(floatOr(layoutObj["keyGapDp"], defaultConfig.keyGapDp)),
            layers = layers
        )
        return PackInfo(
            id = id,
            name = rawName,
            version = version,
            layout = config,
            theme = null,
            sounds = emptyMap()
        )
    }

    private fun parseLayer(value: Any?, layerName: String): LayerSpec {
        val obj = asObject(value, "Layer $layerName")
        val rowsAny = obj["rows"] as? List<*> ?: fail("Layer $layerName needs a rows array")
        if (rowsAny.isEmpty() || rowsAny.size > 8) fail("Layer $layerName must have 1 to 8 rows")
        val rows = ArrayList<RowSpec>(rowsAny.size)
        val seenIds = HashSet<String>()
        for ((rowIndex, rowAny) in rowsAny.withIndex()) {
            val rowObj = asObject(rowAny, "$layerName row ${rowIndex + 1}")
            val keysAny = rowObj["keys"] as? List<*> ?: fail("$layerName row ${rowIndex + 1} needs keys")
            if (keysAny.isEmpty() || keysAny.size > 16) fail("$layerName row ${rowIndex + 1} must have 1 to 16 keys")
            val keys = ArrayList<KeySpec>(keysAny.size)
            for (keyAny in keysAny) {
                val key = parseKey(keyAny)
                if (!seenIds.add(key.id)) fail("Duplicate key id \"${key.id}\" in $layerName")
                keys.add(key)
            }
            val splitRaw = intOrNull(rowObj["splitIndex"])
            val splitIndex = if (splitRaw != null && splitRaw in 1 until keys.size) splitRaw else null
            rows.add(RowSpec(splitIndex, keys))
        }
        return LayerSpec(rows)
    }

    private fun parseKey(value: Any?): KeySpec {
        val obj = asObject(value, "Key")
        val id = obj["id"] as? String ?: fail("Key needs an id")
        if (!KEY_ID_PATTERN.matches(id)) fail("Key id \"$id\" has unsupported characters")
        val label = (obj["label"] as? String) ?: fail("Key \"$id\" needs a label")
        if (label.isEmpty() || label.length > 8) fail("Key \"$id\" label must be 1 to 8 characters")
        val actionName = (obj["action"] as? String) ?: "character"
        val action = KeyAction.values().firstOrNull { it.name.lowercase() == actionName.lowercase() }
            ?: fail("Key \"$id\" has unknown action \"$actionName\"")
        val category = (obj["category"] as? String)?.let { if (it in CATEGORIES) it else "alpha" } ?: "alpha"
        val weight = Limits.weight(floatOr(obj["weight"], 1f))

        val codeRaw = obj["code"]
        if (codeRaw != null && codeRaw !is String) fail("Key \"$id\" code must be text")
        val code = (codeRaw as? String)?.let {
            if (it.length > 8) fail("Key \"$id\" code is too long")
            it
        }
        val finalCode = when (action) {
            KeyAction.CHARACTER -> {
                if (code.isNullOrEmpty()) fail("Key \"$id\" needs a code")
                code
            }
            KeyAction.SPACE -> " "
            else -> code
        }
        val shiftRaw = obj["shiftCode"]
        if (shiftRaw != null && shiftRaw !is String) fail("Key \"$id\" shiftCode must be text")
        val shiftCode = (shiftRaw as? String)?.let {
            if (it.length > 4) fail("Key \"$id\" shiftCode is too long")
            it
        }
        val altCodes = ArrayList<String>()
        obj["altCodes"]?.let { altsAny ->
            val alts = altsAny as? List<*> ?: fail("Key \"$id\" altCodes must be an array")
            if (alts.size > 12) fail("Key \"$id\" has too many alternates")
            for (alt in alts) {
                val text = alt as? String ?: fail("Key \"$id\" alternates must be text")
                if (text.isEmpty() || text.length > 4) fail("Key \"$id\" alternate is not valid")
                altCodes.add(text)
            }
        }

        return KeySpec(
            id = id,
            label = label,
            code = finalCode,
            action = action,
            weight = weight,
            category = category,
            shiftCode = shiftCode,
            altCodes = altCodes
        )
    }

    @Suppress("UNCHECKED_CAST")
    fun parseTheme(themeText: String, packId: String): ThemePalette? {
        val root = try {
            Json.parse(themeText)
        } catch (_: JsonParseException) {
            return null
        }
        val obj = root as? Map<String, Any?> ?: return null
        val base = BuiltinThemes.cassette
        val categories = base.categories.toMutableMap()
        (obj["categories"] as? Map<String, Any?>)?.let { cats ->
            for ((name, value) in cats) {
                if (name !in CATEGORIES) continue
                val colors = parseColors(value) ?: continue
                categories[name] = colors
            }
        }
        val overrides = base.keyOverrides.toMutableMap()
        (obj["keyOverrides"] as? Map<String, Any?>)?.let { over ->
            var count = 0
            for ((keyId, value) in over) {
                if (count >= 32 || !KEY_ID_PATTERN.matches(keyId)) continue
                val colors = parseColors(value) ?: continue
                overrides[keyId] = colors
                count++
            }
        }
        val name = (obj["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() && it.length <= 48 } ?: "Pack theme"
        val defaults = ThemePalette()
        return ThemePalette(
            id = "pack_$packId",
            name = name,
            chassisBg = parseColor(obj["chassisBg"]) ?: base.chassisBg,
            chassisBorder = parseColor(obj["chassisBorder"]) ?: base.chassisBorder,
            chassisBorderWidthDp = clamp(floatOr(obj["borderWidthDp"], base.chassisBorderWidthDp), 0f, 6f),
            keyCornerRadiusDp = clamp(floatOr(obj["keyCornerRadiusDp"], base.keyCornerRadiusDp), 0f, 24f),
            pressTravelDp = clamp(floatOr(obj["pressTravelDp"], base.pressTravelDp), 0f, 10f),
            categories = categories,
            keyOverrides = overrides,
            shiftOneShot = parseColors(obj["shiftOneShot"]) ?: base.shiftOneShot,
            shiftCapsLock = parseColors(obj["shiftCapsLock"]) ?: base.shiftCapsLock,
            ledOneShot = parseColor(obj["ledOneShot"]) ?: defaults.ledOneShot,
            ledCapsLock = parseColor(obj["ledCapsLock"]) ?: defaults.ledCapsLock,
            borderStyle = (obj["borderStyle"] as? String)
                ?.lowercase()
                ?.takeIf { it in ThemePalette.BORDER_STYLES }
                ?: base.borderStyle,
            glassStyle = (obj["glassStyle"] as? String)
                ?.lowercase()
                ?.takeIf { it in ThemePalette.GLASS_STYLES }
                ?: base.glassStyle
        )
    }

    /** Parses a standalone theme JSON file and gives it [themeId]. Returns null when invalid. */
    fun parseThemeWithId(themeText: String, themeId: String): ThemePalette? {
        val parsed = parseTheme(themeText, "import") ?: return null
        return parsed.copy(id = themeId)
    }

    private fun parseColors(value: Any?): KeyColors? {
        val obj = value as? Map<*, *> ?: return null
        val face = parseColor(obj["face"]) ?: return null
        val skirt = parseColor(obj["skirt"]) ?: return null
        val text = parseColor(obj["text"]) ?: return null
        return KeyColors(face, skirt, text)
    }

    /** Accepts "#RRGGBB" (opaque) or "#AARRGGBB". */
    fun parseColor(value: Any?): Int? {
        val s = value as? String ?: return null
        if (!COLOR_PATTERN.matches(s)) return null
        val hex = s.substring(1)
        val parsed = hex.toLongOrNull(16) ?: return null
        return if (hex.length == 6) (0xFF000000L or parsed).toInt() else parsed.toInt()
    }

    private fun parseSounds(soundsText: String, availableFiles: Set<String>): Map<String, String> {
        val root = try {
            Json.parse(soundsText)
        } catch (_: JsonParseException) {
            return emptyMap()
        }
        val obj = root as? Map<*, *> ?: return emptyMap()
        val result = LinkedHashMap<String, String>()
        for ((key, value) in obj) {
            val category = key as? String ?: continue
            val path = value as? String ?: continue
            if (category !in SOUND_CATEGORIES) continue
            if (!SOUND_PATH_PATTERN.matches(path)) continue
            if (path !in availableFiles) continue
            result[category] = path
        }
        return result
    }

    fun isSafeSoundPath(path: String): Boolean = SOUND_PATH_PATTERN.matches(path)

    private fun intOrNull(value: Any?): Int? {
        val d = value as? Double ?: return null
        if (!d.isFinite() || d != Math.floor(d) || d < Int.MIN_VALUE || d > Int.MAX_VALUE) return null
        return d.toInt()
    }

    private fun floatOr(value: Any?, default: Float): Float {
        val d = value as? Double ?: return default
        if (!d.isFinite()) return default
        return d.toFloat()
    }

    private fun clamp(value: Float, min: Float, max: Float): Float {
        if (value.isNaN()) return min
        return value.coerceIn(min, max)
    }
}
