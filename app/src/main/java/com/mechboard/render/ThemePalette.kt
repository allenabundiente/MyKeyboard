package com.mechboard.render

import com.mechboard.pack.PackParser
import com.mechboard.settings.SettingsStore

data class KeyColors(val face: Int, val skirt: Int, val text: Int)

/**
 * Theme palette. Border styles: "solid", "double", "dashed" or "none".
 * Colors are ARGB ints. Text colors should contrast with the key face.
 */
data class ThemePalette(
    val id: String = "cassette",
    val name: String = "Cassette Terminal",
    val chassisBg: Int = 0xFF0A0A09.toInt(),
    val chassisBorder: Int = 0xFFD8D2C0.toInt(),
    val chassisBorderWidthDp: Float = 1.5f,
    val keyCornerRadiusDp: Float = 6f,
    val pressTravelDp: Float = 3f,
    val categories: Map<String, KeyColors> = DEFAULT_CATEGORIES,
    val keyOverrides: Map<String, KeyColors> = DEFAULT_OVERRIDES,
    val shiftOneShot: KeyColors = KeyColors(0xFF1CA8A3.toInt(), 0xFF0E6966.toInt(), 0xFF0E0E0C.toInt()),
    val shiftCapsLock: KeyColors = KeyColors(0xFFF2B33D.toInt(), 0xFF9A6B10.toInt(), 0xFF121210.toInt()),
    val ledOneShot: Int = 0xFFB8FBF5.toInt(),
    val ledCapsLock: Int = 0xFFFFE9A8.toInt(),
    /** Outer chassis border style: "solid", "double", "dashed" or "none". */
    val borderStyle: String = BORDER_SOLID,
    /** Key surface effect: "solid", "frosted" or "liquid". */
    val glassStyle: String = GLASS_SOLID
) {
    fun colorsFor(keyId: String, category: String): KeyColors =
        keyOverrides[keyId] ?: categories[category] ?: DEFAULT_CATEGORIES.getValue("alpha")

    companion object {
        const val BORDER_SOLID = "solid"
        const val BORDER_DOUBLE = "double"
        const val BORDER_DASHED = "dashed"
        const val BORDER_NONE = "none"
        /** Corner brackets only, inspired by technical HUD frames. */
        const val BORDER_CORNER = "corner"
        /** Segmented HUD frame with corner cuts. */
        const val BORDER_HUD = "hud"
        val BORDER_STYLES = listOf(BORDER_SOLID, BORDER_DOUBLE, BORDER_DASHED, BORDER_CORNER, BORDER_HUD, BORDER_NONE)
        /** Opaque keys, frosted glass keys or animated liquid glass keys. */
        const val GLASS_SOLID = "solid"
        const val GLASS_FROSTED = "frosted"
        const val GLASS_LIQUID = "liquid"
        val GLASS_STYLES = listOf(GLASS_SOLID, GLASS_FROSTED, GLASS_LIQUID)

        val DEFAULT_CATEGORIES: Map<String, KeyColors> = mapOf(
            "alpha" to KeyColors(0xFFE3DEC1.toInt(), 0xFF9C967B.toInt(), 0xFF121210.toInt()),
            "modifier" to KeyColors(0xFFE8541A.toInt(), 0xFF9B2F08.toInt(), 0xFF0E0E0C.toInt()),
            "accent" to KeyColors(0xFF1CA8A3.toInt(), 0xFF0E6966.toInt(), 0xFF0E0E0C.toInt()),
            "space" to KeyColors(0xFF363532.toInt(), 0xFF1C1B19.toInt(), 0xFFE3DEC1.toInt())
        )
        val DEFAULT_OVERRIDES: Map<String, KeyColors> = mapOf(
            "f" to KeyColors(0xFFD9D2B0.toInt(), 0xFF8F8A6E.toInt(), 0xFF121210.toInt())
        )

        /** Builds readable skirt and text colors from a user key color. */
        fun customKeyColors(color: Int): KeyColors {
            val face = color or 0xFF000000.toInt()
            val r = (face shr 16) and 0xFF
            val g = (face shr 8) and 0xFF
            val b = face and 0xFF
            val sr = (r * 0.62f).toInt().coerceIn(0, 255)
            val sg = (g * 0.62f).toInt().coerceIn(0, 255)
            val sb = (b * 0.62f).toInt().coerceIn(0, 255)
            val skirt = (0xFF shl 24) or (sr shl 16) or (sg shl 8) or sb
            val luminance = 0.299f * r + 0.587f * g + 0.114f * b
            val text = if (luminance > 140f) 0xFF121210.toInt() else 0xFFF3EFE0.toInt()
            return KeyColors(face, skirt, text)
        }
    }
}

