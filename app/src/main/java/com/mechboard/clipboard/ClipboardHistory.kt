package com.mechboard.clipboard

/**
 * Clipboard history for the clipboard modal. It holds copied text only; typed text
 * is never added here. The list is kept in memory and can be restored from and saved
 * to device-protected storage by [ClipboardStore].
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

    /** Removes one saved entry. Returns true when the entry was found. */
    @Synchronized
    fun remove(text: String?): Boolean {
        val clean = cleanText(text) ?: return false
        return items.remove(clean)
    }

    @Synchronized
    fun clear() {
        items.clear()
    }

    /** Loads saved entries, newest first. Bad or empty entries are skipped. */
    @Synchronized
    fun restore(saved: List<String>) {
        items.clear()
        for (entry in saved.asReversed()) add(entry)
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
