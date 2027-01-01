package com.mechboard.layout

/**
 * Built-in layouts for the four layers: letters, numbers, symbols 1, symbols 2.
 * In phase 4 these move into assets/packs/default/layout.json.
 */
object BuiltinLayouts {

    private const val ALPHA = "alpha"
    private const val MODIFIER = "modifier"
    private const val ACCENT = "accent"
    private const val SPACE_CATEGORY = "space"

    private val ACCENTS: Map<Char, List<String>> = mapOf(
        'a' to listOf("á", "à", "â", "ä", "ã", "å", "æ"),
        'e' to listOf("é", "è", "ê", "ë", "ẽ"),
        'i' to listOf("í", "ì", "î", "ï", "ĩ"),
        'o' to listOf("ó", "ò", "ô", "ö", "õ", "ø", "œ"),
        'u' to listOf("ú", "ù", "û", "ü", "ũ"),
        'n' to listOf("ñ"),
        'c' to listOf("ç"),
        'y' to listOf("ý", "ÿ"),
        's' to listOf("ß")
    )

    private val SYMBOL_ALTERNATES: Map<Char, List<String>> = mapOf(
        'q' to listOf("~", "`"),
        'w' to listOf("@", "§"),
        'e' to listOf("€", "£"),
        'r' to listOf("#", "$"),
        't' to listOf("%", "™"),
        'y' to listOf("¥", "°"),
        'u' to listOf("_", "µ"),
        'i' to listOf("|", "¡"),
        'o' to listOf("°", "•"),
        'p' to listOf("+", "="),
        'a' to listOf("@", "&"),
        's' to listOf("$", "§"),
        'd' to listOf("#", "%"),
        'f' to listOf("-", "_"),
        'g' to listOf("(", ")"),
        'h' to listOf("/", "\\"),
        'j' to listOf(":", ";"),
        'k' to listOf("\"", "'"),
        'l' to listOf("?", "!"),
        'z' to listOf("<", ">"),
        'x' to listOf("×", "÷"),
        'c' to listOf("€", "¢"),
        'v' to listOf("=", "+"),
        'b' to listOf("[", "]"),
        'n' to listOf("~", "^"),
        'm' to listOf("©", "®")
    )

    /** Fractions on the number keys' long-press menu. */
    private val FRACTIONS: Map<Char, List<String>> = mapOf(
        '1' to listOf("½", "⅓", "¼", "⅛"),
        '2' to listOf("⅔", "⅖", "¾", "⅜"),
        '3' to listOf("⅓", "⅔", "⅜", "⅝"),
        '4' to listOf("¼", "¾", "⅖", "⅗"),
        '5' to listOf("⅕", "⅖", "⅗", "⅘"),
        '6' to listOf("⅙", "⅚", "⅜", "⅝"),
        '7' to listOf("⅐", "⅞", "⅙", "⅛"),
        '8' to listOf("⅛", "⅜", "⅝", "⅞"),
        '9' to listOf("⅑", "⅔", "⅗", "⅘"),
        '0' to listOf("⅒", "°", "′")
    )

    /** Superscript digits on the number keys' long-press menu, after the fractions. */
    private val EXPONENTS: Map<Char, String> = mapOf(
        '1' to "¹", '2' to "²", '3' to "³", '4' to "⁴",
        '5' to "⁵", '6' to "⁶", '7' to "⁷", '8' to "⁸",
        '9' to "⁹", '0' to "⁰"
    )

    private fun digit(code: String): KeySpec = sym(
        code,
        alt = (FRACTIONS[code[0]] ?: emptyList()) + listOfNotNull(EXPONENTS[code[0]])
    )

    private val NUMBER_ROW = RowSpec(5, listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { digit(it) })

    /** Adds a number row above [spec] when [show] is true, except on number and emoji pages. */
    fun numberRowLayer(layer: Layer, spec: LayerSpec, show: Boolean): LayerSpec {
        if (!show || layer == Layer.NUMBERS || layer == Layer.EMOJI) return spec
        return LayerSpec(listOf(NUMBER_ROW) + spec.rows)
    }

