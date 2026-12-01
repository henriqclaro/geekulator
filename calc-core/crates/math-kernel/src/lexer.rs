use crate::error::{CalcError, SyntaxErrorKind};
use crate::limits::{tick_step, CancellationToken, EvalLimits};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum TokenKind {
    Number,
    Ident,
    Plus,
    Minus,
    Star,
    Slash,
    Caret,
    Angle,
    Bang,
    Percent,
    PerMille,
    SqrtPrefix,
    CbrtPrefix,
    Superscript,
    LParen,
    RParen,
    LBracket,
    RBracket,
    Semicolon,
    Comma,
    Equals,
    EqEq,
    Ne,
    Lt,
    Le,
    Gt,
    Ge,
    And,
    Or,
    Xor,
    Not,
    Pipe,
    Integral,
    Sum,
    Prod,
    Eof,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) struct Token {
    pub(crate) kind: TokenKind,
    pub(crate) byte_start: usize,
    pub(crate) byte_len: usize,
    pub(crate) char_start: usize,
    pub(crate) char_len: usize,
}

struct Scanner<'a> {
    src: &'a str,
    byte_pos: usize,
    char_pos: usize,
}

impl<'a> Scanner<'a> {
    fn new(src: &'a str) -> Self {
        Self {
            src,
            byte_pos: 0,
            char_pos: 0,
        }
    }

    fn peek(&self) -> Option<char> {
        self.src[self.byte_pos..].chars().next()
    }

    fn peek_second(&self) -> Option<char> {
        let mut chars = self.src[self.byte_pos..].chars();
        chars.next()?;
        chars.next()
    }

    fn bump(&mut self) -> Option<char> {
        let ch = self.peek()?;
        self.byte_pos += ch.len_utf8();
        self.char_pos += 1;
        Some(ch)
    }
}

fn is_ident_start(ch: char) -> bool {
    ch.is_ascii_alphabetic()
        || matches!(
            ch,
            '\u{03C0}' // π
                | '\u{03C4}' // τ
                | '\u{03C6}' // φ
                | '\u{03B8}' // θ
                | '\u{03B1}' // α
                | '\u{03B2}' // β
                | '\u{03B3}' // γ
                | '\u{03C3}' // σ
                | '\u{03BB}' // λ
                | '\u{03C9}' // ω
                | '\u{03C1}' // ρ
                | '\u{03B5}' // ε
                | '\u{03B7}' // η
                | '\u{03BA}' // κ
                | '\u{0394}' // Δ
                | '\u{0393}' // Γ
                | '\u{00B5}' // µ micro
                | '\u{03BC}' // μ greek mu
                | '\u{03A9}' // Ω ohm
                | '\u{0127}' // ħ hbar
                | '\u{00C5}' // Å angstrom
                | '\u{00B0}' // ° degree / °C / °F
        )
}

fn is_superscript_digit(ch: char) -> bool {
    matches!(
        ch,
        '⁰' | '¹' | '²' | '³' | '⁴' | '⁵' | '⁶' | '⁷' | '⁸' | '⁹'
    )
}

fn is_superscript_start(ch: char) -> bool {
    ch == '⁻' || is_superscript_digit(ch)
}

fn lex_superscript(scanner: &mut Scanner<'_>, start_char: usize) -> Result<TokenKind, CalcError> {
    if scanner.peek() == Some('⁻') {
        scanner.bump();
    }
    let mut digits = 0usize;
    while let Some(ch) = scanner.peek() {
        if is_superscript_digit(ch) {
            scanner.bump();
            digits += 1;
        } else {
            break;
        }
    }
    if digits == 0 {
        return Err(CalcError::Syntax {
            kind: SyntaxErrorKind::UnexpectedToken,
            position: start_char,
            length: 1,
        });
    }
    Ok(TokenKind::Superscript)
}

fn is_ident_continue(ch: char) -> bool {
    ch.is_ascii_alphanumeric() || ch == '_'
}

fn token_ends_value(kind: TokenKind) -> bool {
    matches!(
        kind,
        TokenKind::Number
            | TokenKind::Ident
            | TokenKind::RParen
            | TokenKind::RBracket
            | TokenKind::Bang
            | TokenKind::Percent
            | TokenKind::PerMille
            | TokenKind::Superscript
    )
}

