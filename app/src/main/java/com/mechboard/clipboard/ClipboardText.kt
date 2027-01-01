package com.mechboard.clipboard

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context

/**
 * Reads the current clipboard text once. It returns null for empty clips, non-text
 * clips and clips that the copying app marks as sensitive (for example password
 * managers). The caller decides if the text is kept.
 */
fun readClipboardText(context: Context): String? = try {
    val cm = context.getSystemService(ClipboardManager::class.java)
    val clip = cm?.primaryClip
    if (clip == null || clip.itemCount <= 0) {
        null
    } else {
        val description = clip.description
        val sensitive = description?.extras
            ?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true
        if (sensitive || description?.hasMimeType("text/plain") != true) {
            null
        } else {
            clip.getItemAt(0).coerceToText(context)?.toString()
        }
    }
} catch (_: Exception) {
    null
}
