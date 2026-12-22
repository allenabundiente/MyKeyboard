package com.mechboard.layout

import kotlin.math.abs

/** User customization for one key: an optional color and width scale. */
data class KeyStyle(
    val colorArgb: Int? = null,
    val sizeScale: Float = KeyCustomizationLimits.DEFAULT_SIZE
)

/**
 * Per-layer changes. [order] holds flat key ids in display order; row sizes and
 * split indexes stay the same. [styles] are keyed by key id, so a style follows
 * its key when the key moves.
 */
data class LayerCustomization(
    val order: List<String> = emptyList(),
    val styles: Map<String, KeyStyle> = emptyMap()
)

data class KeyCustomizations(
    val layers: Map<Layer, LayerCustomization> = emptyMap()
) {
    fun layer(layer: Layer): LayerCustomization = layers[layer] ?: LayerCustomization()

    fun withLayer(layer: Layer, customization: LayerCustomization): KeyCustomizations {
        val clean = KeyCustomizationLimits.normalize(customization)
        val out = layers.toMutableMap()
        if (clean.order.isEmpty() && clean.styles.isEmpty()) out.remove(layer) else out[layer] = clean
        return KeyCustomizations(out)
    }

    fun isEmpty(): Boolean = layers.isEmpty()
}

object KeyCustomizationLimits {
    const val MIN_SIZE = 0.6f
    const val MAX_SIZE = 1.6f
    const val DEFAULT_SIZE = 1f
    const val MAX_ORDER = 256
    const val MAX_STYLES = 256
    private const val MAX_KEY_ID_LENGTH = 32

    fun sizeScale(raw: Float): Float {
        if (raw.isNaN()) return DEFAULT_SIZE
        return raw.coerceIn(MIN_SIZE, MAX_SIZE)
    }

    fun color(raw: Int?): Int? = raw?.let { it or 0xFF000000.toInt() }

    fun normalize(style: KeyStyle): KeyStyle {
        val size = sizeScale(style.sizeScale)
        val cleanSize = if (abs(size - DEFAULT_SIZE) < 0.001f) DEFAULT_SIZE else size
        return KeyStyle(color(style.colorArgb), cleanSize)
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
            if (clean.colorArgb == null && clean.sizeScale == DEFAULT_SIZE) continue
            styles[id] = clean
        }
        return LayerCustomization(order, styles)
    }

    fun normalize(customizations: KeyCustomizations): KeyCustomizations {
        val out = LinkedHashMap<Layer, LayerCustomization>()
        for ((layer, customization) in customizations.layers) {
            val clean = normalize(customization)
            if (clean.order.isNotEmpty() || clean.styles.isNotEmpty()) out[layer] = clean
        }
        return KeyCustomizations(out)
    }
}

/** Applies key order and per-key style changes to a layer. Pure Kotlin, JVM-testable. */
object KeyCustomizationEngine {

    fun apply(base: LayerSpec, customization: LayerCustomization?): LayerSpec {
        if (customization == null) return base
        val clean = KeyCustomizationLimits.normalize(customization)
        val ordered = applyOrder(base, clean.order)
        if (clean.styles.isEmpty()) return ordered
        val styledRows = ordered.rows.map { row ->
            row.copy(keys = row.keys.map { key ->
                val style = clean.styles[key.id] ?: return@map key
                key.copy(
                    weight = Limits.weight(Limits.weight(key.weight) * style.sizeScale),
                    customColor = style.colorArgb
                )
            })
        }
        return LayerSpec(styledRows)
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
