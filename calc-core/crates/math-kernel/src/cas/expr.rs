use std::collections::{BTreeMap, BTreeSet};
use std::str::FromStr;

use dashu_base::{Abs, Sign};
use dashu_float::DBig;
use dashu_ratio::RBig;

use crate::error::{CalcError, ResourceLimitKind, SyntaxErrorKind};
use crate::eval::NumericValue;
use crate::limits::{tick_step, CancellationToken, EvalLimits};
use crate::parser::{BinOp, Expr, PostfixOp, UnaryOp};

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum SymExpr {
    Const(RBig),
    Var(String),
    Neg(Box<SymExpr>),
    Add(Vec<SymExpr>),
    Mul(Vec<SymExpr>),
    Pow(Box<SymExpr>, Box<SymExpr>),
    Call(String, Vec<SymExpr>),
}

impl SymExpr {
    pub fn zero() -> Self {
        Self::Const(RBig::ZERO)
    }

    pub fn one() -> Self {
        Self::Const(RBig::ONE)
    }

    pub fn int(n: i64) -> Self {
        Self::Const(RBig::from(n))
    }

    pub fn is_zero(&self) -> bool {
        matches!(self, Self::Const(r) if r.is_zero())
    }

    pub fn is_one(&self) -> bool {
        matches!(self, Self::Const(r) if *r == RBig::ONE)
    }

    pub fn contains_var(&self, var: &str) -> bool {
        match self {
            Self::Const(_) => false,
            Self::Var(v) => v == var,
            Self::Neg(u) => u.contains_var(var),
            Self::Add(items) | Self::Mul(items) => items.iter().any(|e| e.contains_var(var)),
            Self::Pow(b, e) => b.contains_var(var) || e.contains_var(var),
            Self::Call(_, args) => args.iter().any(|a| a.contains_var(var)),
        }
    }

    pub fn free_variables(&self) -> Vec<String> {
        let mut set = BTreeSet::new();
        self.collect_vars(&mut set);
        set.into_iter().collect()
    }

    fn collect_vars(&self, out: &mut BTreeSet<String>) {
        match self {
            Self::Const(_) => {}
            Self::Var(v) => {
                if !matches!(
                    v.as_str(),
                    "pi" | "\u{03C0}" | "e" | "tau" | "\u{03C4}" | "phi" | "\u{03C6}" | "i"
                ) {
                    out.insert(v.clone());
                }
            }
            Self::Neg(u) => u.collect_vars(out),
            Self::Add(items) | Self::Mul(items) => {
                for item in items {
                    item.collect_vars(out);
                }
            }
            Self::Pow(b, e) => {
                b.collect_vars(out);
                e.collect_vars(out);
            }
            Self::Call(_, args) => {
                for a in args {
                    a.collect_vars(out);
                }
            }
        }
    }

