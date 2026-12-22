package com.mechboard.render

data class KeyColors(val face: Int, val skirt: Int, val text: Int)

/** Cassette Terminal palette from the design guide. */
data class ThemePalette(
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
    val ledCapsLock: Int = 0xFFFFE9A8.toInt()
) {
    fun colorsFor(keyId: String, category: String): KeyColors =
        keyOverrides[keyId] ?: categories[category] ?: DEFAULT_CATEGORIES.getValue("alpha")

    companion object {
        val DEFAULT_CATEGORIES: Map<String, KeyColors> = mapOf(
            "alpha" to KeyColors(0xFFE3DEC1.toInt(), 0xFF9C967B.toInt(), 0xFF121210.toInt()),
            "modifier" to KeyColors(0xFFE8541A.toInt(), 0xFF9B2F08.toInt(), 0xFF0E0E0C.toInt()),
            "accent" to KeyColors(0xFF1CA8A3.toInt(), 0xFF0E6966.toInt(), 0xFF0E0E0C.toInt()),
            "space" to KeyColors(0xFF363532.toInt(), 0xFF1C1B19.toInt(), 0xFFE3DEC1.toInt())
        )
        val DEFAULT_OVERRIDES: Map<String, KeyColors> = mapOf(
            "f" to KeyColors(0xFFD9D2B0.toInt(), 0xFF8F8A6E.toInt(), 0xFF121210.toInt())
        )
    }
}

object BuiltinTheme {
    val default: ThemePalette = ThemePalette()
}
