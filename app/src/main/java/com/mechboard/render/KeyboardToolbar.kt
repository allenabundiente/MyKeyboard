package com.mechboard.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mechboard.layout.KeyboardLanguages
import com.mechboard.layout.LayoutConfig
import com.mechboard.settings.SettingsLimits

/**
 * Small strip above the keyboard with settings, key mode (normal, split, floating),
 * one-handed side and the number row toggle. Text only, no typed text is stored.
 */
@SuppressLint("ViewConstructor")
class KeyboardToolbar(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onSettingsClicked()
        fun onClipboardClicked() {}
        fun onLanguageClicked() {}
        fun onModeSelected(mode: String)
        fun onOneHandedSelected(mode: String)
        fun onNumberRowToggled(enabled: Boolean)
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private val settingsButton: TextView
    private val clipboardButton: TextView
    private val languageButton: TextView
    private val controllerHint: ImageView
    private val modeButtons = LinkedHashMap<String, TextView>()
    private val oneHandButton: TextView
    private val numberButton: TextView
    private var currentMode: String = LayoutConfig.MODE_WHOLE
    private var oneHanded: String = SettingsLimits.ONE_HANDED_OFF
    private var numberRowOn: Boolean = false
    private var bgColor: Int = BuiltinTheme.default.chassisBg
    private var textColor: Int = BuiltinTheme.default.colorsFor("alpha", "alpha").face
    private var activeBg: Int = BuiltinTheme.default.shiftOneShot.face
    private var activeText: Int = BuiltinTheme.default.shiftOneShot.text

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        // Slightly taller bar, with wider and taller button targets for thumbs.
        minimumHeight = (36 * density).toInt()
        setPadding((4 * density).toInt(), 0, (4 * density).toInt(), 0)
        settingsButton = makeButton("SET", "Keyboard settings") { listener?.onSettingsClicked() }
        addView(settingsButton)
        clipboardButton = makeButton("CLIP", "Open clipboard") { listener?.onClipboardClicked() }
        notificationWidthFix(clipboardButton)
        addView(clipboardButton)
        languageButton = makeButton("EN", "Keyboard language: English. Tap to switch.") {
            listener?.onLanguageClicked()
        }
        notificationWidthFix(languageButton)
        addView(languageButton)
        addView(spacer())
        // Small icon of the controller button that cycles the keyboard mode.
        controllerHint = ImageView(context).apply {
            visibility = View.GONE
            contentDescription = "Controller button for keyboard mode"
            layoutParams = LayoutParams((18 * density).toInt(), (18 * density).toInt()).apply {
                gravity = Gravity.CENTER_VERTICAL
                marginEnd = (2 * density).toInt()
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        addView(controllerHint)
        addModeButton(LayoutConfig.MODE_WHOLE, "NORMAL")
        addModeButton(LayoutConfig.MODE_SPLIT, "SPLIT")
        addModeButton(LayoutConfig.MODE_FLOATING, "FLOAT")
        oneHandButton = makeButton("1H", "One-handed typing: off") {
            setOneHanded(SettingsLimits.nextOneHanded(oneHanded))
            listener?.onOneHandedSelected(oneHanded)
        }
        addView(oneHandButton)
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

    /** Slightly smaller minimum width for the extra clipboard button. */
    private fun notificationWidthFix(button: TextView) {
        button.minimumWidth = (36 * density).toInt()
        button.setPadding((3 * density).toInt(), 0, (3 * density).toInt(), 0)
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            maxLines = 1
            includeFontPadding = false
            // Keep targets at least 40 x 36 dp so all buttons fit in the narrower
            // one-handed panel on phones.
            minimumWidth = (40 * density).toInt()
            minimumHeight = (36 * density).toInt()
            isClickable = true
            isFocusable = true
            setPadding((4 * density).toInt(), 0, (4 * density).toInt(), 0)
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

    fun setOneHanded(mode: String) {
        val clean = SettingsLimits.normalizeOneHanded(mode)
        if (oneHanded == clean) return
        oneHanded = clean
        refresh()
    }

    fun setNumberRow(enabled: Boolean) {
        if (numberRowOn == enabled) return
        numberRowOn = enabled
        refresh()
    }

    /** Updates the language button label (EN, JA or KO). */
    fun setLanguage(language: String) {
        val code = KeyboardLanguages.normalize(language)
        val label = KeyboardLanguages.shortLabel(code)
        if (languageButton.text == label) return
        languageButton.text = label
        languageButton.contentDescription =
            "Keyboard language: ${KeyboardLanguages.label(code)}. Tap to switch."
    }

    /** Drawable icon of the controller mode button, or null to hide the hint. */
    fun setControllerModeHint(iconRes: Int?) {
        if (iconRes == null || iconRes == 0) {
            if (controllerHint.visibility != View.GONE) controllerHint.visibility = View.GONE
            return
        }
        controllerHint.setImageResource(iconRes)
        if (controllerHint.visibility != View.VISIBLE) controllerHint.visibility = View.VISIBLE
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
        style(clipboardButton, active = false)
        style(languageButton, active = false)
        for ((mode, button) in modeButtons) {
            style(button, active = mode == currentMode)
        }
        val oneLabel = when (oneHanded) {
            SettingsLimits.ONE_HANDED_LEFT -> "1H L"
            SettingsLimits.ONE_HANDED_RIGHT -> "1H R"
            else -> "1H"
        }
        oneHandButton.text = oneLabel
        oneHandButton.contentDescription = when (oneHanded) {
            SettingsLimits.ONE_HANDED_LEFT -> "One-handed typing: left thumb"
            SettingsLimits.ONE_HANDED_RIGHT -> "One-handed typing: right thumb"
            else -> "One-handed typing: off"
        }
        style(oneHandButton, active = oneHanded != SettingsLimits.ONE_HANDED_OFF)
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
