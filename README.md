# MechBoard

Retro cassette-futurism mechanical keyboard for Android. It is a custom input method
(IME), built in phases. **Current status: Phase 2 (feel) is done.** Phases 3–5 follow.

## What works in Phases 1–2

- Whole layout with four layers: letters, numbers (`?123`), symbols 1 (`=\<`) and symbols 2 (`MORE`).
- Shift: off, one-shot, and caps lock (double tap). Each state looks different.
  Auto-cap works from field flags (`CAP_SENTENCES`, `CAP_WORDS`, `CAP_CHARACTERS`) and cursor caps mode.
- Enter key: follows `EditorInfo.imeOptions` (Go, Search, Send, Next, Done, Prev).
  The key label changes to the action. It inserts a newline only when no action applies.
- Backspace: deletes the selection first, then deletes one whole character.
  It does not split emoji (surrogate pairs, ZWJ sequences, flags, keycaps, skin tones)
  or letters with combining accents. Hold repeats after 350 ms.
- Touch: keys fire on finger down, so fast two-thumb typing keeps the event order.
  There are no dead zones. A tap in a gap goes to the nearest key.
  The split center gap is inactive (split mode UI arrives in Phase 3).
- Rendering: one Canvas, `onDraw` allocates nothing.
  `onMeasure` sets the height from the row count, not a fixed 290 dp.
- Setup screen: buttons to enable and select MechBoard, a test text field,
  and a live preview keyboard that types into the test field.
- Phone, number and date fields start on the number layer. Password fields have no auto-cap.
- Key feel: each key has a spring key-cap animation. It presses down fast and bounces
  slightly on release.
- Sound: SoundPool plays a short switch sample on key down. Each key type has its own
  sample and pitch (alpha, modifier, Enter, space), with small random pitch jitter.
  Default volume is 0.85. Sound is off when the phone is in silent or vibrate mode
  (the ringer mode is read with no extra permission). The samples in `app/src/main/res/raw/`
  are placeholders made by `tools/generate_sounds.py` and released as CC0 (public domain).
  No external audio is used.
- Haptics: a 9 ms vibration tick on key down. It respects the system haptic feedback setting,
  even in silent or vibrate mode.
- Long-press accents: hold a key that has alternates (a, e, i, o, u, n, c, y, s, comma,
  period and others) for 350 ms. A popup opens above the key. Slide to pick an alternate
  and lift your finger to type it. Shift gives uppercase alternates (Á, Ñ, ...).
  The popup cancels if you move your finger before it opens, or if the system cancels the touch.

Not yet: tablet split, insets and cutouts, height/theme/sound controls, per-field layouts
for email/URL/password, JSON packs and zip import, emoji panel, clipboard key, Direct Boot.
These come in Phases 3–5.

## Requirements and versions

- JDK 17 or newer (built with Temurin 21)
- Android SDK Platform 37 (`platforms;android-37.0`) and Build-Tools 36.0.0
- Set `ANDROID_HOME`, or create `local.properties` with `sdk.dir=/path/to/android-sdk`
- Build setup: AGP 9.5.3, Gradle 9.6.0, Kotlin through AGP built-in Kotlin support,
  `minSdk 26`, `compileSdk 37`, `targetSdk 37`
- Only library dependency: JUnit 4 for unit tests. No AndroidX, no third-party runtime libraries.

## Build and test

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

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
- Backspace reads up to 64 characters before the cursor from the text field to find the emoji
  boundary, and cursor caps mode is read on field start. Nothing is saved.

## Code layout

```
app/src/main/java/com/mechboard/
  layout/   KeyModels.kt, LayoutEngine.kt, BuiltinLayouts.kt   pure Kotlin, JVM-testable
  input/    InputLogic.kt, InputController in InputLogic.kt    shift, enter, backspace, auto-cap, layers
  render/   ThemePalette.kt, MechKeyboardView.kt                Canvas view, spring travel, accent popup
  feedback/ FeedbackEngine.kt                                   SoundPool samples and haptic tick
  ime/      MechInputMethodService.kt                           InputMethodService, InputConnection bridge
  settings/ SetupActivity.kt, EditTextBridge.kt                 setup screen and live preview
tools/generate_sounds.py                                      CC0 placeholder sound generator
app/src/test/java/com/mechboard/
  layout/LayoutEngineTest.kt    geometry, weights, split gap, nearest-key hit test
  layout/BuiltinLayoutsTest.kt  layers, duplicates, weights, accents
  input/InputControllerTest.kt  shift, auto-cap, enter, layers, emoji-safe backspace, accents
```

Input logic sits behind `EditorBridge`. Autocorrect, suggestions, glide typing and voice input
are out of scope for now and can be added later without changing the view.

## Phase plan

1. Typing: whole layout, Shift, Backspace, Enter, symbols. **Done.**
2. Feel: key travel animation, SoundPool switch sound, haptic tick. Long-press accent popup. **Done.**
3. Tablet split, sizing (navigation bar insets and cutouts), settings controls
   (theme, sound volume, haptic strength, height, split mode and gap per orientation),
   per-field layouts for number, phone, email, URL and password fields.
4. JSON packs with validation and value clamping, then `.zip` import with size limits
   and path traversal protection. Built-in default fallback.
5. Emoji panel and clipboard paste key. Direct Boot support for the lock screen.
   Final README and device checks.
