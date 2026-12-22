package com.mechboard.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Small local-only suggestion strip above the keys. It shows up to three words
 * and hides itself when there are none. It never stores typed text.
 */
@SuppressLint("ViewConstructor")
class SuggestionBar(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onSuggestionSelected(text: String)
    }

    var listener: Listener? = null

    private val items = ArrayList<TextView>(MAX_SUGGESTIONS)
    private val pad = (8 * resources.displayMetrics.density).toInt()

    init {
        orientation = HORIZONTAL
        setPadding(pad, pad / 2, pad, pad / 2)
        visibility = View.GONE
        for (i in 0 until MAX_SUGGESTIONS) {
            val item = TextView(context).apply {
                gravity = Gravity.CENTER
                typeface = Typeface.MONOSPACE
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                maxLines = 1
                setPadding(pad, pad, pad, pad)
                setOnClickListener { view ->
                    val word = view.tag as? String
                    if (!word.isNullOrEmpty()) listener?.onSuggestionSelected(word)
                }
            }
            addView(item, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            items.add(item)
        }
    }

    fun setSuggestions(suggestions: List<String>) {
        visibility = if (suggestions.isEmpty()) View.GONE else View.VISIBLE
        for (i in 0 until MAX_SUGGESTIONS) {
            val item = items[i]
            val word = suggestions.getOrNull(i)
            if (word == null) {
                item.visibility = View.GONE
                item.tag = null
            } else {
                item.visibility = View.VISIBLE
                item.text = word
                item.tag = word
                item.contentDescription = "Suggestion: $word"
            }
        }
    }

    fun setColors(background: Int, text: Int) {
        setBackgroundColor(background)
        for (item in items) item.setTextColor(text)
    }

    companion object {
        const val MAX_SUGGESTIONS = 3
    }
}
