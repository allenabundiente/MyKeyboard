package com.mechboard.input

import com.mechboard.layout.FieldProfile
import com.mechboard.layout.KeyAction
import com.mechboard.layout.KeyboardLanguages
import com.mechboard.layout.KeySpec
import com.mechboard.layout.Layer
import java.util.Locale

/**
 * Pure input constants. The values match android.text.InputType, so the service can
 * pass EditorInfo.inputType directly. Keeping them here makes the logic testable on the JVM.
 */
object InputTypes {
    const val CLASS_TEXT = 0x00000001
    const val CLASS_NUMBER = 0x00000002
    const val CLASS_PHONE = 0x00000003
    const val CLASS_DATETIME = 0x00000004
    const val MASK_CLASS = 0x0000000F

    const val MASK_VARIATION = 0x000000F0
    const val VARIATION_PASSWORD = 0x00000080
    const val VARIATION_VISIBLE_PASSWORD = 0x00000090
    const val VARIATION_WEB_EDIT_TEXT = 0x000000A0
    const val VARIATION_URI = 0x00000010
    const val VARIATION_EMAIL_ADDRESS = 0x00000020
    const val VARIATION_WEB_EMAIL_ADDRESS = 0x000000D0
    const val VARIATION_WEB_PASSWORD = 0x000000E0

    const val TYPE_TEXT_FLAG_CAP_CHARACTERS = 0x00001000
    const val TYPE_TEXT_FLAG_CAP_WORDS = 0x00002000
    const val TYPE_TEXT_FLAG_CAP_SENTENCES = 0x00004000
    const val TYPE_TEXT_FLAG_MULTI_LINE = 0x00020000

    const val CAP_MODE_CHARACTERS = 0x00001000
    const val CAP_MODE_WORDS = 0x00002000
    const val CAP_MODE_SENTENCES = 0x00004000
}

/** Values match android.view.inputmethod.EditorInfo. */
object ImeActions {
    const val UNSPECIFIED = 0
    const val NONE = 1
    const val GO = 2
    const val SEARCH = 3
    const val SEND = 4
    const val NEXT = 5
    const val DONE = 6
    const val PREVIOUS = 7
    const val MASK_ACTION = 0xFF
    const val FLAG_NO_FULLSCREEN = 0x02000000
    const val FLAG_NO_ENTER_ACTION = 0x40000000
}

enum class ShiftState { OFF, ONE_SHOT, CAPS_LOCK }

/** Commands available while the Ctrl key is active. */
enum class CtrlCommand { SELECT_ALL, COPY, CUT, PASTE, UNDO, REDO, DELETE_WORD }

/** Maps a key to its Ctrl combination, or null when the combination has no command. */
fun ctrlCommandFor(key: KeySpec): CtrlCommand? {
    if (key.action == KeyAction.BACKSPACE) return CtrlCommand.DELETE_WORD
    if (key.action != KeyAction.CHARACTER) return null
    return when (key.code?.lowercase(Locale.ROOT)) {
        "a" -> CtrlCommand.SELECT_ALL
        "c" -> CtrlCommand.COPY
        "x" -> CtrlCommand.CUT
        "v" -> CtrlCommand.PASTE
        "z" -> CtrlCommand.UNDO
        "y" -> CtrlCommand.REDO
        else -> null
    }
}

/** Code points removed by Ctrl+Backspace: trailing spaces and the word before them. */
fun trailingWordDeletionCodePoints(text: CharSequence?): Int {
    if (text.isNullOrEmpty()) return 0
    val cps = text.toString().codePoints().toArray()
    if (cps.isEmpty()) return 0
    var end = cps.size
    while (end > 0 && Character.isWhitespace(cps[end - 1])) end--
    var start = end
    while (start > 0 && !Character.isWhitespace(cps[start - 1])) start--
    return cps.size - start
}

enum class AutoCapMode { NONE, SENTENCES, WORDS, CHARACTERS }

sealed interface EnterDecision {
    data object Newline : EnterDecision
    data class Action(val action: Int) : EnterDecision
}

/** True when the field asks for capitalization, and for which mode. */
fun autoCapModeFor(inputType: Int): AutoCapMode {
    if (inputType and InputTypes.MASK_CLASS != InputTypes.CLASS_TEXT) return AutoCapMode.NONE
    val variation = inputType and InputTypes.MASK_VARIATION
    if (variation == InputTypes.VARIATION_PASSWORD ||
        variation == InputTypes.VARIATION_VISIBLE_PASSWORD ||
        variation == InputTypes.VARIATION_WEB_PASSWORD
    ) {
        return AutoCapMode.NONE
    }
    return when {
        inputType and InputTypes.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0 -> AutoCapMode.CHARACTERS
        inputType and InputTypes.TYPE_TEXT_FLAG_CAP_WORDS != 0 -> AutoCapMode.WORDS
        inputType and InputTypes.TYPE_TEXT_FLAG_CAP_SENTENCES != 0 -> AutoCapMode.SENTENCES
        else -> AutoCapMode.NONE
    }
}

