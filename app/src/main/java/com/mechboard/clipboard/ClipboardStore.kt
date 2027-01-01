package com.mechboard.clipboard

import android.content.Context
import com.mechboard.pack.Json

/**
 * Saves the clipboard history in device-protected storage so copied text is still
 * there after the app restarts. It saves copied text only, never typed text.
 */
class ClipboardStore(context: Context) {
    private val prefs = context.applicationContext
        .createDeviceProtectedStorageContext()
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        ClipboardHistory.restore(loadSaved())
    }

    fun items(): List<String> = ClipboardHistory.items()

    /** Adds copied text and saves the history. */
    fun add(text: String?) {
        if (ClipboardHistory.cleanText(text) == null) return
        ClipboardHistory.add(text)
        save()
    }

    /** Removes one saved entry and saves the history. */
    fun remove(text: String?) {
        if (ClipboardHistory.remove(text)) save()
    }

    /** Removes all saved entries and saves the empty history. */
    fun clear() {
        ClipboardHistory.clear()
        save()
    }

    private fun loadSaved(): List<String> {
        return try {
            val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
            val list = Json.parse(raw) as? List<*> ?: return emptyList()
            list.mapNotNull { ClipboardHistory.cleanText(it as? String) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun save() {
        try {
            prefs.edit().putString(KEY_HISTORY, Json.write(ClipboardHistory.items())).apply()
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val PREFS_NAME = "mechboard_clipboard"
        const val KEY_HISTORY = "history"
    }
}
