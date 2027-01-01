package com.mechboard.clipboard

/**
 * Clipboard history for the clipboard modal. It holds copied text only; typed text
 * is never added here. The list is kept in memory and can be restored from and saved
 * to device-protected storage by [ClipboardStore].
 */
object ClipboardHistory {
    /** One entry per clipboard cell, so every saved entry is visible and can be removed. */
    const val MAX_ITEMS = 9
    const val MAX_ITEM_CHARS = 4000

    private const val LABEL_WORDS = 3
    private const val LABEL_CHARS = 36
    private val SPACES = Regex("\\s+")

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

    /** Collapses spaces and control characters. Null when nothing useful is left. */
    fun cleanText(text: String?): String? {
        if (text == null) return null
        val clean = text.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ')
            .replace(SPACES, " ").trim().take(MAX_ITEM_CHARS)
        return clean.ifEmpty { null }
    }

    /** First few words of [text], used as the cell label. */
    fun label(text: String): String {
        val words = cleanText(text)?.split(' ')?.filter { it.isNotEmpty() } ?: return ""
        val picked = words.take(LABEL_WORDS).joinToString(" ")
        val base = if (picked.length > LABEL_CHARS) {
            picked.take(LABEL_CHARS - 1).trimEnd() + "…"
        } else {
            picked
        }
        return if (words.size > LABEL_WORDS && !base.endsWith("…")) "$base…" else base
    }
}