/** Field type gets a fitting starting layer: numbers/phone/datetime start on the number page. */
fun initialLayerFor(inputType: Int): Layer {
    val cls = inputType and InputTypes.MASK_CLASS
    return if (cls == InputTypes.CLASS_NUMBER || cls == InputTypes.CLASS_PHONE || cls == InputTypes.CLASS_DATETIME) {
        Layer.NUMBERS
    } else {
        Layer.LETTERS
    }
}

/** Maps EditorInfo.inputType to a field profile that gets a fitting layout. */
fun fieldProfileFor(inputType: Int): FieldProfile {
    val cls = inputType and InputTypes.MASK_CLASS
    if (cls == InputTypes.CLASS_NUMBER || cls == InputTypes.CLASS_DATETIME) return FieldProfile.NUMBER
    if (cls == InputTypes.CLASS_PHONE) return FieldProfile.PHONE
    if (cls != InputTypes.CLASS_TEXT) return FieldProfile.TEXT
    return when (inputType and InputTypes.MASK_VARIATION) {
        InputTypes.VARIATION_EMAIL_ADDRESS,
        InputTypes.VARIATION_WEB_EMAIL_ADDRESS -> FieldProfile.EMAIL
        InputTypes.VARIATION_URI -> FieldProfile.URL
        InputTypes.VARIATION_PASSWORD,
        InputTypes.VARIATION_VISIBLE_PASSWORD,
        InputTypes.VARIATION_WEB_PASSWORD -> FieldProfile.PASSWORD
        else -> FieldProfile.TEXT
    }
}

/**
 * Returns the explicit enter action from imeOptions, or UNSPECIFIED when no action applies.
 * IME_ACTION_NONE, IME_ACTION_UNSPECIFIED and IME_FLAG_NO_ENTER_ACTION mean "no action".
 */
fun enterActionFor(imeOptions: Int): Int {
    if (imeOptions and ImeActions.FLAG_NO_ENTER_ACTION != 0) return ImeActions.UNSPECIFIED
    val action = imeOptions and ImeActions.MASK_ACTION
    return if (action == ImeActions.NONE) ImeActions.UNSPECIFIED else action
}

/**
 * Search / Send / Go / Next / Done (and Previous) are performed as editor actions.
 * A newline is inserted only when no action applies (multiline fields, or fields with no action).
 */
fun enterDecisionFor(inputType: Int, imeOptions: Int): EnterDecision {
    val action = enterActionFor(imeOptions)
    return if (action != ImeActions.UNSPECIFIED) EnterDecision.Action(action) else EnterDecision.Newline
}

/** True when the field accepts new lines in the text. */
fun isMultiLineField(inputType: Int): Boolean =
    (inputType and InputTypes.MASK_CLASS) == InputTypes.CLASS_TEXT &&
        (inputType and InputTypes.TYPE_TEXT_FLAG_MULTI_LINE) != 0

fun enterLabelFor(imeOptions: Int): String = when (enterActionFor(imeOptions)) {
    ImeActions.GO -> "Go"
    ImeActions.SEARCH -> "Search"
    ImeActions.SEND -> "Send"
    ImeActions.NEXT -> "Next"
    ImeActions.DONE -> "Done"
    ImeActions.PREVIOUS -> "Prev"
    else -> "Enter"
}

/** Text committed for a CHARACTER/SPACE key, with shift applied. */
fun resolveText(key: KeySpec, shiftActive: Boolean, layer: Layer): String {
    if (key.action == KeyAction.SPACE) return key.code ?: " "
    val code = key.code ?: return ""
    if (!shiftActive) return code
    key.shiftCode?.let { return it }
    if (layer == Layer.LETTERS && code.length == 1 && code[0] in 'a'..'z') {
        return code[0].uppercaseChar().toString()
    }
    return code
}

/**
 * Number of code points in the last grapheme cluster of [text].
 * Backspace uses it so it never splits an emoji (surrogate pairs, skin tones, ZWJ
 * sequences, flags, keycaps) or a letter with a combining accent.
 * Returns 1 for null or empty input so a plain delete is sent.
 */
fun lastGraphemeCodePointCount(text: CharSequence?): Int {
    if (text == null || text.isEmpty()) return 1
    val cps = text.toString().codePoints().toArray()
    if (cps.isEmpty()) return 1
    var i = cps.size - 1
    if (isRegionalIndicator(cps[i]) && i > 0 && isRegionalIndicator(cps[i - 1])) return 2
    var count = 1
    while (i > 0) {
        val cur = cps[i]
        val prev = cps[i - 1]
        if (cur == ZWJ || isExtend(cur) || prev == ZWJ) {
            i--
            count++
        } else {
            break
        }
    }
    return count
}