object BuiltinThemes {
    const val DEFAULT_ID = "cassette"

    val cassette: ThemePalette = ThemePalette(id = DEFAULT_ID, name = "Cassette Terminal")

    val amber: ThemePalette = ThemePalette(
        id = "amber",
        name = "Amber Phosphor",
        chassisBg = 0xFF0B0805.toInt(),
        chassisBorder = 0xFFE5A83B.toInt(),
        categories = mapOf(
            "alpha" to KeyColors(0xFFE8C878.toInt(), 0xFF9C7E3A.toInt(), 0xFF1A1204.toInt()),
            "modifier" to KeyColors(0xFFC9591A.toInt(), 0xFF7A3208.toInt(), 0xFF0E0E0C.toInt()),
            "accent" to KeyColors(0xFFD9A441.toInt(), 0xFF7D5A14.toInt(), 0xFF1A1204.toInt()),
            "space" to KeyColors(0xFF3A2E18.toInt(), 0xFF1F180A.toInt(), 0xFFE8C878.toInt())
        ),
        keyOverrides = mapOf(
            "f" to KeyColors(0xFFDFBE6A.toInt(), 0xFF94783A.toInt(), 0xFF1A1204.toInt())
        ),
        shiftOneShot = KeyColors(0xFF1CA8A3.toInt(), 0xFF0E6966.toInt(), 0xFF0E0E0C.toInt()),
        shiftCapsLock = KeyColors(0xFFF2B33D.toInt(), 0xFF9A6B10.toInt(), 0xFF121210.toInt()),
        ledOneShot = 0xFFB8FBF5.toInt(),
        ledCapsLock = 0xFFFFE9A8.toInt()
    )

    val lcd: ThemePalette = ThemePalette(
        id = "lcd",
        name = "Pocket LCD",
        chassisBg = 0xFF0E1408.toInt(),
        chassisBorder = 0xFF9FB06A.toInt(),
        categories = mapOf(
            "alpha" to KeyColors(0xFFB8C27A.toInt(), 0xFF6E7745.toInt(), 0xFF10150A.toInt()),
            "modifier" to KeyColors(0xFF8A9A3A.toInt(), 0xFF505C20.toInt(), 0xFF0C1006.toInt()),
            "accent" to KeyColors(0xFF6FA85A.toInt(), 0xFF3E6A30.toInt(), 0xFF0C1006.toInt()),
            "space" to KeyColors(0xFF27301A.toInt(), 0xFF141A0C.toInt(), 0xFFB8C27A.toInt())
        ),
        keyOverrides = mapOf(
            "f" to KeyColors(0xFFA9B46E.toInt(), 0xFF5F683A.toInt(), 0xFF10150A.toInt())
        ),
        shiftOneShot = KeyColors(0xFF1CA8A3.toInt(), 0xFF0E6966.toInt(), 0xFF0E0E0C.toInt()),
        shiftCapsLock = KeyColors(0xFFF2B33D.toInt(), 0xFF9A6B10.toInt(), 0xFF121210.toInt()),
        ledOneShot = 0xFFB8FBF5.toInt(),
        ledCapsLock = 0xFFFFE9A8.toInt()
    )

    /** Sample themes with different color moods and border designs. All legends stay readable. */
    val sunset: ThemePalette = ThemePalette(
        id = "sunset",
        name = "Sunset Cassette",
        chassisBg = 0xFF23131F.toInt(),
        chassisBorder = 0xFFFF9C6B.toInt(),
        chassisBorderWidthDp = 2f,
        keyCornerRadiusDp = 8f,
        categories = mapOf(
            "alpha" to KeyColors(0xFFFFE2C2.toInt(), 0xFFB2855E.toInt(), 0xFF2A1608.toInt()),
            "modifier" to KeyColors(0xFFE8541A.toInt(), 0xFF8E2C08.toInt(), 0xFFFFF4E4.toInt()),
            "accent" to KeyColors(0xFFF2B33D.toInt(), 0xFF966812.toInt(), 0xFF261704.toInt()),
            "space" to KeyColors(0xFF3B2030.toInt(), 0xFF1E0F18.toInt(), 0xFFFFE2C2.toInt())
        ),
        keyOverrides = mapOf(
            "f" to KeyColors(0xFFF3C9A0.toInt(), 0xFF9E7550.toInt(), 0xFF2A1608.toInt())
        ),
        borderStyle = ThemePalette.BORDER_SOLID
    )

