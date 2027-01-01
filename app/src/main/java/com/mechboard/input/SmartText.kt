package com.mechboard.input

/**
 * Small on-device text helpers for word prediction, grammar hints and spelling hints.
 * Everything is local, static and cheap. Typed text is never stored or sent anywhere.
 */
object SmartText {

    /** A small next-word table used when the last word is complete. */
    private val nextWordTable: Map<String, List<String>> = mapOf(
        "the" to listOf("same", "first", "other"),
        "a" to listOf("lot", "new", "good"),
        "i" to listOf("am", "have", "think"),
        "you" to listOf("are", "can", "have"),
        "we" to listOf("are", "can", "have"),
        "they" to listOf("are", "have", "will"),
        "it" to listOf("is", "was", "will"),
        "is" to listOf("not", "a", "the"),
        "are" to listOf("you", "not", "we"),
        "thank" to listOf("you"),
        "thanks" to listOf("for", "again"),
        "good" to listOf("morning", "night", "idea"),
        "please" to listOf("let", "send", "check"),
        "let" to listOf("me", "us", "it"),
        "how" to listOf("are", "is", "many"),
        "what" to listOf("is", "are", "do"),
        "where" to listOf("is", "are"),
        "see" to listOf("you"),
        "i'm" to listOf("sorry", "fine", "here"),
        "don't" to listOf("forget", "worry", "know")
    )

    private val SPACES = Regex("\\s+")
    private val COMMA_NO_SPACE = Regex("[A-Za-z],[A-Za-z]")
    private val PERIOD_NO_SPACE = Regex("[a-z]\\.[A-Za-z]")
    private val LOWERCASE_AFTER_END = Regex("[.!?] [a-z]")

    /** Common next words after [previousWord]. Empty when the word is not in the table. */
    fun nextWords(previousWord: String): List<String> =
        nextWordTable[previousWord.trim().lowercase()] ?: emptyList()

    /**
     * Returns a short grammar hint for the text before the cursor, or null.
     * It checks only simple, safe patterns; it never changes the typed text.
     */
    fun grammarIssue(beforeCursor: String): String? {
        if (beforeCursor.isEmpty()) return null
        if (beforeCursor.endsWith("  ")) return "Double space"
        val trailing = beforeCursor.trimEnd()
        if (trailing.isEmpty()) return null
        val words = trailing.split(SPACES)
        if (words.size >= 2) {
            val last = words[words.size - 1]
            val prev = words[words.size - 2]
            if (last.equals(prev, ignoreCase = true) && last.any { it.isLetter() }) return "Repeated word"
        }
        if (trailing.length >= 2 && trailing[trailing.length - 1] == 'i' &&
            !trailing[trailing.length - 2].isLetter()
        ) {
            return "Capital I"
        }
        val tail = trailing.takeLast(3)
        if (COMMA_NO_SPACE.containsMatchIn(tail)) return "Space after comma"
        if (PERIOD_NO_SPACE.containsMatchIn(tail)) return "Space after period"
        if (LOWERCASE_AFTER_END.containsMatchIn(tail)) return "Capitalize after period"
        return null
    }

    /**
     * True when [word] looks like a real word to check. Skips acronyms, numbers and
     * single letters so ordinary typing is not marked as a spelling error.
     */
    fun shouldCheckSpelling(word: String): Boolean {
        val trimmed = word.trim()
        if (trimmed.length < 2 || trimmed.any { it.isDigit() }) return false
        val letters = trimmed.filter { it.isLetter() }
        if (letters.length < 2) return false
        if (letters.all { it.isUpperCase() }) return false
        return true
    }
}
