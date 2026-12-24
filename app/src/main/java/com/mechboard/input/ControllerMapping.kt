package com.mechboard.input

/**
 * A controller binding: one button, or two buttons pressed together as a combo.
 * Key codes use the same numbers as android.view.KeyEvent.KEYCODE_BUTTON_*.
 * Code 0 means the action is not bound.
 */
data class ControllerChord(val first: Int = 0, val second: Int = 0) {
    val isBound: Boolean get() = first > 0
    val isCombo: Boolean get() = first > 0 && second > 0

    /** Bound button codes, from one to two entries. */
    val codes: List<Int>
        get() = when {
            first <= 0 -> emptyList()
            second > 0 && second != first -> listOf(first, second)
            else -> listOf(first)
        }

    fun contains(code: Int): Boolean =
        code > 0 && (code == first || (second > 0 && code == second))

    companion object {
        val NONE = ControllerChord(0, 0)

        fun single(keyCode: Int): ControllerChord =
            if (keyCode > 0) ControllerChord(keyCode, 0) else NONE

        /** Two different codes make a combo. Equal or bad codes fall back to one button. */
        fun combo(first: Int, second: Int): ControllerChord = when {
            first <= 0 || second <= 0 || first == second -> single(if (first > 0) first else second)
            else -> ControllerChord(first, second)
        }
    }
}

/**
 * Game controller actions for the keyboard and their default button bindings.
 * Shared by the IME and the setup screen so button names never drift.
 *
 * The left stick and the D-pad always move the key highlight. The right stick
 * always seeks in the text. Every button action can be rebound to one button
 * or to a two-button combo. Actions without a default binding start as "not set".
 * Toggle assistive touch also works when the keyboard is closed: press its combo
 * (or single button) to show or hide the floating button. In cursor mode, cursor
 * autoscroll turns the right stick into a scroll control until a click or cancel.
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
    NUMBER_ROW("ctrl_number_row", "Number row on/off"),
    CURSOR_LEFT("ctrl_cursor_left", "Cursor left"),
    CURSOR_RIGHT("ctrl_cursor_right", "Cursor right"),
    EXIT_KEYBOARD("ctrl_exit_keyboard", "Hide keyboard"),
    RECENT_APPS("ctrl_recent_apps", "Open recent apps"),
    SELECT_ALL("ctrl_select_all", "Select all"),
    COPY("ctrl_copy", "Copy"),
    CUT("ctrl_cut", "Cut"),
    PASTE("ctrl_paste", "Paste"),
    UNDO("ctrl_undo", "Undo"),
    REDO("ctrl_redo", "Redo"),
    DELETE_WORD("ctrl_delete_word", "Delete word"),
    TAB("ctrl_tab", "Tab"),
    ASSISTIVE_TOUCH("ctrl_assistive_touch", "Toggle assistive touch (works outside keyboard)"),
    CURSOR_SCROLL("ctrl_cursor_scroll", "Cursor autoscroll (mouse mode)");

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

        /** True for controller button key codes (gamepad buttons and extra buttons). */
        fun isControllerButtonCode(code: Int): Boolean =
            code in KEYCODE_BUTTON_A..KEYCODE_BUTTON_MODE || code in 188..203

        /** D-pad codes that move the key highlight when they come from a controller. */
        val navigationKeyCodes: Set<Int> = setOf(
            19, // KEYCODE_DPAD_UP
            20, // KEYCODE_DPAD_DOWN
            21, // KEYCODE_DPAD_LEFT
            22  // KEYCODE_DPAD_RIGHT
        )

        val defaults: Map<ControllerAction, ControllerChord> = mapOf(
            SEND to ControllerChord.single(KEYCODE_BUTTON_A),
            NAV_PRESS to ControllerChord.single(KEYCODE_BUTTON_THUMBL),
            MODE_SELECT to ControllerChord.single(KEYCODE_BUTTON_SELECT),
            DELETE to ControllerChord.single(KEYCODE_BUTTON_X),
            EMOJI to ControllerChord.single(KEYCODE_BUTTON_Y),
            SPACE to ControllerChord.single(KEYCODE_BUTTON_R1),
            SHIFT to ControllerChord.single(KEYCODE_BUTTON_L1),
            LAYER_SWITCH to ControllerChord.single(KEYCODE_BUTTON_B),
            CURSOR_LEFT to ControllerChord.single(KEYCODE_BUTTON_L2),
            CURSOR_RIGHT to ControllerChord.single(KEYCODE_BUTTON_R2),
            EXIT_KEYBOARD to ControllerChord.single(KEYCODE_BUTTON_START),
            CURSOR_SCROLL to ControllerChord.single(KEYCODE_BUTTON_THUMBR)
        )
    }
}

/**
 * Button bindings for every action. No button is used twice: binding a button or
 * combo that is already used moves the old binding. Actions may be unbound.
 */
