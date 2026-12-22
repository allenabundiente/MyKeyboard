package com.mechboard.render

/**
 * Geometry rules for the floating keyboard panel. Pure Kotlin, JVM-testable.
 *
 * The panel width follows the screen width, kept between 240 and 480 dp.
 * Its position is saved as a fraction of the free space (0..1) so it stays
 * inside the screen after rotation, split screen or a new panel height.
 */
object FloatingKeyboardPolicy {
    const val WIDTH_FRACTION = 0.80f
    const val MIN_WIDTH_DP = 240f
    const val MAX_WIDTH_DP = 480f
    const val DEFAULT_X_FRACTION = 0.5f
    const val DEFAULT_Y_FRACTION = 1f

    /** Panel width in pixels for the available width, between the min/max dp limits. */
    fun panelWidthPx(availableWidthPx: Int, density: Float): Int {
        if (availableWidthPx <= 0 || density <= 0f || density.isNaN()) return 0
        val minPx = MIN_WIDTH_DP * density
        val maxPx = MAX_WIDTH_DP * density
        val available = availableWidthPx.toFloat()
        val lower = minOf(minPx, available)
        val upper = minOf(maxPx, available)
        return (available * WIDTH_FRACTION).coerceIn(lower, upper).toInt()
    }

    /** Saved position fraction. NaN and out-of-range values fall back to the limit or default. */
    fun clampFraction(raw: Float, default: Float): Float {
        if (raw.isNaN()) return default
        return raw.coerceIn(0f, 1f)
    }

    fun offsetX(fraction: Float, freeWidthPx: Float): Float =
        clampFraction(fraction, DEFAULT_X_FRACTION) * freeWidthPx.coerceAtLeast(0f)

    fun offsetY(fraction: Float, freeHeightPx: Float): Float =
        clampFraction(fraction, DEFAULT_Y_FRACTION) * freeHeightPx.coerceAtLeast(0f)

    /** Turns a drag offset into a 0..1 fraction of the free space. */
    fun fractionOf(offsetPx: Float, freePx: Float): Float {
        if (freePx <= 0f || offsetPx.isNaN()) return 0f
        return (offsetPx / freePx).coerceIn(0f, 1f)
    }

    /** New offset after a drag delta, kept inside the free space. */
    fun dragged(startPx: Float, deltaPx: Float, freePx: Float): Float {
        val free = freePx.coerceAtLeast(0f)
        if (startPx.isNaN() || deltaPx.isNaN()) return 0f
        return (startPx + deltaPx).coerceIn(0f, free)
    }
}
