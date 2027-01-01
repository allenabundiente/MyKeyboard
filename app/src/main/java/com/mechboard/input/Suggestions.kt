package com.mechboard.input

import java.util.Locale

/**
 * Small offline English dictionary and typo table used for suggestions and basic autocorrect.
 * All data is static and built into the app. Typed text is never stored or sent anywhere.
 */
object LocalDictionary {

    /** Common words ordered roughly by frequency, so the most likely suggestion comes first. */
    val words: List<String> = listOf(
        "the", "be", "to", "of", "and", "a", "in", "that", "have", "i", "it", "for", "not", "on",
        "with", "he", "as", "you", "do", "at", "this", "but", "his", "by", "from", "they", "we",
        "say", "her", "she", "or", "an", "will", "my", "one", "all", "would", "there", "their",
        "what", "so", "up", "out", "if", "about", "who", "get", "which", "go", "me", "when", "make",
        "can", "like", "time", "no", "just", "him", "know", "take", "people", "into", "year",
        "your", "good", "some", "could", "them", "see", "other", "than", "then", "now", "look",
        "only", "come", "its", "over", "think", "also", "back", "after", "use", "two", "how",
        "our", "work", "first", "well", "way", "even", "new", "want", "because", "any", "these",
        "give", "day", "most", "us", "is", "are", "was", "were", "been", "has", "had", "did",
        "does", "doing", "done", "said", "says", "going", "got", "made", "more", "very", "here",
        "where", "why", "need", "should", "must", "might", "may", "such", "each", "every", "much",
        "many", "few", "little", "own", "same", "different", "big", "small", "long", "short",
        "high", "low", "old", "young", "right", "left", "hand", "hands", "word", "words", "world",
        "life", "home", "house", "school", "phone", "text", "message", "email", "name", "number",
        "please", "thanks", "thank", "sorry", "okay", "yes", "maybe", "sure", "really", "too",
        "again", "never", "always", "often", "sometimes", "still", "already", "almost", "enough",
        "something", "anything", "nothing", "everything", "everyone", "someone", "anyone", "nobody",
        "today", "tomorrow", "yesterday", "morning", "evening", "night", "week", "month", "minute",
        "second", "hour", "help", "hello", "helpful", "held", "hi", "hey", "bye", "goodbye",
        "welcome", "friend", "friends", "family", "mother", "father", "brother", "sister", "child",
        "children", "man", "woman", "boy", "girl", "water", "food", "coffee", "tea", "book",
        "books", "music", "movie", "game", "games", "computer", "keyboard", "internet", "online",
        "offline", "local", "send", "sent", "write", "read", "call", "called", "open", "close",
        "start", "stop", "run", "walk", "talk", "speak", "listen", "watch", "play", "eat", "drink",
        "sleep", "live", "love", "feel", "find", "found", "keep", "kept", "leave", "put", "set",
        "try", "ask", "tell", "told", "show", "given", "turn", "move", "bring", "happen",
        "believe", "remember", "forget", "understand", "mean", "let", "begin", "seem", "receive",
        "separate", "definitely", "occurred", "thought", "through", "though",
        "don't", "can't", "won't", "isn't", "aren't", "wasn't", "weren't", "didn't", "doesn't",
        "couldn't", "wouldn't", "shouldn't", "i'm", "i've", "i'll", "i'd", "you're", "you've",
        "you'll", "we're", "we've", "they're", "they've", "he's", "she's", "it's", "that's",
        "there's", "what's", "let's",
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday",
        "january", "february", "march", "april", "june", "july", "august", "september",
        "october", "november", "december", "spring", "summer", "autumn", "winter",
        "red", "blue", "green", "yellow", "black", "white", "orange", "purple", "pink",
        "brown", "gray", "grey", "light", "dark", "fast", "slow", "early", "late",
        "easy", "hard", "best", "better", "busy", "free", "ready", "safe", "fun", "cool",
        "buy", "pay", "paid", "cost", "price", "money", "bank", "card", "order", "sell",
        "meet", "meeting", "wait", "waiting", "check", "change", "choose", "decide",
        "explain", "describe", "learn", "teach", "study", "finish", "complete", "prepare",
        "plan", "share", "save", "delete", "add", "remove", "click", "type", "paste", "copy",
        "cut", "edit", "create", "build", "fix", "test", "turn", "return", "visit", "travel",
        "drive", "ride", "arrive", "leave", "enter", "exit", "follow", "continue", "begin",
        "end", "happen", "expect", "hope", "wish", "prefer", "agree", "disagree", "allow",
        "deny", "win", "lose", "laugh", "cry", "smile", "sing", "cook", "clean", "wash",
        "wear", "carry", "split", "climb", "draw", "paint", "count", "measure", "compare",
        "address", "street", "city", "town", "country", "place", "room", "door", "window",
        "table", "chair", "bed", "car", "bus", "train", "plane", "bike", "road", "map",
        "weather", "rain", "snow", "wind", "sun", "moon", "star", "sky", "tree", "flower",
        "dog", "cat", "bird", "fish", "idea", "question", "answer", "problem", "reason",
        "result", "report", "page", "file", "folder", "screen", "button", "app", "website",
        "password", "account", "photo", "video", "picture", "note", "list", "item", "group",
        "team", "staff", "boss", "teacher", "student", "doctor", "nurse", "driver", "customer",
        "happy", "sad", "angry", "tired", "hungry", "thirsty", "sick", "strong", "weak",
        "kind", "smart", "funny", "quiet", "loud", "clean", "dirty", "full", "empty",
        "open", "closed", "true", "false", "yes", "maybe", "sure", "ok", "welcome",
        "million", "billion", "hundred", "thousand", "dozen", "half", "quarter", "double",
        "single", "around", "between", "under", "above", "behind", "beside", "inside",
        "outside", "during", "before", "until", "since", "while", "however", "therefore",
        "because", "although", "unless", "instead", "also", "already", "almost", "enough"
    ).distinct()

