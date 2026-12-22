# MechBoard

Retro cassette-futurism mechanical keyboard for Android. It is a custom input method
(IME), built in five phases. **All five phases are done.**

## What works

- Layout: four typing layers (letters, numbers, symbols 1 and 2) plus an emoji panel.
  An optional number row adds 1-0 above letters and symbol pages. Shift has three
  states: off, one-shot and caps lock (double tap). Each looks different.
  Auto-cap follows field flags and the cursor caps mode.
- Top bar above the keyboard: SET opens the settings screen, NORMAL / SPLIT / FLOAT
  switch the key mode for the current orientation, and 123 turns the number row on or
  off. Floating mode shows a movable keyboard panel. Drag its top "DRAG TO MOVE" bar
  anywhere on the screen. The panel width is 80% of the screen, kept between 240 and
  480 dp. The position is saved per orientation. Switching back to normal restores
  the wrapped docked window and keyboard height.
- Floating mode uses a full-height transparent IME window inside the normal IME bounds.
  No overlay permission is needed. The app keeps its full height; touches inside the
  panel go to keys, and touches outside the panel go to the app behind it. The panel can
  overlap app content, so drag it away from a field if needed.
- Enter follows the field action (Go, Search, Send, Next, Done, Prev) and shows the
  action on the key. It inserts a newline only when no action applies.
- Backspace deletes the selection first, then one whole character. It never splits an
  emoji or a letter with a combining accent. Hold repeats after 350 ms.
- Touch: keys fire on finger down, so fast two-thumb typing keeps the event order.
  There are no dead zones. A tap in a gap goes to the nearest key.
  In split mode the center gap is inactive.
- Split keyboard: on per orientation. Keys move to two halves. Gap width is 0–160 dp
  and never more than 40% of the width. Landscape on a tablet (smallest width 600 dp or
  more) starts split. Phone portrait and phone landscape start whole.
- Sizing and insets: key height is 40–80 dp. The keyboard reads navigation bar and
  cutout insets, so keys stay clear of them.
- Per-field layouts: number, date and phone fields start on the number page. Email adds
  `@` and `.`. URL adds `/`, `.` and `:`. Password adds `.`, `_` and `-`, has no
  auto-cap, skips long-press accents and never reads the clipboard.
- Key previews: pressing a key shows a preview bubble with the key label and a row of
  its hidden long-press symbols. The preview closes when a long-press popup opens.