    val blueprint: ThemePalette = ThemePalette(
        id = "blueprint",
        name = "Blueprint Blue",
        chassisBg = 0xFF0B1D33.toInt(),
        chassisBorder = 0xFF6FB7FF.toInt(),
        chassisBorderWidthDp = 1.5f,
        keyCornerRadiusDp = 4f,
        categories = mapOf(
            "alpha" to KeyColors(0xFFE7F0FA.toInt(), 0xFF8FA6BE.toInt(), 0xFF0A1A2C.toInt()),
            "modifier" to KeyColors(0xFF2F6FB5.toInt(), 0xFF173E6B.toInt(), 0xFFF2F8FF.toInt()),
            "accent" to KeyColors(0xFF7FD6E8.toInt(), 0xFF3A8797.toInt(), 0xFF06202A.toInt()),
            "space" to KeyColors(0xFF13314F.toInt(), 0xFF091C30.toInt(), 0xFFD8E9FA.toInt())
        ),
        keyOverrides = mapOf(
            "f" to KeyColors(0xFFD3E2F2.toInt(), 0xFF7C93AB.toInt(), 0xFF0A1A2C.toInt())
        ),
        borderStyle = ThemePalette.BORDER_DOUBLE
    )

    val mint: ThemePalette = ThemePalette(
        id = "mint",
        name = "Mint Terminal",
        chassisBg = 0xFF0E2420.toInt(),
        chassisBorder = 0xFF8FE3C8.toInt(),
        keyCornerRadiusDp = 10f,
        categories = mapOf(
            "alpha" to KeyColors(0xFFD9F2E6.toInt(), 0xFF82AE9C.toInt(), 0xFF0C2119.toInt()),
            "modifier" to KeyColors(0xFFE86A5B.toInt(), 0xFF913A30.toInt(), 0xFFFFF5F1.toInt()),
            "accent" to KeyColors(0xFF2FB79F.toInt(), 0xFF176A5B.toInt(), 0xFFF0FFFA.toInt()),
            "space" to KeyColors(0xFF183A33.toInt(), 0xFF0B211C.toInt(), 0xFFD9F2E6.toInt())
        ),
        keyOverrides = mapOf(
            "f" to KeyColors(0xFFC4E6D7.toInt(), 0xFF709A88.toInt(), 0xFF0C2119.toInt())
        ),
        borderStyle = ThemePalette.BORDER_DASHED
    )

    val cherry: ThemePalette = ThemePalette(
        id = "cherry",
        name = "Cherry Cream",
        chassisBg = 0xFF2A0F14.toInt(),
        chassisBorder = 0xFFFFD9A8.toInt(),
        chassisBorderWidthDp = 2f,
        keyCornerRadiusDp = 9f,
        categories = mapOf(
            "alpha" to KeyColors(0xFFFFF1DC.toInt(), 0xFFB9A385.toInt(), 0xFF2B1418.toInt()),
            "modifier" to KeyColors(0xFFD8344A.toInt(), 0xFF831C2B.toInt(), 0xFFFFF4E6.toInt()),
            "accent" to KeyColors(0xFFF28C5B.toInt(), 0xFF964B28.toInt(), 0xFF2B1418.toInt()),
            "space" to KeyColors(0xFF431D26.toInt(), 0xFF241016.toInt(), 0xFFFFF1DC.toInt())
        ),
        keyOverrides = mapOf(
            "f" to KeyColors(0xFFF7E2C4.toInt(), 0xFFA58E70.toInt(), 0xFF2B1418.toInt())
        ),
        borderStyle = ThemePalette.BORDER_DOUBLE
    )

    val copper: ThemePalette = ThemePalette(
        id = "copper",
        name = "Copper Patina",
        chassisBg = 0xFF10201F.toInt(),
        chassisBorder = 0xFFD98C5F.toInt(),
        categories = mapOf(
            "alpha" to KeyColors(0xFFF0C7A2.toInt(), 0xFFA0734E.toInt(), 0xFF241208.toInt()),
            "modifier" to KeyColors(0xFF2E8C7F.toInt(), 0xFF165048.toInt(), 0xFFF2FFFA.toInt()),
            "accent" to KeyColors(0xFFE0A15C.toInt(), 0xFF8A5A2A.toInt(), 0xFF241208.toInt()),
            "space" to KeyColors(0xFF1C3835.toInt(), 0xFF0C201E.toInt(), 0xFFF0C7A2.toInt())
        ),
        keyOverrides = mapOf(
            "f" to KeyColors(0xFFE6B892.toInt(), 0xFF946947.toInt(), 0xFF241208.toInt())
        ),
        borderStyle = ThemePalette.BORDER_SOLID
    )

