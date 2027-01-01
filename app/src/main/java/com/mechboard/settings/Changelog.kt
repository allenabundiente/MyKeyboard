package com.mechboard.settings

/** One app release shown in the in-app changelog. */
data class ChangelogRelease(
    val version: String,
    val date: String,
    val changes: List<String>
)

/**
 * In-app changelog, newest first, from the first build to now.
 * Each entry lists changes that a user can see or use.
 */
object Changelog {
    val releases: List<ChangelogRelease> = listOf(
        ChangelogRelease(
            "1.8.3",
            "2027-01-01",
            listOf(
                "Japanese typing now converts whole phrases: type a reading like dennsyaninoru and tap the suggestion, or press space, to get 電車に乗る. Space also still adds a space when there is no phrase to convert.",
                "The Japanese dictionary now has common polite, past and negative verb forms and adjective forms, such as 食べます, 行きました and 大きかった.",
                "MechBoard remembers which Japanese candidates you pick and shows the most picked word first. It counts built-in words only, and a button in Keyboard settings resets the counts.",
                "New Japanese next-word hints after a space or a Japanese period, such as の after 日本.",
                "New optional Japanese kana 12-key layout in Keyboard settings. Tap a key for the first kana, hold it for the other kana and voiced kana.",
                "More romaji edge cases: small kana with l (la, li, lu, le, lo, ltu, lya, lyu, lyo) and xn for ん.",
                "Korean now shows local word suggestions while you type Hangul."
            )
        ),
        ChangelogRelease(
            "1.8.2",
            "2027-01-01",
            listOf(
                "The built-in Japanese dictionary now has many more common kanji words for romaji suggestions.",
                "The suggestion bar now shows more katakana-only words, such as コーヒー for koohii, パソコン for pasokon and ラーメン for raamen."
            )
        ),
        ChangelogRelease(
            "1.8.1",
            "2027-01-01",
            listOf(
                "In Japanese romaji mode, the period key now types 。 and the comma key types 、. Typing - types ー. Email, URL and password fields keep plain Latin punctuation."
            )
        ),
        ChangelogRelease(
            "1.8.0",
            "2027-01-01",
            listOf(
                "Japanese mode now uses romaji input like Gboard. The Japanese layout uses the same Latin keys as English: type romaji (for example nihon) and MechBoard writes hiragana (にほん) in the field as you type. No new keys were added.",
                "While you type Japanese kana, the suggestion bar shows local kanji and katakana candidates for the typed reading. Tap a candidate to replace the kana with it. The small kanji dictionary is built into the app."
            )
        ),
        ChangelogRelease(
            "1.7.0",
            "2027-01-01",
            listOf(
                "New clipboard switches in Keyboard settings: turn clipboard history saving on or off, and clear saved clipboard entries when the screen locks. Turning saving off also clears saved entries.",
                "Tap a spelling or grammar hint in the suggestion bar to apply its fix. Spelling fixes replace the word and add a space. Grammar fixes remove a double space, fix a lowercase i, add a space after a comma or period, and capitalize the letter after a period.",
                "New language button in the top bar (EN, JA, KO) to switch English, Japanese and Korean with one tap.",
                "Bigger local English dictionary and next-word table for better spell checks and predictions."
            )
        ),
        ChangelogRelease(
            "1.6.2",
            "2027-01-01",
            listOf(
                "Clipboard history now keeps up to nine entries, one per cell, so every saved entry is visible and can be removed.",
                "Clips marked as sensitive by the copying app (for example password managers) and non-text clips are no longer saved in the clipboard history.",
                "Spelling hints show only when a local fix exists. Unknown words with no fix no longer show a hint.",
                "Clipboard modal and hint text follow the keyboard theme colors."
            )
        ),
        ChangelogRelease(
            "1.6.1",
            "2027-01-01",
            listOf(
                "Clipboard history now stays after the app restarts. Saved entries live in device-protected storage. Typed text is still never saved.",
                "Each clipboard cell has a × button to remove that saved entry. CLEAR ALL removes every saved entry."
            )
        ),
        ChangelogRelease(
            "1.6.0",
            "2027-01-01",
            listOf(
                "New clipboard modal (CLIP in the top bar): a grid of cells for copied text. Each cell shows the first few words. Tap a cell to paste. History stays in memory only and is never saved to disk.",
                "Keyboard language presets: English, Japanese and Korean. Japanese uses a kana layout with dakuten on long press. Korean uses the two-beolsik layout with live Hangul syllable composition.",
                "New local word prediction for the next word, with three switches in Keyboard settings: automatic word selection, grammar highlight and spelling highlight. All checks run on the device; nothing is sent to the network.",
                "Grammar hints show in the suggestion bar: double space, repeated word, capital I, space after comma or period and capital after a period.",
                "Spelling hints show the best local correction in the suggestion bar.",
                "Settings backup includes the language and the new text helper switches."
            )
        ),
        ChangelogRelease(
            "1.5.0",
            "2026-12-24",
            listOf(
                "Fixed the Enter key in search bars: it now starts the search instead of typing a space or moving to the next field.",
                "Controller combos: press two buttons together for one action.",
                "Buttons can be reused: a combo keeps the single-button actions.",
                "Cursor mode: the right stick moves a mouse cursor on the screen.",
                "Cursor mode: a left click on a text field (password, search, email and more) opens the keyboard. The cursor hides while the keyboard is open and returns when it closes, and it takes controller input again right away.",
                "Real Bluetooth or USB mouse on Android 14 and newer: the mouse drives the cursor with the same actions: move to position, left click, right click (Back or context menu), wheel click (Home) and wheel scroll. Drag with the mouse: hold left for the drag hold time, release, move, then left click to drop. The mouse works natively while the cursor is hidden or the keyboard is open.",
                "New mouse settings in Cursor: mouse scroll speed, invert scroll, swap left and right buttons, side-button Back and Forward, drag hold time and double-click speed. The Forward side button scrolls the app forward because Android has no system Forward.",
                "Cursor setting: use the left joystick instead of the right joystick to move the cursor and scroll.",
                "Fixed mouse left click, double click, menu and drag gestures not reaching the app.",
                "Fixed right click Back not reaching the app below the cursor.",
                "Mouse left click (A): tap to click; hold 0.35 s and move to drag.",
                "Mouse double click: two quick left clicks, or its own controller action (Y by default).",
                "Mouse right click (B) goes Back or opens a context menu; the menu is its own action too.",
                "Mouse wheel click (X) goes home.",
                "Mouse actions can be rebound to one button or a combo.",
                "Left, right, wheel and double click each have a switch in Cursor settings.",
                "Autoscroll works like mouse middle-click autoscroll: press the autoscroll button, then push the cursor stick in a direction. A larger tilt scrolls faster; the center stops.",
                "D-pad up and down scroll the app in cursor mode. A quick D-pad tap scrolls a small step and does not open the item under the cursor. D-pad and autoscroll drags stay inside the app area and do not use the status or navigation bar.",
                "Cursor setting: turn off D-pad scroll in cursor mode. Then D-pad up and down use their controller bindings. D-pad up and down can now be bound to controller actions.",
                "Cursor speed, cursor size and autoscroll speed settings.",
                "Custom cursor PNG files for main, pointer, loading and autoscroll.",
                "Cursor mode works when the assistive touch button is hidden.",
                "Toggle cursor mode and toggle assistive touch from the controller.",
                "Outside triggers do not run while typing or during keymap setup.",
                "Device Back and Home do not close the cursor; it stays like a mouse pointer.",
                "Cursor mode is remembered after service restarts and reboots.",
                "Settings backup includes controller bindings, the controller hints switch and custom cursor PNG files.",
                "Hardware keyboard shortcuts with remappable keys (Meta + Alt + key): cursor mode, emoji, voice typing, Back, Home, recent apps, keyboard mode and screenshot.",
                "New Diagnostics screen with live cursor, controller and keyboard state.",
                "Open recent apps controller action.",
                "Setup screen uses a sidebar and content panel layout.",
                "Fixed shared combo buttons firing a second action on release.",
                "Removed long subtitles from the setup screen.",
                "Added this changelog screen."
            )
        ),
        ChangelogRelease(
            "1.4.0",
            "2026-12-24",
            listOf(
                "Left stick and D-pad move the key highlight.",
                "Left stick click types the highlighted key.",
                "Controller actions for keyboard mode (normal, split, floating), numbers/letters layer, cursor left and cursor right.",
                "Controller button icon hints on keys and in the toolbar, with an on/off switch.",
                "Keymap rows for every controller action.",
                "Controller hints show only after controller use (controller sense).",
                "Emoji grid highlight moves with the controller."
            )
        ),
        ChangelogRelease(
            "1.3.0",
            "2026-12-24",
            listOf(
                "Game controller support with default bindings: A = Send, X = Delete, Y = Emoji, R1 = Space, L1 = Shift.",
                "Tap a keymap row to rebind a button, or reset all bindings.",
                "Floating keyboard reports its top edge so the typing area moves above it.",
                "Fixed insets updates while dragging the floating keyboard.",
                "Added a standalone debug build with its own app id and version label."
            )
        ),
        ChangelogRelease(
            "1.2.4",
            "2026-12-23",
            listOf(
                "Show the hidden floating button again with a double press of the Windows/Meta key.",
                "The setup switch stays in sync with Hide button.",
                "NearLink keyboard detection also works from a key event."
            )
        ),
        ChangelogRelease(
            "1.2.3",
            "2026-12-23",
            listOf(
                "External keyboard floating button with Home, Back, voice typing, screenshot and three app shortcuts.",
                "Floating button plays hardware key sounds and shows the pressed key.",
                "Floating menu options: typing sounds, show pressed keys, hide button.",
                "Pick floating app shortcuts and allow the microphone in the setup screen."
            )
        ),
        ChangelogRelease(
            "1.2.2",
            "2026-12-23",
            listOf(
                "Fixed a startup crash in the setup screen background view."
            )
        ),
        ChangelogRelease(
            "1.2.1",
            "2026-12-23",
            listOf(
                "Fixed app load hangs: the app backdrop and liquid glass keys now draw a static look without animation loops."
            )
        ),
        ChangelogRelease(
            "1.2.0",
            "2026-12-22",
            listOf(
                "Frosted glass and liquid glass themes, with a key surface control.",
                "App glass color themes and a frosted photo background.",
                "Key font styles, wider key size range, key image size and tint.",
                "Space bar: tap types a space, slide left or right to seek in the text.",
                "Clear IME backgrounds and correct one-handed panel alignment.",
                "Fixed key color, size and image controls and the floating window background."
            )
        ),
        ChangelogRelease(
            "1.1.0",
            "2026-12-22",
            listOf(
                "Full Unicode emoji panel with categories, search, recent emoji and skin tones.",
                "Number keys offer fractions and superscript exponents on long press.",
                "Legend color setting for letters, symbols and words.",
                "Eight sample themes with border designs and theme JSON import.",
                "Key photo or icon labels, key remaps and an optional TAB key.",
                "Top bar one-handed button cycles off, left and right.",
                "Fixed floating keyboard width, insets, dragging and saved position.",
                "Debug build has its own app id and label.",
                "Hidden secondary symbols while typing; show them on long press."
            )
        ),
        ChangelogRelease(
            "0.2.0",
            "2026-12-22",
            listOf(
                "Top bar with settings, normal/split/floating modes and number row toggle.",
                "Hold letters for symbol menus; recorded switch sounds.",
                "Movable floating panel with saved position and larger toolbar targets.",
                "Ctrl key and Ctrl combos.",
                "Key press previews show hidden symbols.",
                "Drag-swap key editor with per-key color and size.",
                "Version number shown in the setup screen."
            )
        ),
        ChangelogRelease(
            "0.1.0",
            "2026-12-22",
            listOf(
                "First build: retro mechanical keyboard with four layers, shift states, auto-cap, enter actions and hold-repeat backspace.",
                "Spring key animation, switch sounds, haptic ticks and long-press accent popup.",
                "Key sounds mute in silent and vibrate mode.",
                "Split mode with adjustable gap, row height, system bar insets and per-orientation settings.",
                "Field layouts for email, URL and password fields.",
                "Data-only JSON packs and safe zip import with pack themes and sounds.",
                "Emoji layer, clipboard paste key (skips password fields) and Direct Boot support.",
                "Test fields, settings JSON export/import and one-handed mode.",
                "Space bar cursor slide and .com long-press helper.",
                "Optional offline suggestions and basic autocorrect (off by default, local only).",
                "Debug and release builds with release signing."
            )
        )
    )
}
