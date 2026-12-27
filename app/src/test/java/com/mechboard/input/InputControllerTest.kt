package com.mechboard.input

import com.mechboard.layout.BuiltinLayouts
import com.mechboard.layout.FieldProfile
import com.mechboard.layout.KeySpec
import com.mechboard.layout.Layer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeEditor(initial: String = "") : EditorBridge {
    val text = StringBuilder(initial)
    var selection = false
    var deletedSelections = 0
    var lastDeleteCodePoints = 0
    var pastes = 0
    var enterKeys = 0
    val actions = mutableListOf<Int>()
    val cursorMoves = mutableListOf<Int>()
    val ctrlCommands = mutableListOf<CtrlCommand>()

    override fun commitText(text: String) {
        this.text.append(text)
    }

    override fun hasSelection(): Boolean = selection

    override fun deleteSelection() {
        selection = false
        deletedSelections++
        text.setLength(0)
    }

    override fun deleteBackwardCodePoints(codePoints: Int) {
        lastDeleteCodePoints = codePoints
        val s = text.toString()
        var end = s.length
        repeat(codePoints.coerceAtMost(s.codePointCount(0, s.length))) {
            end = s.offsetByCodePoints(end, -1)
        }
        text.setLength(end)
    }

    override fun textBeforeCursor(maxChars: Int): CharSequence? {
        if (text.isEmpty()) return null
        val s = text.toString()
        return s.substring((s.length - maxChars).coerceAtLeast(0))
    }

    override fun performEditorAction(action: Int) {
        actions.add(action)
    }

    override fun sendEnterKey(): Boolean {
        enterKeys++
        return true
    }

    override fun pasteFromClipboard() {
        pastes++
    }

    override fun moveCursorBy(direction: Int) {
        cursorMoves.add(direction)
    }

    override fun performCtrlCommand(command: CtrlCommand) {
        ctrlCommands.add(command)
        if (command == CtrlCommand.DELETE_WORD) {
            val count = trailingWordDeletionCodePoints(text.toString())
            if (count > 0) deleteBackwardCodePoints(count)
        }
    }
}

class InputControllerTest {

    private fun key(layer: Layer, id: String): KeySpec =
        BuiltinLayouts.key(layer, id) ?: error("Missing built-in key $id in $layer")

    private fun lettersKey(id: String) = key(Layer.LETTERS, id)

