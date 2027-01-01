package com.mechboard.input

/**
 * Local ranking for Japanese suggestions. It counts how often the user picks each
 * built-in candidate word and moves the most picked word to the first slot.
 * Only built-in dictionary words are counted, so typed text is never stored.
 */
class JapaneseRanking {

    private val counts = LinkedHashMap<String, Int>()

    /** Saved counts, for storage. Only built-in words with a positive count are kept. */
    fun counts(): Map<String, Int> = counts.toMap()

    /** Loads saved counts, dropping unknown words, bad numbers and extra entries. */
    fun restore(saved: Map<String, Int>) {
        counts.clear()
        for ((word, count) in saved) {
            if (count <= 0 || !JapaneseText.isKnownWord(word)) continue
            counts[word] = count.coerceAtMost(MAX_COUNT)
            if (counts.size >= MAX_WORDS) break
        }
    }

    /** Adds one pick for [word]. Words outside the built-in dictionary are ignored. */
    fun record(word: String) {
        if (!JapaneseText.isKnownWord(word)) return
        counts[word] = ((counts[word] ?: 0) + 1).coerceAtMost(MAX_COUNT)
    }

    /** Returns [candidates] with the most picked word first. Ties keep their order. */
    fun rank(candidates: List<String>): List<String> =
        candidates.sortedByDescending { counts[it] ?: 0 }

    fun clear() {
        counts.clear()
    }

    companion object {
        const val MAX_COUNT = 1000
        const val MAX_WORDS = 200
    }
}
