package com.mechboard.render

import org.junit.Assert.assertEquals
import org.junit.Test

class FloatingKeyboardPolicyTest {

    private fun assertClose(expected: Float, actual: Float) {
        assertEquals(expected.toDouble(), actual.toDouble(), 0.001)
    }

    @Test
    fun panelWidthStaysWithinLimits() {
        // 400 dp wide screen: 80% = 320 dp.
        assertEquals(320, FloatingKeyboardPolicy.panelWidthPx(400, 1f))
        // Narrow 260 dp screen: 80% = 208 dp, raised to the 240 dp minimum.
        assertEquals(240, FloatingKeyboardPolicy.panelWidthPx(260, 1f))
        // Wide 1000 dp tablet: capped at 480 dp.
        assertEquals(480, FloatingKeyboardPolicy.panelWidthPx(1000, 1f))
        // Screen narrower than the minimum: use all of the width.
        assertEquals(200, FloatingKeyboardPolicy.panelWidthPx(200, 1f))
        // Pixels scale with density: 800 px at density 2 is 400 dp, 80% = 640 px.
        assertEquals(640, FloatingKeyboardPolicy.panelWidthPx(800, 2f))
        assertEquals(0, FloatingKeyboardPolicy.panelWidthPx(0, 1f))
    }

    @Test
    fun fractionsClampAndConvert() {
        assertClose(0.5f, FloatingKeyboardPolicy.clampFraction(Float.NaN, 0.5f))
        assertClose(0f, FloatingKeyboardPolicy.clampFraction(-2f, 0.5f))
        assertClose(1f, FloatingKeyboardPolicy.clampFraction(4f, 0.5f))
        assertClose(150f, FloatingKeyboardPolicy.offsetX(0.5f, 300f))
        assertClose(100f, FloatingKeyboardPolicy.offsetY(1f, 100f))
        assertClose(0f, FloatingKeyboardPolicy.offsetY(-3f, 100f))
        assertClose(0.25f, FloatingKeyboardPolicy.fractionOf(50f, 200f))
        assertClose(0f, FloatingKeyboardPolicy.fractionOf(50f, 0f))
        assertClose(200f, FloatingKeyboardPolicy.dragged(190f, 50f, 200f))
        assertClose(0f, FloatingKeyboardPolicy.dragged(10f, -50f, 200f))
        assertClose(125f, FloatingKeyboardPolicy.dragged(100f, 25f, 200f))
    }
}
