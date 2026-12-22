package com.mechboard.emoji

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration

/**
 * Lightweight scrolling emoji grid drawn on one Canvas. Only visible rows are drawn,
 * so the full Unicode set stays fast. Emoji are static text; nothing is stored here.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class EmojiGridView(context: Context) : View(context) {

    interface Listener {
        fun onEmojiClicked(emoji: EmojiCatalog.Emoji, text: String)
        fun onTick()
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private val cellSize = 44f * density
    private val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT
        textAlign = Paint.Align.CENTER
        textSize = 27f * density
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
        textSize = 13f * density
    }
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var items: List<EmojiCatalog.Emoji> = emptyList()
    private var tone: Int = 0
    private var emptyText: String = "No emoji found"
    private var scrollYPos = 0f
    private var maxScroll = 0f
    private var columns = 8
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var dragging = false
    private var downIndex = -1

    var gridBg: Int = 0xFF121210.toInt()
        set(value) {
            field = value
            invalidate()
        }

    var gridText: Int = 0xFFE3DEC1.toInt()
        set(value) {
            field = value
            emptyPaint.color = value
            invalidate()
        }

    fun setItems(list: List<EmojiCatalog.Emoji>, tone: Int, emptyText: String = "No emoji found") {
        items = list
        this.tone = tone.coerceIn(0, 5)
        this.emptyText = emptyText
        maxScroll = maxScrollFor(width, height)
        scrollYPos = scrollYPos.coerceIn(0f, maxScroll)
        invalidate()
    }

    private fun maxScrollFor(w: Int, h: Int): Float {
        if (w <= 0 || h <= 0) return 0f
        val cols = (w / cellSize).toInt().coerceAtLeast(1)
        val rows = (items.size + cols - 1) / cols
        return (rows * cellSize - h).coerceAtLeast(0f)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val desired = (206f * density).toInt()
        setMeasuredDimension(width, resolveSize(desired, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        columns = (w / cellSize).toInt().coerceAtLeast(1)
        maxScroll = maxScrollFor(w, h)
        scrollYPos = scrollYPos.coerceIn(0f, maxScroll)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(gridBg)
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        if (items.isEmpty()) {
            emptyPaint.color = gridText
            val baseline = h * 0.5f - (emptyPaint.descent() + emptyPaint.ascent()) * 0.5f
            canvas.drawText(emptyText, w * 0.5f, baseline, emptyPaint)
            return
        }
        val cols = columns.coerceAtLeast(1)
        val rowH = cellSize
        val firstRow = (scrollYPos / rowH).toInt().coerceAtLeast(0)
        val visibleRows = (h / rowH).toInt() + 2
        val lastRow = minOf(firstRow + visibleRows, (items.size + cols - 1) / cols)
        val gridWidth = cols * cellSize
        val startX = (w - gridWidth) * 0.5f
        val fm = emojiPaint.fontMetrics
        val baselineOffset = -(fm.ascent + fm.descent) * 0.5f
        for (row in firstRow until lastRow) {
            val y = row * rowH - scrollYPos
            val baseline = y + rowH * 0.5f + baselineOffset
            for (col in 0 until cols) {
                val index = row * cols + col
                if (index >= items.size) break
                val emoji = items[index]
                val text = emoji.withTone(tone)
                val cx = startX + (col + 0.5f) * cellSize
                canvas.drawText(text, cx, baseline, emojiPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastY = event.y
                dragging = false
                downIndex = itemIndexAt(event.x, event.y)
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = event.y - lastY
                lastY = event.y
                if (!dragging) {
                    if (kotlin.math.abs(event.y - downY) > touchSlop || kotlin.math.abs(event.x - downX) > touchSlop) {
                        dragging = true
                    }
                }
                if (dragging && maxScroll > 0f) {
                    scrollYPos = (scrollYPos - dy).coerceIn(0f, maxScroll)
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP -> {
                if (!dragging && downIndex in items.indices) {
                    val emoji = items[downIndex]
                    listener?.onTick()
                    listener?.onEmojiClicked(emoji, emoji.withTone(tone))
                    performClick()
                }
                dragging = false
                downIndex = -1
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                downIndex = -1
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun itemIndexAt(x: Float, y: Float): Int {
        if (items.isEmpty() || width <= 0) return -1
        val cols = columns.coerceAtLeast(1)
        val gridWidth = cols * cellSize
        val startX = (width - gridWidth) * 0.5f
        if (x < startX || x > startX + gridWidth) return -1
        val col = ((x - startX) / cellSize).toInt().coerceIn(0, cols - 1)
        val row = ((y + scrollYPos) / cellSize).toInt().coerceAtLeast(0)
        val index = row * cols + col
        return if (index in items.indices) index else -1
    }
}
