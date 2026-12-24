package com.mechboard.input

import org.junit.Assert.assertEquals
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
        assertEquals(ControllerAction.SEND, b.actionFor(ControllerAction.KEYCODE_BUTTON_A))
        assertEquals(ControllerAction.MODE_SELECT, b.actionFor(ControllerAction.KEYCODE_BUTTON_SELECT))
        assertNull(b.actionFor(ControllerAction.KEYCODE_BUTTON_THUMBR))
        assertEquals(ControllerAction.entries.size, b.assigned.size)
        assertTrue(b.isValid())
    }

    @Test
    fun bindingASingleButtonKeepsOthers() {
        val b = ControllerBindings.defaults().withBinding(ControllerAction.SEND, 108)
        assertEquals(108, b.keyCode(ControllerAction.SEND))
        assertEquals(ControllerAction.DELETE, b.actionFor(ControllerAction.KEYCODE_BUTTON_X))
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
    fun modeCycleGoesNormalSplitFloatingThenNormal() {
        assertEquals("split", com.mechboard.settings.SettingsLimits.nextMode("whole"))
        assertEquals("floating", com.mechboard.settings.SettingsLimits.nextMode("split"))
        assertEquals("whole", com.mechboard.settings.SettingsLimits.nextMode("floating"))
        assertEquals("split", com.mechboard.settings.SettingsLimits.nextMode("bogus"))
    }
}