    private val TAB = KeySpec(
        id = "tab",
        label = "TAB",
        action = KeyAction.TAB,
        weight = 0.95f,
        category = MODIFIER,
        altCodes = emptyList()
    )

    /** Adds an optional TAB key at the start of the bottom row on the letters page. */
    fun tabKeyLayer(layer: Layer, spec: LayerSpec, show: Boolean): LayerSpec {
        if (!show || layer != Layer.LETTERS || spec.rows.isEmpty()) return spec
        val rows = spec.rows.toMutableList()
        val lastIndex = rows.lastIndex
        if (rows[lastIndex].keys.any { it.action == KeyAction.TAB }) return spec
        val row = rows[lastIndex]
        rows[lastIndex] = row.copy(keys = listOf(TAB) + row.keys)
        return LayerSpec(rows)
    }

    private fun keyId(code: String): String {
        if (code.length == 1 && code[0] in 'a'..'z') return code
        return "sym_" + Integer.toHexString(code.codePointAt(0))
    }

    private fun letter(ch: Char): KeySpec {
        val s = ch.toString()
        return KeySpec(
            id = s,
            label = s.uppercase(),
            code = s,
            action = KeyAction.CHARACTER,
            weight = 1f,
            category = ALPHA,
            altCodes = (ACCENTS[ch] ?: emptyList()) + (SYMBOL_ALTERNATES[ch] ?: emptyList())
        )
    }

    private fun letters(chars: String): List<KeySpec> = chars.map { letter(it) }

    private fun sym(code: String, alt: List<String> = emptyList()): KeySpec =
        KeySpec(
            id = keyId(code),
            label = code,
            code = code,
            action = KeyAction.CHARACTER,
            weight = 1f,
            category = ALPHA,
            altCodes = alt
        )

    private fun symbols(vararg codes: String): List<KeySpec> = codes.map { sym(it) }

    private fun layerKey(id: String, label: String, action: KeyAction, weight: Float = 1.35f): KeySpec =
        KeySpec(id = id, label = label, action = action, weight = weight, category = MODIFIER)

    private val SHIFT = KeySpec(id = "shift", label = "SHIFT", action = KeyAction.SHIFT, weight = 1.35f, category = MODIFIER)
    private val BKSP = KeySpec(id = "bksp", label = "DEL", action = KeyAction.BACKSPACE, weight = 1.35f, category = MODIFIER)
    private val ENTER = KeySpec(id = "enter", label = "Enter", action = KeyAction.ENTER, weight = 1.5f, category = ACCENT)
    private val SPACE_L = KeySpec(id = "space_l", label = "SPACE", code = " ", action = KeyAction.SPACE, weight = 2.6f, category = SPACE_CATEGORY)
    private val SPACE_R = KeySpec(id = "space_r", label = "SPACE", code = " ", action = KeyAction.SPACE, weight = 2.6f, category = SPACE_CATEGORY)
    private val COMMON_PERIOD_ALTERNATES = listOf(",", ";", ":", "!", "?", "-", "(", ")", "/", "@", "#", ".com")
    private val COMMA = sym(",", alt = listOf(";", "(", ")", "¿"))
    private val PERIOD = sym(".", alt = COMMON_PERIOD_ALTERNATES)
    private val QUESTION = sym("?", alt = listOf("¿"))
    private val EXCLAMATION = sym("!", alt = listOf("¡"))