pub(crate) fn tokenize(
    input: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<Vec<Token>, CalcError> {
    let mut scanner = Scanner::new(input);
    let mut tokens = Vec::new();
    let mut paren_depth = 0usize;
    let mut bracket_depth = 0usize;

    while let Some(ch) = scanner.peek() {
        if ch.is_whitespace() {
            scanner.bump();
            continue;
        }

        let byte_start = scanner.byte_pos;
        let char_start = scanner.char_pos;
        let prev_ends_value = tokens
            .last()
            .is_some_and(|t: &Token| token_ends_value(t.kind));
        let top_level = paren_depth == 0 && bracket_depth == 0;

        let kind = match ch {
            '+' => {
                scanner.bump();
                TokenKind::Plus
            }
            '-' | '\u{2212}' | '\u{2013}' => {
                scanner.bump();
                TokenKind::Minus
            }
            '*' => {
                scanner.bump();
                if scanner.peek() == Some('*') {
                    scanner.bump();
                    TokenKind::Caret
                } else {
                    TokenKind::Star
                }
            }
            '\u{00D7}' | '\u{00B7}' | '\u{22C5}' => {
                scanner.bump();
                TokenKind::Star
            }
            '/' | '\u{00F7}' | ':' => {
                scanner.bump();
                TokenKind::Slash
            }
            '^' => {
                scanner.bump();
                TokenKind::Caret
            }
            '!' => {
                scanner.bump();
                if scanner.peek() == Some('=') {
                    scanner.bump();
                    TokenKind::Ne
                } else {
                    TokenKind::Bang
                }
            }
            '%' => {
                scanner.bump();
                TokenKind::Percent
            }
            '\u{2030}' => {
                scanner.bump();
                TokenKind::PerMille
            }
            '\u{221A}' => {
                scanner.bump();
                TokenKind::SqrtPrefix
            }
            '\u{221B}' => {
                scanner.bump();
                TokenKind::CbrtPrefix
            }
            '(' | '{' => {
                scanner.bump();
                paren_depth = paren_depth.saturating_add(1);
                TokenKind::LParen
            }
            ')' | '}' => {
                scanner.bump();
                paren_depth = paren_depth.saturating_sub(1);
                TokenKind::RParen
            }
            '[' => {
                scanner.bump();
                bracket_depth = bracket_depth.saturating_add(1);
                TokenKind::LBracket
            }
            ']' => {
                scanner.bump();
                bracket_depth = bracket_depth.saturating_sub(1);
                TokenKind::RBracket
            }
            ';' => {
                scanner.bump();
                TokenKind::Semicolon
            }
            ',' => {
                if !prev_ends_value && matches!(scanner.peek_second(), Some('0'..='9')) {
                    lex_number(&mut scanner, char_start, top_level)?
                } else {
                    scanner.bump();
                    TokenKind::Comma
                }
            }
            '\u{2220}' => {
                scanner.bump();
                TokenKind::Angle
            }
            '=' => {
                scanner.bump();
                if scanner.peek() == Some('=') {
                    scanner.bump();
                    TokenKind::EqEq
                } else {
                    TokenKind::Equals
                }
            }
            '<' => {
                scanner.bump();
                match scanner.peek() {
                    Some('=') => {
                        scanner.bump();
                        TokenKind::Le
                    }
                    Some('>') => {
                        scanner.bump();
                        TokenKind::Ne
                    }
                    _ => TokenKind::Lt,
                }
            }
            '>' => {
                scanner.bump();
                if scanner.peek() == Some('=') {
                    scanner.bump();
                    TokenKind::Ge
                } else {
                    TokenKind::Gt
                }
            }
            '\u{2260}' => {
                scanner.bump();
                TokenKind::Ne
            }
            '\u{2264}' => {
                scanner.bump();
                TokenKind::Le
            }
            '\u{2265}' => {
                scanner.bump();
                TokenKind::Ge
            }
            '&' => {
                scanner.bump();
                if scanner.peek() == Some('&') {
                    scanner.bump();
                    TokenKind::And
                } else {
                    return Err(CalcError::Syntax {
                        kind: SyntaxErrorKind::UnexpectedToken,
                        position: char_start,
                        length: 1,
                    });
                }
            }
            '|' => {
                scanner.bump();
                if scanner.peek() == Some('|') {
                    scanner.bump();
                    TokenKind::Or
                } else {
                    TokenKind::Pipe
                }
            }
            '\u{2227}' => {
                scanner.bump();
                TokenKind::And
            }
            '\u{2228}' => {
                scanner.bump();
                TokenKind::Or
            }
            '\u{2295}' => {
                scanner.bump();
                TokenKind::Xor
            }
            '\u{00AC}' | '~' => {
                scanner.bump();
                TokenKind::Not
            }
            c if is_superscript_start(c) => lex_superscript(&mut scanner, char_start)?,
            '\u{222B}' => {
                scanner.bump();
                TokenKind::Integral
            }
            '\u{2211}' => {
                scanner.bump();
                TokenKind::Sum
            }
            '\u{220F}' => {
                scanner.bump();
                TokenKind::Prod
            }
            '0'..='9' | '.' => lex_number(&mut scanner, char_start, top_level)?,
            c if is_ident_start(c) => {
                scanner.bump();
                if c == '\u{00B0}' {
                    // `°C`, `°F`, and `°R` lex as a single unit token; standalone `°` is degree.
                    if matches!(scanner.peek(), Some('C' | 'F' | 'R')) {
                        scanner.bump();
                    }
                    TokenKind::Ident
                } else if matches!(c, '\u{00B5}' | '\u{03BC}') {
                    // Micro prefix `µm`, `µs`, `µg`, etc.
                    while let Some(next_ch) = scanner.peek() {
                        if is_ident_continue(next_ch) {
                            scanner.bump();
                        } else {
                            break;
                        }
                    }
                    TokenKind::Ident
                } else if !c.is_ascii_alphabetic() {
                    // Single-char Greek/symbol constants (π, τ, φ, Ω, ħ, Å) stand alone.
                    TokenKind::Ident
                } else {
                    while let Some(next_ch) = scanner.peek() {
                        if is_ident_continue(next_ch) {
                            scanner.bump();
                        } else {
                            break;
                        }
                    }
                    TokenKind::Ident
                }
            }
            _ => {
                return Err(CalcError::Syntax {
                    kind: SyntaxErrorKind::UnexpectedToken,
                    position: char_start,
                    length: 1,
                });
            }
        };

        tick_step(steps, limits, cancel)?;

        tokens.push(Token {
            kind,
            byte_start,
            byte_len: scanner.byte_pos - byte_start,
            char_start,
            char_len: scanner.char_pos - char_start,
        });
    }

    tick_step(steps, limits, cancel)?;
    tokens.push(Token {
        kind: TokenKind::Eof,
        byte_start: scanner.byte_pos,
        byte_len: 0,
        char_start: scanner.char_pos,
        char_len: 0,
    });

    Ok(tokens)
}

fn lex_number(
    scanner: &mut Scanner<'_>,
    char_start: usize,
    allow_trailing_comma: bool,
) -> Result<TokenKind, CalcError> {
    let mut int_digits = 0usize;
    while matches!(scanner.peek(), Some('0'..='9')) {
        scanner.bump();
        int_digits += 1;
    }

    let mut frac_digits = 0usize;
    let has_dot = scanner.peek() == Some('.');
    let has_decimal_comma = !has_dot
        && scanner.peek() == Some(',')
        && (matches!(scanner.peek_second(), Some('0'..='9'))
            || (allow_trailing_comma && scanner.peek_second().is_none()));

    if has_dot || has_decimal_comma {
        scanner.bump();
        while matches!(scanner.peek(), Some('0'..='9')) {
            scanner.bump();
            frac_digits += 1;
        }

        let extra_decimal_sep = scanner.peek() == Some('.')
            || (scanner.peek() == Some(',') && matches!(scanner.peek_second(), Some('0'..='9')));
        if extra_decimal_sep {
            while matches!(scanner.peek(), Some('0'..='9' | '.' | ',')) {
                scanner.bump();
            }
            return Err(CalcError::Syntax {
                kind: SyntaxErrorKind::InvalidNumber,
                position: char_start,
                length: scanner.char_pos - char_start,
            });
        }

        if int_digits == 0 && frac_digits == 0 {
            return Err(CalcError::Syntax {
                kind: SyntaxErrorKind::InvalidNumber,
                position: char_start,
                length: scanner.char_pos - char_start,
            });
        }
    }

    if matches!(scanner.peek(), Some('e' | 'E')) {
        scanner.bump();
        if matches!(scanner.peek(), Some('+' | '-')) {
            scanner.bump();
        }
        let mut exp_digits = 0usize;
        while matches!(scanner.peek(), Some('0'..='9')) {
            scanner.bump();
            exp_digits += 1;
        }
        if exp_digits == 0 {
            return Err(CalcError::Syntax {
                kind: SyntaxErrorKind::InvalidNumber,
                position: char_start,
                length: scanner.char_pos - char_start,
            });
        }
    }

    Ok(TokenKind::Number)
}
