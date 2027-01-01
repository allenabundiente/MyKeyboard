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

    /** Common words for the next-word prediction after a known word. */
    fun nextWords(previousWord: String, limit: Int = 3): List<String> {
        if (limit <= 0) return emptyList()
        val key = previousWord.trim().lowercase()
        if (key.isEmpty()) return emptyList()
        return nextWordTable[key]?.take(limit) ?: emptyList()
    }

    /**
     * Returns a short grammar hint for the text before the cursor, or null.
     * It checks only simple, safe patterns; it never changes the typed text.
     */
    fun grammarIssue(beforeCursor: String): String? {
        if (beforeCursor.isEmpty()) return null
        val text = beforeCursor
        if (text.length >= 2 && text.endsWith("  ")) return "Double space"
        val trailing = text.trimEnd()
        if (trailing.isEmpty()) return null
        val words = trailing.split(Regex("\\s+"))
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
        if (Regex("[A-Za-z],[A-Za-z]").containsMatchIn(trailing.takeLast(3))) return "Space after comma"
        if (Regex("[a-z]\\.[A-Za-z]").containsMatchIn(trailing.takeLast(3))) return "Space after period"
        if (Regex("[.!?] [a-z]").containsMatchIn(trailing.takeLast(3))) return "Capitalize after period"
        return null
    }

    /**
     * True when [word] looks like a real word to check. Skips acronyms, numbers and
     * single letters so ordinary typing is not marked as a spelling error.
     */
    fun shouldCheckSpelling(word: String): Boolean {
        val trimmed = word.trim()
        if (trimmed.length < 2) return false
        if (trimmed.any { it.isDigit() }) return false
        val letters = trimmed.filter { it.isLetter() }
        if (letters.length < 2) return false
        if (letters.length > 1 && letters.all { it.isUpperCase() }) return false
        return true
    }
}
