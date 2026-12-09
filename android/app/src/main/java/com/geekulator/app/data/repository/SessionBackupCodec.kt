package com.geekulator.app.data.repository

import com.geekulator.app.domain.model.AppFontFamily
import com.geekulator.app.domain.model.AppLanguageMode
import com.geekulator.app.domain.model.CalculatorFeature
import com.geekulator.app.domain.model.DisplayPrecisionConfig
import com.geekulator.app.domain.model.HapticStyle
import com.geekulator.app.domain.model.HistoryRecord
import com.geekulator.app.domain.model.KeyColorLayout
import com.geekulator.app.domain.model.MotionBounceMode
import com.geekulator.app.domain.model.MultiplicationSignStyle
import com.geekulator.app.domain.model.NumberFormatStyle
import com.geekulator.app.domain.model.PaletteStyle
import com.geekulator.app.domain.model.PercentageMode
import com.geekulator.app.domain.model.ThemeAppearanceMode
import com.geekulator.app.domain.model.ThemeContrastLevel
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.features.calculator.KeypadContext

data class SessionBackupPayload(
    val sessionJson: String?,
    val history: List<HistoryRecord>?,
    val themePreferences: UserThemePreferences? = null,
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
        themePreferences: UserThemePreferences? = null,
    ): String {
        val sb = StringBuilder(768)
        sb.append("{\n")
        sb.append("  \"formatVersion\": ").append(if (themePreferences != null) 2 else 1).append(",\n")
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
        sb.append("  ]")
        if (themePreferences != null) {
            sb.append(",\n")
            sb.append("  \"themePreferences\": ")
            appendThemePreferencesJson(sb, themePreferences)
            sb.append("\n")
        } else {
            sb.append("\n")
        }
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

        val themePrefs = (parsed["themePreferences"] as? Map<*, *>)?.let(::decodeThemePreferences)

        if (sessionJson == null && history == null && themePrefs == null) return null
        return SessionBackupPayload(
            sessionJson = sessionJson,
            history = history,
            themePreferences = themePrefs,
        )
    }

    private fun appendThemePreferencesJson(sb: StringBuilder, p: UserThemePreferences) {
        sb.append("{\n")
        sb.append("    \"paletteMode\": ").append(escapeJsonString(p.paletteMode.name)).append(",\n")
        sb.append("    \"paletteStyle\": ").append(escapeJsonString(p.paletteStyle.name)).append(",\n")
        sb.append("    \"customSeedHue\": ").append(p.customSeedHue).append(",\n")
        sb.append("    \"customSeedChroma\": ").append(p.customSeedChroma).append(",\n")
        sb.append("    \"keyColorLayout\": ").append(escapeJsonString(p.keyColorLayout.name)).append(",\n")
        sb.append("    \"appearanceMode\": ").append(escapeJsonString(p.appearanceMode.name)).append(",\n")
        sb.append("    \"amoledBlack\": ").append(p.amoledBlack).append(",\n")
        sb.append("    \"contrastLevel\": ").append(escapeJsonString(p.contrastLevel.name)).append(",\n")
        sb.append("    \"surfaceTintStrength\": ").append(p.surfaceTintStrength).append(",\n")
        sb.append("    \"classicDestructiveColors\": ").append(p.classicDestructiveColors).append(",\n")
        sb.append("    \"cornerRoundness\": ").append(p.cornerRoundness).append(",\n")
        sb.append("    \"motionBounceMode\": ").append(escapeJsonString(p.motionBounceMode.name)).append(",\n")
        sb.append("    \"showKeyBorders\": ").append(p.showKeyBorders).append(",\n")
        sb.append("    \"hapticsEnabled\": ").append(p.hapticsEnabled).append(",\n")
        sb.append("    \"hapticStyle\": ").append(escapeJsonString(p.hapticStyle.name)).append(",\n")
        sb.append("    \"neighborRippleEnabled\": ").append(p.neighborRippleEnabled).append(",\n")
        sb.append("    \"showUndoRedoButtons\": ").append(p.showUndoRedoButtons).append(",\n")
        sb.append("    \"showCopyPasteButtons\": ").append(p.showCopyPasteButtons).append(",\n")
        sb.append("    \"showFormulaLatexCopyButton\": ").append(p.showFormulaLatexCopyButton).append(",\n")
        sb.append("    \"prefillGraphExamples\": ").append(p.prefillGraphExamples).append(",\n")
        sb.append("    \"adaptAppIconToTheme\": ").append(p.adaptAppIconToTheme).append(",\n")
        sb.append("    \"useLatexFontForFormulas\": ").append(p.useLatexFontForFormulas).append(",\n")
        val portableFont = if (p.fontFamily == AppFontFamily.CUSTOM) AppFontFamily.INTER else p.fontFamily
        sb.append("    \"fontFamily\": ").append(escapeJsonString(portableFont.name)).append(",\n")
        sb.append("    \"languageMode\": ").append(escapeJsonString(p.languageMode.name)).append(",\n")
        sb.append("    \"numberFormatStyle\": ").append(escapeJsonString(p.numberFormatStyle.name)).append(",\n")
        sb.append("    \"multiplicationSignStyle\": ").append(escapeJsonString(p.multiplicationSignStyle.name)).append(",\n")
        sb.append("    \"percentageMode\": ").append(escapeJsonString(p.percentageMode.name)).append(",\n")
        sb.append("    \"displayPrecision\": ").append(escapeJsonString(p.displayPrecision.toStorageString())).append(",\n")
        sb.append("    \"keepScreenOn\": ").append(p.keepScreenOn).append(",\n")
        sb.append("    \"tabOrder\": [")
        sb.append(p.tabOrder.joinToString(", ") { escapeJsonString(it.name) })
        sb.append("],\n")
        sb.append("    \"disabledTabs\": [")
        sb.append(p.disabledTabs.joinToString(", ") { escapeJsonString(it.name) })
        sb.append("],\n")
        sb.append("    \"keypadModeOrder\": [")
        sb.append(p.keypadModeOrder.joinToString(", ") { escapeJsonString(it.name) })
        sb.append("],\n")
        sb.append("    \"disabledKeypadModes\": [")
        sb.append(p.disabledKeypadModes.joinToString(", ") { escapeJsonString(it.name) })
        sb.append("]\n")
        sb.append("  }")
    }

    private fun decodeThemePreferences(obj: Map<*, *>): UserThemePreferences {
        val defaults = UserThemePreferences()
        fun <T : Enum<T>> enumOrDefault(key: String, entries: List<T>, fallback: T): T {
            val raw = obj[key] as? String ?: return fallback
            return entries.firstOrNull { it.name == raw } ?: fallback
        }
        fun boolOrDefault(key: String, fallback: Boolean): Boolean =
            (obj[key] as? Boolean) ?: fallback
        fun floatOrDefault(key: String, fallback: Float): Float =
            (obj[key] as? Number)?.toFloat() ?: fallback
        fun <T : Enum<T>> enumListOrDefault(key: String, entries: List<T>, fallback: List<T>): List<T> {
            val list = obj[key] as? List<*> ?: return fallback
            val mapped = list.mapNotNull { raw ->
                (raw as? String)?.let { name -> entries.firstOrNull { it.name == name } }
            }
            return mapped.ifEmpty { fallback }
        }
        fun <T : Enum<T>> enumSetOrDefault(key: String, entries: List<T>, fallback: Set<T>): Set<T> {
            val list = obj[key] as? List<*> ?: return fallback
            return list.mapNotNull { raw ->
                (raw as? String)?.let { name -> entries.firstOrNull { it.name == name } }
            }.toSet()
        }

        val parsedFont = enumOrDefault("fontFamily", AppFontFamily.entries, defaults.fontFamily)
        return UserThemePreferences(
            paletteMode = enumOrDefault("paletteMode", ThemePaletteMode.entries, defaults.paletteMode),
            paletteStyle = enumOrDefault("paletteStyle", PaletteStyle.entries, defaults.paletteStyle),
            customSeedHue = floatOrDefault("customSeedHue", defaults.customSeedHue).coerceIn(0f, 360f),
            customSeedChroma = floatOrDefault("customSeedChroma", defaults.customSeedChroma).coerceIn(0.25f, 1.0f),
            keyColorLayout = enumOrDefault("keyColorLayout", KeyColorLayout.entries, defaults.keyColorLayout),
            appearanceMode = enumOrDefault("appearanceMode", ThemeAppearanceMode.entries, defaults.appearanceMode),
            amoledBlack = boolOrDefault("amoledBlack", defaults.amoledBlack),
            contrastLevel = enumOrDefault("contrastLevel", ThemeContrastLevel.entries, defaults.contrastLevel),
            surfaceTintStrength = floatOrDefault("surfaceTintStrength", defaults.surfaceTintStrength).coerceIn(0f, 1f),
            classicDestructiveColors = boolOrDefault("classicDestructiveColors", defaults.classicDestructiveColors),
            cornerRoundness = floatOrDefault("cornerRoundness", defaults.cornerRoundness).coerceIn(0.20f, 1.00f),
            motionBounceMode = enumOrDefault("motionBounceMode", MotionBounceMode.entries, defaults.motionBounceMode),
            showKeyBorders = boolOrDefault("showKeyBorders", defaults.showKeyBorders),
            hapticsEnabled = boolOrDefault("hapticsEnabled", defaults.hapticsEnabled),
            hapticStyle = enumOrDefault("hapticStyle", HapticStyle.entries, defaults.hapticStyle),
            neighborRippleEnabled = boolOrDefault("neighborRippleEnabled", defaults.neighborRippleEnabled),
            showUndoRedoButtons = boolOrDefault("showUndoRedoButtons", defaults.showUndoRedoButtons),
            showCopyPasteButtons = boolOrDefault("showCopyPasteButtons", defaults.showCopyPasteButtons),
            showFormulaLatexCopyButton = boolOrDefault("showFormulaLatexCopyButton", defaults.showFormulaLatexCopyButton),
            prefillGraphExamples = boolOrDefault("prefillGraphExamples", defaults.prefillGraphExamples),
            adaptAppIconToTheme = boolOrDefault("adaptAppIconToTheme", defaults.adaptAppIconToTheme),
            useLatexFontForFormulas = boolOrDefault("useLatexFontForFormulas", defaults.useLatexFontForFormulas),
            fontFamily = if (parsedFont == AppFontFamily.CUSTOM) AppFontFamily.INTER else parsedFont,
            languageMode = enumOrDefault("languageMode", AppLanguageMode.entries, defaults.languageMode),
            numberFormatStyle = enumOrDefault("numberFormatStyle", NumberFormatStyle.entries, defaults.numberFormatStyle),
            multiplicationSignStyle = enumOrDefault("multiplicationSignStyle", MultiplicationSignStyle.entries, defaults.multiplicationSignStyle),
            percentageMode = enumOrDefault("percentageMode", PercentageMode.entries, defaults.percentageMode),
            displayPrecision = DisplayPrecisionConfig.fromStorageString(obj["displayPrecision"] as? String),
            keepScreenOn = boolOrDefault("keepScreenOn", defaults.keepScreenOn),
            tabOrder = enumListOrDefault("tabOrder", CalculatorFeature.entries, defaults.tabOrder),
            disabledTabs = enumSetOrDefault("disabledTabs", CalculatorFeature.entries, defaults.disabledTabs),
            keypadModeOrder = enumListOrDefault("keypadModeOrder", KeypadContext.entries, defaults.keypadModeOrder),
            disabledKeypadModes = enumSetOrDefault("disabledKeypadModes", KeypadContext.entries, defaults.disabledKeypadModes),
        )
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
