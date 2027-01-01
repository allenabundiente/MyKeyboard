package com.mechboard.input

/**
 * Pure Kotlin romaji-to-hiragana composer for Japanese romaji typing.
 * It takes Latin letters (for example n, i, h, o, n) and builds hiragana text
 * (にほん). Incomplete syllables at the end stay as letters in the composing text.
 * The buffer lives only in memory while typing; typed text is never stored.
 */
class RomajiComposer {

    private val buffer = StringBuilder(16)

    fun isEmpty(): Boolean = buffer.isEmpty()

    /**
     * Adds one Latin letter or one kana (from the kana 12-key layout).
     * Returns the composing text after the change.
     */
    fun push(ch: Char): String {
        val lower = ch.lowercaseChar()
        if (lower in 'a'..'z' || lower == '\'' || isKana(lower)) buffer.append(lower)
        return display()
    }

    /**
     * Replaces the last kana in the buffer with [kana], used by the kana key
     * long-press choices. Returns true when a kana was replaced.
     */
    fun replaceLastKana(kana: String): Boolean {
        if (kana.isEmpty()) return false
        for (i in buffer.length - 1 downTo 0) {
            if (isKana(buffer[i])) {
                buffer.replace(i, i + 1, kana)
                return true
            }
        }
        return false
    }

    /** Removes the last typed letter. Returns the composing text after the change. */
    fun backspace(): String {
        if (buffer.isNotEmpty()) buffer.setLength(buffer.length - 1)
        return display()
    }

    fun clear() {
        buffer.setLength(0)
    }

    /** Hiragana part of the composing text, without incomplete romaji at the end. */
    fun reading(): String = convert(buffer.toString()).first

    /** Hiragana plus any incomplete romaji letters at the end. */
    fun display(): String {
        val (kana, pending) = convert(buffer.toString())
        return kana + pending
    }

    /** Converts [romaji] to hiragana. Returns the kana and any incomplete letters. */
    fun convert(romaji: String): Pair<String, String> {
        val out = StringBuilder(romaji.length)
        var i = 0
        val n = romaji.length
        while (i < n) {
            val ch = romaji[i]
            if (ch == '\'') {
                i++
                continue
            }
            if (isKana(ch)) {
                out.append(ch)
                i++
                continue
            }
            val syllable = matchAt(romaji, i)
            if (syllable != null) {
                out.append(syllable.first)
                i += syllable.second
                continue
            }
            if (ch == 'n') {
                // nn and n' make ん. n before a consonant other than y makes ん.
                if (i + 1 >= n) {
                    out.append('ん')
                    i++
                    continue
                }
                val next = romaji[i + 1]
                if (next == 'n' || next == '\'') {
                    out.append('ん')
                    i += 2
                    continue
                }
                if (next != 'y' && !isVowel(next)) {
                    out.append('ん')
                    i++
                    continue
                }
                if (next == 'y' && !hasVowelAt(romaji, i + 2)) {
                    out.append('ん')
                    i++
                    continue
                }
                // A single n before a vowel is already in the table (na, ni, ...).
                // Only an unknown "ny..." form reaches here: keep it as pending letters.
                return out.toString() to romaji.substring(i)
            }
            // tch makes っ (for example matcha -> まっちゃ).
            if (ch == 't' && romaji.startsWith("ch", i + 1)) {
                out.append('っ')
                i++
                continue
            }
            // A doubled consonant makes っ (for example kk in gakkou -> がっこう).
            if (i + 1 < n && romaji[i + 1] == ch && ch in SOKUON_CONSONANTS) {
                out.append('っ')
                i++
                continue
            }
            // Incomplete syllable or unknown letter: keep the rest as pending letters.
            return out.toString() to romaji.substring(i)
        }
        return out.toString() to ""
    }

    private fun matchAt(s: String, index: Int): Pair<String, Int>? {
        for (len in MAX_SYLLABLE_LENGTH downTo 1) {
            if (index + len > s.length) continue
            val kana = SYLLABLES[s.substring(index, index + len)]
            if (kana != null) return kana to len
        }
        return null
    }

    private fun hasVowelAt(s: String, index: Int): Boolean =
        index < s.length && isVowel(s[index])

    private fun isVowel(ch: Char): Boolean =
        ch == 'a' || ch == 'i' || ch == 'u' || ch == 'e' || ch == 'o'

