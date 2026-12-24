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
    fun bindingAUsedButtonSwapsTheOtherAction() {
        // Give B to Send. Delete had X. Bind X to Space: Delete gets R1, Space gets X.
        val start = ControllerBindings.defaults()
            .withBinding(ControllerAction.SEND, ControllerAction.KEYCODE_BUTTON_B)
        val swapped = start.withBinding(ControllerAction.SPACE, ControllerAction.KEYCODE_BUTTON_X)
        assertEquals(ControllerAction.KEYCODE_BUTTON_X, swapped.keyCode(ControllerAction.SPACE))
        assertEquals(ControllerAction.KEYCODE_BUTTON_R1, swapped.keyCode(ControllerAction.DELETE))
        assertEquals(ControllerAction.KEYCODE_BUTTON_B, swapped.keyCode(ControllerAction.SEND))
        assertEquals(ControllerAction.KEYCODE_BUTTON_L1, swapped.keyCode(ControllerAction.SHIFT))
        assertEquals(ControllerAction.KEYCODE_BUTTON_Y, swapped.keyCode(ControllerAction.EMOJI))
        assertTrue(swapped.isValid())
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
        assertNull(removed.actionFor(ControllerAction.KEYCODE_BUTTON_A))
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
        assertNull(b.actionFor(ControllerAction.KEYCODE_BUTTON_L1))
        assertNull(b.actionForPress(ControllerAction.KEYCODE_BUTTON_L1, setOf(ControllerAction.KEYCODE_BUTTON_L1)))
        assertNull(b.actionForPress(ControllerAction.KEYCODE_BUTTON_R1, setOf(ControllerAction.KEYCODE_BUTTON_R1)))
        assertEquals(
            ControllerAction.EXIT_KEYBOARD,
            b.actionForPress(
                ControllerAction.KEYCODE_BUTTON_R1,
                setOf(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1)
            )
        )
        // Shift and Space lost R1 and L1. The free A from Hide keyboard goes to the first.
        assertFalse(b.chord(ControllerAction.SHIFT).isBound && b.chord(ControllerAction.SPACE).isBound)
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
    fun stolenComboButtonLeavesTheOtherButton() {
        val start = ControllerBindings.defaults()
            .withChord(ControllerAction.UNDO, ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_MODE, ControllerAction.KEYCODE_BUTTON_START))
        val stolen = start.withBinding(ControllerAction.REDO, ControllerAction.KEYCODE_BUTTON_START)
        assertEquals(ControllerAction.KEYCODE_BUTTON_START, stolen.keyCode(ControllerAction.REDO))
        assertEquals(ControllerAction.KEYCODE_BUTTON_MODE, stolen.keyCode(ControllerAction.UNDO))
        assertFalse(stolen.chord(ControllerAction.UNDO).isCombo)
        assertTrue(stolen.isValid())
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
    fun modeCycleGoesNormalSplitFloatingThenNormal() {
        assertEquals("split", com.mechboard.settings.SettingsLimits.nextMode("whole"))
        assertEquals("floating", com.mechboard.settings.SettingsLimits.nextMode("split"))
        assertEquals("whole", com.mechboard.settings.SettingsLimits.nextMode("floating"))
        assertEquals("split", com.mechboard.settings.SettingsLimits.nextMode("bogus"))
    }
}