    val neon: ThemePalette = ThemePalette(
        id = "neon",
        name = "Midnight Neon",
        chassisBg = 0xFF0A0A14.toInt(),
        chassisBorder = 0xFF9B7BFF.toInt(),
        chassisBorderWidthDp = 1.75f,
        keyCornerRadiusDp = 7f,
        pressTravelDp = 3.5f,
        categories = mapOf(
            "alpha" to KeyColors(0xFF24233A.toInt(), 0xFF12111F.toInt(), 0xFFE8E4FF.toInt()),
            "modifier" to KeyColors(0xFFFF4FA3.toInt(), 0xFF8E1F54.toInt(), 0xFF14040C.toInt()),
            "accent" to KeyColors(0xFF38E1D0.toInt(), 0xFF15736A.toInt(), 0xFF041A18.toInt()),
            "space" to KeyColors(0xFF161526.toInt(), 0xFF0A0914.toInt(), 0xFFC9C2FF.toInt())
        ),
        keyOverrides = mapOf(
            "f" to KeyColors(0xFF2E2C4A.toInt(), 0xFF18172A.toInt(), 0xFFEDE9FF.toInt())
        ),
        borderStyle = ThemePalette.BORDER_DASHED
    )

    /** Black, red and paper white, inspired by the Breathe poster. */
    val redline: ThemePalette = ThemePalette(
        id = "redline",
        name = "Redline Breathe",
        chassisBg = 0xFF0D0C0C.toInt(),
        chassisBorder = 0xFFE63329.toInt(),
        chassisBorderWidthDp = 2.5f,
        keyCornerRadiusDp = 3f,
        pressTravelDp = 3.5f,
        categories = mapOf(
            "alpha" to KeyColors(0xFFF2EFE9.toInt(), 0xFF9C9790.toInt(), 0xFF0D0C0C.toInt()),
            "modifier" to KeyColors(0xFFE63329.toInt(), 0xFF8E1610.toInt(), 0xFFFFF6F2.toInt()),
            "accent" to KeyColors(0xFF1A1918.toInt(), 0xFF060606.toInt(), 0xFFF2EFE9.toInt()),
            "space" to KeyColors(0xFF2B2726.toInt(), 0xFF121010.toInt(), 0xFFF2EFE9.toInt())
        ),
        keyOverrides = mapOf(
            "f" to KeyColors(0xFFDDD8D0.toInt(), 0xFF8A857E.toInt(), 0xFF0D0C0C.toInt())
        ),
        shiftOneShot = KeyColors(0xFFE63329.toInt(), 0xFF8E1610.toInt(), 0xFFFFF6F2.toInt()),
        shiftCapsLock = KeyColors(0xFFF2EFE9.toInt(), 0xFF9C9790.toInt(), 0xFF0D0C0C.toInt()),
        ledOneShot = 0xFFFF8A80.toInt(),
        ledCapsLock = 0xFFFFFFFF.toInt(),
        borderStyle = ThemePalette.BORDER_HUD
    )

    /** Paper, ink and signal red, brutalist print style. */
    val manifesto: ThemePalette = ThemePalette(
        id = "manifesto",
        name = "Manifesto Paper",
        chassisBg = 0xFFE9E4DA.toInt(),
        chassisBorder = 0xFF141414.toInt(),
        chassisBorderWidthDp = 1.5f,
        keyCornerRadiusDp = 2f,
        categories = mapOf(
            "alpha" to KeyColors(0xFFF7F3EB.toInt(), 0xFFB7B0A2.toInt(), 0xFF141414.toInt()),
            "modifier" to KeyColors(0xFFD92B21.toInt(), 0xFF84140E.toInt(), 0xFFFBF6F0.toInt()),
            "accent" to KeyColors(0xFF141414.toInt(), 0xFF000000.toInt(), 0xFFF7F3EB.toInt()),
            "space" to KeyColors(0xFFCFC8BA.toInt(), 0xFF8E8779.toInt(), 0xFF141414.toInt())
        ),
        keyOverrides = mapOf(
            "f" to KeyColors(0xFFEDE8DE.toInt(), 0xFFADA697.toInt(), 0xFF141414.toInt())
        ),
        shiftOneShot = KeyColors(0xFFD92B21.toInt(), 0xFF84140E.toInt(), 0xFFFBF6F0.toInt()),
        shiftCapsLock = KeyColors(0xFF141414.toInt(), 0xFF000000.toInt(), 0xFFF7F3EB.toInt()),
        ledOneShot = 0xFFD92B21.toInt(),
        ledCapsLock = 0xFF141414.toInt(),
        borderStyle = ThemePalette.BORDER_CORNER
    )