    companion object {
        /** True for hiragana, katakana or the long vowel mark. */
        fun isKana(ch: Char): Boolean =
            ch in 'ぁ'..'ゖ' || ch in 'ァ'..'ヶ' || ch == 'ー'

        private const val MAX_SYLLABLE_LENGTH = 3
        private const val SOKUON_CONSONANTS = "kstpgzdbmrhcfjv"

        private val SYLLABLES: Map<String, String> = mapOf(
            "a" to "あ", "i" to "い", "u" to "う", "e" to "え", "o" to "お",
            "ka" to "か", "ki" to "き", "ku" to "く", "ke" to "け", "ko" to "こ",
            "kya" to "きゃ", "kyu" to "きゅ", "kyo" to "きょ",
            "sa" to "さ", "si" to "し", "shi" to "し", "su" to "す", "se" to "せ", "so" to "そ",
            "sha" to "しゃ", "shu" to "しゅ", "she" to "しぇ", "sho" to "しょ",
            "sya" to "しゃ", "syu" to "しゅ", "syo" to "しょ",
            "ta" to "た", "ti" to "ち", "chi" to "ち", "tu" to "つ", "tsu" to "つ", "te" to "て", "to" to "と",
            "cha" to "ちゃ", "chu" to "ちゅ", "che" to "ちぇ", "cho" to "ちょ",
            "tya" to "ちゃ", "tyu" to "ちゅ", "tyo" to "ちょ",
            "na" to "な", "ni" to "に", "nu" to "ぬ", "ne" to "ね", "no" to "の",
            "nya" to "にゃ", "nyu" to "にゅ", "nyo" to "にょ",
            "ha" to "は", "hi" to "ひ", "hu" to "ふ", "fu" to "ふ", "he" to "へ", "ho" to "ほ",
            "hya" to "ひゃ", "hyu" to "ひゅ", "hyo" to "ひょ",
            "ma" to "ま", "mi" to "み", "mu" to "む", "me" to "め", "mo" to "も",
            "mya" to "みゃ", "myu" to "みゅ", "myo" to "みょ",
            "ya" to "や", "yu" to "ゆ", "yo" to "よ",
            "ra" to "ら", "ri" to "り", "ru" to "る", "re" to "れ", "ro" to "ろ",
            "rya" to "りゃ", "ryu" to "りゅ", "ryo" to "りょ",
            "wa" to "わ", "wo" to "を",
            "ga" to "が", "gi" to "ぎ", "gu" to "ぐ", "ge" to "げ", "go" to "ご",
            "gya" to "ぎゃ", "gyu" to "ぎゅ", "gyo" to "ぎょ",
            "za" to "ざ", "zi" to "じ", "ji" to "じ", "zu" to "ず", "ze" to "ぜ", "zo" to "ぞ",
            "ja" to "じゃ", "ju" to "じゅ", "je" to "じぇ", "jo" to "じょ",
            "zya" to "じゃ", "zyu" to "じゅ", "zyo" to "じょ",
            "da" to "だ", "di" to "ぢ", "du" to "づ", "de" to "で", "do" to "ど",
            "ba" to "ば", "bi" to "び", "bu" to "ぶ", "be" to "べ", "bo" to "ぼ",
            "bya" to "びゃ", "byu" to "びゅ", "byo" to "びょ",
            "pa" to "ぱ", "pi" to "ぴ", "pu" to "ぷ", "pe" to "ぺ", "po" to "ぽ",
            "pya" to "ぴゃ", "pyu" to "ぴゅ", "pyo" to "ぴょ",
            "vu" to "ゔ",
            "fa" to "ふぁ", "fi" to "ふぃ", "fe" to "ふぇ", "fo" to "ふぉ",
            "xa" to "ぁ", "xi" to "ぃ", "xu" to "ぅ", "xe" to "ぇ", "xo" to "ぉ",
            "xtu" to "っ",
            "xya" to "ゃ", "xyu" to "ゅ", "xyo" to "ょ",
            "la" to "ぁ", "li" to "ぃ", "lu" to "ぅ", "le" to "ぇ", "lo" to "ぉ",
            "ltu" to "っ",
            "lya" to "ゃ", "lyu" to "ゅ", "lyo" to "ょ",
            "xn" to "ん",
            "ye" to "いぇ"
        )
    }
}