    /** Long-press alternates for the Japanese kana keys (dakuten, handakuten, small kana). */
    private val KANA_ALTERNATES: Map<Char, List<String>> = mapOf(
        'あ' to listOf("ぁ"), 'い' to listOf("ぃ"), 'う' to listOf("ぅ"), 'え' to listOf("ぇ"), 'お' to listOf("ぉ"),
        'か' to listOf("が"), 'き' to listOf("ぎ"), 'く' to listOf("ぐ"), 'け' to listOf("げ"), 'こ' to listOf("ご"),
        'さ' to listOf("ざ"), 'し' to listOf("じ"), 'す' to listOf("ず"), 'せ' to listOf("ぜ"), 'そ' to listOf("ぞ"),
        'た' to listOf("だ"), 'ち' to listOf("ぢ"), 'つ' to listOf("づ", "っ"), 'て' to listOf("で"), 'と' to listOf("ど"),
        'は' to listOf("ば", "ぱ"), 'ひ' to listOf("び", "ぴ"), 'ふ' to listOf("ぶ", "ぷ"),
        'へ' to listOf("べ", "ぺ"), 'ほ' to listOf("ぼ", "ぽ"),
        'や' to listOf("ゃ"), 'ゆ' to listOf("ゅ"), 'よ' to listOf("ょ"), 'わ' to listOf("ゎ")
    )

    private fun kana(ch: Char): KeySpec = KeySpec(
        id = "ja_" + Integer.toHexString(ch.code),
        label = ch.toString(),
        code = ch.toString(),
        action = KeyAction.CHARACTER,
        weight = 1f,
        category = ALPHA,
        altCodes = KANA_ALTERNATES[ch] ?: emptyList()
    )

    private fun kanaRow(chars: String): RowSpec = RowSpec(5, chars.map { kana(it) })

    private val JA_PERIOD = KeySpec(
        id = "ja_period",
        label = "。",
        code = "。",
        action = KeyAction.CHARACTER,
        weight = 0.9f,
        category = ALPHA,
        altCodes = listOf("、", "?", "!", ".", ",", "・")
    )

    private fun hangul(ch: Char): KeySpec = KeySpec(
        id = "ko_" + Integer.toHexString(ch.code),
        label = ch.toString(),
        code = ch.toString(),
        action = KeyAction.CHARACTER,
        weight = 1f,
        category = ALPHA
    )

    private fun hangulRow(chars: String): List<KeySpec> = chars.map { hangul(it) }

    private val LAYER_123 = layerKey("layer_123", "?123", KeyAction.LAYER_NUMBERS)
    private val LAYER_ABC = layerKey("layer_abc", "ABC", KeyAction.LAYER_LETTERS)
    private val LAYER_SYM1 = layerKey("layer_sym1", "=\\<", KeyAction.LAYER_SYMBOLS1)
    private val LAYER_SYM2 = layerKey("layer_sym2", "MORE", KeyAction.LAYER_SYMBOLS2)
    private val LAYER_123_FROM_SYM2 = layerKey("layer_sym2_to_123", "123", KeyAction.LAYER_NUMBERS)
    private val EMOJI_KEY = layerKey("emoji", ": )", KeyAction.EMOJI, weight = 0.85f)
    private val PASTE_KEY = layerKey("paste", "PASTE", KeyAction.PASTE, weight = 0.95f)
    private val CTRL_KEY = layerKey("ctrl", "CTRL", KeyAction.CTRL, weight = 1.15f)

    private fun quick(code: String, alt: List<String> = emptyList()): KeySpec =
        KeySpec(
            id = keyId(code),
            label = code,
            code = code,
            action = KeyAction.CHARACTER,
            weight = 0.9f,
            category = ALPHA,
            altCodes = alt
        )

    private val QUICK_AT = quick("@", listOf("_", "-"))
    private val QUICK_SLASH = quick("/")
    private val QUICK_DOT = quick(".", COMMON_PERIOD_ALTERNATES)
    private val QUICK_COLON = quick(":")
    private val QUICK_DASH = quick("-")
    private val QUICK_UNDERSCORE = quick("_")

