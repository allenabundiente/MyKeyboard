package com.mechboard.input

/**
 * Game controller actions for the keyboard and their default button bindings.
 * Shared by the IME and the setup screen so button names never drift.
 * Key codes use the same numbers as android.view.KeyEvent.KEYCODE_BUTTON_*.
 */
enum class ControllerAction(val prefKey: String, val label: String) {
    SEND("ctrl_send", "Send / Enter"),
    DELETE("ctrl_delete", "Delete"),
    EMOJI("ctrl_emoji", "Emoji panel"),
    SPACE("ctrl_space", "Space"),
    SHIFT("ctrl_shift", "Shift");

    companion object {
        const val KEYCODE_BUTTON_A = 96
        const val KEYCODE_BUTTON_B = 97
        const val KEYCODE_BUTTON_X = 99
        const val KEYCODE_BUTTON_Y = 100
        const val KEYCODE_BUTTON_L1 = 102
        const val KEYCODE_BUTTON_R1 = 103

        val defaults: Map<ControllerAction, Int> = mapOf(
            SEND to KEYCODE_BUTTON_A,
            DELETE to KEYCODE_BUTTON_X,
            EMOJI to KEYCODE_BUTTON_Y,
            SPACE to KEYCODE_BUTTON_R1,
            SHIFT to KEYCODE_BUTTON_L1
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
