package com.mechboard.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HardwareShortcutsTest {

    @Test
    fun defaultKeysAreUniqueAndBindable() {
        val keys = HardwareShortcut.entries.map { it.defaultKeyCode }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(HardwareShortcut.entries.all { HardwareShortcut.isBindableKey(it.defaultKeyCode) })
        assertEquals(9, HardwareShortcut.entries.size)
        assertEquals(HardwareShortcut.entries.size, HardwareShortcut.defaults.size)
    }

    @Test
    fun systemKeysAndModifiersAreNotBindable() {
        assertFalse(HardwareShortcut.isBindableKey(0))
        assertFalse(HardwareShortcut.isBindableKey(3)) // Home
        assertFalse(HardwareShortcut.isBindableKey(4)) // Back
        assertFalse(HardwareShortcut.isBindableKey(24)) // Volume up
        assertFalse(HardwareShortcut.isBindableKey(26)) // Power
        assertFalse(HardwareShortcut.isBindableKey(57)) // Alt
        assertFalse(HardwareShortcut.isBindableKey(59)) // Shift
        assertFalse(HardwareShortcut.isBindableKey(113)) // Ctrl
        assertFalse(HardwareShortcut.isBindableKey(117)) // Meta
        assertFalse(HardwareShortcut.isBindableKey(301))
        assertTrue(HardwareShortcut.isBindableKey(29)) // A
        assertTrue(HardwareShortcut.isBindableKey(50)) // V
        assertTrue(HardwareShortcut.isBindableKey(62)) // Space
    }
}
