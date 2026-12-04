package com.geekulator.app.domain.model

data class SessionVariable(
    val name: String,
    val displayValue: String,
)

data class SessionFunction(
    val name: String,
    val params: List<String>,
    val body: String,
) {
    val signature: String
        get() = "$name(${params.joinToString("; ")}) = $body"

    val callTemplate: String
        get() = "$name(${params.joinToString("; ") { "[$it]" }})"
}

data class HistoryRecord(
    val id: Long = 0L,
    val expression: String,
    val resultDisplay: String,
    val timestampMs: Long = 0L,
    val isPinned: Boolean = false,
)

enum class ResultDisclosureMode {
    DEFAULT,
    SCIENTIFIC,
    ENGINEERING,
    PRIME_FACTORS,
    ROUND,
    CEIL,
    FLOOR,
    POLAR,
    MODULUS,
}
