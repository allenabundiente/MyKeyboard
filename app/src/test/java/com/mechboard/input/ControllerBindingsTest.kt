package com.mechboard.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerBindingsTest {

    @Test
    fun defaultsMatchTheGuide() {
        val b = ControllerBindings.defaults()
        assertEquals(ControllerAction.KEYCODE_BUTTON_A, b.keyCode(ControllerAction.SEND))
        assertEquals(ControllerAction.KEYCODE_BUTTON_THUMBL, b.keyCode(ControllerAction.NAV_PRESS))
        assertEquals(ControllerAction.KEYCODE_BUTTON_SELECT, b.keyCode(ControllerAction.MODE_SELECT))
        assertEquals(ControllerAction.KEYCODE_BUTTON_X, b.keyCode(ControllerAction.DELETE))
        assertEquals(ControllerAction.KEYCODE_BUTTON_Y, b.keyCode(ControllerAction.EMOJI))
        assertEquals(ControllerAction.KEYCODE_BUTTON_R1, b.keyCode(ControllerAction.SPACE))
        assertEquals(ControllerAction.KEYCODE_BUTTON_L1, b.keyCode(ControllerAction.SHIFT))
        assertEquals(ControllerAction.KEYCODE_BUTTON_B, b.keyCode(ControllerAction.LAYER_SWITCH))
        assertEquals(ControllerAction.KEYCODE_BUTTON_L2, b.keyCode(ControllerAction.CURSOR_LEFT))
        assertEquals(ControllerAction.KEYCODE_BUTTON_R2, b.keyCode(ControllerAction.CURSOR_RIGHT))
        assertEquals(ControllerAction.KEYCODE_BUTTON_START, b.keyCode(ControllerAction.EXIT_KEYBOARD))
        assertEquals(0, b.keyCode(ControllerAction.NUMBER_ROW))
        assertEquals(0, b.keyCode(ControllerAction.COPY))
        assertFalse(b.chord(ControllerAction.NUMBER_ROW).isBound)
        assertFalse(b.chord(ControllerAction.PASTE).isBound)
        assertFalse(b.chord(ControllerAction.RECENT_APPS).isBound)
        assertFalse(b.chord(ControllerAction.CURSOR_TOGGLE).isBound)
        assertEquals(
            ControllerAction.CURSOR_TOGGLE,
            b.withBinding(ControllerAction.CURSOR_TOGGLE, ControllerAction.KEYCODE_BUTTON_MODE)
                .actionFor(ControllerAction.KEYCODE_BUTTON_MODE)
        )
        assertEquals(
            ControllerAction.RECENT_APPS,
            b.withBinding(ControllerAction.RECENT_APPS, ControllerAction.KEYCODE_BUTTON_MODE)
                .actionFor(ControllerAction.KEYCODE_BUTTON_MODE)
        )
        assertEquals(ControllerAction.SEND, b.actionFor(ControllerAction.KEYCODE_BUTTON_A))
        assertEquals(ControllerAction.MODE_SELECT, b.actionFor(ControllerAction.KEYCODE_BUTTON_SELECT))
        assertEquals(ControllerAction.CURSOR_SCROLL, b.actionFor(ControllerAction.KEYCODE_BUTTON_THUMBR))
        assertEquals(ControllerAction.defaults.size, b.assigned.size)
        assertTrue(b.isValid())
    }

    @Test
    fun bindingASingleButtonKeepsOthers() {
        val b = ControllerBindings.defaults().withBinding(ControllerAction.TAB, 109)
        assertEquals(109, b.keyCode(ControllerAction.TAB))
        assertEquals(ControllerAction.KEYCODE_BUTTON_X, b.keyCode(ControllerAction.DELETE))
        assertEquals(ControllerAction.entries.size, b.assigned.size)
        assertTrue(b.isValid())
    }

    @Test
    fun bindingAUsedButtonKeepsTheOtherAction() {
        // Buttons can be reused. Delete keeps X when Space also uses X.
        val start = ControllerBindings.defaults()
            .withBinding(ControllerAction.SEND, ControllerAction.KEYCODE_BUTTON_B)
        val reused = start.withBinding(ControllerAction.SPACE, ControllerAction.KEYCODE_BUTTON_X)
        assertEquals(ControllerAction.KEYCODE_BUTTON_X, reused.keyCode(ControllerAction.SPACE))
        assertEquals(ControllerAction.KEYCODE_BUTTON_X, reused.keyCode(ControllerAction.DELETE))
        assertEquals(ControllerAction.KEYCODE_BUTTON_B, reused.keyCode(ControllerAction.SEND))
        assertEquals(ControllerAction.KEYCODE_BUTTON_B, reused.keyCode(ControllerAction.LAYER_SWITCH))
        assertEquals(ControllerAction.KEYCODE_BUTTON_L1, reused.keyCode(ControllerAction.SHIFT))
        assertEquals(ControllerAction.KEYCODE_BUTTON_Y, reused.keyCode(ControllerAction.EMOJI))
        assertTrue(reused.isValid())
    }

    @Test
    fun rebindingSameActionSameButtonChangesNothing() {
        val b = ControllerBindings.defaults().withBinding(ControllerAction.SEND, ControllerAction.KEYCODE_BUTTON_A)
        assertEquals(ControllerBindings.defaults(), b)
    }

    @Test
    fun badCodesAreIgnored() {
        val b = ControllerBindings.defaults().withBinding(ControllerAction.SEND, 0)
        assertEquals(ControllerAction.KEYCODE_BUTTON_A, b.keyCode(ControllerAction.SEND))
    }

    @Test
    fun unboundActionCanBeRemovedAndAdded() {
        val removed = ControllerBindings.defaults().withoutBinding(ControllerAction.SEND)
        assertEquals(0, removed.keyCode(ControllerAction.SEND))
        // A stays the mouse left click in cursor mode after Send is unbound.
        assertEquals(ControllerAction.MOUSE_LEFT, removed.actionFor(ControllerAction.KEYCODE_BUTTON_A))
        assertTrue(removed.isValid())
        // Add a new special key to an unbound action.
        val added = removed.withBinding(ControllerAction.COPY, ControllerAction.KEYCODE_BUTTON_A)
        assertEquals(ControllerAction.KEYCODE_BUTTON_A, added.keyCode(ControllerAction.COPY))
        assertEquals(ControllerAction.COPY, added.actionFor(ControllerAction.KEYCODE_BUTTON_A))
        assertTrue(added.isValid())
    }

    @Test
    fun comboFiresOnlyWhenBothButtonsAreHeld() {
        val b = ControllerBindings.defaults()
            .withChord(ControllerAction.EXIT_KEYBOARD, ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1))
        assertEquals(ControllerAction.KEYCODE_BUTTON_L1, b.chord(ControllerAction.EXIT_KEYBOARD).first)
        assertEquals(ControllerAction.KEYCODE_BUTTON_R1, b.chord(ControllerAction.EXIT_KEYBOARD).second)
        assertTrue(b.isComboMember(ControllerAction.KEYCODE_BUTTON_L1))
        assertTrue(b.isComboMember(ControllerAction.KEYCODE_BUTTON_R1))
        // Reuse: Shift keeps L1 and Space keeps R1 while the combo uses both.
        assertEquals(ControllerAction.SHIFT, b.actionFor(ControllerAction.KEYCODE_BUTTON_L1))
        assertEquals(ControllerAction.SPACE, b.actionFor(ControllerAction.KEYCODE_BUTTON_R1))
        assertEquals(
            ControllerAction.SHIFT,
            b.actionForPress(ControllerAction.KEYCODE_BUTTON_L1, setOf(ControllerAction.KEYCODE_BUTTON_L1))
        )
        assertEquals(
            ControllerAction.SPACE,
            b.actionForPress(ControllerAction.KEYCODE_BUTTON_R1, setOf(ControllerAction.KEYCODE_BUTTON_R1))
        )
        assertEquals(
            ControllerAction.EXIT_KEYBOARD,
            b.actionForPress(
                ControllerAction.KEYCODE_BUTTON_R1,
                setOf(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1)
            )
        )
        assertEquals(ControllerAction.KEYCODE_BUTTON_L1, b.keyCode(ControllerAction.SHIFT))
        assertEquals(ControllerAction.KEYCODE_BUTTON_R1, b.keyCode(ControllerAction.SPACE))
        assertTrue(b.isValid())
    }

    @Test
    fun comboWithTheSameButtonIsNotACombo() {
        val chord = ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_A, ControllerAction.KEYCODE_BUTTON_A)
        assertEquals(ControllerAction.KEYCODE_BUTTON_A, chord.first)
        assertEquals(0, chord.second)
        assertFalse(chord.isCombo)
    }

    @Test
    fun sharedComboButtonKeepsTheOtherBindings() {
        val start = ControllerBindings.defaults()
            .withChord(ControllerAction.UNDO, ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_MODE, ControllerAction.KEYCODE_BUTTON_START))
        val reused = start.withBinding(ControllerAction.REDO, ControllerAction.KEYCODE_BUTTON_START)
        assertEquals(ControllerAction.KEYCODE_BUTTON_START, reused.keyCode(ControllerAction.REDO))
        assertEquals(ControllerAction.KEYCODE_BUTTON_START, reused.keyCode(ControllerAction.EXIT_KEYBOARD))
        assertTrue(reused.chord(ControllerAction.UNDO).isCombo)
        assertEquals(ControllerAction.KEYCODE_BUTTON_MODE, reused.chord(ControllerAction.UNDO).first)
        assertEquals(ControllerAction.KEYCODE_BUTTON_START, reused.chord(ControllerAction.UNDO).second)
        assertTrue(reused.isValid())
    }

    @Test
    fun comboButtonSingleActionRunsOnRelease() {
        val b = ControllerBindings.defaults()
            .withChord(ControllerAction.EXIT_KEYBOARD, ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1))
        val t = ControllerKeyTracker()
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_L1, 1000L))
        assertTrue(t.hasPending())
        assertEquals(ControllerAction.SHIFT, t.release(b, ControllerAction.KEYCODE_BUTTON_L1))
        assertFalse(t.hasPending())
    }

    @Test
    fun comboButtonSingleActionFiresAfterWindow() {
        val b = ControllerBindings.defaults()
            .withChord(ControllerAction.EXIT_KEYBOARD, ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1))
        val t = ControllerKeyTracker()
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_L1, 1000L))
        assertTrue(t.flushPending(1500L).isEmpty())
        assertEquals(listOf(ControllerAction.SHIFT), t.flushPending(1900L))
        assertTrue(t.flushPending(2000L).isEmpty())
        assertNull(t.release(b, ControllerAction.KEYCODE_BUTTON_L1))
    }

    @Test
    fun comboCancelsWaitingSingleAction() {
        val b = ControllerBindings.defaults()
            .withChord(ControllerAction.EXIT_KEYBOARD, ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1))
        val t = ControllerKeyTracker()
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_L1, 1000L))
        assertEquals(ControllerAction.EXIT_KEYBOARD, t.press(b, ControllerAction.KEYCODE_BUTTON_R1, 1200L))
        assertFalse(t.hasPending())
        assertNull(t.release(b, ControllerAction.KEYCODE_BUTTON_L1))
        assertNull(t.release(b, ControllerAction.KEYCODE_BUTTON_R1))
        assertTrue(t.flushPending(5000L).isEmpty())
    }

    @Test
    fun comboFiringCancelsBothPendingSinglesAndReleasesAreQuiet() {
        val b = ControllerBindings.defaults()
            .withChord(
                ControllerAction.ASSISTIVE_TOUCH,
                ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1)
            )
        val t = ControllerKeyTracker()
        // L1 is pressed alone first and waits for its single action.
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_L1, 1000L))
        assertTrue(t.hasPending())
        // R1 completes the combo. Both waiting singles are cancelled.
        assertEquals(ControllerAction.ASSISTIVE_TOUCH, t.press(b, ControllerAction.KEYCODE_BUTTON_R1, 1200L))
        assertFalse(t.hasPending())
        // Neither release fires a stale single action.
        assertNull(t.release(b, ControllerAction.KEYCODE_BUTTON_R1))
        assertNull(t.release(b, ControllerAction.KEYCODE_BUTTON_L1))
        assertTrue(t.flushPending(10_000L).isEmpty())
    }

    @Test
    fun comboCompletedByFirstButtonCancelsBothPendingSingles() {
        val b = ControllerBindings.defaults()
            .withChord(
                ControllerAction.ASSISTIVE_TOUCH,
                ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1)
            )
        val t = ControllerKeyTracker()
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_R1, 1000L))
        assertEquals(ControllerAction.ASSISTIVE_TOUCH, t.press(b, ControllerAction.KEYCODE_BUTTON_L1, 1200L))
        assertFalse(t.hasPending())
        assertNull(t.release(b, ControllerAction.KEYCODE_BUTTON_R1))
        assertNull(t.release(b, ControllerAction.KEYCODE_BUTTON_L1))
        assertTrue(t.flushPending(10_000L).isEmpty())
    }

    @Test
    fun repressWhileComboLatchedDoesNotQueueSingleAction() {
        val b = ControllerBindings.defaults()
            .withChord(
                ControllerAction.ASSISTIVE_TOUCH,
                ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1)
            )
        val t = ControllerKeyTracker()
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_L1, 1000L))
        assertEquals(ControllerAction.ASSISTIVE_TOUCH, t.press(b, ControllerAction.KEYCODE_BUTTON_R1, 1200L))
        assertNull(t.release(b, ControllerAction.KEYCODE_BUTTON_R1))
        // L1 is still down, so the combo is locked. A new R1 press must not queue its single action.
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_R1, 1300L))
        assertFalse(t.hasPending())
        assertNull(t.release(b, ControllerAction.KEYCODE_BUTTON_R1))
        assertTrue(t.flushPending(10_000L).isEmpty())
        // After both buttons are up, a single press works again.
        assertNull(t.release(b, ControllerAction.KEYCODE_BUTTON_L1))
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_R1, 2000L))
        assertEquals(ControllerAction.SPACE, t.release(b, ControllerAction.KEYCODE_BUTTON_R1))
    }

    @Test
    fun flushPendingSinglesKeepsButtonCodes() {
        val b = ControllerBindings.defaults()
            .withChord(
                ControllerAction.ASSISTIVE_TOUCH,
                ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1)
            )
        val t = ControllerKeyTracker()
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_L1, 1000L))
        val due = t.flushPendingSingles(1900L)
        assertEquals(1, due.size)
        assertEquals(ControllerAction.KEYCODE_BUTTON_L1, due[0].keyCode)
        assertEquals(ControllerAction.SHIFT, due[0].action)
        // The single action fires only once; the later release is quiet.
        assertNull(t.release(b, ControllerAction.KEYCODE_BUTTON_L1))
    }

    @Test
    fun comboFiresOnlyWhenBothButtonsGoDownTogether() {
        val b = ControllerBindings.defaults()
            .withChord(
                ControllerAction.ASSISTIVE_TOUCH,
                ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1)
            )
        val t = ControllerKeyTracker()
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_L1, 1000L))
        assertEquals(ControllerAction.ASSISTIVE_TOUCH, t.press(b, ControllerAction.KEYCODE_BUTTON_R1, 1200L))
        // A new press of one button while both are still held does not fire again.
        t.release(b, ControllerAction.KEYCODE_BUTTON_R1)
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_R1, 1300L))
        t.release(b, ControllerAction.KEYCODE_BUTTON_L1)
        t.release(b, ControllerAction.KEYCODE_BUTTON_R1)
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_R1, 1400L))
        assertEquals(ControllerAction.ASSISTIVE_TOUCH, t.press(b, ControllerAction.KEYCODE_BUTTON_L1, 1500L))
    }

    @Test
    fun staleHeldButtonDoesNotCompleteACombo() {
        val b = ControllerBindings.defaults()
            .withChord(
                ControllerAction.ASSISTIVE_TOUCH,
                ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1)
            )
        val t = ControllerKeyTracker()
        // L1 went down and its up event was lost.
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_L1, 1000L))
        // Long after, R1 alone must not trigger the combo.
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_R1, 5000L))
        t.release(b, ControllerAction.KEYCODE_BUTTON_L1)
        t.release(b, ControllerAction.KEYCODE_BUTTON_R1)
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_L1, 6000L))
        assertEquals(ControllerAction.ASSISTIVE_TOUCH, t.press(b, ControllerAction.KEYCODE_BUTTON_R1, 6100L))
    }

    @Test
    fun singleActionStillFiresAndClearResetsHeldButtons() {
        val b = ControllerBindings.defaults()
            .withChord(
                ControllerAction.ASSISTIVE_TOUCH,
                ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1)
            )
        val t = ControllerKeyTracker()
        assertEquals(ControllerAction.SEND, t.press(b, ControllerAction.KEYCODE_BUTTON_A, 1000L))
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_L1, 1100L))
        t.clear()
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_R1, 1200L))
    }

    @Test
    fun mouseButtonsUseOutsideScopeAndReuseKeyboardButtons() {
        val b = ControllerBindings.defaults()
        assertEquals(ControllerAction.KEYCODE_BUTTON_A, b.keyCode(ControllerAction.MOUSE_LEFT))
        assertEquals(ControllerAction.KEYCODE_BUTTON_B, b.keyCode(ControllerAction.MOUSE_RIGHT))
        assertEquals(ControllerAction.KEYCODE_BUTTON_X, b.keyCode(ControllerAction.MOUSE_WHEEL))
        assertEquals(ControllerAction.KEYCODE_BUTTON_Y, b.keyCode(ControllerAction.MOUSE_DOUBLE))
        assertFalse(b.chord(ControllerAction.MOUSE_MENU).isBound)
        // Keyboard resolves the same buttons to the keyboard actions.
        assertEquals(
            ControllerAction.SEND,
            b.actionFor(ControllerAction.KEYCODE_BUTTON_A, ControllerAction.keyboardPreference)
        )
        assertEquals(
            ControllerAction.LAYER_SWITCH,
            b.actionFor(ControllerAction.KEYCODE_BUTTON_B, ControllerAction.keyboardPreference)
        )
        assertEquals(
            ControllerAction.DELETE,
            b.actionFor(ControllerAction.KEYCODE_BUTTON_X, ControllerAction.keyboardPreference)
        )
        // Cursor mode resolves them to the mouse buttons.
        assertEquals(
            ControllerAction.MOUSE_LEFT,
            b.actionFor(ControllerAction.KEYCODE_BUTTON_A, ControllerAction.outsidePreference)
        )
        assertEquals(
            ControllerAction.MOUSE_RIGHT,
            b.actionFor(ControllerAction.KEYCODE_BUTTON_B, ControllerAction.outsidePreference)
        )
        assertEquals(
            ControllerAction.MOUSE_WHEEL,
            b.actionFor(ControllerAction.KEYCODE_BUTTON_X, ControllerAction.outsidePreference)
        )
        assertEquals(
            ControllerAction.MOUSE_DOUBLE,
            b.actionFor(ControllerAction.KEYCODE_BUTTON_Y, ControllerAction.outsidePreference)
        )
        // Outside triggers never run while typing; keyboard actions never run outside.
        assertFalse(ControllerAction.MOUSE_DOUBLE.worksInKeyboard)
        assertFalse(ControllerAction.MOUSE_MENU.worksInKeyboard)
        assertTrue(ControllerAction.MOUSE_MENU.worksOutsideKeyboard)
        assertFalse(ControllerAction.MOUSE_LEFT.worksInKeyboard)
        assertFalse(ControllerAction.CURSOR_TOGGLE.worksInKeyboard)
        assertFalse(ControllerAction.ASSISTIVE_TOUCH.worksInKeyboard)
        assertFalse(ControllerAction.CURSOR_SCROLL.worksInKeyboard)
        assertTrue(ControllerAction.MOUSE_LEFT.worksOutsideKeyboard)
        assertTrue(ControllerAction.SEND.worksInKeyboard)
        assertFalse(ControllerAction.SEND.worksOutsideKeyboard)
        assertTrue(ControllerAction.RECENT_APPS.worksInKeyboard)
        assertTrue(ControllerAction.RECENT_APPS.worksOutsideKeyboard)
        assertTrue(b.isValid())
    }

    @Test
    fun outsidePreferenceResolvesReusedButtonForTracker() {
        val b = ControllerBindings.defaults()
            .withBinding(ControllerAction.CURSOR_TOGGLE, ControllerAction.KEYCODE_BUTTON_MODE)
            .withBinding(ControllerAction.SEND, ControllerAction.KEYCODE_BUTTON_MODE)
        val t = ControllerKeyTracker()
        assertEquals(
            ControllerAction.CURSOR_TOGGLE,
            t.press(b, ControllerAction.KEYCODE_BUTTON_MODE, 1000L, ControllerAction.outsidePreference)
        )
        t.clear()
        assertEquals(
            ControllerAction.SEND,
            t.press(b, ControllerAction.KEYCODE_BUTTON_MODE, 2000L, ControllerAction.keyboardPreference)
        )
    }

    @Test
    fun comboFiresForMouseActionInCursorMode() {
        val b = ControllerBindings.defaults().withChord(
            ControllerAction.MOUSE_LEFT,
            ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L2, ControllerAction.KEYCODE_BUTTON_R2)
        )
        val t = ControllerKeyTracker()
        assertNull(t.press(b, ControllerAction.KEYCODE_BUTTON_L2, 1000L, ControllerAction.outsidePreference))
        assertEquals(
            ControllerAction.MOUSE_LEFT,
            t.press(b, ControllerAction.KEYCODE_BUTTON_R2, 1100L, ControllerAction.outsidePreference)
        )
        assertNull(t.release(b, ControllerAction.KEYCODE_BUTTON_R2))
        assertNull(t.release(b, ControllerAction.KEYCODE_BUTTON_L2))
    }

    @Test
    fun modeCycleGoesNormalSplitFloatingThenNormal() {
        assertEquals("split", com.mechboard.settings.SettingsLimits.nextMode("whole"))
        assertEquals("floating", com.mechboard.settings.SettingsLimits.nextMode("split"))
        assertEquals("whole", com.mechboard.settings.SettingsLimits.nextMode("floating"))
        assertEquals("split", com.mechboard.settings.SettingsLimits.nextMode("bogus"))
    }
}
