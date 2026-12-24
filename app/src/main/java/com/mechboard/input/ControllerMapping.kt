package com.mechboard.input

/**
 * Game controller actions for the keyboard and their default button bindings.
 * Shared by the IME and the setup screen so button names never drift.
 * Key codes use the same numbers as android.view.KeyEvent.KEYCODE_BUTTON_*.
 *
 * The left stick and the D-pad always move the key highlight. Stick click types
 * the highlighted key by default. Every button action can be rebound.
 */
enum class ControllerAction(val prefKey: String, val label: String) {
    SEND("ctrl_send", "Send / Enter"),
    NAV_PRESS("ctrl_nav_press", "Type selected key"),
    MODE_SELECT("ctrl_mode_select", "Switch mode (normal/split/float)"),
    DELETE("ctrl_delete", "Delete"),
    EMOJI("ctrl_emoji", "Emoji panel"),
    SPACE("ctrl_space", "Space"),
    SHIFT("ctrl_shift", "Shift"),
    LAYER_SWITCH("ctrl_layer", "Numbers / letters layer"),
    CURSOR_LEFT("ctrl_cursor_left", "Cursor left"),
    CURSOR_RIGHT("ctrl_cursor_right", "Cursor right");

    companion object {
        const val KEYCODE_BUTTON_A = 96
        const val KEYCODE_BUTTON_B = 97
        const val KEYCODE_BUTTON_X = 99
        const val KEYCODE_BUTTON_Y = 100
        const val KEYCODE_BUTTON_L1 = 102
        const val KEYCODE_BUTTON_R1 = 103
        const val KEYCODE_BUTTON_L2 = 104
        const val KEYCODE_BUTTON_R2 = 105
        const val KEYCODE_BUTTON_THUMBL = 106
        const val KEYCODE_BUTTON_THUMBR = 107
        const val KEYCODE_BUTTON_START = 108
        const val KEYCODE_BUTTON_SELECT = 109
        const val KEYCODE_BUTTON_MODE = 110

        /** D-pad codes that move the key highlight when they come from a controller. */
        val navigationKeyCodes: Set<Int> = setOf(
            19, // KEYCODE_DPAD_UP
            20, // KEYCODE_DPAD_DOWN
            21, // KEYCODE_DPAD_LEFT
            22  // KEYCODE_DPAD_RIGHT
        )

        val defaults: Map<ControllerAction, Int> = mapOf(
            SEND to KEYCODE_BUTTON_A,
            NAV_PRESS to KEYCODE_BUTTON_THUMBL,
            MODE_SELECT to KEYCODE_BUTTON_SELECT,
            DELETE to KEYCODE_BUTTON_X,
            EMOJI to KEYCODE_BUTTON_Y,
            SPACE to KEYCODE_BUTTON_R1,
            SHIFT to KEYCODE_BUTTON_L1,
            LAYER_SWITCH to KEYCODE_BUTTON_B,
            CURSOR_LEFT to KEYCODE_BUTTON_L2,
            CURSOR_RIGHT to KEYCODE_BUTTON_R2
        )
    }
}

/**
 * One button code per action. No two actions share a code: binding a code that is
 * already used swaps the old action to this action's previous code.
 */
data class ControllerBindings(
    val assigned: Map<ControllerAction, Int> = ControllerAction.defaults
) {
    fun keyCode(action: ControllerAction): Int =
        assigned[action] ?: ControllerAction.defaults.getValue(action)

    fun actionFor(keyCode: Int): ControllerAction? =
        ControllerAction.entries.firstOrNull { keyCode(it) == keyCode }

    /** Binds [keyCode] to [action] and swaps any other action that had that code. */
    fun withBinding(action: ControllerAction, keyCode: Int): ControllerBindings {
        if (keyCode <= 0) return this
        val existing = actionFor(keyCode)
        val previous = keyCode(action)
        val out = LinkedHashMap<ControllerAction, Int>()
        for (entry in ControllerAction.entries) out[entry] = keyCode(entry)
        if (existing != null && existing != action) out[existing] = previous
        out[action] = keyCode
        return ControllerBindings(out)
    }

    /** True when every action has a distinct, positive key code. */
    fun isValid(): Boolean {
        val codes = ControllerAction.entries.map { keyCode(it) }
        return codes.all { it > 0 } && codes.distinct().size == codes.size
    }

    companion object {
        fun defaults(): ControllerBindings = ControllerBindings(ControllerAction.defaults)
    }
}
