package com.mechboard.emoji

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Emoji panel with the full Unicode set: category tabs, search, recents and skin tones.
 * Search uses the normal keyboard: the host sends typed characters to [appendSearch].
 * This view stores no typed text; only emoji recents and the chosen tone are saved.
 */
@SuppressLint("ViewConstructor")
class EmojiPanel(context: Context) : LinearLayout(context) {

    interface Listener {
        /** The chosen emoji text, with the skin tone applied when supported. */
        fun onEmojiSelected(text: String)
        /** The user wants to return to typing. */
        fun onCloseEmojiPanel()
        /** Search typing starts (true) or ends (false). The host shows or hides the keys. */
        fun onEmojiSearchMode(active: Boolean)
        fun onEmojiTick()
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private val store = EmojiStore(context)
    private val closeButton: TextView
    private val searchView: TextView
    private val clearButton: TextView
    private val toneButton: TextView
    private val tabRow: LinearLayout
    private val grid: EmojiGridView
    private val tabs = ArrayList<Pair<String, TextView>>()

    private var currentTab: String = EmojiCatalog.categories.first().id
    private var searchActive: Boolean = false
    private var query: String = ""
    private var tone: Int = store.tone()
    private var bgColor: Int = 0xFF0A0A09.toInt()
    private var textColor: Int = 0xFFE3DEC1.toInt()
    private var accentBg: Int = 0xFF1CA8A3.toInt()
    private var accentText: Int = 0xFF0E0E0C.toInt()