    @Test
    fun typesLowercaseWhenShiftIsOff() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        assertEquals(Layer.LETTERS, c.layer)
        assertEquals(ShiftState.OFF, c.shift.state)
        c.handleKey(lettersKey("q"), 1000)
        assertEquals("q", editor.text.toString())
    }

    @Test
    fun shiftOffOneshotCapsLockCycle() {
        val editor = FakeEditor()
        val c = InputController(editor)
        val shiftKey = lettersKey("shift")
        c.onStartInput(InputTypes.CLASS_TEXT, 0)

        // OFF -> ONE_SHOT -> type one letter -> OFF
        c.handleKey(shiftKey, 1000)
        assertEquals(ShiftState.ONE_SHOT, c.shift.state)
        c.handleKey(lettersKey("q"), 1100)
        assertEquals("Q", editor.text.toString())
        assertEquals(ShiftState.OFF, c.shift.state)
        c.handleKey(lettersKey("q"), 1200)
        assertEquals("Qq", editor.text.toString())

        // Double tap -> CAPS_LOCK, stays on after letters
        c.handleKey(shiftKey, 2000)
        c.handleKey(shiftKey, 2200)
        assertEquals(ShiftState.CAPS_LOCK, c.shift.state)
        c.handleKey(lettersKey("a"), 2300)
        c.handleKey(lettersKey("b"), 2400)
        assertEquals("QqAB", editor.text.toString())
        assertEquals(ShiftState.CAPS_LOCK, c.shift.state)

        // Tap caps lock -> OFF
        c.handleKey(shiftKey, 2500)
        assertEquals(ShiftState.OFF, c.shift.state)
        c.handleKey(lettersKey("c"), 2600)
        assertEquals("QqABc", editor.text.toString())
    }

    @Test
    fun twoSlowShiftTapsTurnShiftOff() {
        val c = InputController(FakeEditor())
        val shiftKey = lettersKey("shift")
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        c.handleKey(shiftKey, 1000)
        c.handleKey(shiftKey, 1000 + InputController.DEFAULT_DOUBLE_TAP_MS + 1)
        assertEquals(ShiftState.OFF, c.shift.state)
    }

    @Test
    fun autoCapSentencesUsesOneShotAfterSentenceBreak() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_CAP_SENTENCES, 0)
        assertEquals(ShiftState.ONE_SHOT, c.shift.state)

        c.handleKey(lettersKey("h"), 1)
        c.handleKey(lettersKey("i"), 2)
        c.handleKey(lettersKey("sym_2e"), 3)       // "."
        c.handleKey(lettersKey("space_l"), 4)      // space arms shift again
        assertEquals(ShiftState.ONE_SHOT, c.shift.state)
        c.handleKey(lettersKey("a"), 5)
        assertEquals("Hi. A", editor.text.toString())
        assertEquals(ShiftState.OFF, c.shift.state)
    }

    @Test
    fun autoCapWordsArmsShiftAfterSpace() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_CAP_WORDS, 0)
        c.handleKey(lettersKey("h"), 1)
        c.handleKey(lettersKey("i"), 2)
        c.handleKey(lettersKey("space_l"), 3)
        assertEquals(ShiftState.ONE_SHOT, c.shift.state)
        c.handleKey(lettersKey("a"), 4)
        assertEquals("Hi A", editor.text.toString())
    }

    @Test
    fun autoCapCharactersIsCapsLock() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_CAP_CHARACTERS, 0)
        assertEquals(ShiftState.CAPS_LOCK, c.shift.state)
        c.handleKey(lettersKey("a"), 1)
        c.handleKey(lettersKey("b"), 2)
        assertEquals("AB", editor.text.toString())
        assertEquals(ShiftState.CAPS_LOCK, c.shift.state)
    }

    @Test
    fun autoCapRespectsCursorCapsMode() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_CAP_SENTENCES, 0, cursorCapsMode = 0)
        assertEquals(ShiftState.OFF, c.shift.state)
        c.handleKey(lettersKey("a"), 1)
        assertEquals("a", editor.text.toString())

        c.onStartInput(InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_CAP_SENTENCES, 0, cursorCapsMode = InputTypes.CAP_MODE_SENTENCES)
        assertEquals(ShiftState.ONE_SHOT, c.shift.state)
    }

    @Test
    fun passwordFieldHasNoAutoCapAndLettersLayer() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT or InputTypes.VARIATION_PASSWORD, 0)
        assertEquals(AutoCapMode.NONE, c.autoCapMode)
        assertEquals(ShiftState.OFF, c.shift.state)
        assertEquals(Layer.LETTERS, c.layer)
        c.handleKey(lettersKey("a"), 1)
        assertEquals("a", editor.text.toString())
    }

    @Test
    fun phoneAndNumberFieldsStartOnNumbersLayer() {
        val c1 = InputController(FakeEditor())
        c1.onStartInput(InputTypes.CLASS_PHONE, 0)
        assertEquals(Layer.NUMBERS, c1.layer)
        assertEquals(AutoCapMode.NONE, c1.autoCapMode)
        val editor = FakeEditor()
        val c2 = InputController(editor)
        c2.onStartInput(InputTypes.CLASS_NUMBER, 0)
        assertEquals(Layer.NUMBERS, c2.layer)
        c2.handleKey(key(Layer.NUMBERS, "sym_31"), 1) // "1"
        assertEquals("1", editor.text.toString())
    }

    @Test
    fun enterPerformsExplicitEditorActions() {
        val cases = listOf(
            ImeActions.GO to "Go",
            ImeActions.SEARCH to "Search",
            ImeActions.SEND to "Send",
            ImeActions.NEXT to "Next",
            ImeActions.DONE to "Done",
            ImeActions.PREVIOUS to "Prev"
        )
        for ((action, label) in cases) {
            val editor = FakeEditor()
            val c = InputController(editor)
            c.onStartInput(InputTypes.CLASS_TEXT, action)
            assertEquals(label, c.enterLabel)
            c.handleKey(lettersKey("enter"), 1)
            assertEquals(listOf(action), editor.actions)
            assertEquals("", editor.text.toString())
        }
    }

    @Test
    fun enterInsertsNewlineWhenNoActionApplies() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_MULTI_LINE, ImeActions.UNSPECIFIED)
        assertEquals("Enter", c.enterLabel)
        c.handleKey(lettersKey("enter"), 1)
        assertEquals("\n", editor.text.toString())
        assertTrue(editor.actions.isEmpty())

        // IME_ACTION_NONE means no action: a single-line field gets an Enter key.
        c.onStartInput(InputTypes.CLASS_TEXT, ImeActions.NONE)
        c.handleKey(lettersKey("enter"), 2)
        assertEquals("\n", editor.text.toString())
        assertEquals(1, editor.enterKeys)
        assertTrue(editor.actions.isEmpty())
    }

    @Test
    fun enterRespectsExplicitActionEvenInMultilineField() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_MULTI_LINE, ImeActions.SEND)
        assertEquals("Send", c.enterLabel)
        c.handleKey(lettersKey("enter"), 1)
        assertEquals(listOf(ImeActions.SEND), editor.actions)
        assertEquals("", editor.text.toString())
    }

    @Test
    fun enterNoEnterActionFlagForcesNewline() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_MULTI_LINE, ImeActions.DONE or ImeActions.FLAG_NO_ENTER_ACTION)
        assertEquals("Enter", c.enterLabel)
        assertEquals(EnterDecision.Newline, enterDecisionFor(c.inputType, c.imeOptions))
        c.handleKey(lettersKey("enter"), 1)
        assertEquals("\n", editor.text.toString())
        assertTrue(editor.actions.isEmpty())
    }

    @Test
    fun enterKeepsSearchActionWhenNoFullscreenFlagIsSet() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, ImeActions.SEARCH or ImeActions.FLAG_NO_FULLSCREEN)
        assertEquals("Search", c.enterLabel)
        c.handleKey(lettersKey("enter"), 1)
        assertEquals(listOf(ImeActions.SEARCH), editor.actions)
        assertEquals("", editor.text.toString())
        assertEquals(0, editor.enterKeys)
    }

    @Test
    fun enterSendsEnterKeyInSingleLineFieldWithoutAction() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, ImeActions.UNSPECIFIED)
        assertEquals("Enter", c.enterLabel)
        c.handleKey(lettersKey("enter"), 1)
        assertEquals(1, editor.enterKeys)
        assertEquals("", editor.text.toString())
        assertTrue(editor.actions.isEmpty())
    }

    @Test
    fun enterNewlineInSentenceFieldRearmsShift() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(
            InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_MULTI_LINE or InputTypes.TYPE_TEXT_FLAG_CAP_SENTENCES,
            ImeActions.UNSPECIFIED
        )
        c.handleKey(lettersKey("a"), 1)
        assertEquals("A", editor.text.toString())
        assertEquals(ShiftState.OFF, c.shift.state)
        c.handleKey(lettersKey("enter"), 2)
        assertEquals(ShiftState.ONE_SHOT, c.shift.state)
    }

    @Test
    fun layerKeysSwitchBetweenLettersNumbersAndSymbolPages() {
        val c = InputController(FakeEditor())
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        c.handleKey(lettersKey("layer_123"), 1)
        assertEquals(Layer.NUMBERS, c.layer)
        c.handleKey(key(Layer.NUMBERS, "layer_sym1"), 2)
        assertEquals(Layer.SYMBOLS1, c.layer)
        c.handleKey(key(Layer.SYMBOLS1, "layer_sym2"), 3)
        assertEquals(Layer.SYMBOLS2, c.layer)
        c.handleKey(key(Layer.SYMBOLS2, "layer_sym2_to_123"), 4)
        assertEquals(Layer.NUMBERS, c.layer)
        c.handleKey(key(Layer.NUMBERS, "layer_abc"), 5)
        assertEquals(Layer.LETTERS, c.layer)

        c.handleKey(lettersKey("layer_123"), 6)
        c.handleKey(key(Layer.NUMBERS, "layer_sym1"), 7)
        c.handleKey(key(Layer.SYMBOLS1, "layer_abc"), 8)
        assertEquals(Layer.LETTERS, c.layer)
    }

    @Test
    fun symbolsAndDigitsCommitTheirCode() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        c.handleKey(lettersKey("layer_123"), 1)
        c.handleKey(key(Layer.NUMBERS, "sym_31"), 2) // 1
        c.handleKey(key(Layer.NUMBERS, "sym_30"), 3) // 0
        c.handleKey(key(Layer.NUMBERS, "layer_sym1"), 4)
        c.handleKey(key(Layer.SYMBOLS1, "sym_5b"), 5) // [
        c.handleKey(key(Layer.SYMBOLS1, "sym_40"), 6) // @
        assertEquals("10[@", editor.text.toString())
        // Caps lock does not change digits or symbols.
        c.onStartInput(InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_CAP_CHARACTERS, 0)
        c.handleKey(lettersKey("layer_123"), 7)
        c.handleKey(key(Layer.NUMBERS, "sym_31"), 8)
        assertEquals("10[@1", editor.text.toString())
    }

    @Test
    fun backspaceDeletesSelectionFirst() {
        val editor = FakeEditor("keep")
        editor.selection = true
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        c.handleKey(lettersKey("bksp"), 1)
        assertEquals(1, editor.deletedSelections)
        assertEquals("", editor.text.toString())
        assertEquals(0, editor.lastDeleteCodePoints)
        // Next backspace has no selection -> deletes nothing from an empty field.
        c.handleKey(lettersKey("bksp"), 2)
        assertEquals(1, editor.lastDeleteCodePoints)
    }

    @Test
    fun backspaceDeletesWholeGraphemeClusters() {
        val cases = listOf(
            "hi\uD83D\uDC4D" to "hi",                              // thumbs up (surrogate pair)
            "a\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66" to "a", // family ZWJ sequence
            "x\uD83C\uDDFA\uD83C\uDDF8" to "x",                    // flag (two regional indicators)
            "cafe\u0301" to "caf",                                 // e + combining acute
            "ok\uD83D\uDC4D\uD83C\uDFFD" to "ok",                  // thumbs up + skin tone
            "no1\uFE0F\u20E3" to "no"                              // keycap sequence
        )
        for ((input, expected) in cases) {
            val editor = FakeEditor(input)
            val c = InputController(editor)
            c.onStartInput(InputTypes.CLASS_TEXT, 0)
            c.handleKey(lettersKey("bksp"), 1)
            assertEquals("input=$input", expected, editor.text.toString())
        }
    }

    @Test
    fun backspaceHoldRepeatDeletesOneClusterPerStep() {
        val editor = FakeEditor("abcd")
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        val bksp = lettersKey("bksp")
        c.handleKey(bksp, 1)
        assertEquals("abc", editor.text.toString())
        c.repeatBackspace()
        c.repeatBackspace()
        assertEquals("a", editor.text.toString())
        c.repeatBackspace()
        assertEquals("", editor.text.toString())
        assertEquals(350L, InputController.BACKSPACE_REPEAT_DELAY_MS)
        assertTrue(InputController.BACKSPACE_REPEAT_INTERVAL_MS in 20L..100L)
    }

    @Test
    fun lastGraphemeCodePointCountHandlesBasicText() {
        assertEquals(1, lastGraphemeCodePointCount(null))
        assertEquals(1, lastGraphemeCodePointCount(""))
        assertEquals(1, lastGraphemeCodePointCount("hello"))
        assertEquals(1, lastGraphemeCodePointCount("a\uD83D\uDE00"))
        assertEquals(7, lastGraphemeCodePointCount("\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66"))
        assertEquals(2, lastGraphemeCodePointCount("a\uD83C\uDDFA\uD83C\uDDF8"))
        assertEquals(2, lastGraphemeCodePointCount("e\u0301"))
        assertEquals(3, lastGraphemeCodePointCount("1\uFE0F\u20E3"))
        assertEquals(3, lastGraphemeCodePointCount("\uD83D\uDC68\u200D\uD83D\uDC69"))
    }

    @Test
    fun autoCapModeMapping() {
        assertEquals(AutoCapMode.NONE, autoCapModeFor(InputTypes.CLASS_TEXT))
        assertEquals(AutoCapMode.SENTENCES, autoCapModeFor(InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_CAP_SENTENCES))
        assertEquals(AutoCapMode.WORDS, autoCapModeFor(InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_CAP_WORDS))
        assertEquals(AutoCapMode.CHARACTERS, autoCapModeFor(InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_CAP_CHARACTERS))
        assertEquals(AutoCapMode.NONE, autoCapModeFor(InputTypes.CLASS_PHONE or InputTypes.TYPE_TEXT_FLAG_CAP_SENTENCES))
        assertEquals(AutoCapMode.NONE, autoCapModeFor(InputTypes.CLASS_TEXT or InputTypes.VARIATION_PASSWORD or InputTypes.TYPE_TEXT_FLAG_CAP_SENTENCES))
    }

    @Test
    fun longPressAlternatesFollowBaseCase() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        val a = lettersKey("a")
        c.handleKey(a, 1)
        val lower = c.alternatesFor(a)
        assertTrue(lower.contains("á"))
        assertTrue(lower.contains("ä"))
        assertFalse(lower.contains("Á"))
        assertTrue(c.commitAlternate(a, "á"))
        assertEquals("á", editor.text.toString())
        // A second commit for the same key does nothing.
        assertFalse(c.commitAlternate(a, "à"))
        assertEquals("á", editor.text.toString())

        // Shifted base letter gives uppercase alternates and replaces the base.
        c.handleKey(lettersKey("shift"), 10)
        c.handleKey(a, 11)
        assertEquals("áA", editor.text.toString())
        val upper = c.alternatesFor(a)
        assertTrue(upper.contains("Á"))
        assertFalse(upper.contains("á"))
        assertTrue(c.commitAlternate(a, "Á"))
        assertEquals("áÁ", editor.text.toString())
        assertEquals(ShiftState.OFF, c.shift.state)

        // n has ñ plus symbols, uppercase N gives Ñ plus symbols.
        c.handleKey(lettersKey("n"), 20)
        assertEquals(listOf("ñ", "~", "^"), c.alternatesFor(lettersKey("n")))
        c.handleKey(lettersKey("shift"), 21)
        c.handleKey(lettersKey("shift"), 22) // double tap -> caps lock
        c.handleKey(lettersKey("n"), 23)
        assertEquals(listOf("Ñ", "~", "^"), c.alternatesFor(lettersKey("n")))
        assertTrue(c.commitAlternate(lettersKey("n"), "Ñ"))
        assertEquals("áÁnÑ", editor.text.toString())
    }

    @Test
    fun longPressOnPlainLetterShowsSymbols() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        val q = lettersKey("q")
        c.handleKey(q, 1)
        assertEquals("q", editor.text.toString())
        val alts = c.alternatesFor(q)
        assertTrue(alts.contains("~"))
        assertTrue(alts.contains("`"))
        assertTrue(c.commitAlternate(q, "~"))
        assertEquals("~", editor.text.toString())

        val l = lettersKey("l")
        c.handleKey(l, 2)
        assertTrue(c.alternatesFor(l).contains("?"))
        assertTrue(c.alternatesFor(l).contains("!"))
    }

    @Test
    fun alternatesOnlyApplyToLastTypedKey() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        c.handleKey(lettersKey("a"), 1)
        c.handleKey(lettersKey("b"), 2)
        assertTrue(c.alternatesFor(lettersKey("a")).isEmpty())
        assertFalse(c.commitAlternate(lettersKey("a"), "á"))
        assertEquals("ab", editor.text.toString())
        // Period has comma and other common symbols as hidden alternates.
        val period = lettersKey("sym_2e")
        c.handleKey(period, 3)
        val periodAlts = c.alternatesFor(period)
        assertTrue(periodAlts.contains(","))
        assertTrue(periodAlts.contains(";"))
        assertTrue(periodAlts.contains("@"))
        assertTrue(c.commitAlternate(period, ","))
        assertEquals("ab,", editor.text.toString())
    }

    @Test
    fun ctrlKeyRunsKeyboardCombinationsOnce() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        val ctrl = lettersKey("ctrl")
        assertFalse(c.ctrlActive)
        c.handleKey(ctrl, 1)
        assertTrue(c.ctrlActive)
        c.handleKey(lettersKey("a"), 2)
        assertEquals(listOf(CtrlCommand.SELECT_ALL), editor.ctrlCommands)
        assertFalse(c.ctrlActive)
        assertEquals("", editor.text.toString())

        // Tapping Ctrl twice turns it off, and the next letter types normally.
        c.handleKey(ctrl, 3)
        c.handleKey(ctrl, 4)
        assertFalse(c.ctrlActive)
        c.handleKey(lettersKey("b"), 5)
        assertEquals("b", editor.text.toString())
    }

    @Test
    fun ctrlBackspaceDeletesTheLastWord() {
        val editor = FakeEditor("hello world  ")
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        c.handleKey(lettersKey("ctrl"), 1)
        c.handleKey(lettersKey("bksp"), 2)
        assertEquals(listOf(CtrlCommand.DELETE_WORD), editor.ctrlCommands)
        assertEquals("hello ", editor.text.toString())
        assertEquals(0, trailingWordDeletionCodePoints(""))
        assertEquals(2, trailingWordDeletionCodePoints("ab cd"))
    }

    @Test
    fun ctrlPasteIsBlockedInPasswordFields() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT or InputTypes.VARIATION_PASSWORD, 0)
        c.handleKey(lettersKey("ctrl"), 1)
        c.handleKey(lettersKey("v"), 2)
        assertTrue(editor.ctrlCommands.isEmpty())
        assertFalse(c.ctrlActive)

        val normal = FakeEditor()
        val c2 = InputController(normal)
        c2.onStartInput(InputTypes.CLASS_TEXT, 0)
        c2.handleKey(lettersKey("ctrl"), 1)
        c2.handleKey(lettersKey("v"), 2)
        assertEquals(listOf(CtrlCommand.PASTE), normal.ctrlCommands)
    }

    @Test
    fun lettersLayerHasCtrlInsteadOfCommaAndPeriodHoldsComma() {
        val ctrl = lettersKey("ctrl")
        assertEquals(com.mechboard.layout.KeyAction.CTRL, ctrl.action)
        val period = lettersKey("sym_2e")
        assertTrue(period.altCodes.contains(","))
        assertTrue(period.altCodes.size <= 12)
        assertTrue(period.altCodes.contains(".com"))
        assertTrue(period.altCodes.contains("/"))
        assertTrue(period.altCodes.contains("#"))
    }

    @Test
    fun tabKeyInsertsTabAndEmojiTextCommits() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        c.handleKey(KeySpec(id = "tab", label = "TAB", action = com.mechboard.layout.KeyAction.TAB), 1)
        assertEquals("\t", editor.text.toString())
        assertTrue(c.insertText("\uD83D\uDE00"))
        assertEquals("\t\uD83D\uDE00", editor.text.toString())
        assertFalse(c.insertText(""))
        c.handleKey(lettersKey("emoji"), 2)
        assertEquals(Layer.EMOJI, c.layer)
        c.showLetters()
        assertEquals(Layer.LETTERS, c.layer)
    }

    @Test
    fun fieldProfileMappingAndStartLayer() {
        assertEquals(FieldProfile.TEXT, fieldProfileFor(InputTypes.CLASS_TEXT))
        assertEquals(FieldProfile.NUMBER, fieldProfileFor(InputTypes.CLASS_NUMBER))
        assertEquals(FieldProfile.NUMBER, fieldProfileFor(InputTypes.CLASS_DATETIME))
        assertEquals(FieldProfile.PHONE, fieldProfileFor(InputTypes.CLASS_PHONE))
        assertEquals(
            FieldProfile.EMAIL,
            fieldProfileFor(InputTypes.CLASS_TEXT or InputTypes.VARIATION_EMAIL_ADDRESS)
        )
        assertEquals(
            FieldProfile.EMAIL,
            fieldProfileFor(InputTypes.CLASS_TEXT or InputTypes.VARIATION_WEB_EMAIL_ADDRESS)
        )
        assertEquals(
            FieldProfile.URL,
            fieldProfileFor(InputTypes.CLASS_TEXT or InputTypes.VARIATION_URI)
        )
        assertEquals(
            FieldProfile.PASSWORD,
            fieldProfileFor(InputTypes.CLASS_TEXT or InputTypes.VARIATION_PASSWORD)
        )
        assertEquals(
            FieldProfile.PASSWORD,
            fieldProfileFor(InputTypes.CLASS_TEXT or InputTypes.VARIATION_VISIBLE_PASSWORD)
        )
        assertEquals(
            FieldProfile.PASSWORD,
            fieldProfileFor(InputTypes.CLASS_TEXT or InputTypes.VARIATION_WEB_PASSWORD)
        )

        val email = InputController(FakeEditor())
        email.onStartInput(InputTypes.CLASS_TEXT or InputTypes.VARIATION_EMAIL_ADDRESS, 0)
        assertEquals(FieldProfile.EMAIL, email.profile)
        assertEquals(Layer.LETTERS, email.layer)
        assertEquals(AutoCapMode.NONE, email.autoCapMode)

        val url = InputController(FakeEditor())
        url.onStartInput(InputTypes.CLASS_TEXT or InputTypes.VARIATION_URI, 0)
        assertEquals(FieldProfile.URL, url.profile)
        assertEquals(Layer.LETTERS, url.layer)

        val password = InputController(FakeEditor())
        password.onStartInput(InputTypes.CLASS_TEXT or InputTypes.VARIATION_PASSWORD, 0)
        assertEquals(FieldProfile.PASSWORD, password.profile)
        assertEquals(Layer.LETTERS, password.layer)
        assertEquals(AutoCapMode.NONE, password.autoCapMode)

        val phone = InputController(FakeEditor())
        phone.onStartInput(InputTypes.CLASS_PHONE, 0)
        assertEquals(FieldProfile.PHONE, phone.profile)
        assertEquals(Layer.NUMBERS, phone.layer)
    }

    @Test
    fun emojiKeyOpensEmojiPanelAndTypesEmoji() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        c.handleKey(lettersKey("emoji"), 1)
        assertEquals(Layer.EMOJI, c.layer)
        val emojiKey = key(Layer.EMOJI, "emoji_0")
        assertTrue(emojiKey.code!!.isNotEmpty())
        c.handleKey(emojiKey, 2)
        assertEquals(emojiKey.code, editor.text.toString())
        assertEquals(Layer.EMOJI, c.layer)
        // Emoji text is not changed by caps lock.
        c.handleKey(lettersKey("shift"), 3)
        c.handleKey(lettersKey("shift"), 4)
        c.handleKey(key(Layer.EMOJI, "emoji_1"), 5)
        assertEquals(emojiKey.code + key(Layer.EMOJI, "emoji_1").code, editor.text.toString())
        // ABC key returns to letters.
        c.handleKey(key(Layer.EMOJI, "layer_abc"), 6)
        assertEquals(Layer.LETTERS, c.layer)
    }

    @Test
    fun pasteKeyWorksInNormalFieldsButNeverInPasswords() {
        val editor = FakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        c.handleKey(lettersKey("paste"), 1)
        assertEquals(1, editor.pastes)

        val pwdEditor = FakeEditor()
        val pwd = InputController(pwdEditor)
        pwd.onStartInput(InputTypes.CLASS_TEXT or InputTypes.VARIATION_PASSWORD, 0)
        pwd.handleKey(lettersKey("paste"), 1)
        assertEquals(0, pwdEditor.pastes)
        // Password fields also skip long-press accents.
        pwd.handleKey(lettersKey("a"), 2)
        assertEquals("a", pwdEditor.text.toString())
        assertTrue(pwd.alternatesFor(lettersKey("a")).isEmpty())
        assertFalse(pwd.commitAlternate(lettersKey("a"), "\u00e1"))
        assertEquals("a", pwdEditor.text.toString())
    }

    @Test
    fun spaceSlideCursorMoveDelegatesToEditor() {
        val editor = FakeEditor("abc")
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        c.moveCursor(1)
        c.moveCursor(-1)
        c.moveCursor(0)
        assertEquals(listOf(1, -1), editor.cursorMoves)
    }

    @Test
    fun shiftLabelTextOnlyUppercasesLetters() {
        val a = lettersKey("a")
        assertEquals("a", resolveText(a, shiftActive = false, layer = Layer.LETTERS))
        assertEquals("A", resolveText(a, shiftActive = true, layer = Layer.LETTERS))
        val digit = key(Layer.NUMBERS, "sym_31")
        assertEquals("1", resolveText(digit, shiftActive = true, layer = Layer.NUMBERS))
        val bracket = key(Layer.SYMBOLS1, "sym_5b")
        assertEquals("[", resolveText(bracket, shiftActive = true, layer = Layer.SYMBOLS1))
        val space = key(Layer.LETTERS, "space_l")
        assertEquals(" ", resolveText(space, shiftActive = true, layer = Layer.LETTERS))
        assertFalse(resolveText(a, shiftActive = true, layer = Layer.LETTERS).isEmpty())
    }
}
