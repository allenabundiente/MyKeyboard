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
        assertTrue(BuiltinLayouts.key(Layer.LETTERS, "sym_2e")!!.altCodes.contains(".com"))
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
    fun everyLayerHasWayBackToLetters() {
        for (layer in listOf(Layer.NUMBERS, Layer.SYMBOLS1, Layer.SYMBOLS2, Layer.EMOJI)) {
            val hasBack = config.layer(layer).rows.any { row -> row.keys.any { it.action == KeyAction.LAYER_LETTERS } }
            assertTrue("$layer cannot return to letters", hasBack)
        }
    }
}