private const val ZWJ = 0x200D

private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

private fun isExtend(cp: Int): Boolean {
    if (cp == 0x20E3) return true
    if (cp in 0xFE00..0xFE0F) return true
    if (cp in 0xE0100..0xE01EF) return true
    if (cp in 0x1F3FB..0x1F3FF) return true
    if (cp in 0xE0020..0xE007F) return true
    val type = Character.getType(cp)
    return type == Character.NON_SPACING_MARK.toInt() ||
        type == Character.COMBINING_SPACING_MARK.toInt() ||
        type == Character.ENCLOSING_MARK.toInt()
}

/**
 * Shift state machine:
 * OFF -> tap -> ONE_SHOT -> type one character -> OFF.
 * Double tap (within [doubleTapWindowMs]) on ONE_SHOT -> CAPS_LOCK. Tap again -> OFF.
 */
class ShiftController(private val doubleTapWindowMs: Long = 300L) {
    var state: ShiftState = ShiftState.OFF
        private set
    private var lastTapMs: Long = Long.MIN_VALUE
    private var lastTapCreatedOneShot = false

    val isActive: Boolean get() = state != ShiftState.OFF

    fun onShiftTap(nowMs: Long) {
        when (state) {
            ShiftState.OFF -> {
                state = ShiftState.ONE_SHOT
                lastTapCreatedOneShot = true
            }
            ShiftState.ONE_SHOT -> {
                val withinWindow = lastTapCreatedOneShot && nowMs - lastTapMs in 0..doubleTapWindowMs
                state = if (withinWindow) ShiftState.CAPS_LOCK else ShiftState.OFF
                lastTapCreatedOneShot = false
            }
            ShiftState.CAPS_LOCK -> {
                state = ShiftState.OFF
                lastTapCreatedOneShot = false
            }
        }
        lastTapMs = nowMs
    }

    fun onCharacterTyped() {
        if (state == ShiftState.ONE_SHOT) state = ShiftState.OFF
        lastTapCreatedOneShot = false
    }

    fun armAutoCap(target: ShiftState) {
        if (target == ShiftState.OFF) return
        state = target
        lastTapCreatedOneShot = false
    }

    fun reset() {
        state = ShiftState.OFF
        lastTapMs = Long.MIN_VALUE
        lastTapCreatedOneShot = false
    }
}

