package com.mechboard.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltinLayoutsTest {

    private val config = BuiltinLayouts.defaultConfig

    @Test
    fun hasAllLayersWithFourRowsEach() {
        assertEquals(
            setOf(Layer.LETTERS, Layer.NUMBERS, Layer.SYMBOLS1, Layer.SYMBOLS2, Layer.EMOJI),
            config.layers.keys
        )
        for (layer in Layer.values()) {
            val spec = config.layer(layer)
            assertEquals("layer $layer row count", 4, spec.rows.size)
            for (row in spec.rows) {
                assertTrue("empty row in $layer", row.keys.isNotEmpty())
            }
        }
        assertEquals(LayoutConfig.MODE_WHOLE, config.mode)
    }

    @Test
    fun keysAreWellFormedAndWeightsAreInRange() {
        for (layer in Layer.values()) {
            val ids = HashSet<String>()
            var hasSpace = false
            for (row in config.layer(layer).rows) {
                for (key in row.keys) {
                    assertTrue("duplicate key id ${key.id} in $layer", ids.add(key.id))
                    assertTrue("weight out of range for ${key.id}", key.weight in Limits.MIN_WEIGHT..Limits.MAX_WEIGHT)
                    assertTrue("empty label for ${key.id}", key.label.isNotEmpty())
                    assertTrue("unknown category ${key.category}", key.category in setOf("alpha", "modifier", "accent", "space"))
                    if (key.action == KeyAction.CHARACTER) {
                        assertTrue("character key ${key.id} needs code", !key.code.isNullOrEmpty())
                    }
                    if (key.action == KeyAction.SPACE) {
                        hasSpace = true
                        assertEquals(" ", key.code)
                    }
                }
            }
            assertTrue("layer $layer needs a space key", hasSpace)
        }
    }

    @Test
    fun lettersLayerHasAllLetters() {
        val letters = config.layer(Layer.LETTERS).rows
            .flatMap { it.keys }
            .filter { it.action == KeyAction.CHARACTER }
            .mapNotNull { it.code }
            .filter { it.length == 1 && it[0] in 'a'..'z' }
            .toSet()
        assertEquals(('a'..'z').map { it.toString() }.toSet(), letters)
    }

    @Test
    fun everyLetterHasSymbolAlternatesAndFitsPopup() {
        for (ch in 'a'..'z') {
            val key = BuiltinLayouts.key(Layer.LETTERS, ch.toString())
            assertNotNull("missing letter $ch", key)
            assertTrue("no long-press alternates for $ch", key!!.altCodes.isNotEmpty())
            assertTrue("too many alternates for $ch", key.altCodes.size <= 12)
        }
        val q = BuiltinLayouts.key(Layer.LETTERS, "q")!!
        assertTrue(q.altCodes.contains("~"))
        assertTrue(q.altCodes.contains("`"))
        val a = BuiltinLayouts.key(Layer.LETTERS, "a")!!
        assertTrue(a.altCodes.contains("á"))
        assertTrue(a.altCodes.contains("@"))
    }

    @Test
    fun numberRowIsAddedOnlyWhereUseful() {
        val letters = BuiltinLayouts.defaultConfig.layer(Layer.LETTERS)
        val withNumbers = BuiltinLayouts.numberRowLayer(Layer.LETTERS, letters, show = true)
        assertEquals(letters.rows.size + 1, withNumbers.rows.size)
        val first = withNumbers.rows.first()
        assertEquals(5, first.splitIndex)
        assertEquals(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), first.keys.map { it.code })
        // Off, number page and emoji page keep their rows.
        assertEquals(letters, BuiltinLayouts.numberRowLayer(Layer.LETTERS, letters, show = false))
        val numbers = BuiltinLayouts.defaultConfig.layer(Layer.NUMBERS)
        assertEquals(numbers, BuiltinLayouts.numberRowLayer(Layer.NUMBERS, numbers, show = true))
        val emoji = BuiltinLayouts.defaultConfig.layer(Layer.EMOJI)
        assertEquals(emoji, BuiltinLayouts.numberRowLayer(Layer.EMOJI, emoji, show = true))
        // Symbol pages get the row too.
        val symbols = BuiltinLayouts.defaultConfig.layer(Layer.SYMBOLS1)
        assertEquals(symbols.rows.size + 1, BuiltinLayouts.numberRowLayer(Layer.SYMBOLS1, symbols, show = true).rows.size)
    }

    @Test
    fun emojiKeyUsesSmileyText() {
        assertEquals(": )", BuiltinLayouts.key(Layer.LETTERS, "emoji")!!.label)
    }

    @Test
    fun numbersLayerHasAllDigits() {
        val digits = config.layer(Layer.NUMBERS).rows
            .flatMap { it.keys }
            .mapNotNull { it.code }
            .filter { it.length == 1 && it[0] in '0'..'9' }
            .toSet()
        assertEquals(('0'..'9').map { it.toString() }.toSet(), digits)
    }

    @Test
    fun accentAlternatesIncludeNandAccentedVowels() {
        assertTrue(BuiltinLayouts.key(Layer.LETTERS, "n")!!.altCodes.contains("ñ"))
        val vowels = mapOf(
            "a" to "á", "e" to "é", "i" to "í", "o" to "ó", "u" to "ú"
        )
        for ((base, accented) in vowels) {
            val key = BuiltinLayouts.key(Layer.LETTERS, base)
            assertNotNull(key)
            assertTrue("missing $accented on $base", key!!.altCodes.contains(accented))
        }
        val period = BuiltinLayouts.key(Layer.LETTERS, "sym_2e")!!
        assertTrue(period.altCodes.contains(".com"))
        assertTrue(period.altCodes.contains(","))
        assertTrue(period.altCodes.contains(";"))
        // The letters row has Ctrl in place of comma.
        val ctrl = BuiltinLayouts.key(Layer.LETTERS, "ctrl")
        assertNotNull(ctrl)
        assertEquals(KeyAction.CTRL, ctrl!!.action)
        org.junit.Assert.assertNull(BuiltinLayouts.key(Layer.LETTERS, "sym_2c"))
    }

    @Test
    fun fieldLayoutsHaveQuickKeysAndStayWellFormed() {
        val expectedQuick = mapOf(
            FieldProfile.EMAIL to listOf("@", "."),
            FieldProfile.URL to listOf("/", ".", ":"),
            FieldProfile.PASSWORD to listOf(".", "_", "-")
        )
        for ((profile, quickCodes) in expectedQuick) {
            val rows = BuiltinLayouts.layer(profile, Layer.LETTERS).rows
            assertEquals("row count for $profile", 4, rows.size)
            val ids = HashSet<String>()
            val codes = HashSet<String>()
            var hasSpace = false
            for (row in rows) {
                assertTrue("empty row for $profile", row.keys.isNotEmpty())
                if (row.splitIndex != null) {
                    assertTrue("bad splitIndex for $profile", row.splitIndex in 1 until row.keys.size)
                }
                for (key in row.keys) {
                    assertTrue("duplicate id ${key.id} for $profile", ids.add(key.id))
                    assertTrue("weight out of range for $profile", key.weight in Limits.MIN_WEIGHT..Limits.MAX_WEIGHT)
                    if (key.action == KeyAction.SPACE) hasSpace = true
                    key.code?.let { codes.add(it) }
                }
            }
            assertTrue("missing space for $profile", hasSpace)
            for (code in quickCodes) {
                assertTrue("$profile misses quick key $code", codes.contains(code))
            }
            // All 26 letters are still on every field layout.
            for (ch in 'a'..'z') {
                assertTrue("$profile misses letter $ch", codes.contains(ch.toString()))
            }
            // Symbol pages are shared by all field types.
            assertEquals(config.layer(Layer.NUMBERS), BuiltinLayouts.layer(profile, Layer.NUMBERS))
        }
        // Text fields keep the plain letters layout.
        assertEquals(config.layer(Layer.LETTERS), BuiltinLayouts.layer(FieldProfile.TEXT, Layer.LETTERS))
        assertEquals(config.layer(Layer.LETTERS), BuiltinLayouts.layer(FieldProfile.NUMBER, Layer.LETTERS))
    }

    @Test
    fun numberKeysHoldFractionsAndExponentsOnLongPress() {
        val one = BuiltinLayouts.key(Layer.NUMBERS, "sym_31")!!
        assertEquals(listOf("½", "⅓", "¼", "⅛", "¹"), one.altCodes)
        val exponents = mapOf(
            '0' to "⁰", '1' to "¹", '2' to "²", '3' to "³", '4' to "⁴",
            '5' to "⁵", '6' to "⁶", '7' to "⁷", '8' to "⁸", '9' to "⁹"
        )
        for (row in config.layer(Layer.NUMBERS).rows.take(1)) {
            for (key in row.keys) {
                assertTrue("number key ${key.id} needs fraction alternates", key.altCodes.isNotEmpty())
                val digit = key.code!![0]
                assertTrue(
                    "number key $digit needs exponent ${exponents[digit]}",
                    key.altCodes.contains(exponents.getValue(digit))
                )
                assertEquals("each alternate appears once on $digit", key.altCodes.size, key.altCodes.toSet().size)
            }
        }
        val row = BuiltinLayouts.numberRowLayer(Layer.LETTERS, config.layer(Layer.LETTERS), show = true).rows.first()
        assertEquals(listOf("½", "⅓", "¼", "⅛", "¹"), row.keys.first().altCodes)
        val eight = row.keys.first { it.code == "8" }
        assertTrue(eight.altCodes.contains("⅞"))
        assertTrue(eight.altCodes.contains("⁸"))
        val zero = row.keys.first { it.code == "0" }
        assertTrue(zero.altCodes.contains("⁰"))
    }

    @Test
    fun optionalTabKeyCanBeAddedToLettersOnly() {
        val letters = config.layer(Layer.LETTERS)
        val withTab = BuiltinLayouts.tabKeyLayer(Layer.LETTERS, letters, show = true)
        assertEquals(letters.rows.size, withTab.rows.size)
        assertEquals(letters.rows.last().keys.size + 1, withTab.rows.last().keys.size)
        val tab = withTab.rows.last().keys.first()
        assertEquals(KeyAction.TAB, tab.action)
        assertEquals("TAB", tab.label)
        // Adding twice does not duplicate the key.
        assertEquals(
            withTab.rows.last().keys.size,
            BuiltinLayouts.tabKeyLayer(Layer.LETTERS, withTab, show = true).rows.last().keys.size
        )
        // Off and other layers stay unchanged.
        assertEquals(letters, BuiltinLayouts.tabKeyLayer(Layer.LETTERS, letters, show = false))
        val numbers = config.layer(Layer.NUMBERS)
        assertEquals(numbers, BuiltinLayouts.tabKeyLayer(Layer.NUMBERS, numbers, show = true))
    }

    @Test
    fun everyLayerHasWayBackToLetters() {
        for (layer in listOf(Layer.NUMBERS, Layer.SYMBOLS1, Layer.SYMBOLS2, Layer.EMOJI)) {
            val hasBack = config.layer(layer).rows.any { row -> row.keys.any { it.action == KeyAction.LAYER_LETTERS } }
            assertTrue("$layer cannot return to letters", hasBack)
        }
    }
}
