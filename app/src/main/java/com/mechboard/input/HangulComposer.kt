package com.mechboard.input

/**
 * Pure Kotlin Hangul composer for the two-beolsik Korean layout.
 * It takes compatibility jamo (for example ㅎ, ㅏ, ㄴ) and builds syllable blocks.
 * Nothing is stored; the composing text lives only in memory while typing.
 */
class HangulComposer {

    private val buffer = ArrayList<Char>(8)

    fun isEmpty(): Boolean = buffer.isEmpty()

    /** Adds one compatibility jamo. Returns the full composing text after the change. */
    fun push(jamo: Char): String {
        if (!isVowel(jamo) && !isBasicConsonant(jamo)) return display()
        if (buffer.isEmpty()) {
            buffer.add(jamo)
            return display()
        }
        val last = buffer[buffer.size - 1]
        if (isVowel(jamo)) {
            if (isVowel(last)) {
                val compound = MEDIAL_COMPOUND[last to jamo]
                if (compound != null) buffer[buffer.size - 1] = compound else buffer.add(jamo)
                return display()
            }
            // Last is a consonant that closes a syllable (buffer ends with L, V, T).
            if (buffer.size >= 3 && isVowel(buffer[buffer.size - 2]) && last in FINAL_SET) {
                val split = FINAL_SPLIT[last]
                if (split != null) {
                    buffer[buffer.size - 1] = split.first
                    buffer.add(split.second)
                    buffer.add(jamo)
                } else if (last in INITIALS) {
                    // A single final moves and becomes the initial of the new syllable.
                    buffer.removeAt(buffer.size - 1)
                    buffer.add(last)
                    buffer.add(jamo)
                } else {
                    buffer.add(jamo)
                }
                return display()
            }
            buffer.add(jamo)
            return display()
        }
        // New jamo is a consonant.
        if (isVowel(last)) {
            // It closes the syllable when it can be a final; otherwise it starts a new one.
            buffer.add(jamo)
            return display()
        }
        // Last is a consonant that closes a syllable: try a compound final.
        if (buffer.size >= 3 && isVowel(buffer[buffer.size - 2]) && last in FINAL_SET) {
            val compound = FINAL_COMPOUND[last to jamo]
            if (compound != null) buffer[buffer.size - 1] = compound else buffer.add(jamo)
            return display()
        }
        // Two standalone consonants: try a double initial (ㄱ + ㄱ = ㄲ).
        val double = INITIAL_DOUBLE[last to jamo]
        if (double != null) buffer[buffer.size - 1] = double else buffer.add(jamo)
        return display()
    }

    /** Removes the last jamo. Returns the composing text after the change. */
    fun backspace(): String {
        if (buffer.isEmpty()) return ""
        buffer.removeAt(buffer.size - 1)
        return display()
    }

    fun clear() {
        buffer.clear()
    }

    /** Composing text in display form (complete syllables and leftover jamo). */
    fun display(): String {
        val out = StringBuilder(buffer.size)
        var i = 0
        while (i < buffer.size) {
            val first = buffer[i]
            if (i + 1 < buffer.size && first in INITIALS && isVowel(buffer[i + 1])) {
                val initial = INITIALS.indexOf(first)
                val medial = MEDIALS.indexOf(buffer[i + 1])
                var final = 0
                var next = i + 2
                // A consonant followed by a vowel starts the next syllable, not a final.
                val followedByVowel = next + 1 < buffer.size && isVowel(buffer[next + 1])
                if (next < buffer.size && buffer[next] in FINAL_SET && !followedByVowel) {
                    final = finalIndex(buffer[next])
                    next++
                }
                out.append((0xAC00 + (initial * 21 + medial) * 28 + final).toChar())
                i = next
            } else {
                out.append(first)
                i++
            }
        }
        return out.toString()
    }

    private fun finalIndex(jamo: Char): Int {
        for (i in 1 until FINALS.size) if (FINALS[i] == jamo) return i
        return 0
    }