    pub(crate) fn from_ast(
        expr: &Expr,
        src: &str,
        variables: &BTreeMap<String, NumericValue>,
        limits: &EvalLimits,
        cancel: &CancellationToken,
        steps: &mut usize,
    ) -> Result<Self, CalcError> {
        tick_step(steps, limits, cancel)?;
        match expr {
            Expr::Number {
                byte_start,
                byte_len,
            } => {
                let lit = &src[*byte_start..(*byte_start + *byte_len)];
                let normalized: std::borrow::Cow<'_, str> = if lit.contains(',') {
                    std::borrow::Cow::Owned(lit.replace(',', "."))
                } else {
                    std::borrow::Cow::Borrowed(lit)
                };
                let db = DBig::from_str(normalized.as_ref()).map_err(|_| CalcError::Syntax {
                    kind: SyntaxErrorKind::InvalidNumber,
                    position: 0,
                    length: lit.chars().count(),
                })?;
                let rb = RBig::try_from(db).map_err(|_| CalcError::ResourceLimitExceeded {
                    kind: ResourceLimitKind::OperandTooLarge,
                })?;
                Ok(Self::Const(rb))
            }
            Expr::Ident {
                byte_start,
                byte_len,
            } => {
                let name = &src[*byte_start..(*byte_start + *byte_len)];
                if let Some(NumericValue::Exact(r)) = variables.get(name) {
                    return Ok(Self::Const(r.clone()));
                }
                Ok(Self::Var(name.to_string()))
            }
            Expr::Unary { op, rhs } => {
                let inner = Self::from_ast(rhs, src, variables, limits, cancel, steps)?;
                match op {
                    UnaryOp::Plus => Ok(inner),
                    UnaryOp::Neg => Ok(Self::Neg(Box::new(inner))),
                    UnaryOp::Sqrt => Ok(Self::Call("sqrt".to_string(), vec![inner])),
                    UnaryOp::Cbrt => Ok(Self::Call("cbrt".to_string(), vec![inner])),
                    UnaryOp::Not => Err(CalcError::DomainError),
                }
            }
            Expr::Postfix { op, lhs } => {
                let inner = Self::from_ast(lhs, src, variables, limits, cancel, steps)?;
                match op {
                    PostfixOp::Factorial => Ok(Self::Call("factorial".to_string(), vec![inner])),
                    PostfixOp::PowInt(exp) => {
                        Ok(Self::Pow(Box::new(inner), Box::new(Self::int(*exp as i64))))
                    }
                    PostfixOp::Percent => Ok(Self::Mul(vec![
                        inner,
                        Self::Const(RBig::from_parts(1.into(), 100u32.into())),
                    ])),
                    PostfixOp::PerMille => Ok(Self::Mul(vec![
                        inner,
                        Self::Const(RBig::from_parts(1.into(), 1000u32.into())),
                    ])),
                }
            }
            Expr::Binary { op, lhs, rhs, .. } => {
                let l = Self::from_ast(lhs, src, variables, limits, cancel, steps)?;
                let r = Self::from_ast(rhs, src, variables, limits, cancel, steps)?;
                match op {
                    BinOp::Add => Ok(Self::Add(vec![l, r])),
                    BinOp::Sub => Ok(Self::Add(vec![l, Self::Neg(Box::new(r))])),
                    BinOp::Mul => Ok(Self::Mul(vec![l, r])),
                    BinOp::Div => Ok(Self::Mul(vec![
                        l,
                        Self::Pow(Box::new(r), Box::new(Self::int(-1))),
                    ])),
                    BinOp::Pow => Ok(Self::Pow(Box::new(l), Box::new(r))),
                    BinOp::PolarAngle => Err(CalcError::DomainError),
                }
            }
            Expr::Convert { lhs, .. } => Self::from_ast(lhs, src, variables, limits, cancel, steps),
            Expr::Call {
                name_start,
                name_len,
                args,
            } => {
                let raw_name = &src[*name_start..(*name_start + *name_len)];
                let name = crate::eval::canonical_builtin_name(raw_name);
                let mut sym_args = Vec::with_capacity(args.len());
                for a in args {
                    sym_args.push(Self::from_ast(a, src, variables, limits, cancel, steps)?);
                }
                Ok(Self::Call(name.to_string(), sym_args))
            }
            Expr::ChainedComparison { .. } | Expr::Logical { .. } => Err(CalcError::DomainError),
            Expr::List(_) | Expr::InlineCalculus(_) => Err(CalcError::InvalidMatrixDimensions),
        }
    }

    /// Formats the symbolic expression in canonical parseable math syntax.
    pub fn format_plain(&self) -> String {
        self.fmt_prec(0, false)
    }

    /// Formats the symbolic expression with clean Unicode superscripts for UI display.
    pub fn format_pretty(&self) -> String {
        self.fmt_prec(0, true)
    }

    fn fmt_prec(&self, parent_prec: u8, pretty: bool) -> String {
        match self {
            Self::Const(r) => format_rbig_sym(r),
            Self::Var(v) => v.clone(),
            Self::Neg(u) => {
                let inner = u.fmt_prec(30, pretty);
                let out = format!("-{inner}");
                if parent_prec > 30 {
                    format!("({out})")
                } else {
                    out
                }
            }
            Self::Add(terms) => {
                if terms.is_empty() {
                    return "0".to_string();
                }
                let mut out = String::new();
                for (idx, term) in terms.iter().enumerate() {
                    let (neg, body) = split_leading_sign(term, pretty);
                    if idx == 0 {
                        if neg {
                            out.push('-');
                        }
                        out.push_str(&body);
                    } else if neg {
                        out.push_str(" - ");
                        out.push_str(&body);
                    } else {
                        out.push_str(" + ");
                        out.push_str(&body);
                    }
                }
                if parent_prec > 10 {
                    format!("({out})")
                } else {
                    out
                }
            }
            Self::Mul(factors) => {
                if factors.is_empty() {
                    return "1".to_string();
                }
                let mut num = Vec::new();
                let mut den = Vec::new();
                let mut neg = false;

                for f in factors {
                    match f {
                        Self::Const(r) if *r == RBig::from(-1) => {
                            neg = !neg;
                        }
                        Self::Const(r) if r.sign() == Sign::Negative => {
                            neg = !neg;
                            num.push(Self::Const(r.clone().abs()));
                        }
                        Self::Pow(base, exp) => {
                            if let Self::Const(er) = exp.as_ref() {
                                if er.sign() == Sign::Negative {
                                    let pos_exp = er.clone().abs();
                                    if pos_exp == RBig::ONE {
                                        den.push((**base).clone());
                                    } else {
                                        den.push(Self::Pow(
                                            base.clone(),
                                            Box::new(Self::Const(pos_exp)),
                                        ));
                                    }
                                    continue;
                                }
                            }
                            num.push(f.clone());
                        }
                        other => num.push(other.clone()),
                    }
                }

                let sep = if pretty { "·" } else { "*" };
                let num_str = if num.is_empty() {
                    "1".to_string()
                } else {
                    num.iter()
                        .map(|f| f.fmt_prec(20, pretty))
                        .collect::<Vec<_>>()
                        .join(sep)
                };

                let core = if den.is_empty() {
                    num_str
                } else if den.len() == 1 {
                    let d = den[0].fmt_prec(25, pretty);
                    format!("{num_str}/{d}")
                } else {
                    let d = den
                        .iter()
                        .map(|f| f.fmt_prec(20, pretty))
                        .collect::<Vec<_>>()
                        .join(sep);
                    format!("{num_str}/({d})")
                };

                let out = if neg { format!("-{core}") } else { core };
                if parent_prec > 20 {
                    format!("({out})")
                } else {
                    out
                }
            }
            Self::Pow(base, exp) => {
                let b_str = base.fmt_prec(41, pretty);
                if pretty {
                    if let Self::Const(r) = exp.as_ref() {
                        if r.is_int() {
                            if let Some(sup) = to_unicode_superscript(&r.numerator().to_string()) {
                                return format!("{b_str}{sup}");
                            }
                        }
                    }
                }
                let e_str = exp.fmt_prec(40, pretty);
                let out = format!("{b_str}^{e_str}");
                if parent_prec > 40 {
                    format!("({out})")
                } else {
                    out
                }
            }
            Self::Call(name, args) => {
                let joined = args
                    .iter()
                    .map(|a| a.fmt_prec(0, pretty))
                    .collect::<Vec<_>>()
                    .join("; ");
                format!("{name}({joined})")
            }
        }
    }
}