- Long-press symbols and accents: hold a key for 350 ms and a popup opens. Slide to
  pick an alternate and lift to type it. Every letter offers symbols (for example hold
  Q for ~ and `, hold L for ? and !). Keys with accents list accents first, then
  symbols. Shift gives uppercase accents (Á, Ñ, ...). The period key holds comma and
  other common symbols: `, ; : ! ? - ( ) / @ # .com`.
- Ctrl key: the letters row has CTRL in place of comma. Tap CTRL, then a key to run a
  keyboard combination. Ctrl+A selects all, Ctrl+C copies, Ctrl+X cuts, Ctrl+V pastes,
  Ctrl+Z undoes, Ctrl+Y redoes and Ctrl+Delete deletes the last word. Ctrl+V is blocked
  in password fields. Tap CTRL again to turn it off.
- Emoji and clipboard: the EMOJI key (`: )`) opens the emoji panel. The PASTE key reads
  the clipboard once and commits its text. Nothing is stored.
- Feel: spring key-cap travel, SoundPool switch sound per key type with small pitch
  jitter, and a 9 ms haptic tick. Sound is off in silent and vibrate mode (ringer mode
  is read with no extra permission). Haptics follow the system haptic setting.
  Built-in key sounds in `app/src/main/res/raw/` come from the "WOB Rainy 75 PRO
  (FR4 + Kailh Cocoa)" pack by Laika/Raika. See Sound credits below.
  `tools/generate_sounds.py` is an old placeholder generator; running it overwrites
  the current built-in sounds with synthetic samples.
- Settings screen: enable/select buttons, test field, live preview with the top bar,
  theme (Cassette Terminal, Amber Phosphor, Pocket LCD), sound volume, haptic strength,
  key height, key mode (normal, split, floating) and split gap. Height, mode, gap and
  floating position save separately per orientation in `SharedPreferences`. No typed
  text is saved.
- Key editor: turn on EDIT KEYS below the live preview. Pick a layer, then drag a key
  onto another key to swap their slots. Both keys snap into place. Tap a key to pick
  its color and size (width). Changes apply to the real keyboard and the preview, and
  save in settings. RESET SELECTED KEY clears one key style; RESET ALL KEY CHANGES
  clears all swaps, colors and sizes.
- Packs: import a `.zip` in the setup screen under PACKS. Packs are data only and never
  run code. Active pack can be changed in the PACKS spinner or set to Built-in default.
  A broken pack falls back to the built-in default.
- Direct Boot: the IME service is `directBootAware`; settings and packs use
  device-protected storage, so MechBoard works on the lock screen before the first unlock.
- Field test fields: the setup screen has email, URL, number, phone, password and
  search fields. Tap one to test the real keyboard and its field layout.
- One-handed mode: shift the keys to the left or right thumb, saved per orientation.
- Space bar cursor slide: drag left or right on a space key to move the cursor one step
  at a time (18 dp per step).
- Haptic detail: per-key vibration amplitude on devices that support amplitude control.
  A light tick also plays when the accent popup opens or its selection moves.
- URL helper: long-press `.` for `.com` (also `!`, `?`, `…`, `¡`).
- Settings backup: export and import settings as a plain JSON file through the system
  file picker. The file holds settings only, never typed text.
- Offline suggestions and autocorrect (optional, off by default): a setting turns on a
  small local suggestion strip above the keys and basic typo fixes on space, punctuation
  and enter. It uses a built-in English word list and never uses the network. The text
  field is read only through `EditorBridge` to find the word before the cursor; typed
  text is never stored or sent. Password, email, URL, number and phone fields skip it.
- Accessibility basics: the keyboard view has a content description for screen readers.
  Full key-by-key screen reader navigation is not built yet.
- Rendering: one Canvas; `onDraw` allocates nothing. `onMeasure` sets height from the
  row count and key height, not a fixed dp value.

Out of scope for now: glide typing and voice input.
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

## Pack format

A pack is a zip file with `pack.json` (required) and optional `theme.json` and
`sounds.json` plus sound files in `sounds/`.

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

- App version 0.2.0 (versionCode 2)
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

- Only `VIBRATE` is requested (guide spec; used for haptics). There is no `INTERNET` permission.
- No typed text is logged, sent, or stored. `android:allowBackup="false"`.
- Backspace reads up to 64 characters before the cursor to find the emoji boundary.
  Cursor caps mode is read on field start. The PASTE key reads the clipboard once when
  pressed (not in password fields). When the optional suggestions setting is on, up to
  64 characters before the cursor are read locally to find the current word. Nothing is
  saved or sent.
- Settings and imported packs live in device-protected storage so they work on the lock
  screen. They hold settings and pack data only, never typed text.

## Code layout

```
app/src/main/java/com/mechboard/
  layout/   KeyModels.kt, LayoutEngine.kt, BuiltinLayouts.kt, KeyCustomization.kt  pure Kotlin, JVM-testable
  input/    InputLogic.kt, Suggestions.kt                       controller, shift, enter, layers, emoji, paste, local dictionary
  render/   ThemePalette.kt, MechKeyboardView.kt, SuggestionBar.kt, KeyboardToolbar.kt, FloatingDragBar.kt, FloatingKeyboardPolicy.kt  Canvas view, popup, suggestion strip, top bar, floating drag handle and geometry
  feedback/ FeedbackEngine.kt                                   SoundPool samples, haptics, pack sounds
  ime/      MechInputMethodService.kt                           InputMethodService, InputConnection bridge
  settings/ SettingsModel.kt, SettingsStore.kt, SetupActivity.kt, EditTextBridge.kt
  pack/     Json.kt, PackModels.kt, PackZip.kt, PackRepository.kt
tools/generate_sounds.py                                        CC0 placeholder sound generator
app/src/test/java/com/mechboard/
  layout/LayoutEngineTest.kt, BuiltinLayoutsTest.kt, KeyCustomizationTest.kt
  input/InputControllerTest.kt, SuggestionsTest.kt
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
