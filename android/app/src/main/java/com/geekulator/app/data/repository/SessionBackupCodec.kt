package com.geekulator.app.data.repository

import com.geekulator.app.domain.model.HistoryRecord

data class SessionBackupPayload(
    val sessionJson: String?,
    val history: List<HistoryRecord>?,
)

/**
 * Pure-Kotlin JSON backup codec for exporting/importing Geekulator sessions
 * (Rust `math-kernel` variables/functions/angle snapshot + Room calculation history).
 * Zero external JSON library dependencies so unit tests and R8 release builds behave identically.
 */
object SessionBackupCodec {

    fun encode(
        sessionJson: String?,
        history: List<HistoryRecord>,
    ): String {
        val sb = StringBuilder(512)
        sb.append("{\n")
        sb.append("  \"formatVersion\": 1,\n")
        sb.append("  \"sessionJson\": ")
        if (sessionJson != null) {
            sb.append(escapeJsonString(sessionJson))
        } else {
            sb.append("null")
        }
        sb.append(",\n")
        sb.append("  \"history\": [\n")
        history.forEachIndexed { idx, rec ->
            sb.append("    {")
            sb.append("\"expression\": ").append(escapeJsonString(rec.expression)).append(", ")
            sb.append("\"resultDisplay\": ").append(escapeJsonString(rec.resultDisplay)).append(", ")
            sb.append("\"timestampMs\": ").append(rec.timestampMs).append(", ")
            sb.append("\"isPinned\": ").append(rec.isPinned)
            sb.append("}")
            if (idx < history.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ]\n")
        sb.append("}")
        return sb.toString()
    }

    fun decode(raw: String): SessionBackupPayload? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null

        val parsed = try {
            SimpleJsonParser(trimmed).parseValue() as? Map<*, *>
        } catch (_: Exception) {
            null
        } ?: return null

        // Support importing a raw math-kernel SessionSnapshot JSON directly too
        if (parsed.containsKey("angle_mode") && !parsed.containsKey("sessionJson")) {
            return SessionBackupPayload(sessionJson = trimmed, history = null)
        }

        val sessionJson = parsed["sessionJson"] as? String
        val rawHistory = parsed["history"] as? List<*>
        val history = rawHistory?.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val expr = obj["expression"] as? String ?: return@mapNotNull null
            val result = obj["resultDisplay"] as? String ?: return@mapNotNull null
            val ts = (obj["timestampMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
            val pinned = (obj["isPinned"] as? Boolean) ?: false
            HistoryRecord(
                id = 0L,
                expression = expr,
                resultDisplay = result,
                timestampMs = ts,
                isPinned = pinned,
            )
        }

        if (sessionJson == null && history == null) return null
        return SessionBackupPayload(sessionJson = sessionJson, history = history)
    }

    private fun escapeJsonString(s: String): String {
        val sb = StringBuilder(s.length + 8)
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u%04x".format(ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private class SimpleJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) error("Unexpected EOF")
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> error("Unexpected char '${src[pos]}' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            skipWhitespace()
            val map = LinkedHashMap<String, Any?>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                if (pos >= src.length || src[pos] != ':') error("Expected ':'")
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos >= src.length) error("Unterminated object")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> error("Expected ',' or '}'")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            skipWhitespace()
            val list = ArrayList<Any?>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (pos >= src.length) error("Unterminated array")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected ',' or ']'")
                }
            }
        }

        private fun parseString(): String {
            if (pos >= src.length || src[pos] != '"') error("Expected '\"'")
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) error("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) error("Invalid unicode escape")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> error("Invalid escape '\\$esc'")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            error("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && src[pos].isDigit()) pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            val token = src.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }

        private fun parseLiteral(expected: String, result: Any?): Any? {
            if (!src.startsWith(expected, pos)) error("Expected $expected")
            pos += expected.length
            return result
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}
