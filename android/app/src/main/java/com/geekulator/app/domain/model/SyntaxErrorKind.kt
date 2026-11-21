package com.geekulator.app.domain.model

enum class SyntaxErrorKind {
    UNEXPECTED_TOKEN,
    UNEXPECTED_EOF,
    UNCLOSED_PARENTHESIS,
    UNEXPECTED_CLOSING_PARENTHESIS,
    INVALID_NUMBER,
    TRAILING_OPERATOR,
}