    private val wordSet: Set<String> = words.toHashSet()

    /** Frequent typing mistakes mapped to the intended word. Keys are lowercase. */
    private val commonTypos: Map<String, String> = mapOf(
        "teh" to "the",
        "adn" to "and",
        "nad" to "and",
        "taht" to "that",
        "thier" to "their",
        "recieve" to "receive",
        "seperate" to "separate",
        "definately" to "definitely",
        "occured" to "occurred",
        "wich" to "which",
        "jsut" to "just",
        "becuase" to "because",
        "freind" to "friend",
        "peopel" to "people",
        "realy" to "really",
        "agian" to "again",
        "woudl" to "would",
        "coudl" to "could",
        "shoudl" to "should",
        "thnik" to "think",
        "helo" to "hello",
        "hlep" to "help",
        "thnaks" to "thanks",
        "thsi" to "this",
        "wnat" to "want",
        "dont" to "don't",
        "cant" to "can't",
        "wont" to "won't",
        "im" to "i'm",
        "ive" to "i've",
        "youre" to "you're",
        "thats" to "that's",
        "isnt" to "isn't",
        "doesnt" to "doesn't",
        "didnt" to "didn't",
        "couldnt" to "couldn't",
        "wouldnt" to "wouldn't",
        "shouldnt" to "shouldn't"
    )

    fun contains(word: String): Boolean = normalize(word) in wordSet

    /**
     * Up to [limit] completions and near-miss corrections for [prefix], in a useful order.
     * The typed capitalization is applied to every suggestion.
     */
    fun suggestionsFor(prefix: String, limit: Int = 3): List<String> {
        if (limit <= 0) return emptyList()
        val raw = prefix.trim()
        if (raw.isEmpty()) return emptyList()
        val lower = normalize(raw)
        if (lower.isEmpty()) return emptyList()
        val found = LinkedHashSet<String>()
        for (word in words) {
            if (word.startsWith(lower) && word != lower) {
                found.add(word)
                if (found.size >= limit) break
            }
        }
        if (found.size < limit && lower !in wordSet) {
            for (word in words) {
                if (kotlin.math.abs(word.length - lower.length) > 1) continue
                if (isOneEditAway(lower, word)) {
                    found.add(word)
                    if (found.size >= limit) break
                }
            }
        }
        return found.take(limit).map { matchCase(raw, it) }
    }

    /**
     * Returns the best offline spelling fix for [word], or null when no safe fix exists.
     * Known typos win first. Otherwise a unique word one edit away is used.
     * Acronyms and mixed-case words are left alone.
     */
    fun bestCorrection(word: String): String? {
        val trimmed = word.trim()
        if (trimmed.length < 2) return null
        val letters = trimmed.filter { it.isLetter() }
        if (letters.length > 1 && letters.all { it.isUpperCase() }) return null
        if (letters.drop(1).any { it.isUpperCase() }) return null
        val lower = normalize(trimmed)
        if (lower.isEmpty() || lower in wordSet) return null
        commonTypos[lower]?.let { return it }
        if (lower.length < 3) return null
        var match: String? = null
        for (candidate in words) {
            if (kotlin.math.abs(candidate.length - lower.length) > 1) continue
            if (isOneEditAway(lower, candidate)) {
                // Several words fit equally well; do not guess between them.
                if (match != null) return null
                match = candidate
            }
        }
        return match
    }

    /** Applies the capitalization of [typed] to [word]. */
    fun matchCase(typed: String, word: String): String {
        if (typed.isEmpty() || word.isEmpty()) return word
        val letters = typed.filter { it.isLetter() }
        if (letters.length > 1 && letters.all { it.isUpperCase() }) {
            return word.uppercase(Locale.ROOT)
        }
        val first = typed.firstOrNull { it.isLetter() } ?: return word
        if (first.isUpperCase()) {
            return word[0].uppercaseChar() + word.substring(1).lowercase(Locale.ROOT)
        }
        return word.lowercase(Locale.ROOT)
    }

    private fun normalize(word: String): String =
        word.trim().lowercase(Locale.ROOT).replace('\u2019', '\'')

    /** True when [a] and [b] differ by one insertion, deletion, substitution or adjacent swap. */
    internal fun isOneEditAway(a: String, b: String): Boolean {
        if (a == b) return false
        val la = a.length
        val lb = b.length
        if (kotlin.math.abs(la - lb) > 1) return false
        if (la == lb) {
            var diff = -1
            for (i in 0 until la) {
                if (a[i] != b[i]) {
                    if (diff < 0) {
                        diff = i
                    } else {
                        return diff == i - 1 && a[diff] == b[i] && a[i] == b[diff]
                    }
                }
            }
            return diff >= 0
        }
        val longer = if (la > lb) a else b
        val shorter = if (la > lb) b else a
        var i = 0
        var j = 0
        var skipped = false
        while (i < longer.length && j < shorter.length) {
            if (longer[i] == shorter[j]) {
                i++
                j++
            } else {
                if (skipped) return false
                skipped = true
                i++
            }
        }
        return true
    }
}
