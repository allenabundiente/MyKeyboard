package com.mechboard.layout

/** Keyboard layers. Symbol pages are reachable from the number page. */
enum class Layer { LETTERS, NUMBERS, SYMBOLS1, SYMBOLS2, EMOJI }

/** The kind of text field, used to pick a fitting layout. */
enum class FieldProfile { TEXT, NUMBER, PHONE, EMAIL, URL, PASSWORD }

/** What a key does when it is pressed. Packs cannot define new actions. */
enum class KeyAction {
    CHARACTER,
    SPACE,
    SHIFT,
    BACKSPACE,
    ENTER,
    LAYER_LETTERS,
    LAYER_NUMBERS,
    LAYER_SYMBOLS1,
    LAYER_SYMBOLS2,
    EMOJI,
    PASTE,
    CTRL,
    TAB
}

/**
 * One key. Packs describe keys with data only.
 * [code] is the text committed for CHARACTER keys (and " " for SPACE).
 * [altCodes] are long-press alternates (accents, ñ, ...).
 */
data class KeySpec(
    val id: String,
    val label: String,
    val code: String? = null,
    val action: KeyAction = KeyAction.CHARACTER,
    val weight: Float = 1f,
    val category: String = "alpha",
    val shiftCode: String? = null,
    val altCodes: List<String> = emptyList(),
    /** User color override, or null to use the theme color. */
    val customColor: Int? = null,
    /** File name of a user image in files/key_images, or null for a text label. */
    val customImage: String? = null,
    /** Drawn image size scale, 0.4 until 1.6. */
    val customImageScale: Float = 1f,
    /** Optional custom image tint color, or null for the original image colors. */
    val customImageTint: Int? = null
)

/**
 * One row. [splitIndex] is the index of the first key on the right half in split mode.
 * It is ignored in whole mode and when it is out of range (1 until keys.size).
 */
data class RowSpec(val splitIndex: Int?, val keys: List<KeySpec>)

data class LayerSpec(val rows: List<RowSpec>)

data class LayoutConfig(
    val id: String,
    val mode: String = MODE_WHOLE,
    val splitGapDp: Float = 64f,
    val rowGapDp: Float = 6f,
    val keyGapDp: Float = 5f,
    val layers: Map<Layer, LayerSpec>
) {
    fun layer(layer: Layer): LayerSpec = layers[layer] ?: layers.getValue(Layer.LETTERS)

    companion object {
        const val MODE_WHOLE = "whole"
        const val MODE_SPLIT = "split"
        const val MODE_FLOATING = "floating"
    }
}

/** Value clamping. Every number that comes from data passes through here. */
object Limits {
    const val MIN_WEIGHT = 0.4f
    const val MAX_WEIGHT = 6.0f
    const val MIN_SPLIT_GAP_DP = 0f
    const val MAX_SPLIT_GAP_DP = 160f
    const val MIN_ROW_GAP_DP = 0f
    const val MAX_ROW_GAP_DP = 24f
    const val MIN_KEY_GAP_DP = 0f
    const val MAX_KEY_GAP_DP = 20f

    fun weight(raw: Float): Float {
        if (raw.isNaN()) return 1f
        return raw.coerceIn(MIN_WEIGHT, MAX_WEIGHT)
    }

    fun splitGapDp(raw: Float): Float {
        if (raw.isNaN()) return 64f
        return raw.coerceIn(MIN_SPLIT_GAP_DP, MAX_SPLIT_GAP_DP)
    }

    fun rowGapDp(raw: Float): Float {
        if (raw.isNaN()) return 6f
        return raw.coerceIn(MIN_ROW_GAP_DP, MAX_ROW_GAP_DP)
    }

    fun keyGapDp(raw: Float): Float {
        if (raw.isNaN()) return 5f
        return raw.coerceIn(MIN_KEY_GAP_DP, MAX_KEY_GAP_DP)
    }
}
