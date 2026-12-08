package com.damanmikey.kairo.powerpack

/**
 * Lightweight, dependency-free JSON reader for IPC tool arguments and GitHub API payloads
 * so unit tests run identically on pure JVM without Android's stubbed org.json.
 */
internal class JsonObjectMap(private val entries: Map<String, Any?>) {
    fun has(key: String): Boolean = entries.containsKey(key) && entries[key] != null

    fun string(key: String): String? = when (val v = entries[key]) {
        null -> null
        is String -> v
        is Number, is Boolean -> v.toString()
        else -> null
    }

    fun int(key: String): Int? = when (val v = entries[key]) {
        is Number -> v.toInt()
        is String -> v.trim().removeSuffix("%").toDoubleOrNull()?.toInt()
        else -> null
    }

    fun float(key: String): Float? = when (val v = entries[key]) {
        is Number -> v.toFloat()
        is String -> v.trim().toFloatOrNull()
        else -> null
    }

    fun boolean(key: String): Boolean? = when (val v = entries[key]) {
        is Boolean -> v
        is String -> when (v.trim().lowercase()) {
            "true", "1", "yes" -> true
            "false", "0", "no" -> false
            else -> null
        }
        is Number -> v.toInt() != 0
        else -> null
    }

    fun array(key: String): List<Any?> = (entries[key] as? List<*>) ?: emptyList()

    fun obj(key: String): JsonObjectMap? = entries[key] as? JsonObjectMap

    fun isEmpty(): Boolean = entries.isEmpty()
}

internal object SimpleJson {
    fun parseObject(raw: String): JsonObjectMap {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return JsonObjectMap(emptyMap())
        val parser = Parser(trimmed)
        val value = parser.parseValue()
        parser.expectEnd()
        return value as? JsonObjectMap
            ?: throw IllegalArgumentException("Expected a JSON object.")
    }

    fun parseArray(raw: String): List<Any?> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val parser = Parser(trimmed)
        val value = parser.parseValue()
        parser.expectEnd()
        @Suppress("UNCHECKED_CAST")
        return value as? List<Any?>
            ?: throw IllegalArgumentException("Expected a JSON array.")
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= s.length) throw IllegalArgumentException("Unexpected end of JSON.")
            return when (val ch = s[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected token '$ch' at index $pos.")
            }
        }

        fun expectEnd() {
            skipWs()
            if (pos < s.length) {
                throw IllegalArgumentException("Unexpected trailing JSON content at index $pos.")
            }
        }

        private fun parseObject(): JsonObjectMap {
            pos++ // '{'
            skipWs()
            val map = LinkedHashMap<String, Any?>()
            if (pos < s.length && s[pos] == '}') {
                pos++
                return JsonObjectMap(map)
            }
            while (true) {
                skipWs()
                if (pos >= s.length || s[pos] != '"') {
                    throw IllegalArgumentException("Expected object key string at index $pos.")
                }
                val key = parseString()
                skipWs()
                if (pos >= s.length || s[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' after key '$key' at index $pos.")
                }
                pos++
                map[key] = parseValue()
                skipWs()
                if (pos >= s.length) throw IllegalArgumentException("Unterminated JSON object.")
                when (s[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return JsonObjectMap(map)
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at index $pos.")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            skipWs()
            val list = ArrayList<Any?>()
            if (pos < s.length && s[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWs()
                if (pos >= s.length) throw IllegalArgumentException("Unterminated JSON array.")
                when (s[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at index $pos.")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < s.length) {
                val ch = s[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= s.length) throw IllegalArgumentException("Unterminated escape sequence.")
                        val esc = s[pos++]
                        when (esc) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) {
                                    throw IllegalArgumentException("Invalid unicode escape at index $pos.")
                                }
                                val code = s.substring(pos, pos + 4).toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Invalid hex unicode escape.")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc'.")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string.")
        }

        private fun parseBoolean(): Boolean {
            return if (s.startsWith("true", pos)) {
                pos += 4
                true
            } else if (s.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                throw IllegalArgumentException("Invalid boolean literal at index $pos.")
            }
        }

        private fun parseNull(): Any? {
            if (!s.startsWith("null", pos)) {
                throw IllegalArgumentException("Invalid null literal at index $pos.")
            }
            pos += 4
            return null
        }

        private fun parseNumber(): Number {
            val start = pos
            if (s[pos] == '-') pos++
            if (pos >= s.length || !s[pos].isDigit()) {
                throw IllegalArgumentException("Invalid number at index $start.")
            }
            while (pos < s.length && s[pos].isDigit()) pos++
            var isFloating = false
            if (pos < s.length && s[pos] == '.') {
                isFloating = true
                pos++
                if (pos >= s.length || !s[pos].isDigit()) {
                    throw IllegalArgumentException("Invalid decimal number at index $start.")
                }
                while (pos < s.length && s[pos].isDigit()) pos++
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                isFloating = true
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                if (pos >= s.length || !s[pos].isDigit()) {
                    throw IllegalArgumentException("Invalid exponent at index $start.")
                }
                while (pos < s.length && s[pos].isDigit()) pos++
            }
            val token = s.substring(start, pos)
            return if (isFloating) {
                token.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid float '$token'.")
            } else {
                token.toLongOrNull() ?: token.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Invalid number '$token'.")
            }
        }

        private fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }
    }
}
