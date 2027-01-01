package com.mechboard.clipboard

/**
 * In-memory clipboard history for the clipboard modal. It keeps only the current
 * app session and never writes to disk, so copied text is not stored by MechBoard.
 */
object ClipboardHistory {
    const val MAX_ITEMS = 24
    const val MAX_ITEM_CHARS = 4000

    private val items = ArrayList<String>()

    @Synchronized
    fun add(text: String?) {
        val clean = cleanText(text) ?: return
        items.remove(clean)
        items.add(0, clean)
        while (items.size > MAX_ITEMS) items.removeAt(items.size - 1)
    }

    @Synchronized
    fun items(): List<String> = items.toList()

    @Synchronized
    fun clear() {
        items.clear()
    }

    /** Removes control characters and extra spaces. Null when nothing useful is left. */
    fun cleanText(text: String?): String? {
        if (text == null) return null
        val clean = text.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ')
            .replace(Regex("\\s+"), " ").trim().take(MAX_ITEM_CHARS)
        return clean.ifEmpty { null }
    }

    /** First few words of [text], used as the cell label. */
    fun label(text: String, maxWords: Int = 3): String {
        val clean = cleanText(text) ?: return ""
        val words = clean.split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return ""
        val picked = words.take(maxWords.coerceAtLeast(1)).joinToString(" ")
        val more = words.size > maxWords
        val cut = picked.length > 36
        val base = if (cut) picked.take(35).trimEnd() + "…" else picked
        return if (more && !base.endsWith("…")) "$base…" else base
    }
}
