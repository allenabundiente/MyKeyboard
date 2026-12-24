package com.mechboard.emoji

/**
 * Pure grid movement for the controller highlight in the emoji panel.
 * The grid has [columns] cells per row and [count] items in total.
 */
object EmojiGridNavigation {

    /**
     * Moves [index] one cell in direction ([dx], [dy]) and returns the new index.
     * A bad index starts at 0. Movement stops at the grid edges.
     */
    fun move(index: Int, dx: Int, dy: Int, count: Int, columns: Int): Int {
        if (count <= 0) return -1
        val cols = columns.coerceAtLeast(1)
        if (index !in 0 until count) return 0
        if (dx == 0 && dy == 0) return index
        val row = index / cols
        val col = index % cols
        if (dx != 0) {
            val next = (index + dx).coerceIn(0, count - 1)
            return next
        }
        val nextRow = (row + dy).coerceAtLeast(0)
        val rowStart = nextRow * cols
        if (rowStart >= count) return index
        if (dy > 0) {
            // On the last row keep the column when the cell exists.
            val target = rowStart + col
            return if (target < count) target else count - 1
        }
        return rowStart + col
    }
}