/** Text input logic without Android dependencies. Suggestions and autocorrect are optional. */
class InputController(
    private val editor: EditorBridge,
    doubleTapWindowMs: Long = DEFAULT_DOUBLE_TAP_MS
) {
    val shift = ShiftController(doubleTapWindowMs)

    /** Optional and off by default. Uses only the built-in local dictionary. */
    var suggestionsEnabled: Boolean = false

    /** Keyboard language preset: English, Japanese or Korean. */
    var language: String = KeyboardLanguages.ENGLISH
        private set

    /** Optional: use the best local prediction when a word ends. Off by default. */
    var autoWordSelection: Boolean = false

    /** Optional: show a local grammar hint in the suggestion bar. Off by default. */
    var grammarHighlightEnabled: Boolean = false

    /** Optional: show a local spelling hint in the suggestion bar. Off by default. */
    var spellingHighlightEnabled: Boolean = false

    private val hangul = HangulComposer()
    private val romaji = RomajiComposer()

    /** Local ranking of picked Japanese candidates. Counts only built-in words. */
    val japaneseRanking = JapaneseRanking()

    var layer: Layer = Layer.LETTERS
        private set
    var inputType: Int = InputTypes.CLASS_TEXT
        private set
    var imeOptions: Int = 0
        private set
    var autoCapMode: AutoCapMode = AutoCapMode.NONE
        private set
    var profile: FieldProfile = FieldProfile.TEXT
        private set
    /** True after one tap on Ctrl. The next key uses a Ctrl combination. */
    var ctrlActive: Boolean = false
        private set
    private var sentenceBreakPending = false
    private var lastCharKeyId: String? = null
    private var lastCharText: String? = null

    val enterLabel: String get() = enterLabelFor(imeOptions)
    val enterDecision: EnterDecision get() = enterDecisionFor(inputType, imeOptions)

    /**
     * Offline suggestions for the word before the cursor, in up to three entries.
     * Reads the editor through [EditorBridge] on demand and never stores typed text.
     */
    fun currentSuggestions(): List<String> {
        if (profile != FieldProfile.TEXT) return emptyList()
        if (isJapaneseLanguage()) {
            // Japanese romaji input: suggest kanji and katakana for the typed kana.
            val reading = romaji.reading()
            if (reading.isEmpty()) return japaneseNextWords()
            return japaneseRanking.rank(JapaneseText.suggestionsFor(reading, SUGGESTION_LIMIT))
        }
        if (isKoreanLanguage()) {
            val composing = hangul.display()
            if (composing.isEmpty()) return emptyList()
            return KoreanText.suggestionsFor(composing, SUGGESTION_LIMIT)
        }
        if (!suggestionsEnabled || !isEnglishLanguage()) return emptyList()
        val word = wordBeforeCursor()
        if (word.isEmpty()) return nextWordPredictions()
        val found = LinkedHashSet<String>(LocalDictionary.suggestionsFor(word, SUGGESTION_LIMIT))
        if (found.size < SUGGESTION_LIMIT) {
            for (next in nextWordPredictions()) {
                if (found.size >= SUGGESTION_LIMIT) break
                found.add(next)
            }
        }
        return found.take(SUGGESTION_LIMIT).toList()
    }

    /** Next-word hints for Japanese text. Local only, and only after a space or period. */
    private fun japaneseNextWords(): List<String> {
        val before = editor.textBeforeCursor(WORD_CONTEXT_CHARS)?.toString() ?: return emptyList()
        return JapaneseText.nextWordsForText(before).take(SUGGESTION_LIMIT)
    }

    /** Next-word predictions for a complete word before the cursor. Local only. */
    private fun nextWordPredictions(): List<String> {
        val before = editor.textBeforeCursor(WORD_CONTEXT_CHARS)?.toString() ?: return emptyList()
        if (!before.endsWith(" ")) return emptyList()
        val words = before.trimEnd().split(Regex("\\s+"))
        val previous = words.lastOrNull() ?: return emptyList()
        return SmartText.nextWords(previous).map {
            LocalDictionary.matchCase(previous, it)
        }
    }

    /** Short spelling hint with a local fix for the word before the cursor, or null. */
    fun spellingHint(): String? {
        if (!spellingHighlightEnabled || profile != FieldProfile.TEXT || !isEnglishLanguage()) return null
        val fix = spellingFix() ?: return null
        return "Spelling: $fix"
    }

    private fun spellingFix(): String? {
        val word = wordBeforeCursor()
        if (word.isEmpty() || LocalDictionary.contains(word)) return null
        if (!SmartText.shouldCheckSpelling(word)) return null
        return LocalDictionary.bestCorrection(word)
            ?: LocalDictionary.suggestionsFor(word, 1).firstOrNull()
    }

    /**
     * Applies the local fix shown in the suggestion bar. Returns true when the text
     * changed. A spelling fix replaces the word and adds a space. Grammar fixes
     * remove a double space, fix a lowercase "i", add a space after a comma or
     * period, or capitalize the first letter after a period.
     */
    fun applyHintFix(): Boolean {
        if (profile != FieldProfile.TEXT || !isEnglishLanguage()) return false
        if (spellingHighlightEnabled) {
            val fix = spellingFix()
            if (fix != null) {
                val word = wordBeforeCursor()
                editor.deleteBackwardCodePoints(word.codePointCount(0, word.length))
                editor.commitText(LocalDictionary.matchCase(word, fix) + " ")
                clearLastCharacter()
                return true
            }
        }
        if (!grammarHighlightEnabled) return false
        val before = editor.textBeforeCursor(WORD_CONTEXT_CHARS)?.toString() ?: return false
        val issue = SmartText.grammarIssue(before) ?: return false
        val last = before.lastOrNull() ?: return false
        return when (issue) {
            "Double space" -> {
                editor.deleteBackwardCodePoints(1)
                clearLastCharacter()
                true
            }
            "Capital I" -> {
                editor.deleteBackwardCodePoints(1)
                editor.commitText("I")
                clearLastCharacter()
                true
            }
            "Space after comma", "Space after period" -> {
                if (!last.isLetter()) return false
                editor.deleteBackwardCodePoints(1)
                editor.commitText(" " + last)
                clearLastCharacter()
                true
            }
            "Capitalize after period" -> {
                if (!last.isLetter()) return false
                editor.deleteBackwardCodePoints(1)
                editor.commitText(last.uppercase())
                clearLastCharacter()
                true
            }
            else -> false
        }
    }

    /** Short grammar hint for the text before the cursor, or null. Local only. */
    fun grammarHint(): String? {
        if (!grammarHighlightEnabled || profile != FieldProfile.TEXT || !isEnglishLanguage()) return null
        val before = editor.textBeforeCursor(WORD_CONTEXT_CHARS)?.toString() ?: return null
        val issue = SmartText.grammarIssue(before) ?: return null
        return "Grammar: $issue"
    }

    /**
     * Replaces the word before the cursor with [suggestion] and adds a space.
     * Returns false in password and non-text fields, or when there is no word.
     */
    fun commitSuggestion(suggestion: String): Boolean {
        if (profile != FieldProfile.TEXT) return false
        if (isJapaneseLanguage()) {
            if (suggestion.isEmpty()) return false
            if (romaji.reading().isEmpty()) {
                // A next-word hint: remove the space before it and add the word.
                val before = editor.textBeforeCursor(WORD_CONTEXT_CHARS)?.toString() ?: ""
                if (before.endsWith(" ")) editor.deleteBackwardCodePoints(1)
                editor.commitText(suggestion)
                shift.onCharacterTyped()
                clearLastCharacter()
                return true
            }
            editor.setComposingText(suggestion)
            editor.finishComposingText()
            romaji.clear()
            japaneseRanking.record(suggestion)
            shift.onCharacterTyped()
            clearLastCharacter()
            return true
        }
        if (isKoreanLanguage()) {
            if (suggestion.isEmpty() || hangul.isEmpty()) return false
            editor.setComposingText(suggestion)
            editor.finishComposingText()
            hangul.clear()
            shift.onCharacterTyped()
            clearLastCharacter()
            return true
        }
        if (!suggestionsEnabled || !isEnglishLanguage()) return false
        if (suggestion.isEmpty()) return false
        val word = wordBeforeCursor()
        if (word.isEmpty()) return false
        val cased = LocalDictionary.matchCase(word, suggestion)
        editor.deleteBackwardCodePoints(word.codePointCount(0, word.length))
        editor.commitText(cased + " ")
        shift.onCharacterTyped()
        trackAutoCap(" ", isSpace = true)
        clearLastCharacter()
        return true
    }

    /**
     * Call on start of input and on start of input view.
     * [cursorCapsMode] comes from InputConnection.getCursorCapsMode (or -1 if unknown).
     */
    fun onStartInput(inputType: Int, imeOptions: Int, cursorCapsMode: Int = -1) {
        this.inputType = inputType
        this.imeOptions = imeOptions
        shift.reset()
        ctrlActive = false
        sentenceBreakPending = false
        hangul.clear()
        romaji.clear()
        clearLastCharacter()
        autoCapMode = autoCapModeFor(inputType)
        profile = fieldProfileFor(inputType)
        layer = initialLayerFor(inputType)
        val cursorWantsCap = cursorCapsMode < 0 ||
            (cursorCapsMode and (InputTypes.CAP_MODE_CHARACTERS or InputTypes.CAP_MODE_WORDS or InputTypes.CAP_MODE_SENTENCES)) != 0
        when (autoCapMode) {
            AutoCapMode.CHARACTERS -> shift.armAutoCap(ShiftState.CAPS_LOCK)
            AutoCapMode.SENTENCES, AutoCapMode.WORDS -> if (cursorWantsCap) shift.armAutoCap(ShiftState.ONE_SHOT)
            AutoCapMode.NONE -> {}
        }
    }

    fun handleKey(key: KeySpec, nowMs: Long) {
        val korean = KeyboardLanguages.normalize(language) == KeyboardLanguages.KOREAN
        val japanese = KeyboardLanguages.normalize(language) == KeyboardLanguages.JAPANESE
        val hangulJamo = key.action == KeyAction.CHARACTER && isHangulKey(key.code)
        if (korean && !hangul.isEmpty() && key.action != KeyAction.SHIFT &&
            key.action != KeyAction.CTRL && !hangulJamo
        ) {
            commitHangul()
        }
        val romajiKey = japanese && profile == FieldProfile.TEXT &&
            key.action == KeyAction.CHARACTER && isLatinLetter(key.code)
        val kanaKey = japanese && profile == FieldProfile.TEXT &&
            key.action == KeyAction.CHARACTER && isKanaCode(key.code)
        val japaneseSpace = japanese && profile == FieldProfile.TEXT &&
            key.action == KeyAction.SPACE && key.code == " "
        if (japanese && !romaji.isEmpty() && key.action != KeyAction.SHIFT &&
            key.action != KeyAction.CTRL && (!romajiKey && !kanaKey || ctrlActive) && !japaneseSpace
        ) {
            commitRomaji()
        }
        if (ctrlActive && key.action != KeyAction.CTRL) {
            ctrlActive = false
            when (key.action) {
                KeyAction.BACKSPACE -> {
                    clearLastCharacter()
                    editor.performCtrlCommand(CtrlCommand.DELETE_WORD)
                    return
                }
                KeyAction.CHARACTER -> {
                    clearLastCharacter()
                    val command = ctrlCommandFor(key)
                    if (command != null && !(command == CtrlCommand.PASTE && profile == FieldProfile.PASSWORD)) {
                        editor.performCtrlCommand(command)
                    }
                    return
                }
                else -> {}
            }
        }
        when (key.action) {
            KeyAction.CTRL -> {
                ctrlActive = !ctrlActive
                clearLastCharacter()
            }
            KeyAction.SHIFT -> {
                shift.onShiftTap(nowMs)
                clearLastCharacter()
            }
            KeyAction.BACKSPACE -> backspace()
            KeyAction.ENTER -> {
                when (val decision = enterDecisionFor(inputType, imeOptions)) {
                    EnterDecision.Newline -> {
                        if (isMultiLineField(inputType)) {
                            if (!autocorrectAndCommit("\n")) editor.commitText("\n")
                        } else {
                            // Single-line fields such as search bars expect a real Enter key.
                            autocorrectAndCommit("")
                            if (!editor.sendEnterKey()) editor.commitText("\n")
                        }
                        onLineBreak()
                    }
                    is EnterDecision.Action -> {
                        autocorrectAndCommit("")
                        editor.performEditorAction(decision.action)
                    }
                }
                clearLastCharacter()
            }
            KeyAction.LAYER_LETTERS -> {
                layer = Layer.LETTERS
                clearLastCharacter()
            }
            KeyAction.LAYER_NUMBERS -> {
                layer = Layer.NUMBERS
                clearLastCharacter()
            }
            KeyAction.LAYER_SYMBOLS1 -> {
                layer = Layer.SYMBOLS1
                clearLastCharacter()
            }
            KeyAction.LAYER_SYMBOLS2 -> {
                layer = Layer.SYMBOLS2
                clearLastCharacter()
            }
            KeyAction.EMOJI -> {
                layer = Layer.EMOJI
                clearLastCharacter()
            }
            KeyAction.PASTE -> {
                clearLastCharacter()
                // Secure password fields never read the clipboard.
                if (profile != FieldProfile.PASSWORD) editor.pasteFromClipboard()
            }
            KeyAction.TAB -> {
                clearLastCharacter()
                editor.commitText("\t")
                shift.onCharacterTyped()
            }
            KeyAction.CHARACTER, KeyAction.SPACE -> {
                if (korean && hangulJamo && profile == FieldProfile.TEXT) {
                    val code = key.code ?: return
                    val display = hangul.push(code[0])
                    editor.setComposingText(display)
                    shift.onCharacterTyped()
                    clearLastCharacter()
                    return
                }
                if (japanese && (romajiKey || kanaKey)) {
                    val code = key.code ?: return
                    val display = romaji.push(code[0])
                    editor.setComposingText(display)
                    shift.onCharacterTyped()
                    if (kanaKey) {
                        // Kana keys can show their other kana on long press.
                        lastCharKeyId = key.id
                        lastCharText = code
                    } else {
                        clearLastCharacter()
                    }
                    return
                }
                if (japaneseSpace && !romaji.isEmpty()) {
                    // Space converts the whole typed reading to a phrase when it
                    // splits into known words. Otherwise it commits the kana.
                    val reading = romaji.reading()
                    val phrase = JapaneseText.convertPhrase(reading)
                    if (phrase != reading) {
                        editor.setComposingText(phrase)
                        editor.finishComposingText()
                        romaji.clear()
                        shift.onCharacterTyped()
                        clearLastCharacter()
                        return
                    }
                    commitRomaji()
                }
                val text = japaneseMark(resolveText(key, shift.isActive, layer))
                if (text.isEmpty()) return
                val boundary = key.action == KeyAction.SPACE || isWordBoundary(text)
                if (!(boundary && autocorrectAndCommit(text))) {
                    editor.commitText(text)
                }
                shift.onCharacterTyped()
                trackAutoCap(text, key.action == KeyAction.SPACE)
                if (key.action == KeyAction.CHARACTER) {
                    lastCharKeyId = key.id
                    lastCharText = text
                } else {
                    clearLastCharacter()
                }
            }
        }
    }

    /** Commits text picked from the emoji panel. Returns false for empty text. */
    fun insertText(text: String): Boolean {
        if (text.isEmpty()) return false
        commitHangul()
        commitRomaji()
        clearLastCharacter()
        editor.commitText(text)
        shift.onCharacterTyped()
        return true
    }

    private fun isEnglishLanguage(): Boolean =
        KeyboardLanguages.normalize(language) == KeyboardLanguages.ENGLISH

    private fun isJapaneseLanguage(): Boolean =
        KeyboardLanguages.normalize(language) == KeyboardLanguages.JAPANESE

    private fun isKoreanLanguage(): Boolean =
        KeyboardLanguages.normalize(language) == KeyboardLanguages.KOREAN

    private fun isKanaCode(code: String?): Boolean =
        code != null && code.length == 1 && RomajiComposer.isKana(code[0])

    private fun isHangulKey(code: String?): Boolean =
        code != null && code.length == 1 && HangulComposer.isHangulJamo(code[0])

    private fun isLatinLetter(code: String?): Boolean =
        code != null && code.length == 1 && (code[0] in 'a'..'z' || code[0] in 'A'..'Z')

    /**
     * In Japanese text fields, typed punctuation becomes Japanese marks:
     * period -> 。, comma -> 、, hyphen -> ー. Other fields keep plain Latin keys.
     */
    private fun japaneseMark(text: String): String {
        if (!isJapaneseLanguage() || profile != FieldProfile.TEXT) return text
        return when (text) {
            "." -> "。"
            "," -> "、"
            "-" -> "ー"
            else -> text
        }
    }

    /** Changes the keyboard language preset. Commits any live Hangul or romaji first. */
    fun setLanguage(newLanguage: String) {
        val clean = KeyboardLanguages.normalize(newLanguage)
        if (clean == KeyboardLanguages.normalize(language)) return
        commitHangul()
        commitRomaji()
        language = clean
    }

    /** Commits the live Hangul composition into the editor as normal text. */
    private fun commitHangul() {
        if (hangul.isEmpty()) return
        editor.setComposingText(hangul.display())
        editor.finishComposingText()
        hangul.clear()
    }

    /** Commits the live romaji composition into the editor as hiragana text. */
    private fun commitRomaji() {
        if (romaji.isEmpty()) return
        editor.setComposingText(romaji.display())
        editor.finishComposingText()
        romaji.clear()
    }

    /** Leaves the emoji panel and returns to the letters page. */
    fun showLetters() {
        layer = Layer.LETTERS
        clearLastCharacter()
    }

    /**
     * Long-press alternates for [key], in the case of the base character that was
     * just typed (for example "a" gives "á", shifted "A" gives "Á").
     * Returns an empty list when the last typed character did not come from [key].
     */
    fun alternatesFor(key: KeySpec): List<String> {
        if (profile == FieldProfile.PASSWORD || ctrlActive) return emptyList()
        if (key.action != KeyAction.CHARACTER || key.altCodes.isEmpty()) return emptyList()
        if (lastCharKeyId != key.id) return emptyList()
        val base = lastCharText ?: return emptyList()
        if (!base.any { it.isUpperCase() }) return key.altCodes
        return key.altCodes.map { uppercaseAlternate(it) }
    }

    /**
     * Replace the base character that was committed on key down with [alternate].
     * Returns false when the last typed character did not come from [key].
     */
    fun commitAlternate(key: KeySpec, alternate: String): Boolean {
        if (profile == FieldProfile.PASSWORD) return false
        if (lastCharKeyId != key.id) return false
        val base = lastCharText ?: return false
        if (alternate.isEmpty()) return false
        if (isJapaneseLanguage() && profile == FieldProfile.TEXT && isKanaCode(base)) {
            // Kana layout long press: swap the kana in the live composing text.
            if (!romaji.replaceLastKana(alternate)) return false
            editor.setComposingText(romaji.display())
            clearLastCharacter()
            return true
        }
        val text = japaneseMark(alternate)
        editor.deleteBackwardCodePoints(base.codePointCount(0, base.length))
        editor.commitText(text)
        clearLastCharacter()
        trackAutoCap(text, false)
        return true
    }

    private fun clearLastCharacter() {
        lastCharKeyId = null
        lastCharText = null
    }

    /** Reads the word before the cursor through [EditorBridge]. Nothing is kept after the call. */
    private fun wordBeforeCursor(): String {
        val before = editor.textBeforeCursor(WORD_CONTEXT_CHARS)?.toString() ?: return ""
        return trailingWord(before)
    }

    /**
     * Basic autocorrect: if the word before the cursor has a safe offline fix,
     * replace it and add [delimiter] (for example a space, punctuation or newline).
     * Returns true when a replacement was committed.
     */
    private fun autocorrectAndCommit(delimiter: String): Boolean {
        if (profile != FieldProfile.TEXT || !isEnglishLanguage()) return false
        val word = wordBeforeCursor()
        if (word.isEmpty()) return false
        var fix: String? = if (suggestionsEnabled) LocalDictionary.bestCorrection(word) else null
        if (fix == null && autoWordSelection && !LocalDictionary.contains(word)) {
            fix = LocalDictionary.bestCorrection(word)
                ?: LocalDictionary.suggestionsFor(word, 1).firstOrNull()
        }
        if (fix == null) return false
        val cased = LocalDictionary.matchCase(word, fix)
        editor.deleteBackwardCodePoints(word.codePointCount(0, word.length))
        editor.commitText(cased + delimiter)
        clearLastCharacter()
        return true
    }

    /** Last run of letters and apostrophes at the end of [text]. */
    private fun trailingWord(text: String): String {
        var i = text.length
        var hasLetter = false
        while (i > 0) {
            val ch = text[i - 1]
            if (ch.isLetter() || ch == '\'' || ch == '\u2019') {
                if (ch.isLetter()) hasLetter = true
                i--
            } else {
                break
            }
        }
        if (!hasLetter) return ""
        return text.substring(i).trimStart('\'', '\u2019')
    }

    private fun isWordBoundary(text: String): Boolean =
        text.length == 1 && text[0] in ".,!?;:"

    private fun uppercaseAlternate(alt: String): String {
        if (alt == "ß") return "ẞ"
        return alt.uppercase(Locale.ROOT)
    }

    /** Delete the selection if there is one; otherwise delete the last grapheme cluster. */
    fun backspace() {
        if (!hangul.isEmpty()) {
            clearLastCharacter()
            val display = hangul.backspace()
            editor.setComposingText(display)
            return
        }
        if (!romaji.isEmpty()) {
            clearLastCharacter()
            val display = romaji.backspace()
            editor.setComposingText(display)
            return
        }
        clearLastCharacter()
        if (editor.hasSelection()) {
            editor.deleteSelection()
            return
        }
        val before = editor.textBeforeCursor(BACKSPACE_CONTEXT_CHARS)
        editor.deleteBackwardCodePoints(lastGraphemeCodePointCount(before))
    }

    /** One repeat step while backspace is held. */
    fun repeatBackspace() = backspace()

    /** Moves the cursor left (direction < 0) or right (direction > 0), used by the space bar slide. */
    fun moveCursor(direction: Int) {
        if (direction == 0) return
        editor.moveCursorBy(if (direction > 0) 1 else -1)
        clearLastCharacter()
    }

    /** Runs a Ctrl command directly, for a controller or custom button binding. */
    fun performCommand(command: CtrlCommand): Boolean {
        if (command == CtrlCommand.PASTE && profile == FieldProfile.PASSWORD) return false
        clearLastCharacter()
        editor.performCtrlCommand(command)
        return true
    }

    private fun trackAutoCap(text: String, isSpace: Boolean) {
        val last = text[text.length - 1]
        when (autoCapMode) {
            AutoCapMode.NONE, AutoCapMode.CHARACTERS -> {}
            AutoCapMode.SENTENCES -> {
                if (isSpace) {
                    if (sentenceBreakPending) {
                        armOneShotIfOff()
                        sentenceBreakPending = false
                    }
                } else {
                    sentenceBreakPending = last == '.' || last == '!' || last == '?'
                }
            }
            AutoCapMode.WORDS -> if (isSpace) armOneShotIfOff()
        }
    }

    private fun onLineBreak() {
        sentenceBreakPending = false
        if (autoCapMode == AutoCapMode.SENTENCES || autoCapMode == AutoCapMode.WORDS) armOneShotIfOff()
    }

    private fun armOneShotIfOff() {
        if (shift.state == ShiftState.OFF) shift.armAutoCap(ShiftState.ONE_SHOT)
    }

    companion object {
        const val DEFAULT_DOUBLE_TAP_MS = 300L
        const val BACKSPACE_REPEAT_DELAY_MS = 350L
        const val BACKSPACE_REPEAT_INTERVAL_MS = 55L
        const val BACKSPACE_CONTEXT_CHARS = 64
        const val WORD_CONTEXT_CHARS = 64
        const val SUGGESTION_LIMIT = 3
    }
}

/** The only bridge between input logic and the text field. */
interface EditorBridge {
    fun commitText(text: String)
    fun hasSelection(): Boolean
    fun deleteSelection()
    fun deleteBackwardCodePoints(codePoints: Int)
    fun textBeforeCursor(maxChars: Int): CharSequence?
    fun performEditorAction(action: Int)
    /** Sends a hardware Enter key to the editor. Returns false when it cannot be sent. */
    fun sendEnterKey(): Boolean = false
    /** Reads the clipboard once and commits its text. Never stores it. */
    fun pasteFromClipboard() {}
    /** Shows temporary composing text in the editor, or clears it with an empty string. */
    fun setComposingText(text: String) {}
    /** Commits the active composing text as normal text. */
    fun finishComposingText() {}
    /** Moves the editor cursor by one step left (-1) or right (+1). */
    fun moveCursorBy(direction: Int) {}
    /** Runs a Ctrl combination. The default does nothing for test bridges. */
    fun performCtrlCommand(command: CtrlCommand) {}
}

