package com.mechboard.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Small local-only suggestion strip above the keys. It shows up to three words
 * and an optional local spelling or grammar hint, and hides itself when there is
 * nothing to show. It never stores typed text.
 */
@SuppressLint("ViewConstructor")
class SuggestionBar(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onSuggestionSelected(text: String)
        /** Called when the user taps the spelling or grammar hint to apply its fix. */
        fun onHintClicked() {}
    }

    var listener: Listener? = null

    private val items = ArrayList<TextView>(MAX_SUGGESTIONS)
    private val row = LinearLayout(context)
    private val hintView = TextView(context)
    private val pad = (8 * resources.displayMetrics.density).toInt()
    private val density = resources.displayMetrics.density
    private var suggestionsShown = false
    private var hintShown = false
    private var hintColor: Int = HINT_GRAMMAR

    init {
        orientation = VERTICAL
        visibility = View.GONE

        hintView.apply {
            gravity = Gravity.CENTER_VERTICAL
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
            setPadding(pad, pad / 2, pad, pad / 2)
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            setOnClickListener { if (hintShown) listener?.onHintClicked() }
        }
        addView(hintView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        row.apply {
            orientation = HORIZONTAL
            setPadding(pad, pad / 2, pad, pad / 2)
        }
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
            row.addView(item, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            items.add(item)
        }
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun setSuggestions(suggestions: List<String>) {
        suggestionsShown = suggestions.isNotEmpty()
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
        updateVisibility()
    }

    /** Shows a highlighted local spelling hint and/or grammar hint. Null hides one. */
    fun setHints(spelling: String?, grammar: String?) {
        val parts = ArrayList<String>(2)
        if (!spelling.isNullOrEmpty()) parts.add(spelling)
        if (!grammar.isNullOrEmpty()) parts.add(grammar)
        if (parts.isEmpty()) {
            hintShown = false
            hintView.visibility = View.GONE
            hintView.text = ""
            hintView.contentDescription = null
        } else {
            hintShown = true
            hintColor = if (!spelling.isNullOrEmpty()) HINT_SPELLING else HINT_GRAMMAR
            hintView.text = "Tap to fix: " + parts.joinToString("  •  ")
            hintView.contentDescription = "Tap to fix: " + parts.joinToString(", ")
            hintView.setTextColor(hintColor)
            hintView.background = GradientDrawable().apply {
                cornerRadius = 4f * density
                setColor(HINT_BACKGROUND)
                setStroke((1f * density).toInt().coerceAtLeast(1), hintColor)
            }
            hintView.visibility = View.VISIBLE
        }
        updateVisibility()
    }

    fun setColors(background: Int, text: Int) {
        setBackgroundColor(background)
        for (item in items) item.setTextColor(text)
    }

    private fun updateVisibility() {
        visibility = if (suggestionsShown || hintShown) View.VISIBLE else View.GONE
        row.visibility = if (suggestionsShown) View.VISIBLE else View.GONE
    }

    companion object {
        const val MAX_SUGGESTIONS = 3
        private const val HINT_SPELLING = 0xFFFF6B6B.toInt()
        private const val HINT_GRAMMAR = 0xFFFFB454.toInt()
        private const val HINT_BACKGROUND = 0x33000000
    }
}
