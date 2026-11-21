use crate::error::{CalcError, ResourceLimitKind, SyntaxErrorKind};
use crate::lexer::{Token, TokenKind};
use crate::limits::{tick_step, CancellationToken, EvalLimits};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ParseMode {
    Strict,
    LivePreview,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum UnaryOp {
    Plus,
    Neg,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum BinOp {
    Add,
    Sub,
    Mul,
    Div,
    Pow,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub(crate) enum Expr {
    Number {
        byte_start: usize,
        byte_len: usize,
    },
    Unary {
        op: UnaryOp,
        rhs: Box<Expr>,
    },
    Binary {
        op: BinOp,
        lhs: Box<Expr>,
        rhs: Box<Expr>,
    },
}

struct ParsedExpr {
    expr: Expr,
    height: usize,
    ended_with_rparen: bool,
}

struct Parser<'a> {
    tokens: &'a [Token],
    pos: usize,
    mode: ParseMode,
    limits: &'a EvalLimits,
    cancel: &'a CancellationToken,
    steps: &'a mut usize,
}

pub(crate) fn parse(
    tokens: &[Token],
    mode: ParseMode,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<Expr, CalcError> {
    if tokens.is_empty() || tokens[0].kind == TokenKind::Eof {
        return Err(CalcError::EmptyInput);
    }

    let mut parser = Parser {
        tokens,
        pos: 0,
        mode,
        limits,
        cancel,
        steps,
    };

    let parsed = parser.parse_expr(0, 0, None)?;
    let next = parser.peek();
    match next.kind {
        TokenKind::Eof => Ok(parsed.expr),
        TokenKind::RParen => Err(CalcError::Syntax {
            kind: SyntaxErrorKind::UnexpectedClosingParenthesis,
            position: next.char_start,
            length: next.char_len,
        }),
        _ => Err(CalcError::Syntax {
            kind: SyntaxErrorKind::UnexpectedToken,
            position: next.char_start,
            length: next.char_len,
        }),
    }
}

impl<'a> Parser<'a> {
    fn peek(&self) -> Token {
        self.tokens[self.pos]
    }

    fn advance(&mut self) -> Token {
        let tok = self.tokens[self.pos];
        if self.pos + 1 < self.tokens.len() {
            self.pos += 1;
        }
        tok
    }

    fn check_depth(&self, depth: usize) -> Result<(), CalcError> {
        if depth > self.limits.max_ast_depth {
            Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::AstDepth,
            })
        } else {
            Ok(())
        }
    }

    fn parse_expr(
        &mut self,
        min_bp: u8,
        call_depth: usize,
        open_paren: Option<Token>,
    ) -> Result<ParsedExpr, CalcError> {
        self.check_depth(call_depth)?;
        tick_step(self.steps, self.limits, self.cancel)?;

        let mut lhs = self.parse_nud(call_depth, open_paren)?;

        loop {
            tick_step(self.steps, self.limits, self.cancel)?;
            let next = self.peek();

            let (op, l_bp, r_bp, explicit_tok) = match next.kind {
                TokenKind::Plus => (BinOp::Add, 10, 11, Some(next)),
                TokenKind::Minus => (BinOp::Sub, 10, 11, Some(next)),
                TokenKind::Star => (BinOp::Mul, 20, 21, Some(next)),
                TokenKind::Slash => (BinOp::Div, 20, 21, Some(next)),
                TokenKind::Caret => (BinOp::Pow, 41, 40, Some(next)),
                TokenKind::LParen => (BinOp::Mul, 20, 21, None),
                TokenKind::Number if lhs.ended_with_rparen => (BinOp::Mul, 20, 21, None),
                _ => break,
            };

            if l_bp < min_bp {
                break;
            }

            if let Some(op_tok) = explicit_tok {
                self.advance();
                if self.peek().kind == TokenKind::Eof {
                    return Err(CalcError::Syntax {
                        kind: SyntaxErrorKind::TrailingOperator,
                        position: op_tok.char_start,
                        length: op_tok.char_len,
                    });
                }
            }

            let rhs = self.parse_expr(r_bp, call_depth + 1, open_paren)?;
            let height = 1usize.saturating_add(lhs.height.max(rhs.height));
            self.check_depth(height)?;

            let ended_with_rparen = rhs.ended_with_rparen;
            lhs = ParsedExpr {
                expr: Expr::Binary {
                    op,
                    lhs: Box::new(lhs.expr),
                    rhs: Box::new(rhs.expr),
                },
                height,
                ended_with_rparen,
            };
        }

        Ok(lhs)
    }

    fn parse_nud(
        &mut self,
        call_depth: usize,
        open_paren: Option<Token>,
    ) -> Result<ParsedExpr, CalcError> {
        self.check_depth(call_depth)?;
        let tok = self.peek();

        match tok.kind {
            TokenKind::Number => {
                self.advance();
                Ok(ParsedExpr {
                    expr: Expr::Number {
                        byte_start: tok.byte_start,
                        byte_len: tok.byte_len,
                    },
                    height: 1,
                    ended_with_rparen: false,
                })
            }
            TokenKind::LParen => {
                let lparen = self.advance();
                let next_depth = call_depth + 1;
                self.check_depth(next_depth)?;

                let after = self.peek();
                if after.kind == TokenKind::Eof {
                    return Err(CalcError::Syntax {
                        kind: SyntaxErrorKind::UnexpectedEof,
                        position: after.char_start,
                        length: 0,
                    });
                }
                if after.kind == TokenKind::RParen {
                    return Err(CalcError::Syntax {
                        kind: SyntaxErrorKind::UnexpectedToken,
                        position: after.char_start,
                        length: after.char_len,
                    });
                }

                let mut inner = self.parse_expr(0, next_depth, Some(lparen))?;
                let close = self.peek();
                match close.kind {
                    TokenKind::RParen => {
                        self.advance();
                        inner.ended_with_rparen = true;
                        Ok(inner)
                    }
                    TokenKind::Eof => match self.mode {
                        ParseMode::Strict => Err(CalcError::Syntax {
                            kind: SyntaxErrorKind::UnclosedParenthesis,
                            position: lparen.char_start,
                            length: lparen.char_len,
                        }),
                        ParseMode::LivePreview => {
                            inner.ended_with_rparen = true;
                            Ok(inner)
                        }
                    },
                    _ => Err(CalcError::Syntax {
                        kind: SyntaxErrorKind::UnexpectedToken,
                        position: close.char_start,
                        length: close.char_len,
                    }),
                }
            }
            TokenKind::Plus | TokenKind::Minus => {
                let op_tok = self.advance();
                let next_depth = call_depth + 1;
                self.check_depth(next_depth)?;

                if self.peek().kind == TokenKind::Eof {
                    return Err(CalcError::Syntax {
                        kind: SyntaxErrorKind::TrailingOperator,
                        position: op_tok.char_start,
                        length: op_tok.char_len,
                    });
                }

                let rhs = self.parse_expr(30, next_depth, open_paren)?;
                let height = 1usize.saturating_add(rhs.height);
                self.check_depth(height)?;

                let op = if op_tok.kind == TokenKind::Plus {
                    UnaryOp::Plus
                } else {
                    UnaryOp::Neg
                };
                let ended_with_rparen = rhs.ended_with_rparen;
                Ok(ParsedExpr {
                    expr: Expr::Unary {
                        op,
                        rhs: Box::new(rhs.expr),
                    },
                    height,
                    ended_with_rparen,
                })
            }
            TokenKind::RParen => {
                if open_paren.is_none() {
                    Err(CalcError::Syntax {
                        kind: SyntaxErrorKind::UnexpectedClosingParenthesis,
                        position: tok.char_start,
                        length: tok.char_len,
                    })
                } else {
                    Err(CalcError::Syntax {
                        kind: SyntaxErrorKind::UnexpectedToken,
                        position: tok.char_start,
                        length: tok.char_len,
                    })
                }
            }
            TokenKind::Star | TokenKind::Slash | TokenKind::Caret => Err(CalcError::Syntax {
                kind: SyntaxErrorKind::UnexpectedToken,
                position: tok.char_start,
                length: tok.char_len,
            }),
            TokenKind::Eof => Err(CalcError::Syntax {
                kind: SyntaxErrorKind::UnexpectedEof,
                position: tok.char_start,
                length: 0,
            }),
        }
    }
}
