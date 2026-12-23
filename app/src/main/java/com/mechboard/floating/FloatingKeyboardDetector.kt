package com.mechboard.floating

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent

/** Finds an external hardware keyboard, for example Bluetooth or NearLink. */
object FloatingKeyboardDetector {
    fun hasExternalKeyboard(context: Context): Boolean {
        val manager = context.getSystemService(InputManager::class.java) ?: return false
        return try {
            manager.inputDeviceIds.any { id -> isExternalKeyboard(manager.getInputDevice(id)) }
        } catch (_: Exception) {
            false
        }
    }

    fun isExternalKeyboard(device: InputDevice?): Boolean {
        if (device == null) return false
        if (device.id == KeyCharacterMap.VIRTUAL_KEYBOARD || device.isVirtual) return false
        if (device.sources and InputDevice.SOURCE_KEYBOARD == 0) return false
        if (device.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC) return true
        // Some external keyboards do not set a keyboard type. Letter keys still identify them.
        return try {
            device.hasKeys(
                KeyEvent.KEYCODE_A,
                KeyEvent.KEYCODE_B,
                KeyEvent.KEYCODE_E,
                KeyEvent.KEYCODE_Q,
                KeyEvent.KEYCODE_SPACE
            ).any { it }
        } catch (_: Exception) {
            false
        }
    }
}
