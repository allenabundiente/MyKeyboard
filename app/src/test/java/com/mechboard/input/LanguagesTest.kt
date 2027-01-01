package com.mechboard.input

import com.mechboard.clipboard.ClipboardHistory
import com.mechboard.layout.BuiltinLayouts
import com.mechboard.layout.FieldProfile
import com.mechboard.layout.KeyAction
import com.mechboard.layout.KeySpec
import com.mechboard.layout.KeyboardLanguages
import com.mechboard.layout.Layer
import com.mechboard.settings.KeyboardSettings
import com.mechboard.settings.OrientationSettings
import com.mechboard.settings.SettingsBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class ComposingFakeEditor(initial: String = "") : EditorBridge {
    val text = StringBuilder(initial)
    private var composingLength = 0

    override fun commitText(text: String) {
        dropComposing()
        this.text.append(text)
    }

    override fun setComposingText(text: String) {
        dropComposing()
        this.text.append(text)
        composingLength = text.length
    }

    override fun finishComposingText() {
        composingLength = 0
    }

    private fun dropComposing() {
        if (composingLength > 0) {
            text.setLength((text.length - composingLength).coerceAtLeast(0))
            composingLength = 0
        }
    }

    override fun hasSelection(): Boolean = false

    override fun deleteSelection() {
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
}

class LanguagesTest {

    @Test
    fun hangulComposerBuildsSyllables() {
        val h = HangulComposer()
        assertEquals("ㅎ", h.push('ㅎ'))
        assertEquals("하", h.push('ㅏ'))
        assertEquals("한", h.push('ㄴ'))
        assertEquals("하", h.backspace())
        h.clear()
        assertEquals("ㄱ", h.push('ㄱ'))
        assertEquals("가", h.push('ㅏ'))
        assertEquals("간", h.push('ㄴ'))
        assertEquals("가나", h.push('ㅏ'))
        h.clear()
        // Compound vowel and double initial.
        assertEquals("와", h.push('ㅇ').let { h.push('ㅗ').let { h.push('ㅏ') } })
        h.clear()
        assertEquals("까", h.push('ㄱ').let { h.push('ㄱ').let { h.push('ㅏ') } })
        h.clear()
        // Compound final and split before a vowel.
        assertEquals("닭", h.push('ㄷ').let { h.push('ㅏ').let { h.push('ㄹ').let { h.push('ㄱ') } } })
        h.clear()
        assertEquals("가", h.push('ㄱ').let { h.push('ㅏ') })
        assertEquals("갈", h.push('ㄹ'))
        assertEquals("갈가", h.push('ㄱ').let { h.push('ㅏ') })
    }

    @Test
    fun japaneseAndKoreanLayoutsArePresets() {
        // Japanese uses the Latin keys: typed romaji becomes kana in InputController.
        val ja = BuiltinLayouts.layer(KeyboardLanguages.JAPANESE, FieldProfile.TEXT, Layer.LETTERS)
        val jaKeys = ja.rows.flatMap { it.keys }.mapNotNull { it.code }
        assertTrue(jaKeys.contains("q"))
        assertTrue(jaKeys.contains("n"))
        assertFalse(jaKeys.contains("あ"))
        val ko = BuiltinLayouts.layer(KeyboardLanguages.KOREAN, FieldProfile.TEXT, Layer.LETTERS)
        val jamo = ko.rows.flatMap { it.keys }.mapNotNull { it.code }
        assertTrue(jamo.contains("ㅎ"))
        assertTrue(jamo.contains("ㅏ"))
        // Email fields keep Latin keys even in Japanese or Korean mode.
        val email = BuiltinLayouts.layer(KeyboardLanguages.KOREAN, FieldProfile.EMAIL, Layer.LETTERS)
        assertTrue(email.rows.flatMap { it.keys }.any { it.code == "q" })
        assertEquals(KeyboardLanguages.KOREAN, KeyboardLanguages.normalize("ko"))
        assertEquals(KeyboardLanguages.JAPANESE, KeyboardLanguages.next(KeyboardLanguages.ENGLISH))
        assertEquals(KeyboardLanguages.KOREAN, KeyboardLanguages.next(KeyboardLanguages.JAPANESE))
        assertEquals(KeyboardLanguages.ENGLISH, KeyboardLanguages.next(KeyboardLanguages.KOREAN))
        assertEquals("EN", KeyboardLanguages.shortLabel(KeyboardLanguages.ENGLISH))
        assertEquals("JA", KeyboardLanguages.shortLabel(KeyboardLanguages.JAPANESE))
        assertEquals("KO", KeyboardLanguages.shortLabel(KeyboardLanguages.KOREAN))
        assertEquals(KeyboardLanguages.ENGLISH, KeyboardLanguages.normalize("bogus"))
        assertEquals(KeyboardLanguages.ENGLISH, KeyboardLanguages.normalize(null))
    }

    @Test
    fun koreanInputComposesAndCommitsOnSpace() {
        val editor = ComposingFakeEditor()
        val c = InputController(editor)
        c.setLanguage(KeyboardLanguages.KOREAN)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        val layer = BuiltinLayouts.layer(KeyboardLanguages.KOREAN, FieldProfile.TEXT, Layer.LETTERS)
        fun jamo(ch: String): KeySpec = layer.rows.flatMap { it.keys }.first { it.code == ch }
        c.handleKey(jamo("ㅎ"), 1)
        c.handleKey(jamo("ㅏ"), 2)
        c.handleKey(jamo("ㄴ"), 3)
        assertEquals("한", editor.text.toString())
        c.handleKey(jamo("ㄱ"), 4)
        assertEquals("한ㄱ", editor.text.toString())
        c.backspace()
        assertEquals("한", editor.text.toString())
        c.handleKey(KeySpec(id = "space_l", label = "SPACE", code = " ", action = com.mechboard.layout.KeyAction.SPACE, category = "space"), 5)
        assertEquals("한 ", editor.text.toString())
        assertTrue(c.currentSuggestions().isEmpty())
    }

    @Test
    fun romajiComposerBuildsKana() {
        fun convert(romaji: String): String {
            val composer = RomajiComposer()
            for (ch in romaji) composer.push(ch)
            return composer.display()
        }
        assertEquals("にほんご", convert("nihongo"))
        assertEquals("かんじ", convert("kanji"))
        assertEquals("がっこう", convert("gakkou"))
        assertEquals("まっちゃ", convert("matcha"))
        assertEquals("きょう", convert("kyou"))
        assertEquals("しゃしん", convert("shashin"))
        assertEquals("つくえ", convert("tsukue"))
        assertEquals("を", convert("wo"))
        assertEquals("ん", convert("n"))
        assertEquals("かん", convert("kan"))
        assertEquals("かんい", convert("kan'i"))
        // Incomplete romaji stays as letters while typing.
        assertEquals("k", convert("k"))
        assertEquals("しk", convert("shik"))
        // Backspace removes the last typed letter.
        val h = RomajiComposer()
        h.push('k')
        h.push('a')
        assertEquals("か", h.display())
        assertEquals("k", h.backspace())
        assertEquals("", h.backspace())
        assertTrue(h.isEmpty())
        // Katakana conversion and local candidates.
        assertEquals("ニホン", JapaneseText.toKatakana("にほん"))
        assertEquals(listOf("テスト"), JapaneseText.suggestionsFor("てすと"))
        assertTrue(JapaneseText.suggestionsFor("にほん").containsAll(listOf("日本", "ニホン")))
        assertTrue(JapaneseText.suggestionsFor("はな").containsAll(listOf("花", "鼻", "華")))
        assertEquals(3, JapaneseText.suggestionsFor("あつい").size)
    }

    @Test
    fun japaneseDictionaryHasManyCommonWordsAndKatakanaWords() {
        // Expanded kanji words for common readings.
        assertEquals("電車", JapaneseText.suggestionsFor("でんしゃ").first())
        assertEquals("勉強", JapaneseText.kanji("べんきょう").first())
        assertEquals("図書館", JapaneseText.suggestionsFor("としょかん").first())
        assertEquals("冷蔵庫", JapaneseText.suggestionsFor("れいぞうこ").first())
        assertEquals("小学校", JapaneseText.suggestionsFor("しょうがっこう").first())
        assertEquals("花火", JapaneseText.suggestionsFor("はなび").first())
        assertEquals("真ん中", JapaneseText.suggestionsFor("まんなか").first())
        assertEquals("明後日", JapaneseText.suggestionsFor("あさって").first())
        assertEquals("働く", JapaneseText.suggestionsFor("はたらく").first())
        assertEquals("忙しい", JapaneseText.suggestionsFor("いそがしい").first())
        // Katakana-only words, including long vowel spellings.
        assertEquals(listOf("コーヒー"), JapaneseText.suggestionsFor("こおひい"))
        assertEquals(listOf("ラーメン"), JapaneseText.suggestionsFor("らあめん"))
        assertEquals(listOf("パソコン"), JapaneseText.suggestionsFor("ぱそこん"))
        assertEquals(listOf("メール"), JapaneseText.suggestionsFor("めえる"))
        assertEquals(listOf("スケジュール"), JapaneseText.suggestionsFor("すけじゅうる"))
        assertEquals(listOf("クリスマス"), JapaneseText.suggestionsFor("くりすます"))
        // Readings with both kanji and katakana entries keep kanji first.
        assertEquals(listOf("帰る", "変える", "蛙"), JapaneseText.suggestionsFor("かえる"))
        assertTrue(JapaneseText.suggestionsFor("あつい").size == 3)
    }

    @Test
    fun japaneseRomajiInputComposesKanaAndCommitsSuggestions() {
        val editor = ComposingFakeEditor()
        val c = InputController(editor)
        c.setLanguage(KeyboardLanguages.JAPANESE)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        val layer = BuiltinLayouts.layer(KeyboardLanguages.JAPANESE, FieldProfile.TEXT, Layer.LETTERS)
        fun latin(ch: Char): KeySpec = layer.rows.flatMap { it.keys }.first { it.code == ch.toString() }
        for ((i, ch) in "nihon".withIndex()) c.handleKey(latin(ch), i + 1L)
        assertEquals("にほん", editor.text.toString())
        val suggestions = c.currentSuggestions()
        assertTrue(suggestions.contains("日本"))
        assertTrue(suggestions.contains("ニホン"))
        assertTrue(c.commitSuggestion("日本"))
        assertEquals("日本", editor.text.toString())
        assertTrue(c.currentSuggestions().isEmpty())
        // Typing more kana and pressing space commits the kana and adds a space.
        c.handleKey(latin('k'), 10)
        c.handleKey(latin('a'), 11)
        assertEquals("日本か", editor.text.toString())
        c.handleKey(KeySpec(id = "space_l", label = "SPACE", code = " ", action = KeyAction.SPACE, category = "space"), 12)
        assertEquals("日本か ", editor.text.toString())
        // Backspace works on the live romaji composition.
        c.handleKey(latin('t'), 13)
        c.handleKey(latin('e'), 14)
        assertEquals("日本か て", editor.text.toString())
        c.backspace()
        assertEquals("日本か t", editor.text.toString())
        // Email fields keep plain Latin keys without kana conversion.
        val mail = ComposingFakeEditor()
        val m = InputController(mail)
        m.setLanguage(KeyboardLanguages.JAPANESE)
        m.onStartInput(InputTypes.CLASS_TEXT or InputTypes.VARIATION_EMAIL_ADDRESS, 0)
        m.handleKey(latin('k'), 1)
        m.handleKey(latin('a'), 2)
        assertEquals("ka", mail.text.toString())
    }

    @Test
    fun japaneseRomajiPunctuationTypesJapaneseMarks() {
        val editor = ComposingFakeEditor()
        val c = InputController(editor)
        c.setLanguage(KeyboardLanguages.JAPANESE)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        val letters = BuiltinLayouts.layer(KeyboardLanguages.JAPANESE, FieldProfile.TEXT, Layer.LETTERS)
            .rows.flatMap { it.keys }.filter { it.action == KeyAction.CHARACTER }
        val numbers = BuiltinLayouts.layer(KeyboardLanguages.JAPANESE, FieldProfile.TEXT, Layer.NUMBERS)
            .rows.flatMap { it.keys }.filter { it.action == KeyAction.CHARACTER }
        fun keyIn(keys: List<KeySpec>, code: String): KeySpec = keys.first { it.code == code }
        fun latin(ch: Char): KeySpec = keyIn(letters, ch.toString())
        // Live romaji commits first, then the period key types 。
        c.handleKey(latin('k'), 1)
        c.handleKey(latin('a'), 2)
        val period = keyIn(letters, ".")
        c.handleKey(period, 3)
        assertEquals("か。", editor.text.toString())
        // Comma and hyphen keys type 、 and ー on the number page.
        c.handleKey(keyIn(numbers, ","), 4)
        c.handleKey(keyIn(numbers, "-"), 5)
        assertEquals("か。、ー", editor.text.toString())
        // A trailing n commits ん before the period mark.
        c.handleKey(latin('n'), 6)
        c.handleKey(period, 7)
        assertEquals("か。、ーん。", editor.text.toString())
        // The - long-press alternate of the period key also types ー.
        assertTrue(c.commitAlternate(period, "-"))
        assertEquals("か。、ーんー", editor.text.toString())
        // Email fields keep plain punctuation.
        val mail = ComposingFakeEditor()
        val m = InputController(mail)
        m.setLanguage(KeyboardLanguages.JAPANESE)
        m.onStartInput(InputTypes.CLASS_TEXT or InputTypes.VARIATION_EMAIL_ADDRESS, 0)
        m.handleKey(period, 1)
        m.handleKey(keyIn(numbers, ","), 2)
        m.handleKey(keyIn(numbers, "-"), 3)
        assertEquals(".,-", mail.text.toString())
    }

    @Test
    fun japanesePhraseConversionInflectionsAndRanking() {
        // Inflected verb and adjective forms are in the dictionary.
        assertEquals("食べます", JapaneseText.suggestionsFor("たべます").first())
        assertEquals("行きました", JapaneseText.suggestionsFor("いきました").first())
        assertEquals("分かりました", JapaneseText.suggestionsFor("わかりました").first())
        assertEquals("大きかった", JapaneseText.suggestionsFor("おおきかった").first())
        // Whole-phrase conversion splits long readings into known words.
        assertEquals("電車に乗る", JapaneseText.convertPhrase("でんしゃにのる"))
        assertEquals("日本語の勉強", JapaneseText.convertPhrase("にほんごのべんきょう"))
        assertEquals(listOf("電車に乗る"), JapaneseText.suggestionsFor("でんしゃにのる"))
        // Next-word hints appear only after a space or a Japanese period.
        assertTrue(JapaneseText.nextWordsForText("日本 ").contains("の"))
        assertTrue(JapaneseText.nextWordsForText("日本").isEmpty())
        // Ranking moves a picked word first and counts only built-in words.
        val ranking = JapaneseRanking()
        ranking.record("蛙")
        ranking.record("蛙")
        ranking.record("not a built in word")
        assertEquals(listOf("蛙", "帰る", "変える"), ranking.rank(listOf("帰る", "変える", "蛙")))
        ranking.restore(mapOf("蛙" to 5, "bogus" to 9, "帰る" to -1))
        assertEquals(mapOf("蛙" to 5), ranking.counts())
        ranking.clear()
        assertTrue(ranking.counts().isEmpty())
    }

    @Test
    fun japaneseSpaceConvertsPhraseAndNextWordHintCommits() {
        val editor = ComposingFakeEditor()
        val c = InputController(editor)
        c.setLanguage(KeyboardLanguages.JAPANESE)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        val letters = BuiltinLayouts.layer(KeyboardLanguages.JAPANESE, FieldProfile.TEXT, Layer.LETTERS)
            .rows.flatMap { it.keys }.filter { it.action == KeyAction.CHARACTER }
        fun latin(ch: Char): KeySpec = letters.first { it.code == ch.toString() }
        val space = KeySpec(id = "space_l", label = "SPACE", code = " ", action = KeyAction.SPACE, category = "space")
        for ((i, ch) in "dennsyaninoru".withIndex()) c.handleKey(latin(ch), i + 1L)
        assertEquals("でんしゃにのる", editor.text.toString())
        assertEquals("電車に乗る", c.currentSuggestions().first())
        c.handleKey(space, 30)
        assertEquals("電車に乗る", editor.text.toString())
        // Type a word, commit it, press space, then tap the next-word hint.
        for ((i, ch) in "nihon".withIndex()) c.handleKey(latin(ch), 40L + i)
        assertTrue(c.commitSuggestion("日本"))
        c.handleKey(space, 50)
        assertEquals("電車に乗る日本 ", editor.text.toString())
        assertTrue(c.currentSuggestions().contains("に"))
        c.japaneseRanking.restore(mapOf("日本" to 2, "コーヒー" to 7))
        assertTrue(c.currentSuggestions().contains("に"))
        assertTrue(c.commitSuggestion("に"))
        assertEquals("電車に乗る日本に", editor.text.toString())
    }

    @Test
    fun romajiComposerEdgeCasesAndKanaLayout() {
        fun convert(romaji: String): String {
            val composer = RomajiComposer()
            for (ch in romaji) composer.push(ch)
            return composer.display()
        }
        assertEquals("かんい", convert("kan'i"))
        assertEquals("かんい", convert("kanni"))
        assertEquals("がっこう", convert("gakkou"))
        assertEquals("まっちゃ", convert("matcha"))
        assertEquals("っ", convert("ltu"))
        assertEquals("ぁ", convert("la"))
        assertEquals("ん", convert("xn"))
        // Kana keys pass through the composer and replace on long press.
        assertEquals("あか", convert("あか"))
        val composer = RomajiComposer()
        composer.push('あ')
        assertTrue(composer.replaceLastKana("い"))
        assertEquals("い", composer.display())
        // The optional kana 12-key layout is used only for Japanese text fields.
        val plain = BuiltinLayouts.layer(KeyboardLanguages.JAPANESE, FieldProfile.TEXT, Layer.LETTERS)
        assertTrue(plain.rows.flatMap { it.keys }.any { it.code == "q" })
        val kana = BuiltinLayouts.layer(KeyboardLanguages.JAPANESE, FieldProfile.TEXT, Layer.LETTERS, true)
        val kanaKeys = kana.rows.flatMap { it.keys }
        val a = kanaKeys.first { it.code == "あ" }
        assertTrue(a.altCodes.contains("い"))
        assertTrue(kanaKeys.any { it.code == "ん" } == false)
        assertTrue(kanaKeys.first { it.code == "わ" }.altCodes.contains("ん"))
        assertTrue(kanaKeys.any { it.code == "ー" })
        val email = BuiltinLayouts.layer(KeyboardLanguages.JAPANESE, FieldProfile.EMAIL, Layer.LETTERS, true)
        assertTrue(email.rows.flatMap { it.keys }.any { it.code == "q" })
        // Typing with kana keys composes kana and long press swaps the last kana.
        val editor = ComposingFakeEditor()
        val c = InputController(editor)
        c.setLanguage(KeyboardLanguages.JAPANESE)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        c.handleKey(kanaKeys.first { it.code == "あ" }, 1)
        assertEquals("あ", editor.text.toString())
        assertTrue(c.alternatesFor(a).contains("い"))
        assertTrue(c.commitAlternate(a, "い"))
        assertEquals("い", editor.text.toString())
        c.handleKey(kanaKeys.first { it.code == "か" }, 2)
        assertEquals("いか", editor.text.toString())
    }

    @Test
    fun koreanWordSuggestionsAndKanaLayoutBackup() {
        val editor = ComposingFakeEditor()
        val c = InputController(editor)
        c.setLanguage(KeyboardLanguages.KOREAN)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        val layer = BuiltinLayouts.layer(KeyboardLanguages.KOREAN, FieldProfile.TEXT, Layer.LETTERS)
        fun jamo(ch: String): KeySpec = layer.rows.flatMap { it.keys }.first { it.code == ch }
        c.handleKey(jamo("ㅎ"), 1)
        c.handleKey(jamo("ㅏ"), 2)
        assertEquals("하", editor.text.toString())
        val suggestions = c.currentSuggestions()
        assertTrue(suggestions.isNotEmpty())
        assertTrue(suggestions.all { it.startsWith("하") })
        assertTrue(c.commitSuggestion(suggestions.first()))
        assertEquals(suggestions.first(), editor.text.toString())
        assertTrue(c.currentSuggestions().isEmpty())
        // Settings backup keeps the kana layout switch.
        val text = SettingsBackup.encode(
            KeyboardSettings(japaneseKanaLayout = true),
            OrientationSettings("whole", 52f, 64f),
            OrientationSettings("whole", 48f, 64f),
            null
        )
        val decoded = SettingsBackup.decode(text, 400)!!
        assertTrue(decoded.shared.japaneseKanaLayout)
        val old = SettingsBackup.decode("""{"version":1}""", 400)!!
        assertFalse(old.shared.japaneseKanaLayout)
    }

    @Test
    fun smartHintsAndAutoWordSelectionAreOptional() {
        val editor = ComposingFakeEditor("teh")
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        assertNull(c.spellingHint())
        assertNull(c.grammarHint())
        c.spellingHighlightEnabled = true
        assertEquals("Spelling: the", c.spellingHint())
        editor.text.setLength(0)
        editor.text.append("Hello  ")
        c.grammarHighlightEnabled = true
        assertEquals("Grammar: Double space", c.grammarHint())
        assertNotNull(SmartText.nextWords("thank").firstOrNull())
        assertTrue(SmartText.nextWords("unknownword").isEmpty())

        // Automatic word selection fixes a clear typo on space even without the bar.
        val editor2 = ComposingFakeEditor()
        val c2 = InputController(editor2)
        c2.onStartInput(InputTypes.CLASS_TEXT, 0)
        val t = BuiltinLayouts.key(Layer.LETTERS, "t")!!
        val e = BuiltinLayouts.key(Layer.LETTERS, "e")!!
        val h = BuiltinLayouts.key(Layer.LETTERS, "h")!!
        c2.handleKey(t, 1)
        c2.handleKey(e, 2)
        c2.handleKey(h, 3)
        c2.handleKey(BuiltinLayouts.key(Layer.LETTERS, "space_l")!!, 4)
        assertEquals("teh ", editor2.text.toString())
        c2.autoWordSelection = true
        editor2.text.setLength(0)
        c2.handleKey(t, 5)
        c2.handleKey(e, 6)
        c2.handleKey(h, 7)
        c2.handleKey(BuiltinLayouts.key(Layer.LETTERS, "space_l")!!, 8)
        assertEquals("the ", editor2.text.toString())
    }

    @Test
    fun hintFixesApplySpellingAndGrammar() {
        val editor = ComposingFakeEditor("teh")
        val c = InputController(editor)
        c.onStartInput(InputTypes.CLASS_TEXT, 0)
        c.spellingHighlightEnabled = true
        c.grammarHighlightEnabled = true
        assertTrue(c.applyHintFix())
        assertEquals("the ", editor.text.toString())

        fun checkFix(before: String, expected: String) {
            editor.text.setLength(0)
            editor.text.append(before)
            val c2 = InputController(editor)
            c2.onStartInput(InputTypes.CLASS_TEXT, 0)
            c2.grammarHighlightEnabled = true
            assertTrue("$before should be fixed", c2.applyHintFix())
            assertEquals(expected, editor.text.toString())
        }
        checkFix("Hello  ", "Hello ")
        checkFix("hello i", "hello I")
        checkFix("a,b", "a, b")
        checkFix("end.a", "end. a")
        checkFix("end. a", "end. A")

        // With both switches off, a tap does nothing.
        editor.text.setLength(0)
        editor.text.append("teh")
        val off = InputController(editor)
        off.onStartInput(InputTypes.CLASS_TEXT, 0)
        assertFalse(off.applyHintFix())
        assertEquals("teh", editor.text.toString())
    }

    @Test
    fun clipboardCellsUseFirstFewWordsAndStayInMemory() {
        assertEquals("Hello big world…", ClipboardHistory.label("Hello big world and more words"))
        assertEquals("", ClipboardHistory.label("   "))
        ClipboardHistory.clear()
        ClipboardHistory.add("first copy")
        ClipboardHistory.add("second copy")
        ClipboardHistory.add("first copy")
        assertEquals(listOf("first copy", "second copy"), ClipboardHistory.items())
        assertTrue(ClipboardHistory.remove("second copy"))
        assertFalse(ClipboardHistory.remove("missing"))
        assertEquals(listOf("first copy"), ClipboardHistory.items())
        // Saved entries come back newest first after a restart.
        ClipboardHistory.restore(listOf("newest", "older", "  ", "newest"))
        assertEquals(listOf("newest", "older"), ClipboardHistory.items())
        // The history keeps at most nine entries, one per cell.
        ClipboardHistory.restore((1..12).map { "copy $it" })
        assertEquals(9, ClipboardHistory.items().size)
        ClipboardHistory.clear()
        assertTrue(ClipboardHistory.items().isEmpty())
    }

    @Test
    fun backupRoundTripsLanguageAndTextHelperSwitches() {
        val shared = KeyboardSettings(
            keyboardLanguage = KeyboardLanguages.KOREAN,
            autoWordSelection = true,
            grammarHighlightEnabled = true,
            spellingHighlightEnabled = true,
            clipboardHistoryEnabled = false,
            clearClipboardOnLock = true
        )
        val text = SettingsBackup.encode(
            shared,
            OrientationSettings("whole", 52f, 64f),
            OrientationSettings("whole", 48f, 64f),
            null
        )
        val decoded = SettingsBackup.decode(text, 400)!!
        assertEquals(KeyboardLanguages.KOREAN, decoded.shared.keyboardLanguage)
        assertTrue(decoded.shared.autoWordSelection)
        assertTrue(decoded.shared.grammarHighlightEnabled)
        assertTrue(decoded.shared.spellingHighlightEnabled)
        assertFalse(decoded.shared.clipboardHistoryEnabled)
        assertTrue(decoded.shared.clearClipboardOnLock)
        val old = SettingsBackup.decode("""{"version":1}""", 400)!!
        assertEquals(KeyboardLanguages.ENGLISH, old.shared.keyboardLanguage)
        assertFalse(old.shared.autoWordSelection)
        assertFalse(old.shared.grammarHighlightEnabled)
        assertFalse(old.shared.spellingHighlightEnabled)
        assertTrue(old.shared.clipboardHistoryEnabled)
        assertFalse(old.shared.clearClipboardOnLock)
        val bad = SettingsBackup.decode("""{"version":1,"keyboardLanguage":"xx"}""", 400)!!
        assertEquals(KeyboardLanguages.ENGLISH, bad.shared.keyboardLanguage)
    }
}
