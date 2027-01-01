# MechBoard

Retro cassette-futurism mechanical keyboard for Android. It is a custom input method
(IME), built in five phases. **All five phases are done.**

## What works

- Layout: four typing layers (letters, numbers, symbols 1 and 2) plus a full emoji panel.
  An optional number row adds 1-0 above letters and symbol pages. Shift has three
  states: off, one-shot and caps lock (double tap). Each looks different.
  Auto-cap follows field flags and the cursor caps mode.
- Top bar above the keyboard: SET opens the settings screen, NORMAL / SPLIT / FLOAT
  switch the key mode for the current orientation, 1H cycles one-handed typing (off,
  left thumb, 1H L, right thumb, 1H R) and 123 turns the number row on or off. Floating mode shows a movable keyboard panel. Drag its top "DRAG TO MOVE" bar
  anywhere on the screen. The panel width is 80% of the screen, kept between 240 and
  480 dp. The position is saved per orientation. Switching back to normal restores
  the wrapped docked window and keyboard height.
- Floating mode uses a full-height transparent IME window inside the normal IME bounds.
  No overlay permission is needed. Only the movable panel paints; the rest of the window
  stays clear so the app behind is visible and touchable. Touches inside the panel go to
  keys, and touches outside the panel go to the app behind it. All IME window and
  container backgrounds are cleared, including the system IME containers, so no dark
  block covers the screen. When the panel is in the lower half of the screen, the IME
  reports the panel's top edge as the visible content edge, so apps with adjustResize or
  adjustPan move the typing area above the floating keys. When the panel floats in the
  upper half, the app keeps its full height.
  Drag the top bar: the panel follows the finger smoothly without layout requests while
  moving, stays inside the screen and saves its position per orientation. Switching to
  normal or split restores the full width and the original wrapped docked size.
- One-handed mode narrows the keyboard panel to 76% of the width and aligns it to the
  left or right thumb. The unused side stays clear instead of showing a black keyboard
  background. Height, mode and one-handed side save per orientation.
- Enter follows the field action (Go, Search, Send, Next, Done, Prev) and shows the
  action on the key. In a single-line field with no action it sends a real Enter key,
  so search bars start the search. It inserts a newline only in multi-line fields.
- Backspace deletes the selection first, then one whole character. It never splits an
  emoji or a letter with a combining accent. Hold repeats after 350 ms.
- Touch: keys fire on finger down, so fast two-thumb typing keeps the event order.
  There are no dead zones. A tap in a gap goes to the nearest key.
  In split mode the center gap is inactive.
- Split keyboard: on per orientation. Keys move to two halves. Gap width is 0–160 dp
  and never more than 40% of the width. Landscape on a tablet (smallest width 600 dp or
  more) starts split. Phone portrait and phone landscape start whole.
- Sizing and insets: key height is 28–110 dp. The keyboard reads navigation bar and
  cutout insets, so keys stay clear of them.
- Per-field layouts: number, date and phone fields start on the number page. Email adds
  `@` and `.`. URL adds `/`, `.` and `:`. Password adds `.`, `_` and `-`, has no
  auto-cap, skips long-press accents and never reads the clipboard.
- Keyboard languages: a setting in Keyboard chooses English, Japanese or Korean
  (two-beolsik layout with live Hangul syllable composition). Japanese uses the same
  Latin keys as English with romaji input: type romaji (for example nihon) and the
  field shows hiragana (にほん) as live composing text. The suggestion bar shows local
  kanji and katakana candidates for the typed reading; tap one to replace the kana.
  In Japanese text fields, the period key types 。, the comma key types 、 and typing
  - gives ー. Email, URL and password fields keep plain Latin keys. The choice is saved and
  included in the settings backup.
  Japanese also converts whole phrases: type a reading like dennsyaninoru and tap the
  phrase suggestion, or press space, to get 電車に乗る. Space adds a normal space when
  no phrase converts. The dictionary includes common polite, past and negative verb and
  adjective forms. MechBoard remembers which built-in candidates you pick and shows the
  most picked one first; a button in Keyboard settings resets these counts. After a space
  or 。 the suggestion bar shows local next-word hints (for example の after 日本).
  Keyboard settings also has an optional Japanese kana 12-key layout: tap a key for the
  first kana, hold it for the other and voiced kana. Romaji edge cases include small kana
  with l (la, li, lu, le, lo, ltu, lya, lyu, lyo) and xn for ん. Korean mode shows a small
  local word list while Hangul is composing.
