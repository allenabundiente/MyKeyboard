package com.mechboard.emoji

import org.junit.Assert.assertEquals
import org.junit.Test

class EmojiGridNavigationTest {

    @Test
    fun movesLeftAndRightAlongRows() {
        assertEquals(1, EmojiGridNavigation.move(0, 1, 0, 10, 4))
        assertEquals(0, EmojiGridNavigation.move(0, -1, 0, 10, 4))
        assertEquals(9, EmojiGridNavigation.move(9, 1, 0, 10, 4))
    }

    @Test
    fun movesUpAndDownByColumns() {
        assertEquals(4, EmojiGridNavigation.move(0, 0, 1, 10, 4))
        assertEquals(0, EmojiGridNavigation.move(0, 0, -1, 10, 4))
        assertEquals(1, EmojiGridNavigation.move(5, 0, -1, 10, 4))
        assertEquals(8, EmojiGridNavigation.move(4, 0, 1, 10, 4))
        assertEquals(9, EmojiGridNavigation.move(6, 0, 1, 10, 4))
        assertEquals(8, EmojiGridNavigation.move(8, 0, 1, 10, 4))
    }

    @Test
    fun firstMoveStartsAtFirstCellAndEmptyGridStaysEmpty() {
        assertEquals(0, EmojiGridNavigation.move(-1, 1, 0, 10, 4))
        assertEquals(-1, EmojiGridNavigation.move(0, 1, 0, 0, 4))
    }
}