    /** Translucent ice-blue keys with soft glass highlights. */
    val frost: ThemePalette = ThemePalette(
        id = "frost",
        name = "Frosted Ice",
        chassisBg = 0xE60B1A2B.toInt(),
        chassisBorder = 0xFFC9ECFF.toInt(),
        chassisBorderWidthDp = 1.5f,
        keyCornerRadiusDp = 12f,
        categories = mapOf(
            "alpha" to KeyColors(0xFFE6F4FF.toInt(), 0xFF9DB7CF.toInt(), 0xFF0C1B2A.toInt()),
            "modifier" to KeyColors(0xFF6FC8F0.toInt(), 0xFF2F6C91.toInt(), 0xFF061420.toInt()),
            "accent" to KeyColors(0xFF9B7BFF.toInt(), 0xFF4E3AA6.toInt(), 0xFFF4F0FF.toInt()),
            "space" to KeyColors(0xCC294A63.toInt(), 0xCC142A3B.toInt(), 0xFFEAF6FF.toInt())
        ),
        keyOverrides = mapOf(
            "f" to KeyColors(0xFFD5EBFA.toInt(), 0xFF8CA8C2.toInt(), 0xFF0C1B2A.toInt())
        ),
        shiftOneShot = KeyColors(0xFF7FE7FF.toInt(), 0xFF2F8296.toInt(), 0xFF05141B.toInt()),
        shiftCapsLock = KeyColors(0xFFFFD479.toInt(), 0xFF9A6E1D.toInt(), 0xFF1A1204.toInt()),
        ledOneShot = 0xFFC9F7FF.toInt(),
        ledCapsLock = 0xFFFFE9A8.toInt(),
        borderStyle = ThemePalette.BORDER_DOUBLE,
        glassStyle = ThemePalette.GLASS_FROSTED
    )

    /** Flowing aurora colors with animated liquid glass keys. */
    val liquid: ThemePalette = ThemePalette(
        id = "liquid",
        name = "Liquid Aurora",
        chassisBg = 0xE6101226.toInt(),
        chassisBorder = 0xFF9BE7FF.toInt(),
        chassisBorderWidthDp = 1.5f,
        keyCornerRadiusDp = 14f,
        pressTravelDp = 3f,
        categories = mapOf(
            "alpha" to KeyColors(0xFFD8F7FF.toInt(), 0xFF6F9BB3.toInt(), 0xFF0A1B26.toInt()),
            "modifier" to KeyColors(0xFFB18BFF.toInt(), 0xFF5A3FA8.toInt(), 0xFF120A26.toInt()),
            "accent" to KeyColors(0xFF5CF2C8.toInt(), 0xFF1D8B78.toInt(), 0xFF03201A.toInt()),
            "space" to KeyColors(0xCC1B2E4D.toInt(), 0xCC0C1A2E.toInt(), 0xFFE0F7FF.toInt())
        ),
        keyOverrides = mapOf(
            "f" to KeyColors(0xFFC7E9F7.toInt(), 0xFF6592AA.toInt(), 0xFF0A1B26.toInt())
        ),
        shiftOneShot = KeyColors(0xFF5CF2C8.toInt(), 0xFF1D8B78.toInt(), 0xFF03201A.toInt()),
        shiftCapsLock = KeyColors(0xFFFF9AD5.toInt(), 0xFF9A3A73.toInt(), 0xFF2A0618.toInt()),
        ledOneShot = 0xFF9BFFE6.toInt(),
        ledCapsLock = 0xFFFFC7EA.toInt(),
        borderStyle = ThemePalette.BORDER_HUD,
        glassStyle = ThemePalette.GLASS_LIQUID
    )

    val all: List<ThemePalette> = listOf(cassette, amber, lcd, sunset, blueprint, mint, cherry, copper, neon, redline, manifesto, frost, liquid)
    private val byIdMap: Map<String, ThemePalette> = all.associateBy { it.id }

    /** Builtin theme lookup. Unknown or missing ids fall back to Cassette Terminal. */
    fun byId(id: String?): ThemePalette = byIdMap[id] ?: cassette

    /** Returns the builtin theme for [id], or null when the id is not builtin. */
    fun builtinOrNull(id: String?): ThemePalette? = byIdMap[id]
}

object BuiltinTheme {
    val default: ThemePalette get() = BuiltinThemes.cassette
}