fn split_leading_sign(expr: &SymExpr, pretty: bool) -> (bool, String) {
    match expr {
        SymExpr::Neg(u) => (true, u.fmt_prec(11, pretty)),
        SymExpr::Const(r) if r.sign() == Sign::Negative => {
            (true, format_rbig_sym(&r.clone().abs()))
        }
        SymExpr::Mul(factors) => {
            if let Some(SymExpr::Const(r)) = factors.first() {
                if r.sign() == Sign::Negative {
                    let mut pos = factors.clone();
                    let abs_r = r.clone().abs();
                    if abs_r == RBig::ONE {
                        pos.remove(0);
                    } else {
                        pos[0] = SymExpr::Const(abs_r);
                    }
                    let rebuilt = if pos.len() == 1 {
                        pos.into_iter().next().unwrap()
                    } else {
                        SymExpr::Mul(pos)
                    };
                    return (true, rebuilt.fmt_prec(11, pretty));
                }
            }
            (false, expr.fmt_prec(11, pretty))
        }
        _ => (false, expr.fmt_prec(11, pretty)),
    }
}

fn format_rbig_sym(r: &RBig) -> String {
    if r.is_int() {
        r.numerator().to_string()
    } else if let Ok(db) = DBig::try_from(r.clone()) {
        db.to_string()
    } else {
        format!("({}/{})", r.numerator(), r.denominator())
    }
}

fn to_unicode_superscript(digits: &str) -> Option<String> {
    let mut out = String::with_capacity(digits.len() * 2);
    for ch in digits.chars() {
        let mapped = match ch {
            '0' => '⁰',
            '1' => '¹',
            '2' => '²',
            '3' => '³',
            '4' => '⁴',
            '5' => '⁵',
            '6' => '⁶',
            '7' => '⁷',
            '8' => '⁸',
            '9' => '⁹',
            '-' => '⁻',
            _ => return None,
        };
        out.push(mapped);
    }
    Some(out)
}