    // Japanese and Korean presets are created after the shared modifier keys.
    private val japaneseRows: List<RowSpec> = listOf(
        kanaRow("あかさたなはまやらわ"),
        kanaRow("いきしちにひみりをん"),
        kanaRow("うくすつぬふむゆるー"),
        kanaRow("えけせてねへめれっゃ"),
        kanaRow("おこそとのほもよろゅ"),
        RowSpec(
            5,
            listOf(LAYER_123, EMOJI_KEY, PASTE_KEY, CTRL_KEY, SPACE_L, SPACE_R, JA_PERIOD, BKSP, ENTER)
        )
    )

    private val koreanRows: List<RowSpec> = listOf(
        RowSpec(5, hangulRow("ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔ")),
        RowSpec(5, hangulRow("ㅁㄴㅇㄹㅎㅗㅓㅏㅣ")),
        RowSpec(4, listOf(SHIFT) + hangulRow("ㅋㅌㅊㅍㅠㅜㅡ") + listOf(BKSP)),
        RowSpec(5, listOf(LAYER_123, EMOJI_KEY, PASTE_KEY, CTRL_KEY, SPACE_L, SPACE_R, PERIOD, ENTER))
    )

    private val lettersRows: List<RowSpec> = listOf(
        RowSpec(5, letters("qwertyuiop")),
        RowSpec(5, letters("asdfghjkl")),
        RowSpec(4, listOf(SHIFT) + letters("zxcvbnm") + listOf(BKSP)),
        RowSpec(5, listOf(LAYER_123, EMOJI_KEY, PASTE_KEY, CTRL_KEY, SPACE_L, SPACE_R, PERIOD, ENTER))
    )

    // Field layouts: the first three rows are the same as the letters layer.
    private val emailRows: List<RowSpec> = lettersRows.take(3) + RowSpec(
        5,
        listOf(LAYER_123, EMOJI_KEY, PASTE_KEY, QUICK_AT, SPACE_L, SPACE_R, QUICK_DOT, ENTER)
    )

    private val urlRows: List<RowSpec> = lettersRows.take(3) + RowSpec(
        5,
        listOf(LAYER_123, EMOJI_KEY, PASTE_KEY, QUICK_SLASH, QUICK_DOT, QUICK_COLON, SPACE_L, SPACE_R, ENTER)
    )

    private val passwordRows: List<RowSpec> = lettersRows.take(3) + RowSpec(
        3,
        listOf(LAYER_123, QUICK_DOT, QUICK_UNDERSCORE, QUICK_DASH, SPACE_L, SPACE_R, ENTER)
    )

    private val numbersRows: List<RowSpec> = listOf(
        RowSpec(5, listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { digit(it) }),
        RowSpec(5, symbols("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")),
        RowSpec(4, listOf(sym("*"), COMMA, EXCLAMATION, QUESTION, sym(":"), sym(";"), sym("'"), sym("\""), BKSP)),
        RowSpec(5, listOf(LAYER_ABC, EMOJI_KEY, PASTE_KEY, LAYER_SYM1, SPACE_L, SPACE_R, PERIOD, ENTER))
    )

    private val symbols1Rows: List<RowSpec> = listOf(
        RowSpec(5, symbols("[", "]", "{", "}", "<", ">", "=", "+", "-", "_")),
        RowSpec(5, symbols("*", "/", "\\", "|", "~", "^", "`", "'", "\"", ";")),
        RowSpec(4, symbols(":", "?", "!", "@", "#", "$", "%", "&") + BKSP),
        RowSpec(5, listOf(LAYER_ABC, EMOJI_KEY, PASTE_KEY, LAYER_SYM2, SPACE_L, SPACE_R, PERIOD, ENTER))
    )

    private val symbols2Rows: List<RowSpec> = listOf(
        RowSpec(5, symbols("€", "£", "¥", "¢", "©", "®", "™", "°", "±", "×")),
        RowSpec(5, symbols("÷", "µ", "§", "¶", "•", "·", "¿", "¡", "ª", "º")),
        RowSpec(4, symbols("–", "—", "…", "‹", "›", "«", "»", "¤") + BKSP),
        RowSpec(5, listOf(LAYER_ABC, EMOJI_KEY, PASTE_KEY, LAYER_123_FROM_SYM2, SPACE_L, SPACE_R, PERIOD, ENTER))
    )

