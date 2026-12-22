package com.mechboard.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutEngineTest {

    private val engine = LayoutEngine()

    private fun key(id: String, weight: Float = 1f) = KeySpec(id = id, label = id, code = id, weight = weight)

    private fun config(
        splitGapDp: Float = 64f,
        rowGapDp: Float = 6f,
        keyGapDp: Float = 5f
    ) = LayoutConfig(
        id = "test",
        splitGapDp = splitGapDp,
        rowGapDp = rowGapDp,
        keyGapDp = keyGapDp,
        layers = mapOf(Layer.LETTERS to LayerSpec(emptyList()))
    )

    private fun compute(
        rows: List<RowSpec>,
        mode: String = LayoutConfig.MODE_WHOLE,
        width: Float = 420f,
        height: Float = 200f,
        density: Float = 1f,
        padding: Float = 10f,
        splitGapDp: Float = 60f,
        rowGapDp: Float = 6f,
        keyGapDp: Float = 5f
    ): LayoutResult = engine.compute(
        LayerSpec(rows),
        mode,
        config(splitGapDp, rowGapDp, keyGapDp),
        width,
        height,
        density,
        padding
    )

    private fun assertClose(expected: Float, actual: Float, delta: Float = 0.01f) {
        assertEquals(expected.toDouble(), actual.toDouble(), delta.toDouble())
    }

    @Test
    fun wholeLayoutFillsWidthAndRespectsWeights() {
        val rows = listOf(
            RowSpec(null, listOf(key("a", 1f), key("b", 2f), key("c", 1f))),
            RowSpec(null, listOf(key("space", 1f)))
        )
        val res = compute(rows, width = 420f, height = 200f, rowGapDp = 6f, keyGapDp = 5f)

        assertEquals(4, res.placed.size)
        assertNull(res.splitGap)
        // usableW = 400, usableH = 180, rowH = (180 - 6) / 2 = 87
        // row 1: weightArea = 400 - 2 * 5 = 390; widths 97.5 / 195 / 97.5
        val a = res.placed[0].rect
        val b = res.placed[1].rect
        val c = res.placed[2].rect
        assertClose(10f, a.left)
        assertClose(107.5f, a.right)
        assertClose(97.5f, a.width)
        assertClose(112.5f, b.left)
        assertClose(307.5f, b.right)
        assertClose(195f, b.width)
        assertClose(312.5f, c.left)
        assertClose(410f, c.right)
        assertClose(10f, a.top)
        assertClose(97f, a.bottom)

        // row 2
        val space = res.placed[3].rect
        assertClose(103f, space.top)
        assertClose(190f, space.bottom)
        assertClose(10f, space.left)
        assertClose(410f, space.right)
    }

    @Test
    fun wholeLayoutKeysNeverOverlapAndStayInsideContent() {
        val res = engine.compute(
            BuiltinLayouts.layer(Layer.LETTERS),
            LayoutConfig.MODE_WHOLE,
            BuiltinLayouts.defaultConfig,
            1080f,
            660f,
            2.75f,
            7f * 2.75f
        )
        assertEquals(10 + 9 + 9 + 8, res.placed.size)
        for (i in res.placed.indices) {
            val r = res.placed[i].rect
            assertTrue("width must be positive", r.width > 0f)
            assertTrue("height must be positive", r.height > 0f)
            assertTrue("left inside", r.left >= res.contentLeft - 0.01f)
            assertTrue("right inside", r.right <= res.contentRight + 0.01f)
            assertTrue("top inside", r.top >= res.contentTop - 0.01f)
            assertTrue("bottom inside", r.bottom <= res.contentBottom + 0.01f)
            for (j in i + 1 until res.placed.size) {
                val o = res.placed[j].rect
                val overlapX = minOf(r.right, o.right) - maxOf(r.left, o.left)
                val overlapY = minOf(r.bottom, o.bottom) - maxOf(r.top, o.top)
                assertTrue("keys $i and $j overlap", overlapX <= 0.01f || overlapY <= 0.01f)
            }
        }
    }

    @Test
    fun splitLayoutCentersGapAndFillsBothHalves() {
        val row = RowSpec(2, listOf(key("a"), key("b"), key("c"), key("d")))
        val res = compute(listOf(row), mode = LayoutConfig.MODE_SPLIT, width = 500f, height = 200f, splitGapDp = 60f, keyGapDp = 5f)

        val gap = res.splitGap
        assertNotNull(gap)
        gap!!
        assertClose(220f, gap.left)
        assertClose(280f, gap.right)
        assertClose(250f, (gap.left + gap.right) / 2f)

        // Left area [10, 220], two keys, gap 5 -> keys 102.5 wide.
        val a = res.placed[0].rect
        val b = res.placed[1].rect
        val c = res.placed[2].rect
        val d = res.placed[3].rect
        assertClose(10f, a.left)
        assertClose(112.5f, a.right)
        assertClose(117.5f, b.left)
        assertClose(220f, b.right)
        // Right area [280, 490].
        assertClose(280f, c.left)
        assertClose(382.5f, c.right)
        assertClose(387.5f, d.left)
        assertClose(490f, d.right)
    }

    @Test
    fun splitCenterGapIsInactive() {
        val row = RowSpec(2, listOf(key("a"), key("b"), key("c"), key("d")))
        val res = compute(listOf(row), mode = LayoutConfig.MODE_SPLIT, width = 500f, height = 200f, splitGapDp = 60f)
        val y = 50f
        assertEquals(-1, engine.hitTest(res, 250f, y))
        assertEquals(-1, engine.hitTest(res, 220f, y))
        assertEquals(-1, engine.hitTest(res, 280f, y))
        assertEquals(-1, engine.hitTest(res, 250f, 0f))
        assertEquals(1, engine.hitTest(res, 219.9f, y))
        assertEquals(2, engine.hitTest(res, 280.1f, y))
    }

    @Test
    fun splitRowWithoutSplitIndexStaysTappableInTheCenter() {
        val rows = listOf(
            RowSpec(1, listOf(key("a"), key("b"))),
            RowSpec(null, listOf(key("wide")))
        )
        val res = compute(rows, mode = LayoutConfig.MODE_SPLIT, width = 500f, height = 200f, splitGapDp = 60f)
        assertNotNull(res.splitGap)
        // Center of row 0 is inactive.
        assertEquals(-1, engine.hitTest(res, 250f, 20f))
        // Row 1 has no split gap, so its wide key is hit in the center.
        val idx = engine.hitTest(res, 250f, 160f)
        assertTrue(idx >= 0)
        assertEquals("wide", res.placed[idx].spec.id)
    }

    @Test
    fun asymmetricInsetsKeepKeysAndGapInsideContent() {
        val rows = listOf(
            RowSpec(2, listOf(key("a"), key("b"), key("c"), key("d"))),
            RowSpec(1, listOf(key("space"), key("enter")))
        )
        val res = engine.compute(
            LayerSpec(rows),
            LayoutConfig.MODE_SPLIT,
            config(splitGapDp = 60f),
            1000f,
            400f,
            1f,
            20f,
            10f,
            40f,
            30f
        )
        assertClose(20f, res.contentLeft)
        assertClose(960f, res.contentRight)
        assertClose(10f, res.contentTop)
        assertClose(370f, res.contentBottom)
        // Gap is centered in the usable area [20, 960] -> center 490, gap 60 -> [460, 520].
        val gap = res.splitGap!!
        assertClose(490f, (gap.left + gap.right) / 2f)
        assertClose(60f, gap.right - gap.left)
        for (pk in res.placed) {
            val r = pk.rect
            assertTrue(r.left >= res.contentLeft - 0.01f)
            assertTrue(r.right <= res.contentRight + 0.01f)
            assertTrue(r.top >= res.contentTop - 0.01f)
            assertTrue(r.bottom <= res.contentBottom + 0.01f)
            assertTrue(r.width > 0f && r.height > 0f)
        }
        // Center gap is still inactive.
        assertEquals(-1, engine.hitTest(res, 490f, 100f))
    }

    @Test
    fun wholeModeGapTapsGoToNearestKey() {
        val row = RowSpec(null, listOf(key("a"), key("b")))
        // usableW = 180, weightArea = 170 -> each key 85 wide. a=[10,95], b=[105,190].
        val res = compute(listOf(row), mode = LayoutConfig.MODE_WHOLE, width = 200f, height = 100f, keyGapDp = 10f, padding = 10f)
        assertEquals(0, engine.hitTest(res, 96f, 50f))
        assertEquals(1, engine.hitTest(res, 104f, 50f))
        assertEquals(0, engine.hitTest(res, 100f, 50f)) // exact tie goes to the first key
        assertEquals(0, engine.hitTest(res, 2f, 50f))   // left of the padding
        assertEquals(1, engine.hitTest(res, 250f, 50f)) // right of the padding
        assertEquals(0, engine.hitTest(res, 50f, -30f)) // above the keyboard
        assertEquals(1, engine.hitTest(res, 150f, 300f)) // below the keyboard
    }

    @Test
    fun verticalRowGapTapsGoToNearestRow() {
        val rows = listOf(
            RowSpec(null, listOf(key("top"))),
            RowSpec(null, listOf(key("bottom")))
        )
        // usableH = 180, rowGap = 20 -> rowH = 80. top=[10,90], bottom=[110,190].
        val res = compute(rows, mode = LayoutConfig.MODE_WHOLE, width = 200f, height = 200f, rowGapDp = 20f, padding = 10f)
        assertTrue(engine.hitTest(res, 100f, 91f) in res.placed.indices)
        assertEquals("top", res.placed[engine.hitTest(res, 100f, 91f)].spec.id)
        assertEquals("bottom", res.placed[engine.hitTest(res, 100f, 109f)].spec.id)
        assertEquals("top", res.placed[engine.hitTest(res, 100f, 100f)].spec.id) // tie -> first row
    }

    @Test
    fun splitGapIsClampedOnNarrowScreens() {
        val row = RowSpec(1, listOf(key("left"), key("right")))
        val res = compute(listOf(row), mode = LayoutConfig.MODE_SPLIT, width = 100f, height = 100f, splitGapDp = 160f, padding = 10f)
        val gap = res.splitGap!!
        // usableW = 80 -> max gap = 32
        assertClose(32f, gap.right - gap.left)
        assertClose(50f, (gap.left + gap.right) / 2f)
        for (pk in res.placed) {
            assertTrue(pk.rect.width > 0f)
            assertTrue(pk.rect.left >= 10f)
            assertTrue(pk.rect.right <= 90.01f)
        }
    }

    @Test
    fun invalidSplitIndexFallsBackToWholeRow() {
        val rows = listOf(
            RowSpec(0, listOf(key("a"), key("b"), key("c"))),
            RowSpec(5, listOf(key("d"), key("e"), key("f")))
        )
        val res = compute(rows, mode = LayoutConfig.MODE_SPLIT, width = 500f, height = 200f, splitGapDp = 60f)
        assertNull(res.splitGap)
        assertClose(10f, res.placed[0].rect.left)
        assertClose(490f, res.placed[2].rect.right)
        assertClose(10f, res.placed[3].rect.left)
        assertClose(490f, res.placed[5].rect.right)
    }

    @Test
    fun weightsAndGapsAreClamped() {
        val row = RowSpec(null, listOf(key("heavy", 100f), key("light", 0.01f), key("nan", Float.NaN)))
        val res = compute(listOf(row), mode = LayoutConfig.MODE_WHOLE, width = 1000f, height = 100f, keyGapDp = 500f, rowGapDp = -5f, splitGapDp = -20f)
        // Clamped weights: 6, 0.4, 1. Key gap clamps to 20dp = 20px.
        val heavy = res.placed[0].rect.width
        val light = res.placed[1].rect.width
        val nan = res.placed[2].rect.width
        assertClose(15f, heavy / light)
        assertClose(2.5f, nan / light)
        // usableW = 980, gaps = 2 * 20 = 40, weightArea = 940, total = 7.4
        assertClose(940f * 6f / 7.4f, heavy)
    }

    @Test
    fun zeroSizedInputReturnsEmptyResult() {
        val row = RowSpec(null, listOf(key("a")))
        val res = engine.compute(LayerSpec(listOf(row)), LayoutConfig.MODE_WHOLE, config(), 0f, 0f, 1f, 0f)
        assertTrue(res.placed.isEmpty())
        assertEquals(-1, engine.hitTest(res, 10f, 10f))
    }

    @Test
    fun builtinLetterLayoutSplitsAllRows() {
        val res = engine.compute(
            BuiltinLayouts.layer(Layer.LETTERS),
            LayoutConfig.MODE_SPLIT,
            BuiltinLayouts.defaultConfig,
            1200f,
            760f,
            2f,
            14f
        )
        assertNotNull(res.splitGap)
        val gap = res.splitGap!!
        assertEquals(4, res.rows.size)
        for (band in res.rows) assertTrue("every built-in row must split", band.hasSplitGap)
        val midY = 100f
        assertEquals(-1, engine.hitTest(res, (gap.left + gap.right) / 2f, midY))
        for (pk in res.placed) {
            val r = pk.rect
            if (r.right <= gap.left + 0.01f) {
                assertTrue("left key enters gap: ${pk.spec.id}", r.right <= gap.left + 0.01f)
            } else {
                assertTrue("right key enters gap: ${pk.spec.id}", r.left >= gap.right - 0.01f)
            }
        }
    }
}
