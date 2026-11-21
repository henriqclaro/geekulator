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
    Sqrt,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum PostfixOp {
    Factorial,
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
    Ident {
        byte_start: usize,
        byte_len: usize,
    },
    Unary {
        op: UnaryOp,
        rhs: Box<Expr>,
    },
    Postfix {
        op: PostfixOp,
        lhs: Box<Expr>,
    },
    Binary {
        op: BinOp,
        lhs: Box<Expr>,
        rhs: Box<Expr>,
        implicit: bool,
    },
    Convert {
        lhs: Box<Expr>,
        rhs: Box<Expr>,
        rhs_src: String,
    },
    Call {
        name_start: usize,
        name_len: usize,
        args: Vec<Expr>,
    },
    List(Vec<Expr>),
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub(crate) enum Stmt {
    Expr(Expr),
    AssignVar {
        name: String,
        value: Expr,
    },
    DefineFunc {
        name: String,
        params: Vec<String>,
        body: Expr,
        body_src: String,
    },
}

struct ParsedExpr {
    expr: Expr,
    height: usize,
    ended_with_rparen: bool,
    is_plain_number: bool,
}

struct Parser<'a> {
    src: &'a str,
    tokens: &'a [Token],
    pos: usize,
    mode: ParseMode,
    limits: &'a EvalLimits,
    cancel: &'a CancellationToken,
    steps: &'a mut usize,
}

pub(crate) fn parse_stmt(
    src: &str,
    tokens: &[Token],
    mode: ParseMode,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<Stmt, CalcError> {
    if tokens.is_empty() || tokens[0].kind == TokenKind::Eof {
        return Err(CalcError::EmptyInput);
    }

    // Check top-level variable assignment: `name = expr`
    if tokens.len() >= 2
        && tokens[0].kind == TokenKind::Ident
        && tokens[1].kind == TokenKind::Equals
    {
        let name = slice_token(src, tokens[0]).to_string();
        if tokens[2].kind == TokenKind::Eof {
            return Err(CalcError::Syntax {
                kind: SyntaxErrorKind::TrailingOperator,
                position: tokens[1].char_start,
                length: tokens[1].char_len,
            });
        }
        let mut parser = Parser {
            src,
            tokens,
            pos: 2,
            mode,
            limits,
            cancel,
            steps,
        };
        let value = parser.parse_root_expr()?;
        return Ok(Stmt::AssignVar { name, value });
    }

    // Check top-level function definition: `name(p1; p2) = expr`
    if let Some((name, params, eq_idx)) = detect_func_def_header(src, tokens) {
        let eq_tok = tokens[eq_idx];
        let body_start_idx = eq_idx + 1;
        if tokens[body_start_idx].kind == TokenKind::Eof {
            return Err(CalcError::Syntax {
                kind: SyntaxErrorKind::TrailingOperator,
                position: eq_tok.char_start,
                length: eq_tok.char_len,
            });
        }
        let body_byte_start = tokens[body_start_idx].byte_start;
        let body_src = src[body_byte_start..].trim().to_string();
        let mut parser = Parser {
            src,
            tokens,
            pos: body_start_idx,
            mode,
            limits,
            cancel,
            steps,
        };
        let body = parser.parse_root_expr()?;
        return Ok(Stmt::DefineFunc {
            name,
            params,
            body,
            body_src,
        });
    }

    let mut parser = Parser {
        src,
        tokens,
        pos: 0,
        mode,
        limits,
        cancel,
        steps,
    };
    Ok(Stmt::Expr(parser.parse_root_expr()?))
}

pub(crate) fn parse_expr_only(
    src: &str,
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
        src,
        tokens,
        pos: 0,
        mode,
        limits,
        cancel,
        steps,
    };
    parser.parse_root_expr()
}

fn slice_token(src: &str, tok: Token) -> &str {
    &src[tok.byte_start..(tok.byte_start + tok.byte_len)]
}

fn is_convert_keyword(src: &str, tok: Token) -> bool {
    tok.kind == TokenKind::Ident && matches!(slice_token(src, tok), "to" | "in")
}