- Clipboard modal: the CLIP button in the top bar opens a modal grid of cells for copied
  text. Each cell shows only the first few words as its label. Tap a cell to insert the
  full text. The history keeps up to nine copied entries (one per cell) and stays after
  the app restarts: entries are saved in device-protected storage. Typed text is never
  saved. Clips that the copying app marks as sensitive or non-text clips are skipped.
  Each cell has a × button to remove that saved entry, and CLEAR ALL removes every
  saved entry. Password fields never open the clipboard modal. In Keyboard settings,
  a switch turns clipboard history saving off (this also clears saved entries), and a
  second switch clears saved entries when the screen locks.
- Top bar language button: the small EN, JA or KO button switches English, Japanese and
  Korean with one tap and saves the choice.
- Tap-to-fix hints: when a spelling or grammar hint shows in the suggestion bar, tap it
  to apply the fix. Spelling replaces the word and adds a space. Grammar fixes a double
  space, a lowercase i, a missing space after a comma or period, or a lowercase letter
  after a period.
- Hidden symbols: secondary symbols are not shown while typing. A small dot marks
  each key that has hidden long-press symbols. Hold the key for 350 ms and a popup
  opens. Slide to pick an alternate and lift to type it. Every letter offers symbols
  (for example hold Q for ~ and `, hold L for ? and !). Keys with accents list accents
  first, then symbols. Shift gives uppercase accents (Á, Ñ, ...). The period key holds
  comma and other common symbols: `, ; : ! ? - ( ) / @ # .com`. Number keys hold
  fractions and exponents: hold 1 for ½ ⅓ ¼ ⅛ ¹, 2 for ⅔ ⅖ ¾ ⅜ ², 8 for ⅛ ⅜ ⅝ ⅞ ⁸
  and so on (0 holds ⅒ ° ′ ⁰).
- Ctrl key: the letters row has CTRL in place of comma. Tap CTRL, then a key to run a
  keyboard combination. Ctrl+A selects all, Ctrl+C copies, Ctrl+X cuts, Ctrl+V pastes,
  Ctrl+Z undoes, Ctrl+Y redoes and Ctrl+Delete deletes the last word. Ctrl+V is blocked
  in password fields. Tap CTRL again to turn it off.
- Emoji: the EMOJI key (`: )`) opens the emoji panel with the full Unicode 18 emoji set
  (3,963 fully-qualified emoji, 1,952 base forms). It has category tabs (Smileys, People,
  Animals, Food, Travel, Activity, Objects, Symbols, Flags), a Recent tab, skin tones
  for five Fitzpatrick tones on supported emoji, and search by emoji name. Tap the
  search box, type letters with the normal keys, then tap an emoji. With a controller,
  the left stick and D-pad move a highlight in the emoji grid and the Type selected key
  button adds the highlighted emoji. Only emoji recents
  and the chosen tone are saved; typed search text is not stored. The PASTE key reads
  the clipboard once and commits its text. Nothing is stored.
- Game controller: a gamepad, Joy-Con pair or D-pad controls the keyboard while it is
  visible. The left stick and D-pad move a highlight between keys (hold to repeat).
  Tilt the right stick left or right to seek in the text (hold to repeat). The default
  bindings are: A = Send / Enter, B = Numbers / letters layer, X = Delete, Y = Emoji
  panel, R1 = Space, L1 = Shift, left stick click = type the highlighted key,
  Select / View = switch keyboard mode (normal, split, floating), L2 = cursor left,
  R2 = cursor right, Start / Menu = hide keyboard, right stick click = cursor
  autoscroll (mouse mode). Change them in the GAME CONTROLLER
  section of the settings screen: tap a row to set one button, set a two-button combo
  (both buttons pressed together), or remove the binding. A two-button combo triggers
  only when both buttons go down together (within 0.9 s) and both are held. After a
  combo fires it waits for both buttons to be released. Lost focus or a keyboard
  change clears held buttons, so one button cannot trigger a combo by itself. Buttons
  can be reused: binding a combo never disables or changes the single-button actions.
  A button that is part of a combo keeps its own single action. When you press it
  alone, that single action runs on release (or after the 0.9 s combo window if you
  hold it). A combo cancels the waiting single actions of its two buttons.   Extra
  actions start as "not set" so you can add them: Number row on/off, Hide keyboard,
  Select all, Copy, Cut, Paste, Undo, Redo, Delete word, Tab, Open recent apps, Toggle
  assistive touch, Toggle autoscroll, Toggle cursor mode, Mouse left click (hold to
  drag), Mouse right click (Back or menu), Mouse wheel click, Mouse double click and
  Open context menu at cursor. The keymap list groups keyboard actions and outside
  triggers. Keyboard actions work only while the keyboard is shown. Outside triggers
  (assistive touch, autoscroll, cursor mode and the mouse actions) work only
  while the keyboard is closed, even when the floating assistive touch button is
  hidden. While keymap setup waits for a new button, all other controller handling
  pauses, so a press only binds a key. Reused buttons pick the keyboard action while
  typing and the outside action when the keyboard is closed or in cursor mode. The
  controller use shows the floating button too. Other controller buttons still go to
  the app or game while the keyboard is closed. D-pad, left stick and right stick
  navigation stay fixed. In cursor mode, D-pad up and down scroll the app; a Cursor setting turns this off so D-pad up and down use their controller bindings (D-pad up/down can be bound in the keymap). Controller sense: hints show small button icons on keys and
  in the toolbar only after you use a controller, and they hide again on touch typing.
  The controller hints switch turns this on or off. RESET CONTROLLER BINDINGS TO
  DEFAULTS clears all custom bindings. Held buttons do not repeat Send, Emoji or Shift.
  Button up events for handled buttons are consumed too, so the app underneath does not
  get them. Touch typing still works when the controller is off or disconnected.
  Controller bindings, the hardware keyboard shortcut keys and the hint switch are kept
  in device-protected storage and are included in the settings backup file, together
  with custom cursor PNG files. Button icons are from the supplied button icon
  pack in `app/src/main/res/drawable-nodpi/ctrl_*.png`. The left stick click types the
  highlighted key; the first press shows the highlight if none.
- Feel: spring key-cap travel, SoundPool switch sound per key type with small pitch
  jitter, and a 9 ms haptic tick. Sound is off in silent and vibrate mode (ringer mode
  is read with no extra permission). Haptics follow the system haptic setting.
  Built-in key sounds in `app/src/main/res/raw/` come from the "WOB Rainy 75 PRO
  (FR4 + Kailh Cocoa)" pack by Laika/Raika. See Sound credits below.
  `tools/generate_sounds.py` is an old placeholder generator; running it overwrites
  the current built-in sounds with synthetic samples.
- Settings screen: a sidebar navigation with eleven sections (Setup, App look, Assistive
  touch, Controller, Cursor, Test fields, Preview, Keyboard, Packs, Changelog,
  Diagnostics) and a content panel on the right. Changelog lists every release from the
  first build (0.1.0) to now. Diagnostics shows live service, cursor, controller and
  keyboard state, shortcut help, and buttons to open system settings. The active row has a colored pill outline. Setup has enable/select
  buttons and status, App look has app look and keyboard theme (13 built-in themes plus
  imported themes), key font style, key glass effect, legend color, space bar seek
  switch and optional TAB key, Assistive touch has the floating button, Controller has
  the keymap in keyboard and outside groups plus the remappable hardware keyboard
  shortcuts, Cursor has the cursor toggle, mouse
  button switches, mouse scroll speed, invert scroll, swap buttons, side-button switches,
  drag hold time, double-click speed, D-pad scroll switch, speed, size and cursor looks, Test fields has the test
  fields, Preview has the live preview and key editor, Keyboard has sound volume, haptic
  strength, keyboard language, offline suggestions, automatic word selection, grammar
  highlight, spelling highlight, key height, key mode (normal, split, floating), split
  gap and one-handed mode, and Packs has imported packs, themes and settings backup. Height, mode, gap and
  floating position save separately per orientation in `SharedPreferences`. No typed
  text is saved.
- App look: the main app screen follows a desktop workspace arrangement with a left
  sidebar and a right content panel inside one rounded glass window. It has a static
  liquid glass backdrop with soft color glows and translucent glass cards, buttons,
  inputs and spinners. Six app color themes:
  Midnight Glass, Ocean Glass, Sunset Glass, Forest Glass, Amethyst Glass and Frost
  Light. You can also pick a photo as the app background. The app shrinks, blurs and
  stores it locally as a small frosted image, then adds a soft veil so text stays
  readable. CLEAR APP BACKGROUND IMAGE returns to the theme gradient.
- External keyboard floating button: on a tablet or phone with a Bluetooth or NearLink
  keyboard, a semi-transparent round button floats over other apps, like an assistive
  touch button. Turn on the MechBoard floating button accessibility service and the
  button shows when an external keyboard is connected. Drag it anywhere; the position is
  saved. Tap it for a glass menu with HOME, BACK, VOICE typing, SHOT (screenshot), three
  changeable app shortcuts and CLOSE. The menu also has Typing sounds (ON/OFF), Show
  pressed keys (ON/OFF) and Hide button (also a switch in the app). To show a hidden button
  again, turn on the switch in the app, or press the Windows/Meta key twice on the
  external keyboard. Hardware typing plays
  the chosen MechBoard switch sound. The pressed key shows on the button with a small
  pushed scale animation, then fades. Voice typing needs the microphone permission; the
  spoken text goes into the focused field at the cursor and is never stored by MechBoard.
  App shortcuts are picked in the settings screen. No typed text is saved. Screen
  recording is not included; SHOT takes a screenshot. The button also shows when a
  game controller is connected or used. The menu has a Cursor mode switch.
- Controller mouse cursor: turn on Cursor mode from the setup screen Cursor section
  button, from the floating button menu, or with the Toggle cursor mode controller
  binding. Cursor mode works even when the assistive touch button is hidden; the
  MechBoard floating button accessibility service must be on. A
  full-screen transparent accessibility overlay draws the cursor and takes key focus
  for the controller's right stick; touches still go to the app behind it. The right
  stick moves the cursor with a smooth speed curve (radial deadzone, slow near the
  center, frame-smoothed motion). The default mouse actions are A = left click (tap
  at the cursor), B = right click (Back or context menu), X = scroll wheel click
  (home), Y = double click, and the assistive touch combo still toggles the floating
  button. Open context menu at cursor is its own action and starts unbound. Rebind
  these actions in the Controller list. Left, right, wheel and double click each have
  a switch in the Cursor section. Device Back, Home and recent apps never close the
  cursor: it stays on screen like a mouse pointer.
  Hold the left click for the drag hold time (0.35 s by default) and move the
  cursor to drag; release to drop. Two left clicks within the double-click time
  make a double click, and the double click action (Y by default) sends it at the
  cursor. The Cursor section can make the right click open a context
  menu (long press at the cursor) instead of going Back. Cursor mode
  is remembered after the accessibility service restarts or the device reboots, and
  comes back when the keyboard closes. With an external hardware keyboard, Meta + Alt
  + a key runs global shortcuts even when the floating button is hidden: C toggles
  cursor mode, A toggles assistive touch, E opens the emoji panel, V starts voice
  typing, B is Back, H is Home, R opens recent apps, M switches the keyboard mode
  (normal, split, floating) and S takes a screenshot. Change the key for any shortcut
  in the Controller section: tap a shortcut row, then press a key. The Meta + Alt
  modifiers stay the same. Emoji and keyboard mode need the MechBoard keyboard; when
  it is hidden, the shortcut asks the system to show it first.
  Press the autoscroll button (right stick click by default) to scroll like mouse
  middle-click autoscroll: push the cursor stick in a direction and the app
  scrolls that way under the cursor. A larger tilt scrolls faster and the center
  stops. The scroll uses continuous touch drags, so it is smooth in any app. The
  left click stops scrolling and clicks there, and the right click stops without
  a click. In cursor mode, D-pad up and down also scroll the app while held. The
  Cursor section can swap the cursor control to the left joystick; the same stick
  scrolls during autoscroll. Right click goes back and never turns
  cursor mode off. A left click on a text field (password, search, email and
  more) opens the MechBoard keyboard, even with a hardware keyboard connected.
  On Android 14 and newer, a real Bluetooth or USB mouse also drives the cursor
  while cursor mode is on. Move the mouse to move the cursor, left click to
  click, right click for Back or the context menu (per the Cursor setting),
  wheel click for Home, and turn the wheel to scroll the app under the cursor.
  To drag with a real mouse, hold the left button for the drag hold time, release
  it, move the mouse, then left click again to drop. These use the same cursor
  actions and Cursor switches as the controller. Mouse side-button Back goes
  Back. Mouse side-button Forward scrolls the app forward under the cursor;
  Android has no system Forward action. Cursor settings also control mouse
  scroll speed (20% to 300%), inverted scroll, swapped left and right buttons,
  the side-button switches, drag hold time (150 to 1500 ms) and double-click
  speed (120 to 720 ms).
  The service takes the mouse events while the cursor is shown and gives them
  back to the system when the cursor hides, so the mouse works natively while the
  keyboard is open, while the cursor is paused, and when cursor mode is off. On
  Android 13 and older MechBoard cannot take the mouse; only the system pointer
  works.
  Cursor mode pauses
  while the MechBoard keyboard is shown, so the keyboard and controller work
  normally; the cursor returns when the keyboard closes. A hardware keyboard typing
  key also pauses the cursor until the next controller button or keyboard close.
  Cursor speed (20% to 300%), size (16 to 96 dp) and autoscroll
  speed (20% to 300%) are settings. The main cursor, pointer cursor (over clickable
  items), loading cursor (while a click is sent) and autoscroll cursor can each use a
  custom transparent PNG saved under `cursor/` in app storage; without a PNG the
  cursors are drawn by MechBoard.
- Keyboard glass effects: the classic theme setting plus Key surface choices (theme
  default, solid, frosted glass, liquid glass). Frosted glass adds translucent bright
  key faces, gloss bands and light glass edges. Liquid glass adds the same plus a soft
  static light band across the keys. The Frosted Ice and Liquid Aurora themes turn
  these on by default. The backdrop and the keyboard use no animation loops, so they
  do not slow down or block app loading. The backdrop view also has the XML view
  constructors, so the setup screen inflates and opens without a startup crash.
- Key font styles: Mono bold (classic), Mono, Sans, Sans bold, Sans medium, Condensed
  bold, Serif, Serif bold, Casual and Cursive. The chosen font applies to key labels and
  long-press popup symbols in the real keyboard and the preview.
- Legend color: a setting for the color of letters, symbols and words on keys,
  separate from the key color. Shift and Ctrl active colors still use the theme.
- Built-in themes: Cassette Terminal, Amber Phosphor, Pocket LCD, Sunset Cassette,
  Blueprint Blue, Mint Terminal, Cherry Cream, Copper Patina, Midnight Neon,
  Redline Breathe, Manifesto Paper, Frosted Ice and Liquid Aurora. Border styles:
  `solid`, `double`, `dashed`, `corner` (technical corner brackets) and `hud`
  (segmented frame), or `none`. Glass styles: `solid`, `frosted` and `liquid`.
- Key editor: turn on EDIT KEYS below the live preview. Pick a layer, then drag a key
  onto another key to swap their slots. Both keys snap into place. Tap a key to pick
  its color from the active theme (alpha, modifier, accent or space) and its size
  (width, 35% to 220%). You can also set a photo or icon for the key label (saved as a
  small PNG in app storage), adjust the image size (40% to 160%) and image color/tint
  (original, white, ink or the active theme colors), remap the key to another action
  (character, space, shift, backspace, enter, tab, emoji, paste, ctrl, layer
  123/ABC/symbols) and set new key text or symbol. Changes apply to the real keyboard
  and the preview, and save in settings. RESET SELECTED KEY clears the key style and
  remap; RESET ALL KEY CHANGES clears all swaps, colors, sizes, images and remaps.
- Optional TAB key: a checkbox adds a TAB key at the start of the letters bottom row.
  You can also remap any existing key to the TAB action. TAB inserts a tab character.
- Packs: import a `.zip` in the setup screen under PACKS. Packs are data only and never
  run code. Active pack can be changed in the PACKS spinner or set to Built-in default.
  A broken pack falls back to the built-in default.
- Direct Boot: the IME service is `directBootAware`; settings and packs use
  device-protected storage, so MechBoard works on the lock screen before the first unlock.
- Field test fields: the setup screen has email, URL, number, phone, password and
  search fields. Tap one to test the real keyboard and its field layout.
- One-handed mode: the keyboard panel moves to the left or right thumb, saved per
  orientation.
- Space bar tap and slide: a quick tap types a space on release. Press and slide left
  or right on the space bar to seek through the text one character at a time (18 dp per
  step, with a haptic tick per step). While seeking, the space key shows "SEEK" and no
  space is typed. A setting can turn space seeking off.
- Haptic detail: per-key vibration amplitude on devices that support amplitude control.
  A light tick also plays when the accent popup opens or its selection moves.
- URL helper: long-press `.` for `.com` (also `!`, `?`, `…`, `¡`).
- Settings backup: export and import settings as a plain JSON file through the system
  file picker. The file holds settings only, never typed text. It includes the
  controller bindings, the controller hints switch and custom cursor PNG files (as
  Base64 text, up to 256 KB each). Restoring a backup puts the same cursor PNG files
  back and clears cursor files that the backup does not have; old backups without the
  cursor image field keep the current cursor images.
- Offline suggestions and autocorrect (optional, off by default): a setting turns on a
  small local suggestion strip above the keys and basic typo fixes on space, punctuation
  and enter. It uses a built-in English word list and never uses the network. The text
  field is read only through `EditorBridge` to find the word before the cursor; typed
  text is never stored or sent. Password, email, URL, number and phone fields skip it.
  The strip also shows a few next-word predictions for common words.
- Local text helpers (optional, off by default, English text only):
  automatic word selection uses the best local prediction when a word ends; grammar
  highlight shows a short note in the suggestion bar for a double space, a repeated word,
  lowercase i, a missing space after a comma or period, or a lowercase letter after a
  period; spelling highlight shows the best local spelling fix in the bar. All checks
  run on the device with small built-in rules. They do not use a cloud API or the
  network, because MechBoard has no `INTERNET` permission and never sends typed text.
  Password, email, URL, number and phone fields skip them.
- Accessibility basics: the keyboard view has a content description for screen readers.
  Full key-by-key screen reader navigation is not built yet.
- Rendering: one Canvas; `onDraw` allocates nothing. `onMeasure` sets height from the
  row count and key height, not a fixed dp value.

Out of scope for now: glide typing. Voice input is available from the external keyboard
floating button.
Input logic sits behind `EditorBridge`, including the optional offline suggestions and
basic autocorrect.

## Sound credits

The built-in switch samples in `app/src/main/res/raw/` are four short cuts from the
"WOB Rainy 75 PRO (FR4 + Kailh Cocoa)" sound pack by Laika/Raika
(`laika_raika300years_otomad`). The pack states **personal use only**. The original
author can claim the pack and change its license. Source: the Mechvibes library
entry, archived from the pack supplied by the user. These samples are not CC0.

`tools/generate_sounds.py` made the earlier synthetic placeholder sounds and is kept
only as a fallback generator. Do not run it if you want to keep the current samples.

## Theme file format

A theme file is one JSON object. Import it with IMPORT THEME (.json) in the PACKS
section of the settings screen. Invalid JSON or bad colors are rejected. Values are
clamped. Limits: file max 64 KB, name max 48 characters.

```json
{
  "name": "My Theme",
  "chassisBg": "#0D0C0C",
  "chassisBorder": "#E63329",
  "borderWidthDp": 2.5,
  "borderStyle": "hud",
  "glassStyle": "solid",
  "keyCornerRadiusDp": 3,
  "pressTravelDp": 3.5,
  "categories": {
    "alpha":   { "face": "#F2EFE9", "skirt": "#9C9790", "text": "#0D0C0C" },
    "modifier":{ "face": "#E63329", "skirt": "#8E1610", "text": "#FFF6F2" },
    "accent":  { "face": "#1A1918", "skirt": "#060606", "text": "#F2EFE9" },
    "space":   { "face": "#2B2726", "skirt": "#121010", "text": "#F2EFE9" }
  },
  "keyOverrides": {
    "f": { "face": "#DDD8D0", "skirt": "#8A857E", "text": "#0D0C0C" }
  },
  "shiftOneShot": { "face": "#E63329", "skirt": "#8E1610", "text": "#FFF6F2" },
  "shiftCapsLock": { "face": "#F2EFE9", "skirt": "#9C9790", "text": "#0D0C0C" },
  "ledOneShot": "#FF8A80",
  "ledCapsLock": "#FFFFFF",
  "borderStyle": "hud"
}
```

- Colors use `#RRGGBB` or `#AARRGGBB`. Required in each color group: `face`, `skirt`,
  `text`. Missing categories or keys fall back to the Cassette Terminal colors.
- `borderStyle`: `solid`, `double`, `dashed`, `corner` or `hud`. `none` hides the
  border. Unknown values fall back to `solid`.
- `glassStyle`: `solid`, `frosted` or `liquid`. Unknown values fall back to the
  pack or theme default.
- `borderWidthDp` 0–6, `keyCornerRadiusDp` 0–24, `pressTravelDp` 0–10.
- `keyOverrides` maps a key id to its own color group (max 32 keys).
- Keep `text` readable against `face`: dark text on light keys, light text on dark keys.

## Pack format

A pack is a zip file with `pack.json` (required) and optional `theme.json` and
`sounds.json` plus sound files in `sounds/`. A `theme.json` uses the theme file format
above.

Limits: zip max 4 MB, 64 entries, 512 KB per file, 2 MB total unpacked. Entry names
must stay inside the pack: no `..`, no absolute paths, no backslashes, no drive letters.
Only `pack.json`, `theme.json`, `sounds.json` and `sounds/<name>.wav|ogg` are kept.
Every number is clamped. Unknown actions or bad layout entries reject the pack.

```json
{
  "id": "my_pack",
  "name": "My Pack",
  "version": 1,
  "layout": {
    "rowGapDp": 6, "keyGapDp": 5, "splitGapDp": 64,
    "layers": {
      "letters": {
        "rows": [
          { "splitIndex": 5, "keys": [
            { "id": "q", "label": "Q", "code": "q", "action": "character",
              "weight": 1.0, "category": "alpha" }
          ] }
        ]
      }
    }
  }
}
```

Layers not defined in the pack keep the built-in layout. `theme.json` can set
`chassisBg`, `chassisBorder`, `borderWidthDp`, `keyCornerRadiusDp`, `pressTravelDp`,
`categories` (`alpha`, `modifier`, `accent`, `space` each with `face`, `skirt`, `text`),
`keyOverrides`, `shiftOneShot`, `shiftCapsLock`, `ledOneShot` and `ledCapsLock`.
Colors use `#RRGGBB` or `#AARRGGBB`. `sounds.json` maps `alpha`, `modifier`, `accent`
and `space` to `sounds/<name>.wav|ogg`.

## Requirements and versions

- App version 1.8.3 (versionCode 19)
- Debug build: `applicationId com.mechboard`, label "MechBoard Debug". It has the same
  application id and debug signing key as earlier debug builds, so it installs as an
  update. Output: `app/build/outputs/apk/debug/app-debug.apk`.
- Standalone debug build: `applicationId com.mechboard.debug`, label
  "MechBoard Debug v1.8.3". It installs next to the main app as a second keyboard and
  does not replace it. Build with `./gradlew assembleDebugStandalone`; output:
  `app/build/outputs/apk/debugStandalone/app-debugStandalone.apk`.
- JDK 17 or newer (built with Temurin 21)
- Android SDK Platform 37 (`platforms;android-37.0`) and Build-Tools 36.0.0
- Set `ANDROID_HOME`, or create `local.properties` with `sdk.dir=/path/to/android-sdk`
- Build setup: AGP 9.5.3, Gradle 9.6.0, Kotlin through AGP built-in Kotlin support,
  `minSdk 26`, `compileSdk 37`, `targetSdk 37`
- Only test dependency: JUnit 4. No AndroidX, no third-party runtime libraries.

## Build and test

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

## Release build and signing

The release APK must be signed before a device can install it. The build reads the
signing values from environment variables, Gradle properties or a git-ignored
`keystore.properties` file at the repo root.

Values:

- `RELEASE_STORE_FILE`: path to the release keystore file (`.jks` or `.keystore`)
- `RELEASE_STORE_BASE64`: base64 of the release keystore file, for CI or secrets.
  Use this when a file path is not possible. It is decoded into the ignored
  `build/signing/` folder during the build.
- `RELEASE_STORE_PASSWORD`: keystore password
- `RELEASE_KEY_ALIAS`: key alias inside the keystore
- `RELEASE_KEY_PASSWORD`: key password

Set all values, or none. With no values, `./gradlew assembleRelease` makes an
unsigned APK. With all values, the release build uses the release signing config
and makes `app/build/outputs/apk/release/app-release.apk`.

Never commit the keystore, `keystore.properties` or the passwords.

Create the release keystore once and keep it safe. If you lose it, you cannot
update an installed release build.

```bash
keytool -genkeypair -v -keystore release-upload.jks -alias mechboard \
  -keyalg RSA -keysize 2048 -validity 10000
```

Then build the signed release APK:

```bash
./gradlew assembleRelease
```

## Install

With a connected device and USB debugging:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or copy the APK to the device and open it (allow install from this source when asked).

## Turn MechBoard on

1. Open the **MechBoard** app.
2. Press **1. ENABLE MECHBOARD**, turn on **MechBoard** in the list, go back.
3. Press **2. CHOOSE MECHBOARD** and pick **MechBoard**.
4. Tap the test field and press keys in the live preview below it.

On Android 12 and newer, a keyboard switcher button shows in the navigation bar while a text field is active.

## Switch back to Gboard

- Press the keyboard switcher button in the navigation bar and choose **Gboard**.
- Or open MechBoard and press **2. CHOOSE MECHBOARD**, then pick **Gboard**.
- Or go to Settings → System → Languages & input → On-screen keyboard → Choose keyboard.
- To turn MechBoard off: same settings → On-screen keyboard → Manage keyboards → turn off MechBoard.
- To remove it: uninstall the MechBoard app.

## Permissions and privacy

- `VIBRATE` is used for haptics. `RECORD_AUDIO` is optional and only used when you tap
  the floating button VOICE shortcut; deny it and the rest still works. There is no
  `INTERNET` permission.
- The floating button is an Android accessibility service that you turn on yourself in
  system accessibility settings. It reads hardware key events only to play sounds and
  show the pressed key. Voice text goes only into the focused field and is never stored
  or sent by MechBoard.
- No typed text is logged, sent, or stored. `android:allowBackup="false"`.
- Backspace reads up to 64 characters before the cursor to find the emoji boundary.
  Cursor caps mode is read on field start. The PASTE key reads the clipboard once when
  pressed (not in password fields). The clipboard modal saves copied text in
  device-protected storage so the history stays after a restart, and it never stores
  typed text. When the optional suggestions,
  automatic word selection, grammar highlight or spelling highlight settings are on, up
  to 64 characters before the cursor are read locally to find the current word and
  surrounding text. Nothing is saved or sent.
- Settings and imported packs live in device-protected storage so they work on the lock
  screen. They hold settings and pack data only, never typed text.

## Code layout

```
app/src/main/java/com/mechboard/
  layout/   KeyModels.kt, LayoutEngine.kt, BuiltinLayouts.kt, KeyCustomization.kt, Languages.kt  pure Kotlin, JVM-testable
  input/    InputLogic.kt, Suggestions.kt, SmartText.kt, HangulComposer.kt, ControllerMapping.kt  controller, shift, enter, layers, emoji, paste, dictionary, Korean composer, gamepad bindings
  clipboard/ ClipboardHistory.kt, ClipboardStore.kt, ClipboardPanel.kt  saved clipboard history and modal cells
  render/   ThemePalette.kt, MechKeyboardView.kt, SuggestionBar.kt, KeyboardToolbar.kt, FloatingDragBar.kt, FloatingKeyboardPolicy.kt  Canvas view, popup, suggestion strip, top bar, floating drag handle and geometry
  feedback/ FeedbackEngine.kt                                   SoundPool samples, haptics, pack sounds
  floating/ FloatingButtonService.kt, FloatingButtonView.kt,    external keyboard and controller overlay, key sounds,
            FloatingKeyboardDetector.kt, CursorOverlayView.kt   shortcuts, controller mouse cursor
  ime/      MechInputMethodService.kt                           InputMethodService, InputConnection bridge
  settings/ SettingsModel.kt, SettingsStore.kt, SetupActivity.kt, EditTextBridge.kt,
            AppUiTheme.kt, AppBackdropView.kt
  pack/     Json.kt, PackModels.kt, PackZip.kt, PackRepository.kt
tools/generate_sounds.py                                        CC0 placeholder sound generator
app/src/test/java/com/mechboard/
  layout/LayoutEngineTest.kt, BuiltinLayoutsTest.kt, KeyCustomizationTest.kt
  input/InputControllerTest.kt, SuggestionsTest.kt, LanguagesTest.kt, ControllerBindingsTest.kt
  render/FloatingKeyboardPolicyTest.kt
  settings/SettingsModelTest.kt
  pack/PackParserTest.kt, PackZipTest.kt
```

## Phase plan

1. Typing: whole layout, Shift, Backspace, Enter, symbols. **Done.**
2. Feel: key travel, SoundPool switch sound, haptic tick, accent popup. **Done.**
3. Tablet split, sizing and insets, settings controls, per-field layouts. **Done.**
4. JSON packs with validation and clamping, `.zip` import with limits and path
   traversal protection. **Done.**
5. Emoji panel, clipboard paste key, Direct Boot, final README. **Done.**

All features are verified by the build and JVM unit tests. Device checks on a phone and
tablet are still needed.
