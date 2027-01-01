package com.mechboard.clipboard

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
 * Clipboard modal: a grid of cells for copied text. Each cell shows only the first
 * few words as a label; tap a cell to insert the full text, or tap × to remove it.
 * The history is saved locally by [ClipboardStore] and is never sent anywhere.
 */
@SuppressLint("ViewConstructor")
class ClipboardPanel(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onClipSelected(text: String)
        fun onClipRemoved(text: String)
        fun onCloseClipboard()
        fun onClearClipboard()
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private val closeButton: TextView
    private val clearButton: TextView
    private val hintView: TextView
    private val grid: LinearLayout
    private var bgColor: Int = 0xFF0A0A09.toInt()
    private var textColor: Int = 0xFFE3DEC1.toInt()
    private var accentBg: Int = 0xFF1CA8A3.toInt()
    private var accentText: Int = 0xFF0E0E0C.toInt()
    private var items: List<String> = emptyList()

    init {
        orientation = VERTICAL
        setBackgroundColor(bgColor)

        val top = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((4 * density).toInt(), (3 * density).toInt(), (4 * density).toInt(), (3 * density).toInt())
        }
        val title = TextView(context).apply {
            text = "CLIPBOARD"
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding((8 * density).toInt(), 0, (8 * density).toInt(), 0)
            maxLines = 1
        }
        top.addView(title, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        clearButton = makeButton("CLEAR ALL", "Clear all saved clipboard entries") { listener?.onClearClipboard() }
        top.addView(clearButton)
        closeButton = makeButton("ABC", "Close clipboard and type") { listener?.onCloseClipboard() }
        top.addView(closeButton)
        addView(top, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        hintView = TextView(context).apply {
            text = "Tap a cell to paste. Tap × to remove a saved entry."
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setPadding((10 * density).toInt(), 0, (10 * density).toInt(), (4 * density).toInt())
            maxLines = 1
        }
        addView(hintView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        grid = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding((4 * density).toInt(), (2 * density).toInt(), (4 * density).toInt(), (4 * density).toInt())
        }
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        refresh()
    }

    private fun makeButton(label: String, description: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            contentDescription = description
            gravity = Gravity.CENTER
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
            includeFontPadding = false
            minimumWidth = (44 * density).toInt()
            minimumHeight = (36 * density).toInt()
            isClickable = true
            isFocusable = true
            setPadding((8 * density).toInt(), 0, (8 * density).toInt(), 0)
            setOnClickListener { onClick() }
        }

    fun setItems(newItems: List<String>) {
        items = newItems
        refresh()
    }

    private fun refresh() {
        grid.removeAllViews()
        val shown = items.take(MAX_CELLS)
        if (shown.isEmpty()) {
            val empty = TextView(context).apply {
                text = "No copied text yet. Copy text in any app, then open CLIP again."
                typeface = Typeface.MONOSPACE
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding((10 * density).toInt(), (10 * density).toInt(), (10 * density).toInt(), (10 * density).toInt())
                setTextColor(textColor)
            }
            grid.addView(empty, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            return
        }
        var index = 0
        while (index < shown.size) {
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                setPadding(0, (2 * density).toInt(), 0, (2 * density).toInt())
            }
            for (col in 0 until COLUMNS) {
                val item = shown.getOrNull(index) ?: break
                val cell = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = GradientDrawable().apply {
                        cornerRadius = 5f * density
                        setColor(0xFF1B1B18.toInt())
                        setStroke(1, (textColor and 0x00FFFFFF) or 0x55000000.toInt())
                    }
                }
                val label = TextView(context).apply {
                    text = ClipboardHistory.label(item)
                    contentDescription = "Clipboard cell: ${ClipboardHistory.label(item)}. Tap to paste."
                    typeface = Typeface.MONOSPACE
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    maxLines = 1
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((8 * density).toInt(), (10 * density).toInt(), (4 * density).toInt(), (10 * density).toInt())
                    tag = item
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { view ->
                        val full = view.tag as? String
                        if (!full.isNullOrEmpty()) listener?.onClipSelected(full)
                    }
                }
                cell.addView(label, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
                val remove = TextView(context).apply {
                    text = "×"
                    contentDescription = "Remove saved clipboard entry: ${ClipboardHistory.label(item)}"
                    gravity = Gravity.CENTER
                    typeface = Typeface.MONOSPACE
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    includeFontPadding = false
                    minWidth = (28 * density).toInt()
                    minimumHeight = (36 * density).toInt()
                    setPadding((4 * density).toInt(), 0, (8 * density).toInt(), 0)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { listener?.onClipRemoved(item) }
                }
                cell.addView(remove, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
                row.addView(
                    cell,
                    LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (col > 0) marginStart = (4 * density).toInt()
                        if (col < COLUMNS - 1) marginEnd = (4 * density).toInt()
                    }
                )
                index++
            }
            grid.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
    }

    fun setColors(chassisBg: Int, text: Int, activeBg: Int, activeText: Int) {
        bgColor = chassisBg
        textColor = text
        accentBg = activeBg
        accentText = activeText
        setBackgroundColor(bgColor)
        hintView.setTextColor(textColor)
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child is TextView) child.setTextColor(textColor)
            if (child is LinearLayout) {
                for (j in 0 until child.childCount) {
                    (child.getChildAt(j) as? TextView)?.setTextColor(textColor)
                }
            }
        }
        clearButton.setTextColor(textColor)
        closeButton.setTextColor(textColor)
        refresh()
    }

    private companion object {
        const val COLUMNS = 3
        const val MAX_CELLS = 9
    }
}
