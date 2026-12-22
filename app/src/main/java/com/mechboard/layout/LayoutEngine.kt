package com.mechboard.layout

/** Pure Kotlin rectangle. Layout math is testable without the Android framework. */
data class KeyRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun contains(x: Float, y: Float): Boolean = x >= left && x <= right && y >= top && y <= bottom
}

data class PlacedKey(val spec: KeySpec, val rect: KeyRect, val row: Int, val indexInRow: Int)

/** Horizontal band in the middle of a split keyboard. Touches here do nothing. */
data class SplitGap(val left: Float, val right: Float)

data class RowBand(val top: Float, val bottom: Float, val hasSplitGap: Boolean)

data class LayoutResult(
    val placed: List<PlacedKey>,
    val splitGap: SplitGap?,
    val rows: List<RowBand>,
    val contentLeft: Float,
    val contentTop: Float,
    val contentRight: Float,
    val contentBottom: Float
)

/**
 * Turns a layer into key rectangles and finds the nearest key for a touch.
 *
 * Whole mode: all keys of a row fill the full width.
 * Split mode: each row with a valid splitIndex puts its left keys in the left half and
 * its right keys in the right half. The center band (splitGapDp) is inactive.
 * Gaps between keys are never dead: a tap there goes to the nearest key.
 */
class LayoutEngine {

    fun compute(
        layer: LayerSpec,
        mode: String,
        config: LayoutConfig,
        widthPx: Float,
        heightPx: Float,
        density: Float,
        paddingPx: Float
    ): LayoutResult = compute(layer, mode, config, widthPx, heightPx, density, paddingPx, paddingPx, paddingPx, paddingPx)

    /**
     * Like the single-padding overload, but with separate padding on each side.
     * The view uses this for system insets: navigation bar, status/nav bars and cutouts.
     */
    fun compute(
        layer: LayerSpec,
        mode: String,
        config: LayoutConfig,
        widthPx: Float,
        heightPx: Float,
        density: Float,
        paddingLeftPx: Float,
        paddingTopPx: Float,
        paddingRightPx: Float,
        paddingBottomPx: Float
    ): LayoutResult {
        val rows = layer.rows
        val rowCount = rows.size
        val padL = safePad(paddingLeftPx)
        val padT = safePad(paddingTopPx)
        val padR = safePad(paddingRightPx)
        val padB = safePad(paddingBottomPx)
        if (rowCount == 0 || widthPx <= 0f || heightPx <= 0f || density <= 0f) {
            val right = (widthPx - padR).coerceAtLeast(padL)
            val bottom = (heightPx - padB).coerceAtLeast(padT)
            return LayoutResult(emptyList(), null, emptyList(), padL, padT, right, bottom)
        }

        val usableW = (widthPx - padL - padR).coerceAtLeast(1f)
        val usableH = (heightPx - padT - padB).coerceAtLeast(1f)
        val rowGapPx = Limits.rowGapDp(config.rowGapDp) * density
        val keyGapPx = Limits.keyGapDp(config.keyGapDp) * density
        val rowH = ((usableH - rowGapPx * (rowCount - 1)) / rowCount).coerceAtLeast(1f)

        val isSplit = mode == LayoutConfig.MODE_SPLIT
        val contentRight = widthPx - padR
        val centerX = (padL + contentRight) / 2f
        val gapPx = if (isSplit) {
            (Limits.splitGapDp(config.splitGapDp) * density).coerceIn(0f, usableW * MAX_SPLIT_GAP_FRACTION)
        } else {
            0f
        }
        val gapLeft = centerX - gapPx / 2f
        val gapRight = centerX + gapPx / 2f

        var keyCount = 0
        for (row in rows) keyCount += row.keys.size
        val out = ArrayList<PlacedKey>(keyCount)
        val bands = ArrayList<RowBand>(rowCount)
        var anySplitRow = false

        for (r in 0 until rowCount) {
            val row = rows[r]
            val top = padT + r * (rowH + rowGapPx)
            val bottom = top + rowH
            val n = row.keys.size
            val s = row.splitIndex
            val useSplit = isSplit && gapPx > 0f && n > 1 && s != null && s in 1 until n
            if (useSplit) {
                anySplitRow = true
                placeRun(row, 0, s!!, padL, gapLeft, top, bottom, keyGapPx, r, out)
                placeRun(row, s, n, gapRight, contentRight, top, bottom, keyGapPx, r, out)
            } else {
                placeRun(row, 0, n, padL, contentRight, top, bottom, keyGapPx, r, out)
            }
            bands.add(RowBand(top, bottom, useSplit))
        }

        return LayoutResult(
            placed = out,
            splitGap = if (anySplitRow) SplitGap(gapLeft, gapRight) else null,
            rows = bands,
            contentLeft = padL,
            contentTop = padT,
            contentRight = contentRight,
            contentBottom = heightPx - padB
        )
    }

    private fun safePad(raw: Float): Float = if (raw.isFinite()) raw.coerceAtLeast(0f) else 0f

    private fun placeRun(
        row: RowSpec,
        start: Int,
        end: Int,
        areaLeft: Float,
        areaRight: Float,
        top: Float,
        bottom: Float,
        keyGapPx: Float,
        rowIndex: Int,
        out: MutableList<PlacedKey>
    ) {
        val count = end - start
        if (count <= 0) return
        val areaW = (areaRight - areaLeft).coerceAtLeast(0f)
        val gapTotal = keyGapPx * (count - 1)
        val weightArea = (areaW - gapTotal).coerceAtLeast(0f)
        var total = 0f
        for (i in start until end) total += Limits.weight(row.keys[i].weight)
        var x = areaLeft
        for (i in start until end) {
            val key = row.keys[i]
            val w = if (total > 0f) weightArea * (Limits.weight(key.weight) / total) else areaW / count
            out.add(PlacedKey(key, KeyRect(x, top, x + w, bottom), rowIndex, i - start))
            x += w + keyGapPx
        }
    }

    /**
     * Returns the index into [LayoutResult.placed] of the key for a touch at (x, y),
     * or -1 when the touch is in an inactive split center gap.
     * Taps in key gaps and in the outer padding go to the nearest key.
     */
    fun hitTest(result: LayoutResult, x: Float, y: Float): Int {
        val gap = result.splitGap
        if (gap != null && x >= gap.left && x <= gap.right && result.rows.isNotEmpty()) {
            var nearestRow = 0
            var bestDy = Float.MAX_VALUE
            for (i in result.rows.indices) {
                val b = result.rows[i]
                val dy = when {
                    y < b.top -> b.top - y
                    y > b.bottom -> y - b.bottom
                    else -> 0f
                }
                if (dy < bestDy) {
                    bestDy = dy
                    nearestRow = i
                }
            }
            if (result.rows[nearestRow].hasSplitGap) return -1
        }
        var best = -1
        var bestDist = Float.MAX_VALUE
        val placed = result.placed
        for (i in placed.indices) {
            val r = placed[i].rect
            val dx = when {
                x < r.left -> r.left - x
                x > r.right -> x - r.right
                else -> 0f
            }
            val dy = when {
                y < r.top -> r.top - y
                y > r.bottom -> y - r.bottom
                else -> 0f
            }
            val dist = dx * dx + dy * dy
            if (dist < bestDist) {
                bestDist = dist
                best = i
            }
        }
        return best
    }

    companion object {
        /** The split gap can never take more than 40% of the usable width. */
        const val MAX_SPLIT_GAP_FRACTION = 0.4f
    }
}
