package com.mechboard.floating

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent

/** Finds an external hardware keyboard (Bluetooth or NearLink) or a game controller. */
object FloatingKeyboardDetector {
    fun hasExternalKeyboard(context: Context): Boolean {
        val manager = context.getSystemService(InputManager::class.java) ?: return false
        return try {
            manager.inputDeviceIds.any { id -> isExternalKeyboard(manager.getInputDevice(id)) }
        } catch (_: Exception) {
            false
        }
    }

    /** True when a gamepad, joystick or controller is connected. */
    fun hasController(context: Context): Boolean {
        val manager = context.getSystemService(InputManager::class.java) ?: return false
        return try {
            manager.inputDeviceIds.any { id -> isController(manager.getInputDevice(id)) }
        } catch (_: Exception) {
            false
        }
    }

    fun isController(device: InputDevice?): Boolean {
        if (device == null) return false
        if (device.id == KeyCharacterMap.VIRTUAL_KEYBOARD || device.isVirtual) return false
        val sources = device.sources
        return (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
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