    init {
        orientation = VERTICAL
        setBackgroundColor(bgColor)

        val top = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((4 * density).toInt(), (3 * density).toInt(), (4 * density).toInt(), (3 * density).toInt())
        }
        closeButton = makeButton("ABC", "Close emoji and type") {
            if (searchActive) exitSearch() else listener?.onCloseEmojiPanel()
        }
        top.addView(closeButton)
        searchView = TextView(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 1
            setPadding((10 * density).toInt(), 0, (10 * density).toInt(), 0)
            minimumHeight = (38 * density).toInt()
            isClickable = true
            isFocusable = true
            contentDescription = "Search emoji"
            setOnClickListener { enterSearch() }
        }
        top.addView(searchView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        clearButton = makeButton("X", "Clear emoji search") {
            if (query.isNotEmpty()) {
                query = ""
                refreshItems()
            } else if (searchActive) {
                exitSearch()
            }
        }
        top.addView(clearButton)
        toneButton = makeButton("✋", "Change skin tone") { cycleTone() }
        top.addView(toneButton)
        addView(top, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        tabRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        addTab("recent", "Recent")
        for (category in EmojiCatalog.categories) addTab(category.id, shortTitle(category.title))
        scroll.addView(tabRow, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        grid = EmojiGridView(context)
        grid.listener = object : EmojiGridView.Listener {
            override fun onEmojiClicked(emoji: EmojiCatalog.Emoji, text: String) {
                store.addRecent(emoji.text)
                listener?.onEmojiSelected(text)
                if (currentTab == "recent" && !searchActive) refreshItems()
            }

            override fun onTick() {
                listener?.onEmojiTick()
            }
        }
        addView(grid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        refreshToneButton()
        refreshSearchBar()
        refreshTabs()
        refreshItems()
    }

    private fun makeButton(label: String, description: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            contentDescription = description
            gravity = Gravity.CENTER
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            includeFontPadding = false
            minimumWidth = (44 * density).toInt()
            minimumHeight = (38 * density).toInt()
            isClickable = true
            isFocusable = true
            setPadding((8 * density).toInt(), 0, (8 * density).toInt(), 0)
            setOnClickListener { onClick() }
        }

    private fun shortTitle(title: String): String = when (title) {
        "Smileys & Emotion" -> "Smileys"
        "People & Body" -> "People"
        "Animals & Nature" -> "Animals"
        "Food & Drink" -> "Food"
        "Travel & Places" -> "Travel"
        "Activities" -> "Activity"
        "Objects" -> "Objects"
        "Symbols" -> "Symbols"
        "Flags" -> "Flags"
        else -> title
    }

    private fun addTab(id: String, title: String) {
        val tab = makeButton(title, "$title emoji category") { selectTab(id) }
        tab.minimumWidth = 0
        tabRow.addView(tab)
        tabs.add(id to tab)
    }

    fun isSearchActive(): Boolean = searchActive

    fun showPanel() {
        visibility = VISIBLE
    }

    /** Moves the controller highlight in the emoji grid. */
    fun moveSelection(dx: Int, dy: Int): Boolean {
        if (searchActive) return false
        return grid.moveSelection(dx, dy)
    }

    /**
     * Adds the highlighted emoji. Returns false when the first press only showed
     * the highlight.
     */
    fun activateSelection(): Boolean {
        if (searchActive) return false
        return grid.activateSelection()
    }

    /** Removes the controller highlight from the grid. */
    fun clearSelection() {
        grid.clearSelection()
    }

    /** Typed search characters from the host keyboard. */
    fun appendSearch(text: String) {
        if (!searchActive) enterSearch()
        if (query.length >= MAX_QUERY) return
        query += text
        refreshSearchBar()
        refreshItems()
    }

    fun deleteSearch() {
        if (!searchActive) return
        if (query.isEmpty()) {
            exitSearch()
            return
        }
        query = query.dropLast(1)
        refreshSearchBar()
        refreshItems()
    }

    fun exitSearch() {
        if (!searchActive && query.isEmpty()) return
        searchActive = false
        query = ""
        refreshSearchBar()
        refreshTabs()
        refreshItems()
        listener?.onEmojiSearchMode(false)
    }

    /** Returns to the first category and clears the search state. */
    fun reset() {
        searchActive = false
        query = ""
        currentTab = EmojiCatalog.categories.first().id
        refreshSearchBar()
        refreshTabs()
        refreshItems()
    }

    fun setColors(chassisBg: Int, text: Int, activeBg: Int, activeText: Int) {
        bgColor = chassisBg
        textColor = text
        accentBg = activeBg
        accentText = activeText
        setBackgroundColor(bgColor)
        grid.gridBg = bgColor
        grid.gridText = textColor
        grid.gridAccent = accentBg
        refreshSearchBar()
        refreshTabs()
        refreshToneButton()
    }

    private fun enterSearch() {
        if (searchActive) return
        searchActive = true
        query = ""
        refreshSearchBar()
        refreshTabs()
        refreshItems()
        listener?.onEmojiSearchMode(true)
    }

    private fun selectTab(id: String) {
        currentTab = id
        if (searchActive) {
            searchActive = false
            query = ""
            listener?.onEmojiSearchMode(false)
        }
        refreshSearchBar()
        refreshTabs()
        refreshItems()
    }

    private fun cycleTone() {
        tone = (tone + 1) % 6
        store.saveTone(tone)
        refreshToneButton()
        refreshItems()
    }

    private fun refreshItems() {
        val list: List<EmojiCatalog.Emoji>
        val empty: String
        if (searchActive && query.isNotBlank()) {
            list = EmojiCatalog.search(query)
            empty = "No emoji matches \"${query.take(24)}\""
        } else if (currentTab == "recent") {
            list = recentEmojis()
            empty = "No recent emoji yet"
        } else {
            val category = EmojiCatalog.categories.firstOrNull { it.id == currentTab } ?: EmojiCatalog.categories.first()
            list = category.emojis
            empty = "No emoji"
        }
        grid.setItems(list, tone, empty)
    }

    private fun recentEmojis(): List<EmojiCatalog.Emoji> {
        val byText = HashMap<String, EmojiCatalog.Emoji>()
        for (emoji in EmojiCatalog.all) byText[emoji.text] = emoji
        return store.recentTexts().mapNotNull { byText[it] }
    }

    private fun refreshSearchBar() {
        searchView.text = if (searchActive) {
            if (query.isEmpty()) "Type to search emoji" else query
        } else {
            "Search emoji"
        }
        searchView.setTextColor(if (searchActive) textColor else (textColor and 0x00FFFFFF) or 0x99000000.toInt())
        searchView.background = GradientDrawable().apply {
            cornerRadius = 4f * density
            setColor(0xFF1B1B18.toInt())
            setStroke(1, (textColor and 0x00FFFFFF) or 0x55000000.toInt())
        }
        clearButton.visibility = if (searchActive || query.isNotEmpty()) View.VISIBLE else View.GONE
        styleButton(closeButton, active = false)
        styleButton(clearButton, active = false)
    }

    private fun refreshToneButton() {
        val sample = "✋" + (EmojiCatalog.TONE_MODIFIERS.getOrNull(tone - 1) ?: "")
        toneButton.text = sample
        toneButton.contentDescription = if (tone == 0) "Skin tone: default" else "Skin tone ${tone} of 5"
        styleButton(toneButton, active = tone != 0)
    }

    private fun refreshTabs() {
        for ((id, tab) in tabs) {
            styleButton(tab, active = !searchActive && id == currentTab)
        }
    }

    private fun styleButton(button: TextView, active: Boolean) {
        button.setTextColor(if (active) accentText else textColor)
        button.background = GradientDrawable().apply {
            cornerRadius = 4f * density
            setColor(if (active) accentBg else 0x00000000)
        }
    }

    private companion object {
        const val MAX_QUERY = 32
    }
}
