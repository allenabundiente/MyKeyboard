package com.mechboard.layout

import kotlin.math.abs

/** User customization for one key: optional color, width scale and image label file. */
data class KeyStyle(
    val colorArgb: Int? = null,
    val sizeScale: Float = KeyCustomizationLimits.DEFAULT_SIZE,
    /** File name under files/key_images, or null for the normal text label. */
    val imageName: String? = null,
    /** Drawn image size relative to the key face, from 0.4 to 1.6. */
    val imageScale: Float = KeyCustomizationLimits.DEFAULT_IMAGE_SCALE,
    /** Tint color for the custom image, or null for the original colors. */
    val imageTint: Int? = null
)

/** Reassigns what a key types or does. Null fields keep the original value. */
data class KeyRemap(
    val label: String? = null,
    val code: String? = null,
    val action: String? = null
)

/**
 * Per-layer changes. [order] holds flat key ids in display order; row sizes and
 * split indexes stay the same. [styles] and [remaps] are keyed by key id, so they
 * follow the key when it moves.
 */
data class LayerCustomization(
    val order: List<String> = emptyList(),
    val styles: Map<String, KeyStyle> = emptyMap(),
    val remaps: Map<String, KeyRemap> = emptyMap()
)

data class KeyCustomizations(
    val layers: Map<Layer, LayerCustomization> = emptyMap()
) {
    fun layer(layer: Layer): LayerCustomization = layers[layer] ?: LayerCustomization()

    fun withLayer(layer: Layer, customization: LayerCustomization): KeyCustomizations {
        val clean = KeyCustomizationLimits.normalize(customization)
        val out = layers.toMutableMap()
        if (clean.order.isEmpty() && clean.styles.isEmpty() && clean.remaps.isEmpty()) {
            out.remove(layer)
        } else {
            out[layer] = clean
        }
        return KeyCustomizations(out)
    }

    fun isEmpty(): Boolean = layers.isEmpty()
}

object KeyCustomizationLimits {
    const val MIN_SIZE = 0.35f
    const val MAX_SIZE = 2.2f
    const val DEFAULT_SIZE = 1f
    const val MIN_IMAGE_SCALE = 0.4f
    const val MAX_IMAGE_SCALE = 1.6f
    const val DEFAULT_IMAGE_SCALE = 1f
    const val MAX_ORDER = 256
    const val MAX_STYLES = 256
    const val MAX_REMAPS = 256
    const val MAX_LABEL = 8
    const val MAX_CODE = 8
    private const val MAX_KEY_ID_LENGTH = 32
    private val IMAGE_PATTERN = Regex("^[a-z0-9_]{1,32}\\.png$")

    fun sizeScale(raw: Float): Float {
        if (raw.isNaN()) return DEFAULT_SIZE
        return raw.coerceIn(MIN_SIZE, MAX_SIZE)
    }

    fun color(raw: Int?): Int? = raw?.let { it or 0xFF000000.toInt() }

    fun imageScale(raw: Float): Float {
        if (raw.isNaN()) return DEFAULT_IMAGE_SCALE
        return raw.coerceIn(MIN_IMAGE_SCALE, MAX_IMAGE_SCALE)
    }

    fun imageName(raw: String?): String? {
        val name = raw ?: return null
        return if (IMAGE_PATTERN.matches(name)) name else null
    }

    fun normalize(style: KeyStyle): KeyStyle {
        val size = sizeScale(style.sizeScale)
        val cleanSize = if (abs(size - DEFAULT_SIZE) < 0.001f) DEFAULT_SIZE else size
        val image = imageScale(style.imageScale)
        val cleanImage = if (abs(image - DEFAULT_IMAGE_SCALE) < 0.001f) DEFAULT_IMAGE_SCALE else image
        return KeyStyle(color(style.colorArgb), cleanSize, imageName(style.imageName), cleanImage, color(style.imageTint))
    }

    fun hasStyle(style: KeyStyle): Boolean = style.colorArgb != null ||
        style.sizeScale != DEFAULT_SIZE ||
        style.imageName != null ||
        style.imageScale != DEFAULT_IMAGE_SCALE ||
        style.imageTint != null

    fun normalize(remap: KeyRemap): KeyRemap? {
        val label = remap.label?.takeIf { it.isNotEmpty() && it.length <= MAX_LABEL }
        val code = remap.code?.takeIf { it.isNotEmpty() && it.length <= MAX_CODE }
        val action = remap.action?.let { raw ->
            KeyAction.values().firstOrNull { it.name.equals(raw, ignoreCase = true) }
        }
        if (label == null && code == null && action == null) return null
        return KeyRemap(label, code, action?.name?.lowercase())
    }