data class ControllerBindings(
    val assigned: Map<ControllerAction, ControllerChord> = ControllerAction.defaults
) {
    fun chord(action: ControllerAction): ControllerChord =
        assigned[action] ?: ControllerAction.defaults[action] ?: ControllerChord.NONE

    /** First button code of the binding, or 0 when the action is not bound. */
    fun keyCode(action: ControllerAction): Int = chord(action).first

    /** Action bound to one button alone, or null. Combo buttons are skipped. */
    fun actionFor(keyCode: Int): ControllerAction? {
        if (keyCode <= 0) return null
        return ControllerAction.entries.firstOrNull {
            val c = chord(it)
            !c.isCombo && c.first == keyCode
        }
    }

    /** True when [keyCode] is one part of a two-button combo binding. */
    fun isComboMember(keyCode: Int): Boolean {
        if (keyCode <= 0) return false
        return ControllerAction.entries.any { chord(it).isCombo && chord(it).contains(keyCode) }
    }

    /**
     * Action for a pressed button. [held] holds every button that is down now.
     * A two-button combo wins when both of its buttons are held. A button that is
     * part of a combo does nothing when it is pressed alone.
     */
    fun actionForPress(keyCode: Int, held: Collection<Int>): ControllerAction? {
        if (keyCode <= 0) return null
        for (action in ControllerAction.entries) {
            val c = chord(action)
            if (c.isCombo && c.contains(keyCode) && held.any { it != keyCode && c.contains(it) }) return action
        }
        return actionFor(keyCode)
    }

    /** Binds [keyCode] to [action]. Bad codes and the same code change nothing. */
    fun withBinding(action: ControllerAction, keyCode: Int): ControllerBindings =
        if (keyCode <= 0) this else withChord(action, ControllerChord.single(keyCode))

    /** Removes the binding for [action]. Other actions keep their buttons. */
    fun withoutBinding(action: ControllerAction): ControllerBindings {
        val out = list(assigned)
        out[action] = ControllerChord.NONE
        return ControllerBindings(out)
    }

    /**
     * Binds [chord] to [action]. An empty chord removes the binding. If another
     * action uses one of the new buttons, that action loses the button. An action
     * that loses its only button gets a released button from this action, or
     * becomes unbound when there is none.
     */
    fun withChord(action: ControllerAction, chord: ControllerChord): ControllerBindings {
        val clean = ControllerChord.combo(chord.first, chord.second)
        val out = list(assigned)
        if (!clean.isBound) {
            out[action] = ControllerChord.NONE
            return ControllerBindings(out)
        }
        val previous = chord(action)
        if (previous == clean) return this
        val released = previous.codes.filter { it !in clean.codes }
        val displaced = ArrayList<ControllerAction>()
        for (entry in ControllerAction.entries) {
            if (entry == action) continue
            val current = out.getValue(entry)
            if (current.codes.none { it in clean.codes }) continue
            val remaining = current.codes.filter { it !in clean.codes }
            out[entry] = when (remaining.size) {
                0 -> ControllerChord.NONE
                1 -> ControllerChord.single(remaining[0])
                else -> ControllerChord(remaining[0], remaining[1])
            }
            if (remaining.isEmpty()) displaced.add(entry)
        }
        out[action] = clean
        var next = 0
        for (entry in displaced) {
            out[entry] = if (next < released.size) {
                ControllerChord.single(released[next++])
            } else {
                ControllerChord.NONE
            }
        }
        return ControllerBindings(out)
    }

    /** True when every chord is well formed and no button is used twice. */
    fun isValid(): Boolean {
        val seen = HashSet<Int>()
        for (action in ControllerAction.entries) {
            val c = chord(action)
            if (c.first < 0 || c.second < 0) return false
            if (c.first == 0 && c.second != 0) return false
            if (c.second != 0 && c.second == c.first) return false
            for (code in c.codes) if (!seen.add(code)) return false
        }
        return true
    }

    private fun list(source: Map<ControllerAction, ControllerChord>): LinkedHashMap<ControllerAction, ControllerChord> {
        val out = LinkedHashMap<ControllerAction, ControllerChord>()
        for (entry in ControllerAction.entries) {
            out[entry] = source[entry] ?: ControllerAction.defaults[entry] ?: ControllerChord.NONE
        }
        return out
    }

    companion object {
        fun defaults(): ControllerBindings = ControllerBindings(ControllerAction.defaults)
    }
}

/**
 * Tracks controller buttons that are down and resolves new presses to actions.
 *
 * A two-button combo fires only when both buttons go down within [comboWindowMs]
 * of each other and both are still down. A button that belongs to a combo does
 * nothing alone. After a combo fires it waits until both buttons are released
 * before it can fire again. A button whose up event was missed cannot complete a
 * combo later because its down time is older than the window.
 */
class ControllerKeyTracker(private val comboWindowMs: Long = COMBO_WINDOW_MS) {
    private val downAt = HashMap<Int, Long>()
    private val latched = HashSet<ControllerAction>()

    fun clear() {
        downAt.clear()
        latched.clear()
    }

    /** True when a button is down in this focus session. */
    fun isHeld(keyCode: Int): Boolean = downAt.containsKey(keyCode)

    /**
     * Records a new button press (repeat count 0). Returns the action to run,
     * or null when the button does nothing alone or waits for its combo partner.
     */
    fun press(bindings: ControllerBindings, keyCode: Int, nowMs: Long): ControllerAction? {
        if (keyCode <= 0) return null
        downAt[keyCode] = nowMs
        for (action in ControllerAction.entries) {
            val chord = bindings.chord(action)
            if (!chord.isCombo || !chord.contains(keyCode)) continue
            if (action in latched) continue
            val partner = if (keyCode == chord.first) chord.second else chord.first
            val partnerAt = downAt[partner] ?: continue
            val gap = nowMs - partnerAt
            if (gap < 0L || gap > comboWindowMs) continue
            latched.add(action)
            return action
        }
        return bindings.actionFor(keyCode)
    }

    /**
     * Records a button release. A fired combo is unlocked when both of its
     * buttons are up again.
     */
    fun release(bindings: ControllerBindings, keyCode: Int) {
        downAt.remove(keyCode)
        if (latched.isEmpty()) return
        val done = ArrayList<ControllerAction>()
        for (action in latched) {
            val chord = bindings.chord(action)
            var anyDown = false
            for (code in chord.codes) {
                if (downAt.containsKey(code)) anyDown = true
            }
            if (!anyDown) done.add(action)
        }
        latched.removeAll(done)
    }

    companion object {
        const val COMBO_WINDOW_MS = 900L
    }
}
