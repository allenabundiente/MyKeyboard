package com.mechboard.clipboard

import android.content.Context
import com.mechboard.pack.Json

/**
 * Saves the clipboard history in device-protected storage so copied text is still
 * there after the app restarts. It saves copied text only, never typed text.
 */
class ClipboardStore(context: Context) {
    private val appContext = context.applicationContext
    private val storageContext = try {
        appContext.createDeviceProtectedStorageContext()
    } catch (_: Exception) {
        appContext
    }
    private val prefs = storageContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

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
        val raw = try {
            prefs.getString(KEY_HISTORY, null)
        } catch (_: ClassCastException) {
            null
        } ?: return emptyList()
        return try {
            val list = Json.parse(raw) as? List<*> ?: return emptyList()
            list.mapNotNull { ClipboardHistory.cleanText(it as? String) }
                .take(ClipboardHistory.MAX_ITEMS)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun save() {
        try {
            val list = ClipboardHistory.items()
            prefs.edit().putString(KEY_HISTORY, Json.write(list)).apply()
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val PREFS_NAME = "mechboard_clipboard"
        const val KEY_HISTORY = "history"
    }
}
