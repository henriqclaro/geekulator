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
    Cbrt,
    Not,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum PostfixOp {
    Factorial,
    Percent,
    PerMille,
    PowInt(i32),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum BinOp {
    Add,
    Sub,
    Mul,
    Div,
    Pow,
    PolarAngle,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum CmpOp {
    Eq,
    Ne,
    Lt,
    Le,
    Gt,
    Ge,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum LogicOp {
    And,
    Xor,
    Or,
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
    ChainedComparison {
        operands: Vec<Expr>,
        ops: Vec<CmpOp>,
    },
    Logical {
        op: LogicOp,
        lhs: Box<Expr>,
        rhs: Box<Expr>,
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
    InlineCalculus(Box<InlineCalculusExpr>),
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub(crate) enum InlineCalculusExpr {
    SymDiff {
        expr: Expr,
        var: String,
    },
    PointDeriv {
        expr: Expr,
        var: String,
        point: Expr,
    },
    DefiniteIntegral {
        expr: Expr,
        var: String,
        lower: Expr,
        upper: Expr,
    },
    IndefiniteIntegral {
        expr: Expr,
        var: String,
    },
    Summation {
        expr: Expr,
        var: String,
        start: Expr,
        end: Expr,
    },
    Product {
        expr: Expr,
        var: String,
        start: Expr,
        end: Expr,
    },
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
    allow_single_eq_cmp: bool,
    limits: &'a EvalLimits,
    cancel: &'a CancellationToken,
    steps: &'a mut usize,
}

fn is_non_callable_constant_ident(name: &str) -> bool {
    matches!(
        name,
        "i" | "pi" | "\u{03C0}" | "e" | "tau" | "\u{03C4}" | "phi" | "\u{03C6}" | "ans"
    ) || (name.len() >= 2 && name.bytes().all(|b| b == b'i'))
}

fn is_power_callable_func(name: &str) -> bool {
    matches!(
        crate::eval::canonical_builtin_name(name),
        "sin"
            | "cos"
            | "tan"
            | "csc"
            | "sec"
            | "cot"
            | "asin"
            | "acos"
            | "atan"
            | "acsc"
            | "asec"
            | "acot"
            | "sinh"
            | "cosh"
            | "tanh"
            | "csch"
            | "sech"
            | "coth"
            | "asinh"
            | "acosh"
            | "atanh"
            | "acsch"
            | "asech"
            | "acoth"
            | "ln"
            | "log"
            | "exp"
            | "sqrt"
            | "cbrt"
            | "abs"
    )
}

fn parse_superscript_i32(raw: &str) -> Option<i32> {
    let mut neg = false;
    let mut acc: i32 = 0;
    let mut has_digit = false;
    for ch in raw.chars() {
        if ch == '⁻' && !has_digit && !neg {
            neg = true;
            continue;
        }
        let d = match ch {
            '⁰' => 0,
            '¹' => 1,
            '²' => 2,
            '³' => 3,
            '⁴' => 4,
            '⁵' => 5,
            '⁶' => 6,
            '⁷' => 7,
            '⁸' => 8,
            '⁹' => 9,
            _ => return None,
        };
        acc = acc.checked_mul(10)?.checked_add(d)?;
        has_digit = true;
    }
    if !has_digit {
        return None;
    }
    if neg {
        acc.checked_neg()
    } else {
        Some(acc)
    }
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
            allow_single_eq_cmp: false,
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
            allow_single_eq_cmp: false,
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
        allow_single_eq_cmp: false,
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
        allow_single_eq_cmp: false,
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

fn logical_infix_op(src: &str, tok: Token) -> Option<(LogicOp, u8, u8)> {
    match tok.kind {
        TokenKind::Or => Some((LogicOp::Or, 2, 3)),
        TokenKind::Xor => Some((LogicOp::Xor, 4, 5)),
        TokenKind::And => Some((LogicOp::And, 6, 7)),
        TokenKind::Ident => match slice_token(src, tok) {
            "or" => Some((LogicOp::Or, 2, 3)),
            "xor" => Some((LogicOp::Xor, 4, 5)),
            "and" => Some((LogicOp::And, 6, 7)),
            _ => None,
        },
        _ => None,
    }
}

fn is_not_prefix_token(src: &str, tok: Token) -> bool {
    matches!(tok.kind, TokenKind::Not | TokenKind::Bang)
        || (tok.kind == TokenKind::Ident && slice_token(src, tok) == "not")
}

fn comparison_op(tok: Token, allow_single_eq: bool) -> Option<CmpOp> {
    match tok.kind {
        TokenKind::EqEq => Some(CmpOp::Eq),
        TokenKind::Equals if allow_single_eq => Some(CmpOp::Eq),
        TokenKind::Ne => Some(CmpOp::Ne),
        TokenKind::Lt => Some(CmpOp::Lt),
        TokenKind::Le => Some(CmpOp::Le),
        TokenKind::Gt => Some(CmpOp::Gt),
        TokenKind::Ge => Some(CmpOp::Ge),
        _ => None,
    }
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

            // Postfix factorial `!`, percentage `%`, per-mille `‰`, and superscript powers `²`, `⁻³`
            if matches!(
                next.kind,
                TokenKind::Bang | TokenKind::Percent | TokenKind::PerMille | TokenKind::Superscript
            ) {
                if 60 < min_bp {
                    break;
                }
                let post_tok = self.advance();
                let post_op = match post_tok.kind {
                    TokenKind::Bang => PostfixOp::Factorial,
                    TokenKind::Percent => PostfixOp::Percent,
                    TokenKind::PerMille => PostfixOp::PerMille,
                    TokenKind::Superscript => {
                        let raw =
                            &self.src[post_tok.byte_start..post_tok.byte_start + post_tok.byte_len];
                        let exp = parse_superscript_i32(raw).ok_or(CalcError::Syntax {
                            kind: SyntaxErrorKind::InvalidNumber,
                            position: post_tok.char_start,
                            length: post_tok.char_len,
                        })?;
                        PostfixOp::PowInt(exp)
                    }
                    _ => unreachable!(),
                };
                let height = 1usize.saturating_add(lhs.height);
                self.check_depth(height)?;
                lhs = ParsedExpr {
                    expr: Expr::Postfix {
                        op: post_op,
                        lhs: Box::new(lhs.expr),
                    },
                    height,
                    ended_with_rparen: true,
                    is_plain_number: false,
                };
                continue;
            }

            // Logical infix connectives: `or` (2/3) < `xor` (4/5) < `and` (6/7)
            if let Some((logic_op, l_bp, r_bp)) = logical_infix_op(self.src, next) {
                if l_bp < min_bp {
                    break;
                }
                let op_tok = self.advance();
                if self.peek().kind == TokenKind::Eof {
                    return Err(CalcError::Syntax {
                        kind: SyntaxErrorKind::TrailingOperator,
                        position: op_tok.char_start,
                        length: op_tok.char_len,
                    });
                }
                let rhs = self.parse_expr(r_bp, call_depth + 1, open_paren)?;
                let height = 1usize.saturating_add(lhs.height.max(rhs.height));
                self.check_depth(height)?;
                lhs = ParsedExpr {
                    expr: Expr::Logical {
                        op: logic_op,
                        lhs: Box::new(lhs.expr),
                        rhs: Box::new(rhs.expr),
                    },
                    height,
                    ended_with_rparen: rhs.ended_with_rparen,
                    is_plain_number: false,
                };
                continue;
            }

            // Relational comparisons & chained inequalities (`a < b <= c`): l_bp = 10, r_bp = 11
            if let Some(first_cmp) = comparison_op(next, self.allow_single_eq_cmp) {
                if 10 < min_bp {
                    break;
                }
                let mut operands = vec![lhs.expr];
                let mut ops = Vec::new();
                let mut max_h = lhs.height;
                let mut ended_rp;
                let mut current_cmp = first_cmp;
                loop {
                    let op_tok = self.advance();
                    if self.peek().kind == TokenKind::Eof {
                        return Err(CalcError::Syntax {
                            kind: SyntaxErrorKind::TrailingOperator,
                            position: op_tok.char_start,
                            length: op_tok.char_len,
                        });
                    }
                    let rhs = self.parse_expr(11, call_depth + 1, open_paren)?;
                    max_h = max_h.max(rhs.height);
                    ended_rp = rhs.ended_with_rparen;
                    ops.push(current_cmp);
                    operands.push(rhs.expr);
                    if let Some(next_cmp) = comparison_op(self.peek(), self.allow_single_eq_cmp) {
                        tick_step(self.steps, self.limits, self.cancel)?;
                        current_cmp = next_cmp;
                    } else {
                        break;
                    }
                }
                let height = 1usize.saturating_add(max_h);
                self.check_depth(height)?;
                lhs = ParsedExpr {
                    expr: Expr::ChainedComparison { operands, ops },
                    height,
                    ended_with_rparen: ended_rp,
                    is_plain_number: false,
                };
                continue;
            }

            // Explicit unit conversion operator: `expr to target_unit` / `expr in target_unit`
            if is_convert_keyword(self.src, next) {
                if 15 < min_bp {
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
                let rhs = self.parse_expr(16, call_depth + 1, open_paren)?;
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
                TokenKind::Plus => (BinOp::Add, 20, 21, Some(next)),
                TokenKind::Minus => (BinOp::Sub, 20, 21, Some(next)),
                TokenKind::Star => (BinOp::Mul, 30, 31, Some(next)),
                TokenKind::Slash => (BinOp::Div, 30, 31, Some(next)),
                TokenKind::Angle => (BinOp::PolarAngle, 32, 33, Some(next)),
                TokenKind::Caret => (BinOp::Pow, 51, 50, Some(next)),
                // Implicit `Number Ident` (e.g. `120 km / 1.5 h`) binds tighter than `/`
                // so `120 km / 1.5 h` parses cleanly as `(120 km) / (1.5 h)`.
                TokenKind::Ident if lhs.is_plain_number => (BinOp::Mul, 35, 36, None),
                TokenKind::LParen
                | TokenKind::LBracket
                | TokenKind::Ident
                | TokenKind::SqrtPrefix
                | TokenKind::CbrtPrefix => (BinOp::Mul, 30, 31, None),
                TokenKind::Number if lhs.ended_with_rparen => (BinOp::Mul, 30, 31, None),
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

        if is_not_prefix_token(self.src, tok) {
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
            // `not` binds tighter than `and`/`xor`/`or` (6) and looser than comparisons (10).
            let rhs = self.parse_expr(8, next_depth, open_paren)?;
            let height = 1usize.saturating_add(rhs.height);
            self.check_depth(height)?;
            return Ok(ParsedExpr {
                expr: Expr::Unary {
                    op: UnaryOp::Not,
                    rhs: Box::new(rhs.expr),
                },
                height,
                ended_with_rparen: rhs.ended_with_rparen,
                is_plain_number: false,
            });
        }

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
                // Check natural inline derivative syntax: `d/d<var>(<expr>)` and `d/d<var>(<expr>) | <var> = <point>`
                if slice_token(self.src, tok) == "d"
                    && self.tokens.get(self.pos + 1).map(|t| t.kind) == Some(TokenKind::Slash)
                    && self.tokens.get(self.pos + 2).map(|t| t.kind) == Some(TokenKind::Ident)
                    && self.tokens.get(self.pos + 3).map(|t| t.kind) == Some(TokenKind::LParen)
                {
                    let dvar_tok = self.tokens[self.pos + 2];
                    let dvar_str = slice_token(self.src, dvar_tok);
                    if let Some(var_name) = dvar_str.strip_prefix('d') {
                        if !var_name.is_empty() {
                            return self
                                .parse_inline_derivative(var_name.to_string(), call_depth + 1);
                        }
                    }
                }
                self.advance();
                let ident_name = slice_token(self.src, tok);
                if self.peek().kind == TokenKind::LParen
                    && !is_non_callable_constant_ident(ident_name)
                {
                    let lparen = self.advance();
                    self.parse_call_args(tok, lparen, call_depth + 1)
                } else if is_power_callable_func(ident_name)
                    && matches!(self.peek().kind, TokenKind::Superscript | TokenKind::Caret)
                {
                    self.try_parse_powered_func_call(tok, call_depth, open_paren)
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
            TokenKind::Integral => self.parse_inline_integral(call_depth + 1),
            TokenKind::Sum => self.parse_inline_series(true, call_depth + 1),
            TokenKind::Prod => self.parse_inline_series(false, call_depth + 1),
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
            TokenKind::Plus | TokenKind::Minus | TokenKind::SqrtPrefix | TokenKind::CbrtPrefix => {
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

                let rhs = self.parse_expr(40, next_depth, open_paren)?;
                let height = 1usize.saturating_add(rhs.height);
                self.check_depth(height)?;

                let op = match op_tok.kind {
                    TokenKind::Plus => UnaryOp::Plus,
                    TokenKind::Minus => UnaryOp::Neg,
                    TokenKind::SqrtPrefix => UnaryOp::Sqrt,
                    TokenKind::CbrtPrefix => UnaryOp::Cbrt,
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
            | TokenKind::Angle
            | TokenKind::Bang
            | TokenKind::Percent
            | TokenKind::PerMille
            | TokenKind::Semicolon
            | TokenKind::Comma
            | TokenKind::Equals
            | TokenKind::EqEq
            | TokenKind::Ne
            | TokenKind::Lt
            | TokenKind::Le
            | TokenKind::Gt
            | TokenKind::Ge
            | TokenKind::And
            | TokenKind::Or
            | TokenKind::Xor
            | TokenKind::Not
            | TokenKind::Pipe
            | TokenKind::Superscript => Err(CalcError::Syntax {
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

    #[inline(never)]
    fn try_parse_powered_func_call(
        &mut self,
        tok: Token,
        call_depth: usize,
        open_paren: Option<Token>,
    ) -> Result<ParsedExpr, CalcError> {
        if self.peek().kind == TokenKind::Superscript
            && self.tokens.get(self.pos + 1).map(|t| t.kind) == Some(TokenKind::LParen)
        {
            let sup_tok = self.advance();
            let raw_sup = slice_token(self.src, sup_tok);
            let exp_i32 = parse_superscript_i32(raw_sup).ok_or(CalcError::Syntax {
                kind: SyntaxErrorKind::InvalidNumber,
                position: sup_tok.char_start,
                length: sup_tok.char_len,
            })?;
            let lparen = self.advance();
            let call = self.parse_call_args(tok, lparen, call_depth + 1)?;
            let height = 1usize.saturating_add(call.height);
            self.check_depth(height)?;
            return Ok(ParsedExpr {
                expr: Expr::Postfix {
                    op: PostfixOp::PowInt(exp_i32),
                    lhs: Box::new(call.expr),
                },
                height,
                ended_with_rparen: call.ended_with_rparen,
                is_plain_number: false,
            });
        }

        if self.peek().kind == TokenKind::Caret {
            let saved_pos = self.pos;
            self.advance();
            let exp_parsed = match self.peek().kind {
                TokenKind::Number => {
                    let num_tok = self.advance();
                    Some(ParsedExpr {
                        expr: Expr::Number {
                            byte_start: num_tok.byte_start,
                            byte_len: num_tok.byte_len,
                        },
                        height: 1,
                        ended_with_rparen: false,
                        is_plain_number: true,
                    })
                }
                TokenKind::Minus
                    if self.tokens.get(self.pos + 1).map(|t| t.kind) == Some(TokenKind::Number) =>
                {
                    self.advance();
                    let num_tok = self.advance();
                    Some(ParsedExpr {
                        expr: Expr::Unary {
                            op: UnaryOp::Neg,
                            rhs: Box::new(Expr::Number {
                                byte_start: num_tok.byte_start,
                                byte_len: num_tok.byte_len,
                            }),
                        },
                        height: 2,
                        ended_with_rparen: false,
                        is_plain_number: false,
                    })
                }
                TokenKind::Ident
                    if self.tokens.get(self.pos + 1).map(|t| t.kind) == Some(TokenKind::LParen) =>
                {
                    let exp_id = self.advance();
                    Some(ParsedExpr {
                        expr: Expr::Ident {
                            byte_start: exp_id.byte_start,
                            byte_len: exp_id.byte_len,
                        },
                        height: 1,
                        ended_with_rparen: false,
                        is_plain_number: false,
                    })
                }
                TokenKind::LParen => self.parse_nud(call_depth + 1, open_paren).ok(),
                _ => None,
            };
            if let Some(exp_expr) = exp_parsed {
                if self.peek().kind == TokenKind::LParen {
                    let lparen = self.advance();
                    let call = self.parse_call_args(tok, lparen, call_depth + 1)?;
                    let height = 1usize.saturating_add(call.height.max(exp_expr.height));
                    self.check_depth(height)?;
                    return Ok(ParsedExpr {
                        expr: Expr::Binary {
                            op: BinOp::Pow,
                            lhs: Box::new(call.expr),
                            rhs: Box::new(exp_expr.expr),
                            implicit: false,
                        },
                        height,
                        ended_with_rparen: call.ended_with_rparen,
                        is_plain_number: false,
                    });
                }
            }
            self.pos = saved_pos;
        }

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

    fn parse_call_args(
        &mut self,
        name_tok: Token,
        lparen: Token,
        call_depth: usize,
    ) -> Result<ParsedExpr, CalcError> {
        self.check_depth(call_depth)?;
        let fn_name = slice_token(self.src, name_tok);
        let mut args = Vec::new();
        let mut max_arg_height = 0usize;

        if self.peek().kind == TokenKind::RParen {
            self.advance();
            if self.mode == ParseMode::LivePreview {
                return Err(CalcError::Incomplete);
            }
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
            if self.mode == ParseMode::LivePreview {
                return Err(CalcError::Incomplete);
            }
            return Err(CalcError::Syntax {
                kind: SyntaxErrorKind::UnexpectedEof,
                position: self.peek().char_start,
                length: 0,
            });
        }

        loop {
            // Detect empty argument slot in known templates (e.g. `solve( = 0, x)` or `solve(, x)`)
            if matches!(
                self.peek().kind,
                TokenKind::Equals | TokenKind::Comma | TokenKind::Semicolon | TokenKind::RParen
            ) {
                return Err(CalcError::Incomplete);
            }

            let prev_allow_eq = self.allow_single_eq_cmp;
            if fn_name == "if" && args.is_empty() {
                self.allow_single_eq_cmp = true;
            }
            let arg_res = self.parse_expr(0, call_depth, Some(lparen));
            self.allow_single_eq_cmp = prev_allow_eq;
            let mut arg = arg_res?;
            // Support equation syntax inside `solve(lhs = rhs, var[, guess])` -> `(lhs) - (rhs)`
            if fn_name == "solve" && args.is_empty() && self.peek().kind == TokenKind::Equals {
                self.advance();
                if matches!(
                    self.peek().kind,
                    TokenKind::Comma | TokenKind::Semicolon | TokenKind::RParen | TokenKind::Eof
                ) {
                    return Err(CalcError::Incomplete);
                }
                let rhs = self.parse_expr(0, call_depth, Some(lparen))?;
                let height = 1usize.saturating_add(arg.height.max(rhs.height));
                self.check_depth(height)?;
                arg = ParsedExpr {
                    expr: Expr::Binary {
                        op: BinOp::Sub,
                        lhs: Box::new(arg.expr),
                        rhs: Box::new(rhs.expr),
                        implicit: false,
                    },
                    height,
                    ended_with_rparen: rhs.ended_with_rparen,
                    is_plain_number: false,
                };
            }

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
                    if matches!(
                        self.peek().kind,
                        TokenKind::RParen | TokenKind::Comma | TokenKind::Semicolon
                    ) {
                        return Err(CalcError::Incomplete);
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

    fn parse_inline_derivative(
        &mut self,
        var: String,
        call_depth: usize,
    ) -> Result<ParsedExpr, CalcError> {
        self.check_depth(call_depth)?;
        // Consume `d`, `/`, `d<var>`, `(`
        self.advance();
        self.advance();
        self.advance();
        let lparen = self.advance();

        if matches!(self.peek().kind, TokenKind::RParen | TokenKind::Eof) {
            return Err(CalcError::Incomplete);
        }

        let body = self.parse_expr(0, call_depth, Some(lparen))?;
        match self.peek().kind {
            TokenKind::RParen => {
                self.advance();
            }
            TokenKind::Eof if self.mode == ParseMode::LivePreview => {
                return Err(CalcError::Incomplete);
            }
            _ => {
                return Err(CalcError::Syntax {
                    kind: SyntaxErrorKind::UnclosedParenthesis,
                    position: lparen.char_start,
                    length: lparen.char_len,
                });
            }
        }

        // Optional evaluation bar: `d/dx(expr) | x = point`
        if self.peek().kind == TokenKind::Pipe {
            self.advance();
            if self.peek().kind != TokenKind::Ident {
                return Err(CalcError::Incomplete);
            }
            let eval_var_tok = self.advance();
            let eval_var = slice_token(self.src, eval_var_tok).to_string();
            if self.peek().kind != TokenKind::Equals {
                return Err(CalcError::Incomplete);
            }
            self.advance();
            if self.peek().kind == TokenKind::Eof {
                return Err(CalcError::Incomplete);
            }
            let point = self.parse_expr(0, call_depth, None)?;
            let height = 1usize.saturating_add(body.height.max(point.height));
            self.check_depth(height)?;
            return Ok(ParsedExpr {
                expr: Expr::InlineCalculus(Box::new(InlineCalculusExpr::PointDeriv {
                    expr: body.expr,
                    var: eval_var,
                    point: point.expr,
                })),
                height,
                ended_with_rparen: point.ended_with_rparen,
                is_plain_number: false,
            });
        }

        let height = 1usize.saturating_add(body.height);
        self.check_depth(height)?;
        Ok(ParsedExpr {
            expr: Expr::InlineCalculus(Box::new(InlineCalculusExpr::SymDiff {
                expr: body.expr,
                var,
            })),
            height,
            ended_with_rparen: true,
            is_plain_number: false,
        })
    }

    fn parse_inline_integral(&mut self, call_depth: usize) -> Result<ParsedExpr, CalcError> {
        self.check_depth(call_depth)?;
        self.advance(); // consume `∫`

        if self.peek().kind == TokenKind::Eof {
            return Err(CalcError::Incomplete);
        }

        // Distinguish definite integral `∫(a, b) f(x) dx` from indefinite `∫ f(x) dx`
        // (including parenthesized integrands like `∫ (x + 1)^2 dx`).
        let has_bounds_tuple = if self.peek().kind == TokenKind::LParen {
            let mut scan = self.pos + 1;
            let mut depth = 1usize;
            let mut found_sep = false;
            while scan < self.tokens.len() && self.tokens[scan].kind != TokenKind::Eof {
                match self.tokens[scan].kind {
                    TokenKind::LParen | TokenKind::LBracket => depth += 1,
                    TokenKind::RParen | TokenKind::RBracket => {
                        depth -= 1;
                        if depth == 0 {
                            break;
                        }
                    }
                    TokenKind::Comma | TokenKind::Semicolon if depth == 1 => {
                        found_sep = true;
                        break;
                    }
                    _ => {}
                }
                scan += 1;
            }
            found_sep
        } else {
            false
        };

        let bounds = if has_bounds_tuple {
            let lparen = self.advance();
            if matches!(
                self.peek().kind,
                TokenKind::Comma | TokenKind::Semicolon | TokenKind::RParen | TokenKind::Eof
            ) {
                return Err(CalcError::Incomplete);
            }
            let lower = self.parse_expr(0, call_depth, Some(lparen))?;
            if !matches!(self.peek().kind, TokenKind::Comma | TokenKind::Semicolon) {
                return Err(CalcError::Incomplete);
            }
            self.advance();
            if matches!(self.peek().kind, TokenKind::RParen | TokenKind::Eof) {
                return Err(CalcError::Incomplete);
            }
            let upper = self.parse_expr(0, call_depth, Some(lparen))?;
            if self.peek().kind != TokenKind::RParen {
                return Err(CalcError::Incomplete);
            }
            self.advance();
            Some((lower, upper))
        } else {
            None
        };

        // Scan forward at nesting depth 0 for the trailing differential `d<var>` (e.g. `dx`, `dt`)
        let body_start = self.pos;
        let mut scan = body_start;
        let mut depth = 0usize;
        let mut diff_idx: Option<usize> = None;
        let mut diff_var = String::new();

        while scan < self.tokens.len() && self.tokens[scan].kind != TokenKind::Eof {
            let t = self.tokens[scan];
            match t.kind {
                TokenKind::LParen | TokenKind::LBracket => depth += 1,
                TokenKind::RParen | TokenKind::RBracket => {
                    if depth == 0 {
                        break;
                    }
                    depth -= 1;
                }
                TokenKind::Ident if depth == 0 => {
                    let s = slice_token(self.src, t);
                    if let Some(v) = s.strip_prefix('d') {
                        if !v.is_empty() && v.chars().all(|c| c.is_ascii_alphabetic() || c == 'θ')
                        {
                            diff_idx = Some(scan);
                            diff_var = v.to_string();
                            break;
                        }
                    }
                }
                _ => {}
            }
            scan += 1;
        }

        let Some(d_idx) = diff_idx else {
            return Err(CalcError::Incomplete);
        };
        if d_idx == body_start {
            // Empty integrand before `dx` (e.g., `∫(0, 1)  dx` or `∫  dx`)
            return Err(CalcError::Incomplete);
        }

        let mut sub_tokens = self.tokens[body_start..d_idx].to_vec();
        sub_tokens.push(Token {
            kind: TokenKind::Eof,
            byte_start: self.tokens[d_idx].byte_start,
            byte_len: 0,
            char_start: self.tokens[d_idx].char_start,
            char_len: 0,
        });
        let mut sub_parser = Parser {
            src: self.src,
            tokens: &sub_tokens,
            pos: 0,
            mode: self.mode,
            allow_single_eq_cmp: false,
            limits: self.limits,
            cancel: self.cancel,
            steps: self.steps,
        };
        let body = sub_parser.parse_root_expr()?;
        self.pos = d_idx + 1;

        match bounds {
            Some((lower, upper)) => {
                let height = 2usize.saturating_add(lower.height.max(upper.height));
                self.check_depth(height)?;
                Ok(ParsedExpr {
                    expr: Expr::InlineCalculus(Box::new(InlineCalculusExpr::DefiniteIntegral {
                        expr: body,
                        var: diff_var,
                        lower: lower.expr,
                        upper: upper.expr,
                    })),
                    height,
                    ended_with_rparen: true,
                    is_plain_number: false,
                })
            }
            None => {
                let height = 2usize;
                self.check_depth(height)?;
                Ok(ParsedExpr {
                    expr: Expr::InlineCalculus(Box::new(InlineCalculusExpr::IndefiniteIntegral {
                        expr: body,
                        var: diff_var,
                    })),
                    height,
                    ended_with_rparen: true,
                    is_plain_number: false,
                })
            }
        }
    }

    fn parse_inline_series(
        &mut self,
        is_sum: bool,
        call_depth: usize,
    ) -> Result<ParsedExpr, CalcError> {
        self.check_depth(call_depth)?;
        self.advance(); // consume `∑` or `∏`
        if self.peek().kind != TokenKind::LParen {
            return Err(CalcError::Incomplete);
        }
        let lparen = self.advance();
        if self.peek().kind != TokenKind::Ident {
            return Err(CalcError::Incomplete);
        }
        let var_tok = self.advance();
        let var = slice_token(self.src, var_tok).to_string();

        if self.peek().kind != TokenKind::Equals {
            return Err(CalcError::Incomplete);
        }
        self.advance();
        if matches!(
            self.peek().kind,
            TokenKind::Comma | TokenKind::Semicolon | TokenKind::RParen | TokenKind::Eof
        ) {
            return Err(CalcError::Incomplete);
        }
        let start = self.parse_expr(0, call_depth, Some(lparen))?;
        if !matches!(self.peek().kind, TokenKind::Comma | TokenKind::Semicolon) {
            return Err(CalcError::Incomplete);
        }
        self.advance();
        if matches!(self.peek().kind, TokenKind::RParen | TokenKind::Eof) {
            return Err(CalcError::Incomplete);
        }
        let end = self.parse_expr(0, call_depth, Some(lparen))?;
        if self.peek().kind != TokenKind::RParen {
            return Err(CalcError::Incomplete);
        }
        self.advance();

        if matches!(
            self.peek().kind,
            TokenKind::Eof | TokenKind::RParen | TokenKind::Comma | TokenKind::Semicolon
        ) {
            return Err(CalcError::Incomplete);
        }
        let body = self.parse_expr(0, call_depth, None)?;
        let height = 1usize.saturating_add(body.height.max(start.height).max(end.height));
        self.check_depth(height)?;

        let node = if is_sum {
            InlineCalculusExpr::Summation {
                expr: body.expr,
                var,
                start: start.expr,
                end: end.expr,
            }
        } else {
            InlineCalculusExpr::Product {
                expr: body.expr,
                var,
                start: start.expr,
                end: end.expr,
            }
        };
        Ok(ParsedExpr {
            expr: Expr::InlineCalculus(Box::new(node)),
            height,
            ended_with_rparen: body.ended_with_rparen,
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