    private val emojiPage = listOf(
        "\uD83D\uDE00", "\uD83D\uDE02", "\uD83E\uDD70", "\uD83D\uDE0D", "\uD83D\uDE0E", "\uD83E\uDD14", "\uD83D\uDE05", "\uD83D\uDE43",
        "\uD83D\uDE22", "\uD83D\uDE21", "\uD83D\uDC4D", "\uD83D\uDC4E", "\uD83D\uDC4F", "\uD83D\uDE4F", "\uD83D\uDCAA", "\uD83D\uDC4C",
        "\u2764\uFE0F", "\uD83D\uDD25", "\u2728", "\uD83C\uDF89", "\uD83D\uDE34", "\uD83E\uDD2F", "\uD83D\uDE07", "\uD83E\uDD29"
    )

    private fun emojiKey(emoji: String, index: Int): KeySpec = KeySpec(
        id = "emoji_$index",
        label = emoji,
        code = emoji,
        action = KeyAction.CHARACTER,
        weight = 1f,
        category = ALPHA
    )

    private val emojiRows: List<RowSpec> = listOf(
        RowSpec(4, (0 until 8).map { emojiKey(emojiPage[it], it) }),
        RowSpec(4, (8 until 16).map { emojiKey(emojiPage[it], it) }),
        RowSpec(4, (16 until 24).map { emojiKey(emojiPage[it], it) }),
        RowSpec(3, listOf(LAYER_ABC, BKSP, SPACE_L, SPACE_R, PERIOD, ENTER))
    )

    val defaultConfig: LayoutConfig = LayoutConfig(
        id = "builtin_default",
        mode = LayoutConfig.MODE_WHOLE,
        splitGapDp = 64f,
        rowGapDp = 6f,
        keyGapDp = 5f,
        layers = mapOf(
            Layer.LETTERS to LayerSpec(lettersRows),
            Layer.NUMBERS to LayerSpec(numbersRows),
            Layer.SYMBOLS1 to LayerSpec(symbols1Rows),
            Layer.SYMBOLS2 to LayerSpec(symbols2Rows),
            Layer.EMOJI to LayerSpec(emojiRows)
        )
    )

    fun layer(layer: Layer): LayerSpec = layer(FieldProfile.TEXT, layer)

    /** Letters layer for [profile]. Other layers are shared by every field type. */
    fun layer(profile: FieldProfile, layer: Layer): LayerSpec {
        if (layer != Layer.LETTERS) return defaultConfig.layer(layer)
        return when (profile) {
            FieldProfile.EMAIL -> LayerSpec(emailRows)
            FieldProfile.URL -> LayerSpec(urlRows)
            FieldProfile.PASSWORD -> LayerSpec(passwordRows)
            else -> LayerSpec(lettersRows)
        }
    }

    /**
     * Letters layer for a keyboard language preset. Japanese and Korean replace the
     * letters page for normal text fields; email, URL and password fields keep Latin keys.
     */
    fun layer(language: String, profile: FieldProfile, layer: Layer): LayerSpec {
        if (layer != Layer.LETTERS) return layer(profile, layer)
        if (profile != FieldProfile.TEXT) return layer(profile, layer)
        return when (KeyboardLanguages.normalize(language)) {
            KeyboardLanguages.JAPANESE -> LayerSpec(japaneseRows)
            KeyboardLanguages.KOREAN -> LayerSpec(koreanRows)
            else -> LayerSpec(lettersRows)
        }
    }

    /** Test/debug helper: finds a key by id in one layer. */
    fun key(layer: Layer, id: String): KeySpec? {
        for (row in this.layer(layer).rows) {
            for (key in row.keys) {
                if (key.id == id) return key
            }
        }
        return null
    }
}
