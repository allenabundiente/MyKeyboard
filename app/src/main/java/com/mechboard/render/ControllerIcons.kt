package com.mechboard.render

import com.mechboard.R
import com.mechboard.input.ControllerAction
import com.mechboard.input.ControllerBindings
import com.mechboard.layout.KeyAction

/**
 * Maps controller button codes and actions to the bundled button icons.
 * Icons are drawn as small hints on the keys and in the keyboard toolbar.
 * Two-button combos have no single icon, so they show no hint icon.
 */
object ControllerIcons {
    /** Drawable for a controller key code, or null when this pack has no icon for it. */
    fun forKeyCode(keyCode: Int): Int? = when (keyCode) {
        ControllerAction.KEYCODE_BUTTON_A -> R.drawable.ctrl_a
        ControllerAction.KEYCODE_BUTTON_B -> R.drawable.ctrl_b
        ControllerAction.KEYCODE_BUTTON_X -> R.drawable.ctrl_x
        ControllerAction.KEYCODE_BUTTON_Y -> R.drawable.ctrl_y
        ControllerAction.KEYCODE_BUTTON_L1 -> R.drawable.ctrl_lb
        ControllerAction.KEYCODE_BUTTON_R1 -> R.drawable.ctrl_rb
        ControllerAction.KEYCODE_BUTTON_L2 -> R.drawable.ctrl_lt
        ControllerAction.KEYCODE_BUTTON_R2 -> R.drawable.ctrl_rt
        ControllerAction.KEYCODE_BUTTON_THUMBL -> R.drawable.ctrl_l_click
        ControllerAction.KEYCODE_BUTTON_THUMBR -> R.drawable.ctrl_r_click
        ControllerAction.KEYCODE_BUTTON_SELECT -> R.drawable.ctrl_share
        else -> null
    }

    /** Icon for one action's binding, or null when it is unbound, a combo or has no icon. */
    fun iconFor(bindings: ControllerBindings, action: ControllerAction): Int? {
        val chord = bindings.chord(action)
        if (!chord.isBound || chord.isCombo) return null
        return forKeyCode(chord.first)
    }

    /**
     * Key action to icon for the current bindings. Keys with a single-button
     * controller binding show that button icon at their corner as a hint.
     */
    fun keyHints(bindings: ControllerBindings): Map<KeyAction, Int> {
        val out = LinkedHashMap<KeyAction, Int>()
        fun add(keyAction: KeyAction, controllerAction: ControllerAction) {
            iconFor(bindings, controllerAction)?.let { out[keyAction] = it }
        }
        add(KeyAction.ENTER, ControllerAction.SEND)
        add(KeyAction.BACKSPACE, ControllerAction.DELETE)
        add(KeyAction.SPACE, ControllerAction.SPACE)
        add(KeyAction.SHIFT, ControllerAction.SHIFT)
        add(KeyAction.EMOJI, ControllerAction.EMOJI)
        add(KeyAction.LAYER_NUMBERS, ControllerAction.LAYER_SWITCH)
        add(KeyAction.LAYER_LETTERS, ControllerAction.LAYER_SWITCH)
        return out
    }
}
