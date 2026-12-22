package com.mechboard.pack

/** Small, strict JSON parser and writer. No Android imports, so it is JVM-testable. */
class JsonParseException(message: String) : Exception(message)

object Json {
    private const val MAX_DEPTH = 24

    fun parse(text: String): Any? {
        val parser = Parser(text)
        val value = parser.parseValue(0)
        parser.skipWhitespace()
        if (!parser.atEnd()) throw JsonParseException("Extra data after JSON value")
        return value
    }

    /** Serializes maps, lists, strings, numbers, booleans and null. */
    fun write(value: Any?): String {
        val out = StringBuilder()
        writeValue(out, value)
        return out.toString()
    }

    private fun writeValue(out: StringBuilder, value: Any?) {
        when (value) {
            null -> out.append("null")
            is String -> writeString(out, value)
            is Boolean -> out.append(if (value) "true" else "false")
            is Int -> out.append(value)
            is Long -> out.append(value)
            is Float -> {
                if (value.isFinite()) out.append(value.toString()) else out.append("null")
            }
            is Double -> {
                if (value.isFinite()) out.append(value.toString()) else out.append("null")
            }
            is Map<*, *> -> {
                out.append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) out.append(',')
                    first = false
                    writeString(out, k.toString())
                    out.append(':')
                    writeValue(out, v)
                }
                out.append('}')
            }
            is Iterable<*> -> {
                out.append('[')
                var first = true
                for (item in value) {
                    if (!first) out.append(',')
                    first = false
                    writeValue(out, item)
                }
                out.append(']')
            }
            else -> writeString(out, value.toString())
        }
    }

    private fun writeString(out: StringBuilder, s: String) {
        out.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch < ' ') out.append(String.format("\\u%04x", ch.code)) else out.append(ch)
            }
        }
        out.append('"')
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun atEnd(): Boolean = pos >= s.length

        fun skipWhitespace() {
            while (pos < s.length && (s[pos] == ' ' || s[pos] == '\t' || s[pos] == '\n' || s[pos] == '\r')) pos++
        }

        fun parseValue(depth: Int): Any? {
            if (depth > MAX_DEPTH) throw JsonParseException("JSON is nested too deep")
            skipWhitespace()
            if (atEnd()) throw JsonParseException("Unexpected end of JSON")
            return when (val c = s[pos]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                else -> if (c == '-' || c in '0'..'9') parseNumber() else throw JsonParseException("Unexpected character '$c'")
            }
        }

        private fun parseLiteral(word: String, value: Any?): Any? {
            if (!s.startsWith(word, pos)) throw JsonParseException("Bad JSON literal")
            pos += word.length
            return value
        }

        private fun parseObject(depth: Int): Map<String, Any?> {
            pos++ // {
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (peek() != '"') throw JsonParseException("Object key must be a string")
                val key = parseString()
                skipWhitespace()
                if (peek() != ':') throw JsonParseException("Missing ':' after object key")
                pos++
                val value = parseValue(depth)
                if (map.containsKey(key)) throw JsonParseException("Duplicate key \"$key\"")
                map[key] = value
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw JsonParseException("Expected ',' or '}'")
                }
            }
        }

        private fun parseArray(depth: Int): List<Any?> {
            pos++ // [
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue(depth))
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw JsonParseException("Expected ',' or ']'")
                }
            }
        }

        private fun parseString(): String {
            pos++ // opening quote
            val out = StringBuilder()
            while (true) {
                if (atEnd()) throw JsonParseException("Unterminated string")
                val c = s[pos++]
                when {
                    c == '"' -> return out.toString()
                    c == '\\' -> {
                        if (atEnd()) throw JsonParseException("Bad escape")
                        when (val e = s[pos++]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) throw JsonParseException("Bad unicode escape")
                                val hex = s.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16) ?: throw JsonParseException("Bad unicode escape")
                                out.append(code.toChar())
                                pos += 4
                            }
                            else -> throw JsonParseException("Bad escape \\$e")
                        }
                    }
                    c < ' ' -> throw JsonParseException("Control character in string")
                    else -> out.append(c)
                }
            }
        }

        private fun parseNumber(): Double {
            val start = pos
            if (peek() == '-') pos++
            while (pos < s.length && s[pos] in '0'..'9') pos++
            if (peek() == '.') {
                pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            if (peek() == 'e' || peek() == 'E') {
                pos++
                if (peek() == '+' || peek() == '-') pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            val raw = s.substring(start, pos)
            return raw.toDoubleOrNull() ?: throw JsonParseException("Bad number \"$raw\"")
        }

        private fun peek(): Char = if (pos < s.length) s[pos] else '\u0000'
    }
}
