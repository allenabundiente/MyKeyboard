package com.mechboard.input

import com.mechboard.layout.BuiltinLayouts
import com.mechboard.layout.KeySpec
import com.mechboard.layout.Layer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class SuggestionFakeEditor(initial: String = "") : EditorBridge {
    val text = StringBuilder(initial)
    var selection = false

    override fun commitText(text: String) {
        this.text.append(text)
    }

    override fun hasSelection(): Boolean = selection

    override fun deleteSelection() {
        selection = false
        text.setLength(0)
    }

    override fun deleteBackwardCodePoints(codePoints: Int) {
        if (codePoints <= 0) return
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

    override fun performEditorAction(action: Int) {}

    override fun pasteFromClipboard() {}

    override fun moveCursorBy(direction: Int) {}
}

class SuggestionsTest {

    private fun key(id: String): KeySpec =
        BuiltinLayouts.key(Layer.LETTERS, id) ?: error("Missing built-in key $id")

    private fun type(controller: InputController, text: String) {
        for (ch in text) {
            when {
                ch == ' ' -> controller.handleKey(key("space_l"), 1)
                ch == '.' -> controller.handleKey(key("sym_2e"), 1)
                ch.isUpperCase() -> {
                    controller.handleKey(key("shift"), 1)
                    controller.handleKey(letterKey(ch.lowercaseChar()), 1)
                }
                else -> controller.handleKey(letterKey(ch), 1)
            }
        }
    }

    private fun letterKey(ch: Char): KeySpec =
        BuiltinLayouts.key(Layer.LETTERS, ch.toString())
            ?: error("Missing letter key $ch")

    @Test
    fun dictionarySuggestsCompletionsWithTypedCase() {
        val lower = LocalDictionary.suggestionsFor("hel", 3)
        assertTrue(lower.contains("help"))
        assertTrue(lower.contains("hello"))
        assertEquals("Hello", LocalDictionary.suggestionsFor("Hell", 1).first())
        assertEquals("HELLO", LocalDictionary.suggestionsFor("HELL", 1).first())
        assertTrue(LocalDictionary.suggestionsFor("", 3).isEmpty())
        assertTrue(LocalDictionary.suggestionsFor("zzzzzz", 3).isEmpty())
    }

    @Test
    fun dictionaryFixesCommonTyposAndSkipsUnsafeWords() {
        assertEquals("the", LocalDictionary.bestCorrection("teh"))
        assertEquals("and", LocalDictionary.bestCorrection("adn"))
        assertEquals("receive", LocalDictionary.bestCorrection("recieve"))
        assertEquals("definitely", LocalDictionary.bestCorrection("definately"))
        assertEquals("don't", LocalDictionary.bestCorrection("dont"))
        // One edit away and unique.
        assertEquals("hello", LocalDictionary.bestCorrection("helllo"))
        // Correct words, acronyms and mixed-case words are left alone.
        assertNull(LocalDictionary.bestCorrection("the"))
        assertNull(LocalDictionary.bestCorrection("TEH"))
        assertNull(LocalDictionary.bestCorrection("iPhone"))
        assertNull(LocalDictionary.bestCorrection("a"))
    }

    @Test
    fun suggestionsAreOffByDefaultAndDoNotChangeText() {
        val editor = SuggestionFakeEditor()
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        type(c, "hel")
        assertTrue(c.currentSuggestions().isEmpty())
        type(c, " ")
        assertEquals("hel ", editor.text.toString())
        assertFalse(c.commitSuggestion("hello"))
        assertEquals("hel ", editor.text.toString())
    }

    @Test
    fun enabledSuggestionsReadEditorAndCommitReplacement() {
        val editor = SuggestionFakeEditor()
        val c = InputController(editor)
        c.suggestionsEnabled = true
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        type(c, "hel")
        val suggestions = c.currentSuggestions()
        assertTrue(suggestions.contains("hello"))
        assertTrue(c.commitSuggestion("hello"))
        assertEquals("hello ", editor.text.toString())
        // After the replacement there is no word left to suggest for.
        assertTrue(c.currentSuggestions().isEmpty())

        // Capitalization of the typed word is kept.
        editor.text.setLength(0)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        type(c, "Hel")
        assertTrue(c.commitSuggestion("help"))
        assertEquals("Help ", editor.text.toString())
    }

    @Test
    fun enabledAutocorrectFixesWordOnSpaceAndPunctuation() {
        val editor = SuggestionFakeEditor()
        val c = InputController(editor)
        c.suggestionsEnabled = true
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        type(c, "teh ")
        assertEquals("the ", editor.text.toString())

        editor.text.setLength(0)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        type(c, "recieve.")
        assertEquals("receive.", editor.text.toString())

        editor.text.setLength(0)
        c.onStartInput(InputTypes.CLASS_TEXT or InputTypes.TYPE_TEXT_FLAG_MULTI_LINE, 0)
        type(c, "adn")
        c.handleKey(key("enter"), 1)
        assertEquals("and\n", editor.text.toString())
    }

    @Test
    fun autocorrectKeepsCapitalizationAndSkipsCorrectWords() {
        val editor = SuggestionFakeEditor()
        val c = InputController(editor)
        c.suggestionsEnabled = true
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        type(c, "Teh ")
        assertEquals("The ", editor.text.toString())

        editor.text.setLength(0)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        type(c, "the ")
        assertEquals("the ", editor.text.toString())
    }

    @Test
    fun suggestionsAndAutocorrectNeverRunInSecretOrSpecialFields() {
        val inputs = listOf(
            InputTypes.CLASS_TEXT or InputTypes.VARIATION_PASSWORD,
            InputTypes.CLASS_TEXT or InputTypes.VARIATION_EMAIL_ADDRESS,
            InputTypes.CLASS_TEXT or InputTypes.VARIATION_URI,
            InputTypes.CLASS_NUMBER,
            InputTypes.CLASS_PHONE
        )
        for (inputType in inputs) {
            val editor = SuggestionFakeEditor()
            val c = InputController(editor)
            c.suggestionsEnabled = true
            c.onStartInput(inputType, 0)
            // Feed the word directly: some of these layers have no letter keys.
            editor.text.append("teh")
            assertTrue("inputType=$inputType", c.currentSuggestions().isEmpty())
            assertFalse("inputType=$inputType", c.commitSuggestion("the"))
            assertEquals("inputType=$inputType", "teh", editor.text.toString())
            c.handleKey(key("space_l"), 1)
            assertEquals("inputType=$inputType", "teh ", editor.text.toString())
        }
    }

    @Test
    fun suggestionsFollowLiveEditorTextAndAreNeverStored() {
        val editor = SuggestionFakeEditor("hel")
        val c = InputController(editor)
        c.suggestionsEnabled = true
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        assertTrue(c.currentSuggestions().contains("hello"))
        // Clear the editor outside the controller: suggestions disappear with it.
        editor.text.setLength(0)
        assertTrue(c.currentSuggestions().isEmpty())
        // A new field start does not bring old text back.
        editor.text.append("ple")
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        assertTrue(c.currentSuggestions().contains("please"))
        editor.text.setLength(0)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        assertTrue(c.currentSuggestions().isEmpty())
    }

    @Test
    fun passwordFieldNeverGetsSuggestionsOrAutocorrect() {
        val editor = SuggestionFakeEditor("teh")
        val c = InputController(editor)
        c.suggestionsEnabled = true
        c.onStartInput(InputTypes.CLASS_TEXT or InputTypes.VARIATION_PASSWORD, 0)
        assertTrue(c.currentSuggestions().isEmpty())
        c.handleKey(key("space_l"), 1)
        assertEquals("teh ", editor.text.toString())
    }
}
