use crate::error::{CalcError, SyntaxErrorKind};
use crate::limits::{tick_step, CancellationToken, EvalLimits};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum TokenKind {
    Number,
    Plus,
    Minus,
    Star,
    Slash,
    Caret,
    LParen,
    RParen,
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

    fn bump(&mut self) -> Option<char> {
        let ch = self.peek()?;
        self.byte_pos += ch.len_utf8();
        self.char_pos += 1;
        Some(ch)
    }
}

pub(crate) fn tokenize(
    input: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<Vec<Token>, CalcError> {
    let mut scanner = Scanner::new(input);
    let mut tokens = Vec::new();

    while let Some(ch) = scanner.peek() {
        if ch.is_whitespace() {
            scanner.bump();
            continue;
        }

        let byte_start = scanner.byte_pos;
        let char_start = scanner.char_pos;

        let kind = match ch {
            '+' => {
                scanner.bump();
                TokenKind::Plus
            }
            '-' | '\u{2212}' => {
                scanner.bump();
                TokenKind::Minus
            }
            '*' | '\u{00D7}' => {
                scanner.bump();
                TokenKind::Star
            }
            '/' | '\u{00F7}' => {
                scanner.bump();
                TokenKind::Slash
            }
            '^' => {
                scanner.bump();
                TokenKind::Caret
            }
            '(' => {
                scanner.bump();
                TokenKind::LParen
            }
            ')' => {
                scanner.bump();
                TokenKind::RParen
            }
            '0'..='9' | '.' => lex_number(&mut scanner, char_start)?,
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

fn lex_number(scanner: &mut Scanner<'_>, char_start: usize) -> Result<TokenKind, CalcError> {
    let mut int_digits = 0usize;
    while matches!(scanner.peek(), Some('0'..='9')) {
        scanner.bump();
        int_digits += 1;
    }

    let mut frac_digits = 0usize;
    if scanner.peek() == Some('.') {
        scanner.bump();
        while matches!(scanner.peek(), Some('0'..='9')) {
            scanner.bump();
            frac_digits += 1;
        }

        if scanner.peek() == Some('.') {
            while matches!(scanner.peek(), Some('0'..='9' | '.')) {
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
