package com.mechboard.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiCatalogTest {

    @Test
    fun catalogCoversTheFullStandardSetWithCategories() {
        assertEquals(9, EmojiCatalog.categories.size)
        assertTrue("expected the full Unicode emoji set", EmojiCatalog.all.size >= 1900)
        val ids = EmojiCatalog.categories.map { it.id }
        assertEquals(
            listOf("smileys", "people", "animals", "food", "travel", "activities", "objects", "symbols", "flags"),
            ids
        )
        for (category in EmojiCatalog.categories) {
            assertTrue(category.title.isNotEmpty())
            assertTrue("empty category ${category.id}", category.emojis.isNotEmpty())
            for (emoji in category.emojis) {
                assertTrue("empty emoji in ${category.id}", emoji.text.isNotEmpty())
                assertTrue("missing name in ${category.id}", emoji.name.isNotEmpty())
            }
        }
    }

    @Test
    fun skinTonesApplyOnlyWhenSupported() {
        val wave = EmojiCatalog.search("waving hand").firstOrNull { it.name.contains("waving hand") }
        assertNotNull(wave)
        assertTrue(wave!!.hasSkinTone)
        assertEquals(wave.text, wave.withTone(0))
        val toned = wave.withTone(3)
        assertTrue(toned != wave.text)
        assertTrue(toned.contains('\uD83C'))
        assertEquals(wave.text, wave.withTone(9))
        val flag = EmojiCatalog.search("flag").first()
        assertEquals(flag.text, flag.withTone(2))
    }

    @Test
    fun searchIsCaseInsensitiveAndMatchesWordParts() {
        val cats = EmojiCatalog.search("CAT")
        assertTrue(cats.any { it.name.contains("cat") })
        assertTrue(EmojiCatalog.search("face").isNotEmpty())
        assertTrue(EmojiCatalog.search("thumbs up").isNotEmpty())
        assertTrue(EmojiCatalog.search("").isEmpty())
        assertTrue(EmojiCatalog.search("zzzz-no-such-emoji").isEmpty())
        assertFalse(EmojiCatalog.search("grinning").isEmpty())
    }
}