fn detect_func_def_header(src: &str, tokens: &[Token]) -> Option<(String, Vec<String>, usize)> {
    if tokens.len() < 4 || tokens[0].kind != TokenKind::Ident || tokens[1].kind != TokenKind::LParen
    {
        return None;
    }

    let mut idx = 2usize;
    let mut params = Vec::new();
    if tokens[idx].kind != TokenKind::RParen {
        loop {
            if tokens.get(idx)?.kind != TokenKind::Ident {
                return None;
            }
            params.push(slice_token(src, tokens[idx]).to_string());
            idx += 1;
            match tokens.get(idx)?.kind {
                TokenKind::Semicolon | TokenKind::Comma => {
                    idx += 1;
                }
                TokenKind::RParen => break,
                _ => return None,
            }
        }
    }
    idx += 1;
    if tokens.get(idx)?.kind == TokenKind::Equals {
        let name = slice_token(src, tokens[0]).to_string();
        Some((name, params, idx))
    } else {
        None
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

    fn parse_root_expr(&mut self) -> Result<Expr, CalcError> {
        let parsed = self.parse_expr(0, 0, None)?;
        let next = self.peek();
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

            // Postfix factorial `!` binds tighter than power (l_bp = 50)
            if next.kind == TokenKind::Bang {
                if 50 < min_bp {
                    break;
                }
                self.advance();
                let height = 1usize.saturating_add(lhs.height);
                self.check_depth(height)?;
                lhs = ParsedExpr {
                    expr: Expr::Postfix {
                        op: PostfixOp::Factorial,
                        lhs: Box::new(lhs.expr),
                    },
                    height,
                    ended_with_rparen: true,
                    is_plain_number: false,
                };
                continue;
            }

            // Explicit unit conversion operator: `expr to target_unit` / `expr in target_unit`
            if is_convert_keyword(self.src, next) {
                if 5 < min_bp {
                    break;
                }
                let kw_tok = self.advance();
                if self.peek().kind == TokenKind::Eof {
                    return Err(CalcError::Syntax {
                        kind: SyntaxErrorKind::TrailingOperator,
                        position: kw_tok.char_start,
                        length: kw_tok.char_len,
                    });
                }
                let rhs_byte_start = self.peek().byte_start;
                let rhs = self.parse_expr(6, call_depth + 1, open_paren)?;
                let rhs_byte_end = self.peek().byte_start;
                let rhs_src = self.src[rhs_byte_start..rhs_byte_end].trim().to_string();
                let height = 1usize.saturating_add(lhs.height.max(rhs.height));
                self.check_depth(height)?;
                lhs = ParsedExpr {
                    expr: Expr::Convert {
                        lhs: Box::new(lhs.expr),
                        rhs: Box::new(rhs.expr),
                        rhs_src,
                    },
                    height,
                    ended_with_rparen: rhs.ended_with_rparen,
                    is_plain_number: false,
                };
                continue;
            }

            let (op, l_bp, r_bp, explicit_tok) = match next.kind {
                TokenKind::Plus => (BinOp::Add, 10, 11, Some(next)),
                TokenKind::Minus => (BinOp::Sub, 10, 11, Some(next)),
                TokenKind::Star => (BinOp::Mul, 20, 21, Some(next)),
                TokenKind::Slash => (BinOp::Div, 20, 21, Some(next)),
                TokenKind::Caret => (BinOp::Pow, 41, 40, Some(next)),
                // Implicit `Number Ident` (e.g. `120 km / 1.5 h`) binds tighter than `/`
                // so `120 km / 1.5 h` parses cleanly as `(120 km) / (1.5 h)`.
                TokenKind::Ident if lhs.is_plain_number => (BinOp::Mul, 25, 26, None),
                TokenKind::LParen
                | TokenKind::LBracket
                | TokenKind::Ident
                | TokenKind::SqrtPrefix => (BinOp::Mul, 20, 21, None),
                TokenKind::Number if lhs.ended_with_rparen => (BinOp::Mul, 20, 21, None),
                _ => break,
            };

            if l_bp < min_bp {
                break;
            }

            let implicit = explicit_tok.is_none();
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
                    implicit,
                },
                height,
                ended_with_rparen,
                is_plain_number: false,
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
                    is_plain_number: true,
                })
            }
            TokenKind::Ident => {
                self.advance();
                if self.peek().kind == TokenKind::LParen {
                    let lparen = self.advance();
                    self.parse_call_args(tok, lparen, call_depth + 1)
                } else {
                    Ok(ParsedExpr {
                        expr: Expr::Ident {
                            byte_start: tok.byte_start,
                            byte_len: tok.byte_len,
                        },
                        height: 1,
                        ended_with_rparen: false,
                        is_plain_number: false,
                    })
                }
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
                    TokenKind::LBracket => {
                        let lbrack = self.advance();
                        self.parse_list_literal(lbrack, call_depth + 1)
                    }
                    TokenKind::RBracket => Err(CalcError::Syntax {
                        kind: SyntaxErrorKind::UnexpectedToken,
                        position: tok.char_start,
                        length: tok.char_len,
                    }),
                    TokenKind::RParen => {
                        self.advance();
                        inner.ended_with_rparen = true;
                        inner.is_plain_number = false;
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
                            inner.is_plain_number = false;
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
            TokenKind::Plus | TokenKind::Minus | TokenKind::SqrtPrefix => {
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

                let op = match op_tok.kind {
                    TokenKind::Plus => UnaryOp::Plus,
                    TokenKind::Minus => UnaryOp::Neg,
                    TokenKind::SqrtPrefix => UnaryOp::Sqrt,
                    _ => unreachable!(),
                };
                let ended_with_rparen = rhs.ended_with_rparen;
                let is_plain_number =
                    matches!(op, UnaryOp::Plus | UnaryOp::Neg) && rhs.is_plain_number;
                Ok(ParsedExpr {
                    expr: Expr::Unary {
                        op,
                        rhs: Box::new(rhs.expr),
                    },
                    height,
                    ended_with_rparen,
                    is_plain_number,
                })
            }
            TokenKind::LBracket => {
                let lbrack = self.advance();
                self.parse_list_literal(lbrack, call_depth + 1)
            }
            TokenKind::RBracket => Err(CalcError::Syntax {
                kind: SyntaxErrorKind::UnexpectedToken,
                position: tok.char_start,
                length: tok.char_len,
            }),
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
            TokenKind::Star
            | TokenKind::Slash
            | TokenKind::Caret
            | TokenKind::Bang
            | TokenKind::Semicolon
            | TokenKind::Comma
            | TokenKind::Equals => Err(CalcError::Syntax {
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

    fn parse_call_args(
        &mut self,
        name_tok: Token,
        lparen: Token,
        call_depth: usize,
    ) -> Result<ParsedExpr, CalcError> {
        self.check_depth(call_depth)?;
        let mut args = Vec::new();
        let mut max_arg_height = 0usize;

        if self.peek().kind == TokenKind::RParen {
            self.advance();
            return Ok(ParsedExpr {
                expr: Expr::Call {
                    name_start: name_tok.byte_start,
                    name_len: name_tok.byte_len,
                    args,
                },
                height: 1,
                ended_with_rparen: true,
                is_plain_number: false,
            });
        }

        if self.peek().kind == TokenKind::Eof {
            return Err(CalcError::Syntax {
                kind: SyntaxErrorKind::UnexpectedEof,
                position: self.peek().char_start,
                length: 0,
            });
        }

        loop {
            let arg = self.parse_expr(0, call_depth, Some(lparen))?;
            max_arg_height = max_arg_height.max(arg.height);
            args.push(arg.expr);

            let next = self.peek();
            match next.kind {
                TokenKind::Semicolon | TokenKind::Comma => {
                    let sep = self.advance();
                    if self.peek().kind == TokenKind::Eof {
                        return Err(CalcError::Syntax {
                            kind: SyntaxErrorKind::TrailingOperator,
                            position: sep.char_start,
                            length: sep.char_len,
                        });
                    }
                }
                TokenKind::RParen => {
                    self.advance();
                    break;
                }
                TokenKind::Eof => match self.mode {
                    ParseMode::Strict => {
                        return Err(CalcError::Syntax {
                            kind: SyntaxErrorKind::UnclosedParenthesis,
                            position: lparen.char_start,
                            length: lparen.char_len,
                        });
                    }
                    ParseMode::LivePreview => break,
                },
                _ => {
                    return Err(CalcError::Syntax {
                        kind: SyntaxErrorKind::UnexpectedToken,
                        position: next.char_start,
                        length: next.char_len,
                    });
                }
            }
        }

        let height = 1usize.saturating_add(max_arg_height);
        self.check_depth(height)?;
        Ok(ParsedExpr {
            expr: Expr::Call {
                name_start: name_tok.byte_start,
                name_len: name_tok.byte_len,
                args,
            },
            height,
            ended_with_rparen: true,
            is_plain_number: false,
        })
    }

    fn parse_list_literal(
        &mut self,
        lbrack: Token,
        call_depth: usize,
    ) -> Result<ParsedExpr, CalcError> {
        self.check_depth(call_depth)?;
        let mut items = Vec::new();
        let mut max_height = 0usize;

        if self.peek().kind == TokenKind::RBracket {
            self.advance();
            return Ok(ParsedExpr {
                expr: Expr::List(items),
                height: 1,
                ended_with_rparen: true,
                is_plain_number: false,
            });
        }

        if self.peek().kind == TokenKind::Eof {
            return Err(CalcError::Syntax {
                kind: SyntaxErrorKind::UnexpectedEof,
                position: self.peek().char_start,
                length: 0,
            });
        }

        loop {
            let elem = self.parse_expr(0, call_depth, Some(lbrack))?;
            max_height = max_height.max(elem.height);
            items.push(elem.expr);

            let next = self.peek();
            match next.kind {
                TokenKind::Comma | TokenKind::Semicolon => {
                    let sep = self.advance();
                    if self.peek().kind == TokenKind::Eof {
                        return Err(CalcError::Syntax {
                            kind: SyntaxErrorKind::TrailingOperator,
                            position: sep.char_start,
                            length: sep.char_len,
                        });
                    }
                }
                TokenKind::RBracket => {
                    self.advance();
                    break;
                }
                TokenKind::Eof => match self.mode {
                    ParseMode::Strict => {
                        return Err(CalcError::Syntax {
                            kind: SyntaxErrorKind::UnclosedParenthesis,
                            position: lbrack.char_start,
                            length: lbrack.char_len,
                        });
                    }
                    ParseMode::LivePreview => break,
                },
                _ => {
                    return Err(CalcError::Syntax {
                        kind: SyntaxErrorKind::UnexpectedToken,
                        position: next.char_start,
                        length: next.char_len,
                    });
                }
            }
        }

        let height = 1usize.saturating_add(max_height);
        self.check_depth(height)?;
        Ok(ParsedExpr {
            expr: Expr::List(items),
            height,
            ended_with_rparen: true,
            is_plain_number: false,
        })
    }
}