    fun normalize(layer: LayerCustomization): LayerCustomization {
        val order = layer.order
            .filter { it.isNotBlank() && it.length <= MAX_KEY_ID_LENGTH }
            .distinct()
            .take(MAX_ORDER)
        val styles = LinkedHashMap<String, KeyStyle>()
        for ((id, style) in layer.styles) {
            if (styles.size >= MAX_STYLES) break
            if (id.isBlank() || id.length > MAX_KEY_ID_LENGTH) continue
            val clean = normalize(style)
            if (!hasStyle(clean)) continue
            styles[id] = clean
        }
        val remaps = LinkedHashMap<String, KeyRemap>()
        for ((id, remap) in layer.remaps) {
            if (remaps.size >= MAX_REMAPS) break
            if (id.isBlank() || id.length > MAX_KEY_ID_LENGTH) continue
            val clean = normalize(remap) ?: continue
            remaps[id] = clean
        }
        return LayerCustomization(order, styles, remaps)
    }

    fun normalize(customizations: KeyCustomizations): KeyCustomizations {
        val out = LinkedHashMap<Layer, LayerCustomization>()
        for ((layer, customization) in customizations.layers) {
            val clean = normalize(customization)
            if (clean.order.isNotEmpty() || clean.styles.isNotEmpty() || clean.remaps.isNotEmpty()) {
                out[layer] = clean
            }
        }
        return KeyCustomizations(out)
    }
}

/** Applies key order, style and remap changes to a layer. Pure Kotlin, JVM-testable. */
object KeyCustomizationEngine {

    fun apply(base: LayerSpec, customization: LayerCustomization?): LayerSpec {
        if (customization == null) return base
        val clean = KeyCustomizationLimits.normalize(customization)
        val ordered = applyOrder(base, clean.order)
        if (clean.styles.isEmpty() && clean.remaps.isEmpty()) return ordered
        val styledRows = ordered.rows.map { row ->
            row.copy(keys = row.keys.map { key ->
                val style = clean.styles[key.id]
                val remap = clean.remaps[key.id]
                if (style == null && remap == null) return@map key
                var out = key
                if (style != null) {
                    out = out.copy(
                        weight = Limits.weight(Limits.weight(out.weight) * style.sizeScale),
                        customColor = style.colorArgb,
                        customImage = style.imageName,
                        customImageScale = style.imageScale,
                        customImageTint = style.imageTint
                    )
                }
                if (remap != null) {
                    out = applyRemap(out, remap)
                }
                out
            })
        }
        return LayerSpec(styledRows)
    }

    private fun applyRemap(key: KeySpec, remap: KeyRemap): KeySpec {
        var out = key
        if (remap.action != null) {
            val action = KeyAction.values().firstOrNull { it.name.equals(remap.action, ignoreCase = true) }
            if (action != null) out = out.copy(action = action)
        }
        val code = remap.code
        if (code != null) {
            out = out.copy(code = code)
            if (out.action == KeyAction.CHARACTER && remap.label == null) {
                out = out.copy(label = code)
            }
        }
        if (remap.label != null) out = out.copy(label = remap.label)
        return out
    }

    /**
     * Reorders keys by id. Missing ids fall back to the base keys, so a layout
     * saved for the text field also works on email, URL and password layouts.
     */
    fun applyOrder(base: LayerSpec, order: List<String>): LayerSpec {
        if (order.isEmpty()) return base
        val baseFlat = base.rows.flatMap { it.keys }
        if (baseFlat.isEmpty()) return base
        val byId = baseFlat.associateBy { it.id }
        val used = HashSet<String>()
        val ids = arrayOfNulls<String>(baseFlat.size)
        val limit = minOf(order.size, baseFlat.size)
        for (i in 0 until limit) {
            val id = order[i]
            if (byId.containsKey(id) && used.add(id)) ids[i] = id
        }
        for (i in baseFlat.indices) {
            if (ids[i] != null) continue
            val preferred = baseFlat[i].id
            val pick = if (preferred !in used) preferred else baseFlat.firstOrNull { it.id !in used }?.id
            if (pick != null && used.add(pick)) ids[i] = pick
        }
        if (ids.any { it == null }) return base
        val out = ArrayList<RowSpec>(base.rows.size)
        var cursor = 0
        for (row in base.rows) {
            val keys = ArrayList<KeySpec>(row.keys.size)
            for (j in row.keys.indices) {
                keys.add(byId.getValue(ids[cursor++]!!))
            }
            out.add(row.copy(keys = keys))
        }
        return LayerSpec(out)
    }

    /** Flat key ids in display order after [customization] is applied. */
    fun orderedIds(base: LayerSpec, customization: LayerCustomization?): List<String> {
        val effective = apply(base, customization)
        return effective.rows.flatMap { it.keys }.map { it.id }
    }

    /** Swaps two keys in the current order and returns the new explicit order. */
    fun swappedOrder(
        base: LayerSpec,
        customization: LayerCustomization?,
        fromId: String,
        toId: String
    ): List<String> {
        val ids = orderedIds(base, customization).toMutableList()
        val from = ids.indexOf(fromId)
        val to = ids.indexOf(toId)
        if (from < 0 || to < 0 || from == to) return ids
        val tmp = ids[from]
        ids[from] = ids[to]
        ids[to] = tmp
        return ids
    }

    /** True when [order] matches the base key order. */
    fun isBaseOrder(base: LayerSpec, order: List<String>): Boolean {
        val baseIds = base.rows.flatMap { it.keys }.map { it.id }
        return order == baseIds
    }
}
