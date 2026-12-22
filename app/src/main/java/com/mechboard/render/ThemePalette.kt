package com.mechboard.render

data class KeyColors(val face: Int, val skirt: Int, val text: Int)

/** Cassette Terminal palette from the design guide, plus other built-in themes. */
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

    val all: List<ThemePalette> = listOf(cassette, amber, lcd)
    private val byIdMap: Map<String, ThemePalette> = all.associateBy { it.id }

    /** Unknown or missing ids fall back to Cassette Terminal. */
    fun byId(id: String?): ThemePalette = byIdMap[id] ?: cassette
}

object BuiltinTheme {
    val default: ThemePalette get() = BuiltinThemes.cassette
}
