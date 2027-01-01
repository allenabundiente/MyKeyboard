package com.mechboard.layout

/** Keyboard language presets. English, Japanese and Korean. */
object KeyboardLanguages {
    const val ENGLISH = "en"
    const val JAPANESE = "ja"
    const val KOREAN = "ko"

    val ALL = listOf(ENGLISH, JAPANESE, KOREAN)

    fun normalize(raw: String?): String = if (raw != null && raw in ALL) raw else ENGLISH

    fun label(raw: String?): String = when (normalize(raw)) {
        JAPANESE -> "Japanese"
        KOREAN -> "Korean"
        else -> "English"
    }
}