    companion object {
        private const val INITIALS = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
        private const val MEDIALS = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ"
        private val FINALS: List<Char> = listOf(
            '\u0000', 'ㄱ', 'ㄲ', 'ㄳ', 'ㄴ', 'ㄵ', 'ㄶ', 'ㄷ', 'ㄹ', 'ㄺ', 'ㄻ', 'ㄼ', 'ㄽ', 'ㄾ',
            'ㄿ', 'ㅀ', 'ㅁ', 'ㅂ', 'ㅄ', 'ㅅ', 'ㅆ', 'ㅇ', 'ㅈ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
        )
        private val FINAL_SET: Set<Char> = FINALS.filter { it != '\u0000' }.toHashSet()

        private val MEDIAL_COMPOUND: Map<Pair<Char, Char>, Char> = mapOf(
            ('ㅗ' to 'ㅏ') to 'ㅘ',
            ('ㅗ' to 'ㅐ') to 'ㅙ',
            ('ㅗ' to 'ㅣ') to 'ㅚ',
            ('ㅜ' to 'ㅓ') to 'ㅝ',
            ('ㅜ' to 'ㅔ') to 'ㅞ',
            ('ㅜ' to 'ㅣ') to 'ㅟ',
            ('ㅡ' to 'ㅣ') to 'ㅢ'
        )

        private val FINAL_COMPOUND: Map<Pair<Char, Char>, Char> = mapOf(
            ('ㄱ' to 'ㅅ') to 'ㄳ',
            ('ㄴ' to 'ㅈ') to 'ㄵ',
            ('ㄴ' to 'ㅎ') to 'ㄶ',
            ('ㄹ' to 'ㄱ') to 'ㄺ',
            ('ㄹ' to 'ㅁ') to 'ㄻ',
            ('ㄹ' to 'ㅂ') to 'ㄼ',
            ('ㄹ' to 'ㅅ') to 'ㄽ',
            ('ㄹ' to 'ㅌ') to 'ㄾ',
            ('ㄹ' to 'ㅍ') to 'ㄿ',
            ('ㄹ' to 'ㅎ') to 'ㅀ',
            ('ㅂ' to 'ㅅ') to 'ㅄ'
        )

        /** Compound finals split when a vowel follows (for example ㄺ becomes ㄹ + ㄱ). */
        private val FINAL_SPLIT: Map<Char, Pair<Char, Char>> = mapOf(
            'ㄳ' to ('ㄱ' to 'ㅅ'),
            'ㄵ' to ('ㄴ' to 'ㅈ'),
            'ㄶ' to ('ㄴ' to 'ㅎ'),
            'ㄺ' to ('ㄹ' to 'ㄱ'),
            'ㄻ' to ('ㄹ' to 'ㅁ'),
            'ㄼ' to ('ㄹ' to 'ㅂ'),
            'ㄽ' to ('ㄹ' to 'ㅅ'),
            'ㄾ' to ('ㄹ' to 'ㅌ'),
            'ㄿ' to ('ㄹ' to 'ㅍ'),
            'ㅀ' to ('ㄹ' to 'ㅎ'),
            'ㅄ' to ('ㅂ' to 'ㅅ')
        )

        private val INITIAL_DOUBLE: Map<Pair<Char, Char>, Char> = mapOf(
            ('ㄱ' to 'ㄱ') to 'ㄲ',
            ('ㄷ' to 'ㄷ') to 'ㄸ',
            ('ㅂ' to 'ㅂ') to 'ㅃ',
            ('ㅅ' to 'ㅅ') to 'ㅆ',
            ('ㅈ' to 'ㅈ') to 'ㅉ'
        )

        private fun isVowel(ch: Char): Boolean = ch in MEDIALS

        private fun isBasicConsonant(ch: Char): Boolean = ch in INITIALS

        /** True for a compatibility jamo (consonant or vowel). */
        fun isHangulJamo(ch: Char): Boolean = ch in 'ㄱ'..'ㅣ'
    }
}
