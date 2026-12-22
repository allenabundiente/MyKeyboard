package com.mechboard.emoji

import android.content.Context
import com.mechboard.pack.Json

/**
 * Saves recent emoji and the chosen skin tone. No typed text is stored here.
 * Uses device-protected storage so the emoji panel works on the lock screen too.
 */
class EmojiStore(context: Context) {
    private val appContext = context.applicationContext
    private val storageContext = try {
        appContext.createDeviceProtectedStorageContext()
    } catch (_: Exception) {
        appContext
    }
    private val prefs = storageContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun tone(): Int = try {
        prefs.getInt(KEY_TONE, 0).coerceIn(0, 5)
    } catch (_: ClassCastException) {
        0
    }

    fun saveTone(tone: Int) {
        prefs.edit().putInt(KEY_TONE, tone.coerceIn(0, 5)).apply()
    }

    /** Base emoji texts, newest first. */
    fun recentTexts(): List<String> {
        val raw = try {
            prefs.getString(KEY_RECENTS, null)
        } catch (_: ClassCastException) {
            null
        } ?: return emptyList()
        return try {
            val list = Json.parse(raw) as? List<*> ?: return emptyList()
            list.mapNotNull { it as? String }.filter { it.isNotEmpty() }.take(MAX_RECENTS)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addRecent(baseText: String) {
        if (baseText.isEmpty()) return
        val list = recentTexts().toMutableList()
        list.remove(baseText)
        list.add(0, baseText)
        while (list.size > MAX_RECENTS) list.removeAt(list.size - 1)
        prefs.edit().putString(KEY_RECENTS, Json.write(list)).apply()
    }

    private companion object {
        const val PREFS_NAME = "mechboard_emoji"
        const val KEY_TONE = "skin_tone"
        const val KEY_RECENTS = "recents"
        const val MAX_RECENTS = 36
    }
}
