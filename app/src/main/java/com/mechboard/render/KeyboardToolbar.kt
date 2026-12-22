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
import com.mechboard.layout.LayoutConfig

/**
 * Small strip above the keyboard with settings, key mode (normal, split, floating)
 * and the number row toggle. Text only, no typed text is stored.
 */
@SuppressLint("ViewConstructor")
class KeyboardToolbar(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onSettingsClicked()
        fun onModeSelected(mode: String)
        fun onNumberRowToggled(enabled: Boolean)
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private val settingsButton: TextView
    private val modeButtons = LinkedHashMap<String, TextView>()
    private val numberButton: TextView
    private var currentMode: String = LayoutConfig.MODE_WHOLE
    private var numberRowOn: Boolean = false
    private var bgColor: Int = BuiltinTheme.default.chassisBg
    private var textColor: Int = BuiltinTheme.default.colorsFor("alpha", "alpha").face
    private var activeBg: Int = BuiltinTheme.default.shiftOneShot.face
    private var activeText: Int = BuiltinTheme.default.shiftOneShot.text

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = (30 * density).toInt()
        setPadding((4 * density).toInt(), (2 * density).toInt(), (4 * density).toInt(), (2 * density).toInt())
        settingsButton = makeButton("SET", "Keyboard settings") { listener?.onSettingsClicked() }
        addView(settingsButton)
        addView(spacer())
        addModeButton(LayoutConfig.MODE_WHOLE, "NORMAL")
        addModeButton(LayoutConfig.MODE_SPLIT, "SPLIT")
        addModeButton(LayoutConfig.MODE_FLOATING, "FLOAT")
        addView(spacer())
        numberButton = makeButton("123", "Show number row") {
            setNumberRow(!numberRowOn)
            listener?.onNumberRowToggled(numberRowOn)
        }
        addView(numberButton)
        refresh()
    }

    private fun spacer(): View = View(context).apply {
        layoutParams = LayoutParams(0, 1, 1f)
    }

    private fun addModeButton(mode: String, label: String) {
        val button = makeButton(label, "$label keyboard mode") {
            setMode(mode)
            listener?.onModeSelected(mode)
        }
        modeButtons[mode] = button
        addView(button)
    }

    private fun makeButton(label: String, description: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            contentDescription = description
            gravity = Gravity.CENTER
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            isClickable = true
            isFocusable = true
            setPadding((6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
            setOnClickListener { onClick() }
        }

    fun setMode(mode: String) {
        val clean = when (mode) {
            LayoutConfig.MODE_SPLIT, LayoutConfig.MODE_FLOATING -> mode
            else -> LayoutConfig.MODE_WHOLE
        }
        if (currentMode == clean) return
        currentMode = clean
        refresh()
    }

    fun setNumberRow(enabled: Boolean) {
        if (numberRowOn == enabled) return
        numberRowOn = enabled
        refresh()
    }

    fun setColors(background: Int, text: Int, activeBackground: Int, activeText: Int) {
        bgColor = background
        textColor = text
        activeBg = activeBackground
        this.activeText = activeText
        refresh()
    }

    private fun refresh() {
        setBackgroundColor(bgColor)
        style(settingsButton, active = false)
        for ((mode, button) in modeButtons) {
            style(button, active = mode == currentMode)
        }
        style(numberButton, active = numberRowOn)
    }

    private fun style(button: TextView, active: Boolean) {
        button.setTextColor(if (active) activeText else textColor)
        val shape = GradientDrawable().apply {
            cornerRadius = 4f * density
            setColor(if (active) activeBg else 0x00000000)
        }
        button.background = shape
    }
}
