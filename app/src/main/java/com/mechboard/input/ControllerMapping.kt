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
 * Where a controller action works. Keyboard actions never run outside the
 * keyboard, and outside triggers never run while the keyboard is shown or while
 * the setup screen waits for a new key binding.
 */
enum class ActionScope {
    /** Works only while the MechBoard keyboard is shown. */
    KEYBOARD,
    /** Works only outside the keyboard: standalone toggles and mouse buttons. */
    OUTSIDE,
    /** Works in the keyboard and outside it. */
    BOTH
}

/**
 * Game controller actions for the keyboard and their default button bindings.
 * Shared by the IME and the setup screen so button names never drift.
 *
 * The left stick and the D-pad always move the key highlight. The right stick
 * always seeks in the text. Every button action can be rebound to one button
 * or to a two-button combo. Actions without a default binding start as "not set".
 * Outside triggers (assistive touch, cursor mode, autoscroll and the mouse
 * buttons) work only when the keyboard is closed. In cursor mode, autoscroll
 * turns the right stick into a scroll control until a click or cancel. D-pad up
 * and down scroll the app when the Cursor D-pad scroll setting is on; when it
 * is off they use their controller bindings.
 */
enum class ControllerAction(
    val prefKey: String,
    val label: String,
    val scope: ActionScope = ActionScope.KEYBOARD
) {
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
    RECENT_APPS("ctrl_recent_apps", "Open recent apps", ActionScope.BOTH),
    SELECT_ALL("ctrl_select_all", "Select all"),
    COPY("ctrl_copy", "Copy"),
    CUT("ctrl_cut", "Cut"),
    PASTE("ctrl_paste", "Paste"),
    UNDO("ctrl_undo", "Undo"),
    REDO("ctrl_redo", "Redo"),
    DELETE_WORD("ctrl_delete_word", "Delete word"),
    TAB("ctrl_tab", "Tab"),
    ASSISTIVE_TOUCH("ctrl_assistive_touch", "Toggle assistive touch", ActionScope.OUTSIDE),
    CURSOR_SCROLL("ctrl_cursor_scroll", "Toggle autoscroll", ActionScope.OUTSIDE),
    CURSOR_TOGGLE("ctrl_cursor_toggle", "Toggle cursor mode", ActionScope.OUTSIDE),
    MOUSE_LEFT("ctrl_mouse_left", "Mouse left click (hold to drag)", ActionScope.OUTSIDE),
    MOUSE_RIGHT("ctrl_mouse_right", "Mouse right click (Back or menu)", ActionScope.OUTSIDE),
    MOUSE_WHEEL("ctrl_mouse_wheel", "Mouse wheel click (home)", ActionScope.OUTSIDE),
    MOUSE_DOUBLE("ctrl_mouse_double", "Mouse double click", ActionScope.OUTSIDE),
    MOUSE_MENU("ctrl_mouse_menu", "Open context menu at cursor", ActionScope.OUTSIDE);

    /** True when the action can run while the keyboard is shown. */
    val worksInKeyboard: Boolean get() = scope != ActionScope.OUTSIDE

    /** True when the action can run while the keyboard is closed. */
    val worksOutsideKeyboard: Boolean get() = scope != ActionScope.KEYBOARD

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
            CURSOR_SCROLL to ControllerChord.single(KEYCODE_BUTTON_THUMBR),
            // Mouse buttons reuse keyboard buttons. They run only in cursor mode,
            // so A still sends and X still deletes while the keyboard is shown.
            MOUSE_LEFT to ControllerChord.single(KEYCODE_BUTTON_A),
            MOUSE_RIGHT to ControllerChord.single(KEYCODE_BUTTON_B),
            MOUSE_WHEEL to ControllerChord.single(KEYCODE_BUTTON_X),
            MOUSE_DOUBLE to ControllerChord.single(KEYCODE_BUTTON_Y)
            // MOUSE_MENU starts unbound; bind it or turn on the right-click menu setting.
        )

        /** Actions that win when a button is reused in the keyboard. */
        val keyboardPreference: Set<ControllerAction> by lazy {
            ControllerAction.entries.filter { it.worksInKeyboard }.toSet()
        }

        /** Actions that win when a button is reused outside the keyboard or in cursor mode. */
        val outsidePreference: Set<ControllerAction> by lazy {
            ControllerAction.entries.filter { it.worksOutsideKeyboard }.toSet()
        }
    }
}

