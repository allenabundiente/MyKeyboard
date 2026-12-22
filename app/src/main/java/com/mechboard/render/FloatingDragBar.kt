package com.mechboard.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Drag handle on top of the floating keyboard panel. Touch and move it to move
 * the whole keyboard. It receives no typed text.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class FloatingDragBar(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onDragStart()
        fun onDrag(dx: Float, dy: Float)
        fun onDragEnd()
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private val labelView: TextView
    private var dragging = false
    private var lastRawX = 0f
    private var lastRawY = 0f

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        minimumHeight = (26 * density).toInt()
        setPadding((6 * density).toInt(), (3 * density).toInt(), (6 * density).toInt(), (3 * density).toInt())
        contentDescription = "Drag to move the keyboard"
        labelView = TextView(context).apply {
            text = "DRAG TO MOVE"
            gravity = Gravity.CENTER
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            isAllCaps = true
        }
        addView(labelView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        setBackgroundColor(BuiltinTheme.default.chassisBg)
        setColors(BuiltinTheme.default.chassisBg, BuiltinTheme.default.colorsFor("alpha", "alpha").face)
    }

    fun setColors(background: Int, text: Int) {
        setBackgroundColor(background)
        labelView.setTextColor(text)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = true
                lastRawX = event.rawX
                lastRawY = event.rawY
                parent?.requestDisallowInterceptTouchEvent(true)
                listener?.onDragStart()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging) return false
                val dx = event.rawX - lastRawX
                val dy = event.rawY - lastRawY
                lastRawX = event.rawX
                lastRawY = event.rawY
                listener?.onDrag(dx, dy)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!dragging) return false
                dragging = false
                listener?.onDragEnd()
                if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
