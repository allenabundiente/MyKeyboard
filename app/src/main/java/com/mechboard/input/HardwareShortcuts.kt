package com.mechboard.input

/**
 * Global shortcuts on an external hardware keyboard. Each shortcut uses the
 * Meta + Alt modifier pair plus one key. The key can be changed in setup.
 * Key codes use the same numbers as android.view.KeyEvent.KEYCODE_*.
 */
enum class HardwareShortcut(
    val prefKey: String,
    val label: String,
    val defaultKeyCode: Int
) {
    ASSISTIVE_TOUCH("ks_assistive_touch", "Toggle assistive touch", 29), // A
    CURSOR_MODE("ks_cursor_mode", "Toggle cursor mode", 31), // C
    EMOJI("ks_emoji", "Open emoji panel", 33), // E
    VOICE("ks_voice", "Voice typing", 50), // V
    BACK("ks_back", "Back", 30), // B
    HOME("ks_home", "Home", 36), // H
    RECENTS("ks_recents", "Recent apps", 46), // R
    KEYBOARD_MODE("ks_keyboard_mode", "Switch keyboard mode", 41), // M
    SCREENSHOT("ks_screenshot", "Screenshot", 47); // S

    companion object {
        val defaults: Map<HardwareShortcut, Int> = entries.associateWith { it.defaultKeyCode }

        /**
         * Keys that can be bound to a shortcut. Modifier keys, system keys
         * (Back, Home, volume, power and so on) and unknown codes are rejected.
         */
        fun isBindableKey(keyCode: Int): Boolean {
            if (keyCode <= 0) return false
            return when (keyCode) {
                3, 4, 5, 6, // HOME, BACK, CALL, ENDCALL
                24, 25, 26, 27, // VOLUME_UP, VOLUME_DOWN, POWER, CAMERA
                57, 58, 59, 60, // ALT, SHIFT
                78, 82, 84, // HEADSETHOOK, MENU, SEARCH
                113, 114, 115, 116, 117, 118, // CTRL, CAPS_LOCK, SCROLL_LOCK, META
                164, 187, // VOLUME_MUTE, APP_SWITCH
                224, 225, 226, 227, 228, 229, 230, 231 -> false // WAKEUP..SLEEP
                else -> keyCode <= 300
            }
        }
    }
}