/**
 * Shared gate for keymap setup. While the setup screen waits for a controller
 * button, every other controller handler pauses, so a press only binds a key
 * and never toggles the cursor, assistive touch or any other action.
 */
object ControllerKeyCapture {
    @Volatile
    var active: Boolean = false
}

/**
 * Button bindings for every action. A button may be used more than once, for
 * example as a single action and as one part of a combo. Binding a combo never
 * changes or disables the single-button actions. Actions may be unbound.
 */
data class ControllerBindings(
    val assigned: Map<ControllerAction, ControllerChord> = ControllerAction.defaults
) {
    fun chord(action: ControllerAction): ControllerChord =
        assigned[action] ?: ControllerAction.defaults[action] ?: ControllerChord.NONE

    /** First button code of the binding, or 0 when the action is not bound. */
    fun keyCode(action: ControllerAction): Int = chord(action).first

    /**
     * Action bound to one button alone, or null. Combo buttons are skipped.
     * Actions in [prefer] win when several actions share the same button.
     */
    fun actionFor(keyCode: Int, prefer: Set<ControllerAction> = emptySet()): ControllerAction? {
        if (keyCode <= 0) return null
        if (prefer.isNotEmpty()) {
            val preferred = ControllerAction.entries.firstOrNull { action ->
                action in prefer && chord(action).let { !it.isCombo && it.first == keyCode }
            }
            if (preferred != null) return preferred
        }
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
    fun actionForPress(
        keyCode: Int,
        held: Collection<Int>,
        prefer: Set<ControllerAction> = emptySet()
    ): ControllerAction? {
        if (keyCode <= 0) return null
        for (action in ordered(prefer)) {
            val c = chord(action)
            if (c.isCombo && c.contains(keyCode) && held.any { it != keyCode && c.contains(it) }) return action
        }
        return actionFor(keyCode, prefer)
    }

    /** Actions in [prefer] first, then the rest in enum order. */
    private fun ordered(prefer: Set<ControllerAction>): List<ControllerAction> {
        if (prefer.isEmpty()) return ControllerAction.entries
        return prefer.filter { it in ControllerAction.entries } +
            ControllerAction.entries.filter { it !in prefer }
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
     * Binds [chord] to [action]. An empty chord removes the binding. Buttons may
     * be reused, so other actions keep their bindings. A button can be one part
     * of a combo and also the single trigger of its own action.
     */
    fun withChord(action: ControllerAction, chord: ControllerChord): ControllerBindings {
        val clean = ControllerChord.combo(chord.first, chord.second)
        val previous = chord(action)
        if (previous == clean) return this
        val out = list(assigned)
        out[action] = clean
        return ControllerBindings(out)
    }

    /** True when every chord is well formed. Buttons may be reused. */
    fun isValid(): Boolean {
        for (action in ControllerAction.entries) {
            val c = chord(action)
            if (c.first < 0 || c.second < 0) return false
            if (c.first == 0 && c.second != 0) return false
            if (c.second != 0 && c.second == c.first) return false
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
 * of each other and both are still down. A button can also keep its own single
 * action while it is part of a combo: the single action runs when the button is
 * released alone before the window ends, or after [flushPending] when it is held
 * alone for the full window. A combo cancels the waiting single actions of its
 * two buttons. After a combo fires it waits until both buttons are released
 * before it can fire again. A button whose up event was missed cannot complete a
 * combo later because its down time is older than the window.
 */
class ControllerKeyTracker(private val comboWindowMs: Long = COMBO_WINDOW_MS) {
    /** A waiting single action and the button that owns it. */
    data class PendingSingle(val keyCode: Int, val action: ControllerAction)

    private val downAt = HashMap<Int, Long>()
    private val latched = HashSet<ControllerAction>()
    private val pending = HashMap<Int, ControllerAction>()

    fun clear() {
        downAt.clear()
        latched.clear()
        pending.clear()
    }

    /** True when a button is down in this focus session. */
    fun isHeld(keyCode: Int): Boolean = downAt.containsKey(keyCode)

    /** True when a single action waits for its combo window or for key up. */
    fun hasPending(): Boolean = pending.isNotEmpty()

    /**
     * Records a new button press (repeat count 0). Returns the action to run at
     * once, or null when the button waits for its combo partner or for its
     * single action to finish the combo window.
     */
    fun press(
        bindings: ControllerBindings,
        keyCode: Int,
        nowMs: Long,
        prefer: Set<ControllerAction> = emptySet()
    ): ControllerAction? {
        if (keyCode <= 0) return null
        downAt[keyCode] = nowMs
        for (action in ordered(bindings, prefer)) {
            val chord = bindings.chord(action)
            if (!chord.isCombo || !chord.contains(keyCode)) continue
            if (action in latched) continue
            val partner = if (keyCode == chord.first) chord.second else chord.first
            val partnerAt = downAt[partner] ?: continue
            val gap = nowMs - partnerAt
            if (gap < 0L || gap > comboWindowMs) continue
            latched.add(action)
            pending.remove(keyCode)
            pending.remove(partner)
            return action
        }
        // A button that waits for a latched combo to unlock does nothing alone.
        if (isLatchedMember(bindings, keyCode)) {
            pending.remove(keyCode)
            return null
        }
        val single = bindings.actionFor(keyCode, prefer) ?: return null
        if (bindings.isComboMember(keyCode)) {
            pending[keyCode] = single
            return null
        }
        return single
    }

    /** Actions in [prefer] first, then the rest in enum order. */
    private fun ordered(
        bindings: ControllerBindings,
        prefer: Set<ControllerAction>
    ): List<ControllerAction> {
        if (prefer.isEmpty()) return ControllerAction.entries
        return prefer.filter { it in ControllerAction.entries } +
            ControllerAction.entries.filter { it !in prefer }
    }

    /**
     * Records a button release. Returns a waiting single action when the button
     * was released alone before its combo fired, or null. A fired combo unlocks
     * when both of its buttons are up again. A button of a latched combo never
     * returns a single action, so a stale press cannot fire on release.
     */
    fun release(bindings: ControllerBindings, keyCode: Int): ControllerAction? {
        downAt.remove(keyCode)
        val single = pending.remove(keyCode)
        if (latched.isEmpty()) return single
        val wasLatched = isLatchedMember(bindings, keyCode)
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
        return if (wasLatched) null else single
    }

    /**
     * Returns the single actions of buttons held alone for the full combo
     * window. Call it after [comboWindowMs] from a press that left [hasPending].
     */
    fun flushPending(nowMs: Long): List<ControllerAction> =
        flushPendingSingles(nowMs).map { it.action }

    /** Same as [flushPending], with the button code of each waiting action. */
    fun flushPendingSingles(nowMs: Long): List<PendingSingle> {
        if (pending.isEmpty()) return emptyList()
        val due = ArrayList<PendingSingle>()
        val keys = ArrayList<Int>()
        for ((code, action) in pending) {
            val at = downAt[code] ?: continue
            if (nowMs - at >= comboWindowMs) {
                due.add(PendingSingle(code, action))
                keys.add(code)
            }
        }
        for (key in keys) pending.remove(key)
        return due
    }

    /** True when [keyCode] is one part of a combo that already fired. */
    private fun isLatchedMember(bindings: ControllerBindings, keyCode: Int): Boolean =
        latched.any { bindings.chord(it).contains(keyCode) }

    companion object {
        const val COMBO_WINDOW_MS = 900L
    }
}
