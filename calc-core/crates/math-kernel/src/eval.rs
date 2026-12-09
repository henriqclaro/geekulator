use std::collections::BTreeMap;
use std::str::FromStr;

use dashu_base::{Abs, BitTest, Sign, UnsignedAbs};
use dashu_float::round::mode::HalfAway;
use dashu_float::DBig;
use dashu_int::IBig;
use dashu_ratio::RBig;
use serde::{Deserialize, Serialize};

use crate::calculus::eval_f64::{eval_ast_f64, numeric_to_f64};
use crate::calculus::{adaptive_gauss_kronrod, find_root, ridders_derivative};
use crate::cas::{
    differentiate, expand as cas_expand, integrate_symbolic, simplify as cas_simplify, SymExpr,
};
use crate::complex::{
    c_abs, c_acos, c_add, c_arg, c_asin, c_atan, c_cos, c_cosh, c_div, c_exp, c_ln, c_mul, c_pow,
    c_sin, c_sinh, c_sqrt, c_sub, c_tan, c_tanh, ComplexBig,
};
use crate::error::{CalcError, ResourceLimitKind, SyntaxErrorKind};
use crate::extensions::ExtensionRegistry;
use crate::lexer;
use crate::limits::{tick_step, CancellationToken, EvalLimits};
use crate::linalg::{
    mat_add, mat_det, mat_eigenvals, mat_inv, mat_linsolve, mat_mul, mat_pow, mat_rref, mat_scale,
    mat_trace, mat_transpose, matrix_condition_number, matrix_frobenius_norm, MatrixBig,
};
use crate::parser::{
    self, BinOp, CmpOp, Expr, InlineCalculusExpr, LogicOp, ParseMode, PostfixOp, UnaryOp,
};
use crate::stats::{
    binomial_pmf, expreg, iqr as stats_iqr, linreg as stats_linreg, mean as stats_mean,
    median as stats_median, mode as stats_mode, normal_cdf, normal_pdf, poisson_pmf,
    polyreg as stats_polyreg, pop_stdev as stats_pop_stdev, quartiles as stats_quartiles,
    sample_stdev as stats_stdev, sample_variance as stats_variance,
};
use crate::transcendental::{
    angle_to_radians, atan2_rad, atan_rad, cbrt_real, cosh_real, e_dbig, exp_real, fp_add, fp_ctx,
    fp_div, fp_mul, fp_sub, gamma_real, ln_real, phi_dbig, pi_dbig, radians_to_angle, sin_cos_rad,
    sinh_real, snap_zero, sqrt_real, tanh_real, working_prec,
};
use crate::units::{
    compatible_units_for, lookup_physical_constant, lookup_unit, AffineTemp, Dimension, UnitDef,
};
use crate::value::{
    format_complex_polar, format_complex_rect, format_dbig, AngleMode, EvalValue, PercentageMode,
};

#[derive(Debug, Clone)]
pub(crate) enum NumericValue {
    Exact(RBig),
    Approx(DBig),
    Complex(ComplexBig),
    Quantity {
        si_value: Box<NumericValue>,
        dim: Dimension,
        display_unit: Option<String>,
        display_scale: Option<Box<NumericValue>>,
        affine_temp: Option<AffineTemp>,
    },
    Symbolic(SymExpr),
    IndefiniteSymbolic(SymExpr),
    Matrix(MatrixBig),
    Boolean(bool),
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct UserFunction {
    pub name: String,
    pub params: Vec<String>,
    pub body: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct StoredVariable {
    pub name: String,
    pub expression: String,
    pub value: SerializedValue,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(tag = "kind", rename_all = "snake_case")]
pub enum SerializedValue {
    Exact {
        numer: String,
        denom: String,
    },
    Approx {
        value: String,
    },
    Complex {
        re: String,
        im: String,
    },
    Quantity {
        si_value: Box<SerializedValue>,
        dim: Dimension,
        display_unit: Option<String>,
    },
    Matrix {
        rows: usize,
        cols: usize,
        cells: Vec<SerializedValue>,
    },
    Boolean {
        value: bool,
    },
}

impl NumericValue {
    pub(crate) fn dimension(&self) -> Dimension {
        match self {
            Self::Quantity { dim, .. } => *dim,
            _ => Dimension::DIMENSIONLESS,
        }
    }

    pub(crate) fn into_dbig(self, wp: usize) -> Result<DBig, CalcError> {
        match self {
            Self::Exact(r) => Ok(r.to_float::<HalfAway, 10>(wp).value()),
            Self::Approx(d) => Ok(d),
            Self::Complex(c) => {
                if c.im.repr().significand().is_zero() {
                    Ok(c.re)
                } else {
                    Err(CalcError::IndeterminateOrNonReal)
                }
            }
            Self::Quantity { dim, .. } => Err(CalcError::DimensionMismatch {
                expected: Dimension::DIMENSIONLESS.format_dim_signature(),
                found: dim.format_dim_signature(),
            }),
            Self::Symbolic(_)
            | Self::IndefiniteSymbolic(_)
            | Self::Matrix(_)
            | Self::Boolean(_) => Err(CalcError::DomainError),
        }
    }

    pub(crate) fn into_complex(self, wp: usize) -> Result<ComplexBig, CalcError> {
        match self {
            Self::Exact(r) => Ok(ComplexBig::real(r.to_float::<HalfAway, 10>(wp).value())),
            Self::Approx(d) => Ok(ComplexBig::real(d)),
            Self::Complex(c) => Ok(c),
            Self::Quantity { dim, .. } => Err(CalcError::DimensionMismatch {
                expected: Dimension::DIMENSIONLESS.format_dim_signature(),
                found: dim.format_dim_signature(),
            }),
            Self::Symbolic(_)
            | Self::IndefiniteSymbolic(_)
            | Self::Matrix(_)
            | Self::Boolean(_) => Err(CalcError::DomainError),
        }
    }

    pub(crate) fn from_complex(c: ComplexBig, wp: usize) -> Self {
        let cleaned = c.clean(wp);
        if cleaned.im.repr().significand().is_zero() {
            if cleaned.re.repr().significand().is_zero() {
                Self::Exact(RBig::ZERO)
            } else {
                Self::Approx(cleaned.re)
            }
        } else {
            Self::Complex(cleaned)
        }
    }

    pub(crate) fn to_serialized(&self) -> SerializedValue {
        match self {
            Self::Exact(r) => SerializedValue::Exact {
                numer: r.numerator().to_string(),
                denom: r.denominator().to_string(),
            },
            Self::Approx(d) => SerializedValue::Approx {
                value: d.to_string(),
            },
            Self::Complex(c) => SerializedValue::Complex {
                re: c.re.to_string(),
                im: c.im.to_string(),
            },
            Self::Quantity {
                si_value,
                dim,
                display_unit,
                ..
            } => SerializedValue::Quantity {
                si_value: Box::new(si_value.to_serialized()),
                dim: *dim,
                display_unit: display_unit.clone(),
            },
            Self::Symbolic(sym) | Self::IndefiniteSymbolic(sym) => SerializedValue::Approx {
                value: sym.format_plain(),
            },
            Self::Matrix(m) => SerializedValue::Matrix {
                rows: m.rows,
                cols: m.cols,
                cells: m.data.iter().map(Self::to_serialized).collect(),
            },
            Self::Boolean(value) => SerializedValue::Boolean { value: *value },
        }
    }

    pub(crate) fn from_serialized(sv: &SerializedValue) -> Result<Self, CalcError> {
        match sv {
            SerializedValue::Exact { numer, denom } => {
                let n = IBig::from_str(numer).map_err(|_| CalcError::SerializationError)?;
                let d = IBig::from_str(denom).map_err(|_| CalcError::SerializationError)?;
                if d.is_zero() {
                    return Err(CalcError::SerializationError);
                }
                Ok(Self::Exact(RBig::from_parts(n, d.unsigned_abs())))
            }
            SerializedValue::Approx { value } => {
                let d = DBig::from_str(value).map_err(|_| CalcError::SerializationError)?;
                Ok(Self::Approx(d))
            }
            SerializedValue::Complex { re, im } => {
                let r = DBig::from_str(re).map_err(|_| CalcError::SerializationError)?;
                let i = DBig::from_str(im).map_err(|_| CalcError::SerializationError)?;
                Ok(Self::Complex(ComplexBig::new(r, i)))
            }
            SerializedValue::Quantity {
                si_value,
                dim,
                display_unit,
            } => {
                let inner = Self::from_serialized(si_value)?;
                Ok(Self::Quantity {
                    si_value: Box::new(inner),
                    dim: *dim,
                    display_unit: display_unit.clone(),
                    display_scale: None,
                    affine_temp: None,
                })
            }
            SerializedValue::Matrix { rows, cols, cells } => {
                let mut data = Vec::with_capacity(cells.len());
                for c in cells {
                    data.push(Self::from_serialized(c)?);
                }
                let m = MatrixBig::new(*rows, *cols, data, &EvalLimits::default())?;
                Ok(Self::Matrix(m))
            }
            SerializedValue::Boolean { value } => Ok(Self::Boolean(*value)),
        }
    }
}

pub(crate) struct EvalContext<'a> {
    pub(crate) angle_mode: AngleMode,
    pub(crate) percentage_mode: PercentageMode,
    pub(crate) variables: &'a BTreeMap<String, NumericValue>,
    pub(crate) functions: &'a BTreeMap<String, UserFunction>,
    pub(crate) extensions: Option<&'a ExtensionRegistry>,
    pub(crate) last_value: Option<&'a NumericValue>,
    pub(crate) limits: &'a EvalLimits,
    pub(crate) cancel: &'a CancellationToken,
}

pub(crate) fn is_reserved_name(name: &str) -> bool {
    matches!(
        name,
        "pi" | "\u{03C0}"
            | "e"
            | "i"
            | "tau"
            | "\u{03C4}"
            | "phi"
            | "\u{03C6}"
            | "ans"
            | "to"
            | "in"
            | "sin"
            | "cos"
            | "tan"
            | "csc"
            | "sec"
            | "cot"
            | "asin"
            | "acos"
            | "atan"
            | "atan2"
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
            | "log10"
            | "log2"
            | "exp"
            | "sqrt"
            | "cbrt"
            | "abs"
            | "floor"
            | "ceil"
            | "round"
            | "sign"
            | "ncr"
            | "npr"
            | "gcd"
            | "lcm"
            | "mod"
            | "factorial"
            | "gamma"
            | "re"
            | "im"
            | "arg"
            | "conj"
            | "diff"
            | "lim"
            | "taylor"
            | "norm"
            | "cond"
            | "expand"
            | "simplify"
            | "nderiv"
            | "integrate"
            | "sum"
            | "prod"
            | "solve"
            | "transpose"
            | "trace"
            | "det"
            | "inv"
            | "rref"
            | "rank"
            | "linsolve"
            | "eigenvals"
            | "and"
            | "or"
            | "xor"
            | "not"
            | "true"
            | "false"
            | "if"
    )
}

#[allow(clippy::too_many_arguments)]
pub(crate) fn eval_expr(
    expr: &Expr,
    src: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    call_depth: usize,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    match eval_expr_mode(expr, src, ctx, locals, call_depth, false, steps) {
        Ok(val) => Ok(val),
        Err(CalcError::UndefinedIdentifier { name })
            if locals.is_none() && call_depth == 0 && !expr_has_unknown_call(expr, src, ctx) =>
        {
            let _ = name;
            let sym = SymExpr::from_ast(expr, src, ctx.variables, ctx.limits, ctx.cancel, steps)?;
            let simplified = cas_simplify(sym, ctx.limits, ctx.cancel, steps)?;
            match simplified {
                SymExpr::Const(r) => Ok(NumericValue::Exact(r)),
                other => Ok(NumericValue::Symbolic(other)),
            }
        }
        Err(err) => Err(err),
    }
}

fn expr_has_unknown_call(expr: &Expr, src: &str, ctx: &EvalContext<'_>) -> bool {
    match expr {
        Expr::Number { .. } | Expr::Ident { .. } => false,
        Expr::Unary { rhs, .. } => expr_has_unknown_call(rhs, src, ctx),
        Expr::Postfix { lhs, .. } => expr_has_unknown_call(lhs, src, ctx),
        Expr::Binary { lhs, rhs, .. } => {
            expr_has_unknown_call(lhs, src, ctx) || expr_has_unknown_call(rhs, src, ctx)
        }
        Expr::ChainedComparison { operands, .. } => {
            operands.iter().any(|e| expr_has_unknown_call(e, src, ctx))
        }
        Expr::Logical { lhs, rhs, .. } => {
            expr_has_unknown_call(lhs, src, ctx) || expr_has_unknown_call(rhs, src, ctx)
        }
        Expr::Convert { lhs, rhs, .. } => {
            expr_has_unknown_call(lhs, src, ctx) || expr_has_unknown_call(rhs, src, ctx)
        }
        Expr::List(items) => items.iter().any(|e| expr_has_unknown_call(e, src, ctx)),
        Expr::InlineCalculus(_) => false,
        Expr::Call {
            name_start,
            name_len,
            args,
        } => {
            let name = &src[*name_start..(*name_start + *name_len)];
            let canonical = canonical_builtin_name(name);
            let known = is_reserved_name(canonical)
                || ctx.functions.contains_key(name)
                || ctx.variables.contains_key(name);
            if !known {
                true
            } else {
                args.iter().any(|a| expr_has_unknown_call(a, src, ctx))
            }
        }
    }
}

#[allow(clippy::too_many_arguments)]
fn eval_expr_mode(
    expr: &Expr,
    src: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    call_depth: usize,
    unit_mode: bool,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    tick_step(steps, ctx.limits, ctx.cancel)?;
    let wp = working_prec(ctx.limits);

    match expr {
        Expr::Number {
            byte_start,
            byte_len,
        } => {
            let lit = &src[*byte_start..(*byte_start + *byte_len)];
            let rbig = parse_literal(lit, ctx.limits)?;
            Ok(NumericValue::Exact(rbig))
        }
        Expr::Ident {
            byte_start,
            byte_len,
        } => {
            let name = &src[*byte_start..(*byte_start + *byte_len)];
            resolve_ident(name, ctx, locals, unit_mode, wp, steps)
        }
        Expr::Unary { op, rhs } => {
            let val = eval_expr_mode(rhs, src, ctx, locals, call_depth, unit_mode, steps)?;
            match op {
                UnaryOp::Plus => Ok(val),
                UnaryOp::Neg => negate_value(val, wp, ctx.limits),
                UnaryOp::Sqrt => eval_sqrt(val, wp, ctx.limits, ctx.cancel, steps),
                UnaryOp::Cbrt => {
                    try_eval_builtin("cbrt", &[val], ctx, wp, steps)?.ok_or(CalcError::DomainError)
                }
                UnaryOp::Not => match val {
                    NumericValue::Boolean(b) => Ok(NumericValue::Boolean(!b)),
                    _ => Err(CalcError::DomainError),
                },
            }
        }
        Expr::Postfix { op, lhs } => {
            let val = eval_expr_mode(lhs, src, ctx, locals, call_depth, unit_mode, steps)?;
            match op {
                PostfixOp::Factorial => eval_factorial(val, wp, ctx.limits, ctx.cancel, steps),
                PostfixOp::PowInt(exp) => eval_binary(
                    BinOp::Pow,
                    val,
                    NumericValue::Exact(RBig::from(*exp)),
                    wp,
                    ctx.limits,
                    ctx.cancel,
                    steps,
                ),
                PostfixOp::Percent => eval_binary(
                    BinOp::Div,
                    val,
                    NumericValue::Exact(RBig::from(100)),
                    wp,
                    ctx.limits,
                    ctx.cancel,
                    steps,
                ),
                PostfixOp::PerMille => eval_binary(
                    BinOp::Div,
                    val,
                    NumericValue::Exact(RBig::from(1000)),
                    wp,
                    ctx.limits,
                    ctx.cancel,
                    steps,
                ),
            }
        }
        Expr::Binary {
            op,
            lhs,
            rhs,
            implicit,
        } => {
            // Standard calculator additive/subtractive percentage semantics (when Relative mode):
            // `A + B%` -> `A + A * (B / 100)`, `A - B%` -> `A - A * (B / 100)` (same for `‰` / 1000).
            if ctx.percentage_mode == PercentageMode::Relative
                && matches!(op, BinOp::Add | BinOp::Sub)
            {
                if let Expr::Postfix {
                    op: pct_op @ (PostfixOp::Percent | PostfixOp::PerMille),
                    lhs: pct_inner,
                } = rhs.as_ref()
                {
                    let lval = eval_expr_mode(lhs, src, ctx, locals, call_depth, unit_mode, steps)?;
                    let pct_raw =
                        eval_expr_mode(pct_inner, src, ctx, locals, call_depth, false, steps)?;
                    let denom = if *pct_op == PostfixOp::Percent {
                        100
                    } else {
                        1000
                    };
                    let frac = eval_binary(
                        BinOp::Div,
                        pct_raw,
                        NumericValue::Exact(RBig::from(denom)),
                        wp,
                        ctx.limits,
                        ctx.cancel,
                        steps,
                    )?;
                    let delta = eval_binary(
                        BinOp::Mul,
                        lval.clone(),
                        frac,
                        wp,
                        ctx.limits,
                        ctx.cancel,
                        steps,
                    )?;
                    return eval_binary(*op, lval, delta, wp, ctx.limits, ctx.cancel, steps);
                }
            }

            // Disambiguate `1.5 h` and `100 km / h` (hours) vs `h * 5e14 Hz` (Planck constant)
            let lval = eval_expr_mode(lhs, src, ctx, locals, call_depth, unit_mode, steps)?;
            let rhs_unit_mode = unit_mode
                || (*implicit && *op == BinOp::Mul && matches!(rhs.as_ref(), Expr::Ident { .. }))
                || (*op == BinOp::Div
                    && matches!(rhs.as_ref(), Expr::Ident { .. })
                    && lval.dimension() == Dimension::LENGTH);
            let rval = eval_expr_mode(rhs, src, ctx, locals, call_depth, rhs_unit_mode, steps)?;
            if *op == BinOp::PolarAngle {
                return eval_polar_angle(
                    lval,
                    rval,
                    ctx.angle_mode,
                    wp,
                    ctx.limits,
                    ctx.cancel,
                    steps,
                );
            }
            eval_binary(*op, lval, rval, wp, ctx.limits, ctx.cancel, steps)
        }
        Expr::ChainedComparison { operands, ops } => {
            eval_chained_comparison(operands, ops, src, ctx, locals, call_depth, wp, steps)
        }
        Expr::Logical { op, lhs, rhs } => {
            eval_logical(*op, lhs, rhs, src, ctx, locals, call_depth, wp, steps)
        }
        Expr::Convert { lhs, rhs, rhs_src } => {
            let lval = eval_expr_mode(lhs, src, ctx, locals, call_depth, false, steps)?;
            let target = eval_expr_mode(rhs, src, ctx, locals, call_depth, true, steps)?;
            eval_convert(lval, target, rhs_src, wp, ctx.limits, ctx.cancel, steps)
        }
        Expr::Call {
            name_start,
            name_len,
            args,
        } => {
            let name = &src[*name_start..(*name_start + *name_len)];
            if let Some(special) =
                try_eval_special_form(name, args, src, ctx, locals, call_depth, wp, steps)?
            {
                return Ok(special);
            }
            let mut eval_args = Vec::with_capacity(args.len());
            for arg in args {
                eval_args.push(eval_expr_mode(
                    arg, src, ctx, locals, call_depth, unit_mode, steps,
                )?);
            }
            eval_call(name, eval_args, ctx, locals, call_depth, wp, steps)
        }
        Expr::List(items) => eval_matrix_literal(items, src, ctx, locals, call_depth, steps),
        Expr::InlineCalculus(calc) => {
            eval_inline_calculus(calc, src, ctx, locals, call_depth, wp, steps)
        }
    }
}

/// Evaluates the derivative of `expr` with respect to `var` at `pt_val`.
///
/// Prefers exact symbolic differentiation (`cas::differentiate`) followed by arbitrary-precision
/// evaluation at `pt_val` so polynomial/elementary point derivatives produce exact results (e.g.
/// `d/dx(x^2) | x = 2 == 4`, while `d/dx(x^2 + 1e-9*x) | x = 2 == 4.000000001`). Falls back to
/// Ridders' extrapolated central-difference method when symbolic differentiation is not applicable.
#[allow(clippy::too_many_arguments)]
fn eval_point_derivative(
    expr: &Expr,
    var: &str,
    pt_val: NumericValue,
    src: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    call_depth: usize,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    // 1. Exact symbolic differentiation + arbitrary-precision point evaluation
    if let Ok(sym) = SymExpr::from_ast(expr, src, ctx.variables, ctx.limits, ctx.cancel, steps) {
        if let Ok(deriv_sym) = differentiate(&sym, var, ctx.limits, ctx.cancel, steps) {
            let deriv_src = deriv_sym.format_plain();
            if let Ok(tokens) = lexer::tokenize(&deriv_src, ctx.limits, ctx.cancel, steps) {
                if let Ok(deriv_ast) = parser::parse_expr_only(
                    &deriv_src,
                    &tokens,
                    ParseMode::Strict,
                    ctx.limits,
                    ctx.cancel,
                    steps,
                ) {
                    let mut local_map = locals.cloned().unwrap_or_default();
                    local_map.insert(var.to_string(), pt_val.clone());
                    if let Ok(exact_val) = eval_expr_mode(
                        &deriv_ast,
                        &deriv_src,
                        ctx,
                        Some(&local_map),
                        call_depth + 1,
                        false,
                        steps,
                    ) {
                        if !matches!(
                            exact_val,
                            NumericValue::Symbolic(_) | NumericValue::IndefiniteSymbolic(_)
                        ) {
                            return Ok(exact_val);
                        }
                    }
                }
            }
        }
    }

    // 2. Fallback: Ridders' numerical derivative in f64
    let pt = numeric_to_f64(&pt_val)?;
    let deriv = ridders_derivative(
        |x, st| eval_ast_f64(expr, src, ctx, var, x, locals, ctx.limits, ctx.cancel, st),
        pt,
        ctx.limits,
        ctx.cancel,
        steps,
    )?;
    f64_to_numeric(deriv)
}

#[allow(clippy::too_many_arguments)]
fn eval_inline_calculus(
    calc: &InlineCalculusExpr,
    src: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    call_depth: usize,
    wp: usize,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    match calc {
        InlineCalculusExpr::SymDiff { expr, var } => {
            let sym = SymExpr::from_ast(expr, src, ctx.variables, ctx.limits, ctx.cancel, steps)?;
            let deriv = differentiate(&sym, var, ctx.limits, ctx.cancel, steps)?;
            let simplified = cas_simplify(deriv, ctx.limits, ctx.cancel, steps)?;
            Ok(sym_to_numeric(simplified))
        }
        InlineCalculusExpr::PointDeriv { expr, var, point } => {
            let pt_val = eval_expr_mode(point, src, ctx, locals, call_depth, false, steps)?;
            eval_point_derivative(expr, var, pt_val, src, ctx, locals, call_depth, steps)
        }
        InlineCalculusExpr::DefiniteIntegral {
            expr,
            var,
            lower,
            upper,
        } => {
            let a_val = eval_expr_mode(lower, src, ctx, locals, call_depth, false, steps)?;
            let b_val = eval_expr_mode(upper, src, ctx, locals, call_depth, false, steps)?;
            let a = numeric_to_f64(&a_val)?;
            let b = numeric_to_f64(&b_val)?;
            let area = adaptive_gauss_kronrod(
                |x, st| eval_ast_f64(expr, src, ctx, var, x, locals, ctx.limits, ctx.cancel, st),
                a,
                b,
                ctx.limits,
                ctx.cancel,
                steps,
            )?;
            f64_to_numeric(area)
        }
        InlineCalculusExpr::IndefiniteIntegral { expr, var } => {
            let sym = SymExpr::from_ast(expr, src, ctx.variables, ctx.limits, ctx.cancel, steps)?;
            let antideriv = integrate_symbolic(&sym, var, ctx.limits, ctx.cancel, steps)?;
            Ok(NumericValue::IndefiniteSymbolic(antideriv))
        }
        InlineCalculusExpr::Summation {
            expr,
            var,
            start,
            end,
        }
        | InlineCalculusExpr::Product {
            expr,
            var,
            start,
            end,
        } => {
            let is_sum = matches!(calc, InlineCalculusExpr::Summation { .. });
            let s_val = eval_expr_mode(start, src, ctx, locals, call_depth, false, steps)?;
            let e_val = eval_expr_mode(end, src, ctx, locals, call_depth, false, steps)?;
            let s = numeric_to_i64(&s_val)?;
            let e = numeric_to_i64(&e_val)?;
            if s > e {
                return Ok(NumericValue::Exact(if is_sum {
                    RBig::ZERO
                } else {
                    RBig::ONE
                }));
            }
            let count = e.saturating_sub(s).saturating_add(1) as usize;
            if count > ctx.limits.max_steps {
                return Err(CalcError::ResourceLimitExceeded {
                    kind: ResourceLimitKind::StepBudget,
                });
            }
            let mut acc = NumericValue::Exact(if is_sum { RBig::ZERO } else { RBig::ONE });
            let mut local_map = locals.cloned().unwrap_or_default();
            for k in s..=e {
                tick_step(steps, ctx.limits, ctx.cancel)?;
                local_map.insert(var.clone(), NumericValue::Exact(RBig::from(k)));
                let term = eval_expr_mode(
                    expr,
                    src,
                    ctx,
                    Some(&local_map),
                    call_depth + 1,
                    false,
                    steps,
                )?;
                acc = eval_binary(
                    if is_sum { BinOp::Add } else { BinOp::Mul },
                    acc,
                    term,
                    wp,
                    ctx.limits,
                    ctx.cancel,
                    steps,
                )?;
            }
            Ok(acc)
        }
    }
}

#[allow(clippy::too_many_arguments)]
fn eval_matrix_literal(
    items: &[Expr],
    src: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    call_depth: usize,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    if items.is_empty() {
        return Err(CalcError::InvalidMatrixDimensions);
    }
    let all_nested = items.iter().all(|e| matches!(e, Expr::List(_)));
    let any_nested = items.iter().any(|e| matches!(e, Expr::List(_)));
    if any_nested && !all_nested {
        return Err(CalcError::InvalidMatrixDimensions);
    }

    if all_nested {
        let rows = items.len();
        if rows > ctx.limits.max_matrix_dim {
            return Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::MatrixTooLarge,
            });
        }
        let mut expected_cols: Option<usize> = None;
        let mut data = Vec::new();
        for row_expr in items {
            let Expr::List(row_items) = row_expr else {
                unreachable!();
            };
            if row_items.is_empty() {
                return Err(CalcError::InvalidMatrixDimensions);
            }
            if row_items.len() > ctx.limits.max_matrix_dim {
                return Err(CalcError::ResourceLimitExceeded {
                    kind: ResourceLimitKind::MatrixTooLarge,
                });
            }
            match expected_cols {
                None => expected_cols = Some(row_items.len()),
                Some(c) if c != row_items.len() => {
                    return Err(CalcError::InvalidMatrixDimensions);
                }
                _ => {}
            }
            for cell_expr in row_items {
                tick_step(steps, ctx.limits, ctx.cancel)?;
                let cell = eval_expr_mode(cell_expr, src, ctx, locals, call_depth, false, steps)?;
                if matches!(cell, NumericValue::Matrix(_)) {
                    return Err(CalcError::InvalidMatrixDimensions);
                }
                data.push(cell);
            }
        }
        let cols = expected_cols.unwrap_or(0);
        Ok(NumericValue::Matrix(MatrixBig::new(
            rows, cols, data, ctx.limits,
        )?))
    } else {
        // 1×n row vector literal `[1, 2, 3]`
        let cols = items.len();
        if cols > ctx.limits.max_matrix_dim {
            return Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::MatrixTooLarge,
            });
        }
        let mut data = Vec::with_capacity(cols);
        for cell_expr in items {
            tick_step(steps, ctx.limits, ctx.cancel)?;
            let cell = eval_expr_mode(cell_expr, src, ctx, locals, call_depth, false, steps)?;
            if matches!(cell, NumericValue::Matrix(_)) {
                return Err(CalcError::InvalidMatrixDimensions);
            }
            data.push(cell);
        }
        Ok(NumericValue::Matrix(MatrixBig::new(
            1, cols, data, ctx.limits,
        )?))
    }
}

#[allow(clippy::too_many_arguments)]
fn try_eval_special_form(
    name: &str,
    args: &[Expr],
    src: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    call_depth: usize,
    wp: usize,
    steps: &mut usize,
) -> Result<Option<NumericValue>, CalcError> {
    match name {
        "if" => {
            if args.len() != 3 {
                return Err(CalcError::WrongArgumentCount {
                    name: name.to_string(),
                    expected: 3,
                    found: args.len(),
                });
            }
            let cond = eval_expr_mode(&args[0], src, ctx, locals, call_depth, false, steps)?;
            let take_then = match cond {
                NumericValue::Boolean(b) => b,
                _ => return Err(CalcError::DomainError),
            };
            let branch = if take_then { &args[1] } else { &args[2] };
            let res = eval_expr_mode(branch, src, ctx, locals, call_depth, false, steps)?;
            Ok(Some(res))
        }
        "simplify" => {
            if args.len() != 1 {
                return Err(CalcError::WrongArgumentCount {
                    name: name.to_string(),
                    expected: 1,
                    found: args.len(),
                });
            }
            let sym =
                SymExpr::from_ast(&args[0], src, ctx.variables, ctx.limits, ctx.cancel, steps)?;
            let res = cas_simplify(sym, ctx.limits, ctx.cancel, steps)?;
            Ok(Some(sym_to_numeric(res)))
        }
        "expand" => {
            if args.len() != 1 {
                return Err(CalcError::WrongArgumentCount {
                    name: name.to_string(),
                    expected: 1,
                    found: args.len(),
                });
            }
            let sym =
                SymExpr::from_ast(&args[0], src, ctx.variables, ctx.limits, ctx.cancel, steps)?;
            let res = cas_expand(sym, ctx.limits, ctx.cancel, steps)?;
            Ok(Some(sym_to_numeric(res)))
        }
        "diff" => {
            if args.is_empty() || args.len() > 2 {
                return Err(CalcError::WrongArgumentCount {
                    name: name.to_string(),
                    expected: 2,
                    found: args.len(),
                });
            }
            let sym =
                SymExpr::from_ast(&args[0], src, ctx.variables, ctx.limits, ctx.cancel, steps)?;
            let var_name = if args.len() == 2 {
                extract_var_name(&args[1], src)?
            } else {
                sym.free_variables()
                    .into_iter()
                    .next()
                    .unwrap_or_else(|| "x".to_string())
            };
            let res = differentiate(&sym, &var_name, ctx.limits, ctx.cancel, steps)?;
            Ok(Some(sym_to_numeric(res)))
        }
        "lim" => {
            if args.len() < 3 || args.len() > 4 {
                return Err(CalcError::WrongArgumentCount {
                    name: name.to_string(),
                    expected: 3,
                    found: args.len(),
                });
            }
            let var_name = extract_var_name(&args[1], src)?;
            let target = eval_limit_target(&args[2], src, ctx, locals, call_depth, steps)?;
            let direction = if args.len() == 4 {
                eval_limit_direction(&args[3], src, ctx, locals, call_depth, steps)?
            } else {
                0
            };
            let val = eval_limit_expr(
                &args[0], &var_name, target, direction, src, ctx, locals, steps,
            )?;
            Ok(Some(val))
        }
        "taylor" => {
            if args.len() < 3 || args.len() > 4 {
                return Err(CalcError::WrongArgumentCount {
                    name: name.to_string(),
                    expected: 4,
                    found: args.len(),
                });
            }
            let var_name = extract_var_name(&args[1], src)?;
            let (center, order_expr) = if args.len() == 3 {
                (0.0, &args[2])
            } else {
                let a_val = eval_expr_mode(&args[2], src, ctx, locals, call_depth, false, steps)?;
                (numeric_to_f64(&a_val)?, &args[3])
            };
            let order_val = eval_expr_mode(order_expr, src, ctx, locals, call_depth, false, steps)?;
            let order_f = numeric_to_f64(&order_val)?;
            if !order_f.is_finite() || order_f < 0.0 || (order_f - order_f.round()).abs() > 1e-9 {
                return Err(CalcError::DomainError);
            }
            let order = order_f.round() as usize;
            if order > 12 {
                return Err(CalcError::ResourceLimitExceeded {
                    kind: ResourceLimitKind::StepBudget,
                });
            }
            let sym =
                SymExpr::from_ast(&args[0], src, ctx.variables, ctx.limits, ctx.cancel, steps)?;
            let poly = compute_taylor_polynomial(
                &sym,
                &var_name,
                center,
                order,
                ctx.angle_mode,
                ctx.limits,
                ctx.cancel,
                steps,
            )?;
            Ok(Some(sym_to_numeric(poly)))
        }
        "nderiv" => {
            if args.len() != 3 {
                return Err(CalcError::WrongArgumentCount {
                    name: name.to_string(),
                    expected: 3,
                    found: args.len(),
                });
            }
            let var_name = extract_var_name(&args[1], src)?;
            let pt_val = eval_expr_mode(&args[2], src, ctx, locals, call_depth, false, steps)?;
            let res = eval_point_derivative(
                &args[0], &var_name, pt_val, src, ctx, locals, call_depth, steps,
            )?;
            Ok(Some(res))
        }
        "integrate" => {
            if args.len() == 2 {
                let var_name = extract_var_name(&args[1], src)?;
                let sym =
                    SymExpr::from_ast(&args[0], src, ctx.variables, ctx.limits, ctx.cancel, steps)?;
                let antideriv = integrate_symbolic(&sym, &var_name, ctx.limits, ctx.cancel, steps)?;
                return Ok(Some(NumericValue::IndefiniteSymbolic(antideriv)));
            }
            if args.len() != 4 {
                return Err(CalcError::WrongArgumentCount {
                    name: name.to_string(),
                    expected: 4,
                    found: args.len(),
                });
            }
            let var_name = extract_var_name(&args[1], src)?;
            let a_val = eval_expr_mode(&args[2], src, ctx, locals, call_depth, false, steps)?;
            let b_val = eval_expr_mode(&args[3], src, ctx, locals, call_depth, false, steps)?;
            let a = numeric_to_f64(&a_val)?;
            let b = numeric_to_f64(&b_val)?;
            let area = adaptive_gauss_kronrod(
                |x, st| {
                    eval_ast_f64(
                        &args[0], src, ctx, &var_name, x, locals, ctx.limits, ctx.cancel, st,
                    )
                },
                a,
                b,
                ctx.limits,
                ctx.cancel,
                steps,
            )?;
            Ok(Some(f64_to_numeric(area)?))
        }
        "sum" | "prod" => {
            if args.len() != 4 {
                return Err(CalcError::WrongArgumentCount {
                    name: name.to_string(),
                    expected: 4,
                    found: args.len(),
                });
            }
            let var_name = extract_var_name(&args[1], src)?;
            let s_val = eval_expr_mode(&args[2], src, ctx, locals, call_depth, false, steps)?;
            let e_val = eval_expr_mode(&args[3], src, ctx, locals, call_depth, false, steps)?;
            let start = numeric_to_i64(&s_val)?;
            let end = numeric_to_i64(&e_val)?;
            let is_sum = name == "sum";
            if start > end {
                return Ok(Some(NumericValue::Exact(if is_sum {
                    RBig::ZERO
                } else {
                    RBig::ONE
                })));
            }
            let count = end.saturating_sub(start).saturating_add(1) as usize;
            if count > ctx.limits.max_steps {
                return Err(CalcError::ResourceLimitExceeded {
                    kind: ResourceLimitKind::StepBudget,
                });
            }
            let mut acc = NumericValue::Exact(if is_sum { RBig::ZERO } else { RBig::ONE });
            let mut local_map = locals.cloned().unwrap_or_default();
            for k in start..=end {
                tick_step(steps, ctx.limits, ctx.cancel)?;
                local_map.insert(var_name.clone(), NumericValue::Exact(RBig::from(k)));
                let term = eval_expr_mode(
                    &args[0],
                    src,
                    ctx,
                    Some(&local_map),
                    call_depth + 1,
                    false,
                    steps,
                )?;
                acc = eval_binary(
                    if is_sum { BinOp::Add } else { BinOp::Mul },
                    acc,
                    term,
                    wp,
                    ctx.limits,
                    ctx.cancel,
                    steps,
                )?;
            }
            Ok(Some(acc))
        }
        "solve" => {
            if args.len() != 2 && args.len() != 3 {
                return Err(CalcError::WrongArgumentCount {
                    name: name.to_string(),
                    expected: 2,
                    found: args.len(),
                });
            }
            let var_name = extract_var_name(&args[1], src)?;
            if args.len() == 3 {
                let g_val = eval_expr_mode(&args[2], src, ctx, locals, call_depth, false, steps)?;
                let guess = numeric_to_f64(&g_val)?;
                let root = find_root(
                    |x, st| {
                        eval_ast_f64(
                            &args[0], src, ctx, &var_name, x, locals, ctx.limits, ctx.cancel, st,
                        )
                    },
                    guess,
                    ctx.limits,
                    ctx.cancel,
                    steps,
                )?;
                Ok(Some(f64_to_numeric(root)?))
            } else {
                // Auto-probe initial guesses when user omits optional guess: `solve(x^2 - 2 = 0, x)`
                let mut last_err = CalcError::DomainError;
                for guess in [1.0, 0.0, -1.0, 2.0, -2.0] {
                    match find_root(
                        |x, st| {
                            eval_ast_f64(
                                &args[0], src, ctx, &var_name, x, locals, ctx.limits, ctx.cancel,
                                st,
                            )
                        },
                        guess,
                        ctx.limits,
                        ctx.cancel,
                        steps,
                    ) {
                        Ok(root) => return Ok(Some(f64_to_numeric(root)?)),
                        Err(CalcError::Cancelled) => return Err(CalcError::Cancelled),
                        Err(e) => last_err = e,
                    }
                }
                Err(last_err)
            }
        }
        _ => Ok(None),
    }
}

fn sym_to_numeric(sym: SymExpr) -> NumericValue {
    match sym {
        SymExpr::Const(r) => NumericValue::Exact(r),
        other => NumericValue::Symbolic(other),
    }
}

fn extract_var_name(expr: &Expr, src: &str) -> Result<String, CalcError> {
    match expr {
        Expr::Ident {
            byte_start,
            byte_len,
        } => Ok(src[*byte_start..(*byte_start + *byte_len)].to_string()),
        _ => Err(CalcError::InvalidDefinition),
    }
}

fn numeric_to_i64(val: &NumericValue) -> Result<i64, CalcError> {
    match val {
        NumericValue::Exact(r) if r.is_int() => {
            i64::try_from(r.numerator()).map_err(|_| CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::OperandTooLarge,
            })
        }
        _ => Err(CalcError::DomainError),
    }
}

fn f64_to_numeric(val: f64) -> Result<NumericValue, CalcError> {
    if !val.is_finite() {
        return Err(CalcError::DomainError);
    }
    let clean = if val.abs() < 1e-13 { 0.0 } else { val };
    let s = format!("{clean:.12}");
    let db = DBig::from_str(&s).map_err(|_| CalcError::DomainError)?;
    Ok(NumericValue::Approx(db))
}

fn negate_value(
    val: NumericValue,
    wp: usize,
    limits: &EvalLimits,
) -> Result<NumericValue, CalcError> {
    match val {
        NumericValue::Exact(r) => {
            let neg = -r;
            check_rbig_bits(&neg, limits)?;
            Ok(NumericValue::Exact(neg))
        }
        NumericValue::Approx(d) => Ok(NumericValue::Approx(-d)),
        NumericValue::Complex(c) => Ok(NumericValue::from_complex(
            ComplexBig::new(-c.re, -c.im),
            wp,
        )),
        NumericValue::Quantity {
            si_value,
            dim,
            display_unit,
            display_scale,
            affine_temp,
        } => Ok(NumericValue::Quantity {
            si_value: Box::new(negate_value(*si_value, wp, limits)?),
            dim,
            display_unit,
            display_scale,
            affine_temp,
        }),
        NumericValue::Symbolic(sym) => Ok(NumericValue::Symbolic(SymExpr::Neg(Box::new(sym)))),
        NumericValue::IndefiniteSymbolic(sym) => Ok(NumericValue::IndefiniteSymbolic(
            SymExpr::Neg(Box::new(sym)),
        )),
        NumericValue::Matrix(m) => {
            let mut neg_data = Vec::with_capacity(m.data.len());
            for cell in m.data {
                neg_data.push(negate_value(cell, wp, limits)?);
            }
            Ok(NumericValue::Matrix(MatrixBig::new(
                m.rows, m.cols, neg_data, limits,
            )?))
        }
        NumericValue::Boolean(_) => Err(CalcError::DomainError),
    }
}

fn unit_def_to_numeric(
    unit: UnitDef,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    let scale_val = if let Some(exact) = unit.scale_exact {
        NumericValue::Exact(exact)
    } else if let Some(pi_ratio) = unit.scale_pi_ratio {
        let pi = pi_dbig(wp, limits, cancel, steps)?;
        let r_f = pi_ratio.to_float::<HalfAway, 10>(wp).value();
        let fctx = fp_ctx(wp);
        NumericValue::Approx(fp_mul(&fctx, &pi, &r_f, limits)?)
    } else {
        NumericValue::Exact(RBig::ONE)
    };

    Ok(NumericValue::Quantity {
        si_value: Box::new(scale_val),
        dim: unit.dim,
        display_unit: Some(unit.symbol),
        display_scale: None,
        affine_temp: unit.affine_temp,
    })
}

fn resolve_ident(
    name: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    unit_mode: bool,
    wp: usize,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    if unit_mode {
        if let Some(unit) = lookup_unit(name) {
            return unit_def_to_numeric(unit, wp, ctx.limits, ctx.cancel, steps);
        }
    }

    if let Some(local_map) = locals {
        if let Some(v) = local_map.get(name) {
            return Ok(v.clone());
        }
    }

    // Mathematical constants & `ans`
    match name {
        "true" => return Ok(NumericValue::Boolean(true)),
        "false" => return Ok(NumericValue::Boolean(false)),
        "pi" | "\u{03C0}" => {
            return Ok(NumericValue::Approx(pi_dbig(
                wp, ctx.limits, ctx.cancel, steps,
            )?))
        }
        "tau" | "\u{03C4}" => {
            let pi = pi_dbig(wp, ctx.limits, ctx.cancel, steps)?;
            let fctx = fp_ctx(wp);
            return Ok(NumericValue::Approx(fp_mul(
                &fctx,
                &DBig::from(2),
                &pi,
                ctx.limits,
            )?));
        }
        "e" => {
            return Ok(NumericValue::Approx(e_dbig(
                wp, ctx.limits, ctx.cancel, steps,
            )?))
        }
        "phi" | "\u{03C6}" => {
            return Ok(NumericValue::Approx(phi_dbig(
                wp, ctx.limits, ctx.cancel, steps,
            )?))
        }
        "i" => {
            return Ok(NumericValue::Complex(ComplexBig::new(
                DBig::ZERO,
                DBig::ONE,
            )))
        }
        "ans" => {
            return match ctx.last_value {
                Some(v) => Ok(v.clone()),
                None => Ok(NumericValue::Exact(RBig::ZERO)),
            }
        }
        _ => {}
    }

    // User-defined session variables
    if let Some(v) = ctx.variables.get(name) {
        return Ok(v.clone());
    }

    // Repeated imaginary unit (`ii` = i^2 = -1, `iii` = i^3 = -i, `iiii` = i^4 = 1, ...)
    if name.len() >= 2 && name.bytes().all(|b| b == b'i') {
        return Ok(match name.len() % 4 {
            0 => NumericValue::Exact(RBig::ONE),
            1 => NumericValue::Complex(ComplexBig::new(DBig::ZERO, DBig::ONE)),
            2 => NumericValue::Exact(-RBig::ONE),
            3 => NumericValue::Complex(ComplexBig::new(DBig::ZERO, -DBig::ONE)),
            _ => unreachable!(),
        });
    }

    // Built-in physical constants (`c`, `G`, `h`, `hbar`, `k_B`, `N_A`, `q_e`, `eps_0`, `mu_0`)
    if let Some(pc) = lookup_physical_constant(name) {
        let parsed = NumericValue::Exact(parse_literal(pc.value_str, ctx.limits)?);
        let mut val = if pc.is_exact {
            parsed
        } else {
            NumericValue::Approx(parsed.into_dbig(wp)?)
        };
        if pc.divide_by_two_pi {
            let pi = pi_dbig(wp, ctx.limits, ctx.cancel, steps)?;
            let fctx = fp_ctx(wp);
            let two_pi = fp_mul(&fctx, &DBig::from(2), &pi, ctx.limits)?;
            let val_f = val.into_dbig(wp)?;
            val = NumericValue::Approx(fp_div(&fctx, &val_f, &two_pi, ctx.limits)?);
        }
        return Ok(NumericValue::Quantity {
            si_value: Box::new(val),
            dim: pc.dim,
            display_unit: None,
            display_scale: None,
            affine_temp: None,
        });
    }

    // Units (SI, metric prefixes, IEC binary prefixes, imperial, affine temperature)
    if let Some(unit) = lookup_unit(name) {
        return unit_def_to_numeric(unit, wp, ctx.limits, ctx.cancel, steps);
    }

    Err(CalcError::UndefinedIdentifier {
        name: name.to_string(),
    })
}

fn eval_convert(
    lhs: NumericValue,
    target: NumericValue,
    rhs_src: &str,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    let (lhs_si, lhs_dim) = match lhs {
        NumericValue::Quantity { si_value, dim, .. } => (*si_value, dim),
        other => (other, Dimension::DIMENSIONLESS),
    };

    let (target_scale, target_dim, target_unit_label, target_affine) = match target {
        NumericValue::Quantity {
            si_value,
            dim,
            display_unit,
            affine_temp,
            ..
        } => {
            let label = if !rhs_src.is_empty() {
                normalize_target_unit_label(rhs_src)
            } else {
                display_unit.unwrap_or_else(|| dim.format_si_unit())
            };
            (*si_value, dim, label, affine_temp)
        }
        other => (other, Dimension::DIMENSIONLESS, rhs_src.to_string(), None),
    };

    if lhs_dim != target_dim {
        return Err(CalcError::DimensionMismatch {
            expected: target_dim.format_dim_signature(),
            found: lhs_dim.format_dim_signature(),
        });
    }

    if target_dim.is_dimensionless() {
        return eval_binary(BinOp::Div, lhs_si, target_scale, wp, limits, cancel, steps);
    }

    Ok(NumericValue::Quantity {
        si_value: Box::new(lhs_si),
        dim: lhs_dim,
        display_unit: Some(target_unit_label),
        display_scale: if target_affine.is_some() {
            None
        } else {
            Some(Box::new(target_scale))
        },
        affine_temp: target_affine,
    })
}

fn normalize_target_unit_label(raw: &str) -> String {
    let trimmed = raw.trim();
    match trimmed {
        "degC" => "°C".to_string(),
        "degF" => "°F".to_string(),
        "ohm" => "Ω".to_string(),
        "kph" | "kmh" => "km/h".to_string(),
        "knot" | "kn" => "knots".to_string(),
        _ => trimmed.replace(" / ", "/").replace(" * ", "*"),
    }
}

fn to_kelvin(
    val: NumericValue,
    temp: AffineTemp,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    match temp {
        AffineTemp::Celsius => {
            // K = C + 273.15
            let offset = NumericValue::Exact(parse_literal("273.15", limits)?);
            eval_binary(BinOp::Add, val, offset, wp, limits, cancel, steps)
        }
        AffineTemp::Fahrenheit => {
            // K = (F + 459.67) * 5 / 9
            let offset = NumericValue::Exact(parse_literal("459.67", limits)?);
            let shifted = eval_binary(BinOp::Add, val, offset, wp, limits, cancel, steps)?;
            let scale = NumericValue::Exact(RBig::from_parts(IBig::from(5), 9u32.into()));
            eval_binary(BinOp::Mul, shifted, scale, wp, limits, cancel, steps)
        }
    }
}

fn from_kelvin(
    kelvin: NumericValue,
    temp: AffineTemp,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    match temp {
        AffineTemp::Celsius => {
            // C = K - 273.15
            let offset = NumericValue::Exact(parse_literal("273.15", limits)?);
            eval_binary(BinOp::Sub, kelvin, offset, wp, limits, cancel, steps)
        }
        AffineTemp::Fahrenheit => {
            // F = K * 9 / 5 - 459.67
            let scale = NumericValue::Exact(RBig::from_parts(IBig::from(9), 5u32.into()));
            let scaled = eval_binary(BinOp::Mul, kelvin, scale, wp, limits, cancel, steps)?;
            let offset = NumericValue::Exact(parse_literal("459.67", limits)?);
            eval_binary(BinOp::Sub, scaled, offset, wp, limits, cancel, steps)
        }
    }
}

fn expect_arity(name: &str, args: &[NumericValue], expected: usize) -> Result<(), CalcError> {
    if args.len() != expected {
        Err(CalcError::WrongArgumentCount {
            name: name.to_string(),
            expected,
            found: args.len(),
        })
    } else {
        Ok(())
    }
}

#[allow(clippy::too_many_arguments)]
fn eval_call(
    name: &str,
    args: Vec<NumericValue>,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    call_depth: usize,
    wp: usize,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    if let Some(res) = try_eval_builtin(name, &args, ctx, wp, steps)? {
        return Ok(res);
    }

    if let Some(registry) = ctx.extensions {
        if !registry.is_empty() {
            if let Ok(f_args) = args
                .iter()
                .map(numeric_to_f64)
                .collect::<Result<Vec<f64>, CalcError>>()
            {
                if let Some(ext_res) =
                    registry.dispatch_function(name, &f_args, ctx.limits, ctx.cancel)
                {
                    return f64_to_numeric(ext_res?);
                }
            }
        }
    }

    if let Some(func) = ctx.functions.get(name) {
        if args.len() != func.params.len() {
            return Err(CalcError::WrongArgumentCount {
                name: name.to_string(),
                expected: func.params.len(),
                found: args.len(),
            });
        }
        let next_depth = call_depth.saturating_add(1);
        if next_depth > ctx.limits.max_ast_depth {
            return Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::CallDepth,
            });
        }

        let mut local_scope = BTreeMap::new();
        for (p, v) in func.params.iter().zip(args) {
            local_scope.insert(p.clone(), v);
        }

        let tokens = lexer::tokenize(&func.body, ctx.limits, ctx.cancel, steps)?;
        let body_ast = parser::parse_expr_only(
            &func.body,
            &tokens,
            ParseMode::Strict,
            ctx.limits,
            ctx.cancel,
            steps,
        )?;
        return eval_expr(
            &body_ast,
            &func.body,
            ctx,
            Some(&local_scope),
            next_depth,
            steps,
        );
    }

    if args.len() == 1 {
        if let Ok(var_val) = resolve_ident(name, ctx, locals, false, wp, steps) {
            return eval_binary(
                BinOp::Mul,
                var_val,
                args.into_iter().next().unwrap(),
                wp,
                ctx.limits,
                ctx.cancel,
                steps,
            );
        }
    }

    Err(CalcError::UndefinedIdentifier {
        name: name.to_string(),
    })
}

fn extract_trig_radians(
    arg: &NumericValue,
    angle_mode: AngleMode,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    match arg {
        NumericValue::Quantity { si_value, dim, .. } if *dim == Dimension::ANGLE => {
            si_value.as_ref().clone().into_dbig(wp)
        }
        other => {
            let x = other.clone().into_dbig(wp)?;
            angle_to_radians(&x, angle_mode, wp, limits, cancel, steps)
        }
    }
}

pub(crate) fn canonical_builtin_name(name: &str) -> &str {
    match name {
        "sen" => "sin",
        "tg" => "tan",
        "ctg" | "cotg" => "cot",
        "cosec" | "cossec" => "csc",
        "senh" => "sinh",
        "tgh" => "tanh",
        "ctgh" | "cotgh" => "coth",
        "cosech" | "cossech" => "csch",
        "arcsin" | "arcsen" | "asen" => "asin",
        "arccos" => "acos",
        "arctan" | "arctg" | "atg" => "atan",
        "arccsc" | "arccosec" | "arccossec" | "acosec" | "acossec" => "acsc",
        "arcsec" => "asec",
        "arccot" | "arcctg" | "arccotg" | "actg" | "acotg" => "acot",
        "arsinh" | "arcsinh" | "arsenh" | "arcsenh" | "asenh" => "asinh",
        "arcosh" | "arccosh" => "acosh",
        "artanh" | "arctanh" | "artgh" | "arctgh" | "atgh" => "atanh",
        "arcsch" | "arccsch" | "arcosech" | "arccosech" | "arccossech" => "acsch",
        "arsech" | "arcsech" => "asech",
        "arcoth" | "arccoth" | "arcotgh" | "arccotgh" | "acotgh" => "acoth",
        "log10" | "lg" => "log",
        "nCr" | "ncr" | "comb" => "ncr",
        "nPr" | "npr" | "perm" => "npr",
        "gcd" | "mdc" => "gcd",
        "lcm" | "mmc" => "lcm",
        "sgn" => "sign",
        other => other,
    }
}

fn try_eval_builtin(
    name: &str,
    args: &[NumericValue],
    ctx: &EvalContext<'_>,
    wp: usize,
    steps: &mut usize,
) -> Result<Option<NumericValue>, CalcError> {
    let fctx = fp_ctx(wp);
    let limits = ctx.limits;
    let cancel = ctx.cancel;

    let canonical_name = canonical_builtin_name(name);

    let res = match canonical_name {
        "sin" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    NumericValue::from_complex(c_sin(c, wp, limits, cancel, steps)?, wp)
                }
                other => {
                    let rad =
                        extract_trig_radians(other, ctx.angle_mode, wp, limits, cancel, steps)?;
                    let (s, _) = sin_cos_rad(&rad, wp, limits, cancel, steps)?;
                    NumericValue::Approx(s)
                }
            }
        }
        "cos" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    NumericValue::from_complex(c_cos(c, wp, limits, cancel, steps)?, wp)
                }
                other => {
                    let rad =
                        extract_trig_radians(other, ctx.angle_mode, wp, limits, cancel, steps)?;
                    let (_, c) = sin_cos_rad(&rad, wp, limits, cancel, steps)?;
                    NumericValue::Approx(c)
                }
            }
        }
        "tan" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    NumericValue::from_complex(c_tan(c, wp, limits, cancel, steps)?, wp)
                }
                other => {
                    let rad =
                        extract_trig_radians(other, ctx.angle_mode, wp, limits, cancel, steps)?;
                    let (s, c) = sin_cos_rad(&rad, wp, limits, cancel, steps)?;
                    if c.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    let t = snap_zero(fp_div(&fctx, &s, &c, limits)?, wp);
                    NumericValue::Approx(t)
                }
            }
        }
        "csc" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    let s = c_sin(c, wp, limits, cancel, steps)?;
                    NumericValue::from_complex(
                        c_div(&ComplexBig::real(DBig::ONE), &s, wp, limits)?,
                        wp,
                    )
                }
                other => {
                    let rad =
                        extract_trig_radians(other, ctx.angle_mode, wp, limits, cancel, steps)?;
                    let (s, _) = sin_cos_rad(&rad, wp, limits, cancel, steps)?;
                    if s.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    NumericValue::Approx(fp_div(&fctx, &DBig::ONE, &s, limits)?)
                }
            }
        }
        "sec" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    let cv = c_cos(c, wp, limits, cancel, steps)?;
                    NumericValue::from_complex(
                        c_div(&ComplexBig::real(DBig::ONE), &cv, wp, limits)?,
                        wp,
                    )
                }
                other => {
                    let rad =
                        extract_trig_radians(other, ctx.angle_mode, wp, limits, cancel, steps)?;
                    let (_, c) = sin_cos_rad(&rad, wp, limits, cancel, steps)?;
                    if c.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    NumericValue::Approx(fp_div(&fctx, &DBig::ONE, &c, limits)?)
                }
            }
        }
        "cot" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    let s = c_sin(c, wp, limits, cancel, steps)?;
                    let cv = c_cos(c, wp, limits, cancel, steps)?;
                    NumericValue::from_complex(c_div(&cv, &s, wp, limits)?, wp)
                }
                other => {
                    let rad =
                        extract_trig_radians(other, ctx.angle_mode, wp, limits, cancel, steps)?;
                    let (s, c) = sin_cos_rad(&rad, wp, limits, cancel, steps)?;
                    if s.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    let v = snap_zero(fp_div(&fctx, &c, &s, limits)?, wp);
                    NumericValue::Approx(v)
                }
            }
        }
        "asin" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    NumericValue::from_complex(c_asin(c, wp, limits, cancel, steps)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    if x.clone().abs() > DBig::ONE {
                        let c = ComplexBig::real(x);
                        NumericValue::from_complex(c_asin(&c, wp, limits, cancel, steps)?, wp)
                    } else if x.clone().abs() == DBig::ONE {
                        let pi = pi_dbig(wp, limits, cancel, steps)?;
                        let mut rad = fp_div(&fctx, &pi, &DBig::from(2), limits)?;
                        if x.sign() == Sign::Negative {
                            rad = -rad;
                        }
                        NumericValue::Approx(radians_to_angle(
                            &rad,
                            ctx.angle_mode,
                            wp,
                            limits,
                            cancel,
                            steps,
                        )?)
                    } else {
                        let x2 = fp_mul(&fctx, &x, &x, limits)?;
                        let one_m_x2 = fp_sub(&fctx, &DBig::ONE, &x2, limits)?;
                        let root = sqrt_real(&one_m_x2, wp, limits, cancel, steps)?;
                        let ratio = fp_div(&fctx, &x, &root, limits)?;
                        let rad = atan_rad(&ratio, wp, limits, cancel, steps)?;
                        NumericValue::Approx(radians_to_angle(
                            &rad,
                            ctx.angle_mode,
                            wp,
                            limits,
                            cancel,
                            steps,
                        )?)
                    }
                }
            }
        }
        "acos" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    NumericValue::from_complex(c_acos(c, wp, limits, cancel, steps)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    if x.clone().abs() > DBig::ONE {
                        let c = ComplexBig::real(x);
                        NumericValue::from_complex(c_acos(&c, wp, limits, cancel, steps)?, wp)
                    } else {
                        let pi = pi_dbig(wp, limits, cancel, steps)?;
                        let half_pi = fp_div(&fctx, &pi, &DBig::from(2), limits)?;
                        let rad = if x.clone().abs() == DBig::ONE {
                            if x.sign() == Sign::Positive {
                                DBig::ZERO
                            } else {
                                pi
                            }
                        } else {
                            let x2 = fp_mul(&fctx, &x, &x, limits)?;
                            let one_m_x2 = fp_sub(&fctx, &DBig::ONE, &x2, limits)?;
                            let root = sqrt_real(&one_m_x2, wp, limits, cancel, steps)?;
                            let ratio = fp_div(&fctx, &x, &root, limits)?;
                            let a = atan_rad(&ratio, wp, limits, cancel, steps)?;
                            fp_sub(&fctx, &half_pi, &a, limits)?
                        };
                        NumericValue::Approx(radians_to_angle(
                            &rad,
                            ctx.angle_mode,
                            wp,
                            limits,
                            cancel,
                            steps,
                        )?)
                    }
                }
            }
        }
        "atan" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    NumericValue::from_complex(c_atan(c, wp, limits, cancel, steps)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    let rad = atan_rad(&x, wp, limits, cancel, steps)?;
                    NumericValue::Approx(radians_to_angle(
                        &rad,
                        ctx.angle_mode,
                        wp,
                        limits,
                        cancel,
                        steps,
                    )?)
                }
            }
        }
        "atan2" => {
            expect_arity(name, args, 2)?;
            let y = args[0].clone().into_dbig(wp)?;
            let x = args[1].clone().into_dbig(wp)?;
            let rad = atan2_rad(&y, &x, wp, limits, cancel, steps)?;
            NumericValue::Approx(radians_to_angle(
                &rad,
                ctx.angle_mode,
                wp,
                limits,
                cancel,
                steps,
            )?)
        }
        "acsc" => {
            expect_arity(name, args, 1)?;
            let inv = match &args[0] {
                NumericValue::Complex(c) => {
                    if c.is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    NumericValue::from_complex(
                        c_div(&ComplexBig::real(DBig::ONE), c, wp, limits)?,
                        wp,
                    )
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    if x.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    NumericValue::Approx(fp_div(&fctx, &DBig::ONE, &x, limits)?)
                }
            };
            try_eval_builtin("asin", &[inv], ctx, wp, steps)?.ok_or(CalcError::DomainError)?
        }
        "asec" => {
            expect_arity(name, args, 1)?;
            let inv = match &args[0] {
                NumericValue::Complex(c) => {
                    if c.is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    NumericValue::from_complex(
                        c_div(&ComplexBig::real(DBig::ONE), c, wp, limits)?,
                        wp,
                    )
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    if x.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    NumericValue::Approx(fp_div(&fctx, &DBig::ONE, &x, limits)?)
                }
            };
            try_eval_builtin("acos", &[inv], ctx, wp, steps)?.ok_or(CalcError::DomainError)?
        }
        "acot" => {
            expect_arity(name, args, 1)?;
            let pi = pi_dbig(wp, limits, cancel, steps)?;
            let half_pi = fp_div(&fctx, &pi, &DBig::from(2), limits)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    let a = c_atan(c, wp, limits, cancel, steps)?;
                    NumericValue::from_complex(
                        c_sub(&ComplexBig::real(half_pi), &a, wp, limits)?,
                        wp,
                    )
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    let a = atan_rad(&x, wp, limits, cancel, steps)?;
                    let rad = fp_sub(&fctx, &half_pi, &a, limits)?;
                    NumericValue::Approx(radians_to_angle(
                        &rad,
                        ctx.angle_mode,
                        wp,
                        limits,
                        cancel,
                        steps,
                    )?)
                }
            }
        }
        "sinh" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    NumericValue::from_complex(c_sinh(c, wp, limits, cancel, steps)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    NumericValue::Approx(sinh_real(&x, wp, limits, cancel, steps)?)
                }
            }
        }
        "cosh" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    NumericValue::from_complex(c_cosh(c, wp, limits, cancel, steps)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    NumericValue::Approx(cosh_real(&x, wp, limits, cancel, steps)?)
                }
            }
        }
        "tanh" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    NumericValue::from_complex(c_tanh(c, wp, limits, cancel, steps)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    NumericValue::Approx(tanh_real(&x, wp, limits, cancel, steps)?)
                }
            }
        }
        "csch" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    let s = c_sinh(c, wp, limits, cancel, steps)?;
                    NumericValue::from_complex(
                        c_div(&ComplexBig::real(DBig::ONE), &s, wp, limits)?,
                        wp,
                    )
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    if x.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    let s = sinh_real(&x, wp, limits, cancel, steps)?;
                    if s.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    NumericValue::Approx(fp_div(&fctx, &DBig::ONE, &s, limits)?)
                }
            }
        }
        "sech" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    let cv = c_cosh(c, wp, limits, cancel, steps)?;
                    NumericValue::from_complex(
                        c_div(&ComplexBig::real(DBig::ONE), &cv, wp, limits)?,
                        wp,
                    )
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    let cv = cosh_real(&x, wp, limits, cancel, steps)?;
                    NumericValue::Approx(fp_div(&fctx, &DBig::ONE, &cv, limits)?)
                }
            }
        }
        "coth" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    let s = c_sinh(c, wp, limits, cancel, steps)?;
                    let cv = c_cosh(c, wp, limits, cancel, steps)?;
                    NumericValue::from_complex(c_div(&cv, &s, wp, limits)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    if x.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    let s = sinh_real(&x, wp, limits, cancel, steps)?;
                    if s.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    let cv = cosh_real(&x, wp, limits, cancel, steps)?;
                    NumericValue::Approx(fp_div(&fctx, &cv, &s, limits)?)
                }
            }
        }
        "asinh" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    let c2 = c_mul(c, c, wp, limits)?;
                    let c2p1 = c_add(&c2, &ComplexBig::real(DBig::ONE), wp, limits)?;
                    let root = c_sqrt(&c2p1, wp, limits, cancel, steps)?;
                    let sum = c_add(c, &root, wp, limits)?;
                    NumericValue::from_complex(c_ln(&sum, wp, limits, cancel, steps)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    let neg = x.sign() == Sign::Negative;
                    let ax = x.abs();
                    let ax2 = fp_mul(&fctx, &ax, &ax, limits)?;
                    let ax2p1 = fp_add(&fctx, &ax2, &DBig::ONE, limits)?;
                    let root = sqrt_real(&ax2p1, wp, limits, cancel, steps)?;
                    let arg = fp_add(&fctx, &ax, &root, limits)?;
                    let mut res = ln_real(&arg, wp, limits, cancel, steps)?;
                    if neg {
                        res = -res;
                    }
                    NumericValue::Approx(snap_zero(res, wp))
                }
            }
        }
        "acosh" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    let cm1 = c_sub(c, &ComplexBig::real(DBig::ONE), wp, limits)?;
                    let cp1 = c_add(c, &ComplexBig::real(DBig::ONE), wp, limits)?;
                    let r1 = c_sqrt(&cm1, wp, limits, cancel, steps)?;
                    let r2 = c_sqrt(&cp1, wp, limits, cancel, steps)?;
                    let prod = c_mul(&r1, &r2, wp, limits)?;
                    let sum = c_add(c, &prod, wp, limits)?;
                    NumericValue::from_complex(c_ln(&sum, wp, limits, cancel, steps)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    if x >= DBig::ONE {
                        let x2 = fp_mul(&fctx, &x, &x, limits)?;
                        let x2m1 = fp_sub(&fctx, &x2, &DBig::ONE, limits)?;
                        let root = sqrt_real(&x2m1, wp, limits, cancel, steps)?;
                        let arg = fp_add(&fctx, &x, &root, limits)?;
                        NumericValue::Approx(snap_zero(
                            ln_real(&arg, wp, limits, cancel, steps)?,
                            wp,
                        ))
                    } else {
                        let c = ComplexBig::real(x);
                        let cm1 = c_sub(&c, &ComplexBig::real(DBig::ONE), wp, limits)?;
                        let cp1 = c_add(&c, &ComplexBig::real(DBig::ONE), wp, limits)?;
                        let r1 = c_sqrt(&cm1, wp, limits, cancel, steps)?;
                        let r2 = c_sqrt(&cp1, wp, limits, cancel, steps)?;
                        let prod = c_mul(&r1, &r2, wp, limits)?;
                        let sum = c_add(&c, &prod, wp, limits)?;
                        NumericValue::from_complex(c_ln(&sum, wp, limits, cancel, steps)?, wp)
                    }
                }
            }
        }
        "atanh" => {
            expect_arity(name, args, 1)?;
            let half = DBig::from_parts(IBig::from(5), -1);
            match &args[0] {
                NumericValue::Complex(c) => {
                    let one = ComplexBig::real(DBig::ONE);
                    let num = c_add(&one, c, wp, limits)?;
                    let den = c_sub(&one, c, wp, limits)?;
                    if num.is_zero() || den.is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    let ratio = c_div(&num, &den, wp, limits)?;
                    let l = c_ln(&ratio, wp, limits, cancel, steps)?;
                    NumericValue::from_complex(c_mul(&ComplexBig::real(half), &l, wp, limits)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    let ax = x.clone().abs();
                    if ax == DBig::ONE {
                        return Err(CalcError::DomainError);
                    } else if ax < DBig::ONE {
                        let num = fp_add(&fctx, &DBig::ONE, &x, limits)?;
                        let den = fp_sub(&fctx, &DBig::ONE, &x, limits)?;
                        let ratio = fp_div(&fctx, &num, &den, limits)?;
                        let l = ln_real(&ratio, wp, limits, cancel, steps)?;
                        NumericValue::Approx(snap_zero(fp_mul(&fctx, &half, &l, limits)?, wp))
                    } else {
                        let c = ComplexBig::real(x);
                        let one = ComplexBig::real(DBig::ONE);
                        let num = c_add(&one, &c, wp, limits)?;
                        let den = c_sub(&one, &c, wp, limits)?;
                        let ratio = c_div(&num, &den, wp, limits)?;
                        let l = c_ln(&ratio, wp, limits, cancel, steps)?;
                        NumericValue::from_complex(
                            c_mul(&ComplexBig::real(half), &l, wp, limits)?,
                            wp,
                        )
                    }
                }
            }
        }
        "acsch" => {
            expect_arity(name, args, 1)?;
            let inv = match &args[0] {
                NumericValue::Complex(c) => {
                    if c.is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    NumericValue::from_complex(
                        c_div(&ComplexBig::real(DBig::ONE), c, wp, limits)?,
                        wp,
                    )
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    if x.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    NumericValue::Approx(fp_div(&fctx, &DBig::ONE, &x, limits)?)
                }
            };
            try_eval_builtin("asinh", &[inv], ctx, wp, steps)?.ok_or(CalcError::DomainError)?
        }
        "asech" => {
            expect_arity(name, args, 1)?;
            let inv = match &args[0] {
                NumericValue::Complex(c) => {
                    if c.is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    NumericValue::from_complex(
                        c_div(&ComplexBig::real(DBig::ONE), c, wp, limits)?,
                        wp,
                    )
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    if x.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    NumericValue::Approx(fp_div(&fctx, &DBig::ONE, &x, limits)?)
                }
            };
            try_eval_builtin("acosh", &[inv], ctx, wp, steps)?.ok_or(CalcError::DomainError)?
        }
        "acoth" => {
            expect_arity(name, args, 1)?;
            let inv = match &args[0] {
                NumericValue::Complex(c) => {
                    if c.is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    NumericValue::from_complex(
                        c_div(&ComplexBig::real(DBig::ONE), c, wp, limits)?,
                        wp,
                    )
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    if x.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    NumericValue::Approx(fp_div(&fctx, &DBig::ONE, &x, limits)?)
                }
            };
            try_eval_builtin("atanh", &[inv], ctx, wp, steps)?.ok_or(CalcError::DomainError)?
        }
        "ln" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    NumericValue::from_complex(c_ln(c, wp, limits, cancel, steps)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    if x.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    if x.sign() == Sign::Negative {
                        let c = ComplexBig::real(x);
                        NumericValue::from_complex(c_ln(&c, wp, limits, cancel, steps)?, wp)
                    } else {
                        NumericValue::Approx(ln_real(&x, wp, limits, cancel, steps)?)
                    }
                }
            }
        }
        "log10" => {
            expect_arity(name, args, 1)?;
            let ln10 = ln_real(&DBig::from(10), wp, limits, cancel, steps)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    let l = c_ln(c, wp, limits, cancel, steps)?;
                    NumericValue::from_complex(c_div(&l, &ComplexBig::real(ln10), wp, limits)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    if x.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    if x.sign() == Sign::Negative {
                        let l = c_ln(&ComplexBig::real(x), wp, limits, cancel, steps)?;
                        NumericValue::from_complex(
                            c_div(&l, &ComplexBig::real(ln10), wp, limits)?,
                            wp,
                        )
                    } else {
                        let lx = ln_real(&x, wp, limits, cancel, steps)?;
                        NumericValue::Approx(fp_div(&fctx, &lx, &ln10, limits)?)
                    }
                }
            }
        }
        "log2" => {
            expect_arity(name, args, 1)?;
            let ln2 = ln_real(&DBig::from(2), wp, limits, cancel, steps)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    let l = c_ln(c, wp, limits, cancel, steps)?;
                    NumericValue::from_complex(c_div(&l, &ComplexBig::real(ln2), wp, limits)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    if x.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    if x.sign() == Sign::Negative {
                        let l = c_ln(&ComplexBig::real(x), wp, limits, cancel, steps)?;
                        NumericValue::from_complex(
                            c_div(&l, &ComplexBig::real(ln2), wp, limits)?,
                            wp,
                        )
                    } else {
                        let lx = ln_real(&x, wp, limits, cancel, steps)?;
                        NumericValue::Approx(fp_div(&fctx, &lx, &ln2, limits)?)
                    }
                }
            }
        }
        "log" => {
            if args.len() == 1 {
                let ln10 = ln_real(&DBig::from(10), wp, limits, cancel, steps)?;
                let l = c_ln(
                    &args[0].clone().into_complex(wp)?,
                    wp,
                    limits,
                    cancel,
                    steps,
                )?;
                NumericValue::from_complex(c_div(&l, &ComplexBig::real(ln10), wp, limits)?, wp)
            } else if args.len() == 2 {
                // `log(x; base)` = ln(x) / ln(base)
                let val_c = args[0].clone().into_complex(wp)?;
                let base_c = args[1].clone().into_complex(wp)?;
                let lb = c_ln(&base_c, wp, limits, cancel, steps)?;
                if lb.is_zero() {
                    return Err(CalcError::DomainError);
                }
                let lv = c_ln(&val_c, wp, limits, cancel, steps)?;
                NumericValue::from_complex(c_div(&lv, &lb, wp, limits)?, wp)
            } else {
                return Err(CalcError::WrongArgumentCount {
                    name: name.to_string(),
                    expected: 2,
                    found: args.len(),
                });
            }
        }
        "floor" => {
            expect_arity(name, args, 1)?;
            let r = numeric_to_rbig_for_rounding(&args[0], wp, limits)?;
            let q = floor_rbig(&r);
            NumericValue::Exact(RBig::from(q))
        }
        "ceil" => {
            expect_arity(name, args, 1)?;
            let r = numeric_to_rbig_for_rounding(&args[0], wp, limits)?;
            let q = ceil_rbig(&r);
            NumericValue::Exact(RBig::from(q))
        }
        "round" => {
            if args.len() != 1 && args.len() != 2 {
                return Err(CalcError::WrongArgumentCount {
                    name: name.to_string(),
                    expected: 1,
                    found: args.len(),
                });
            }
            let r = numeric_to_rbig_for_rounding(&args[0], wp, limits)?;
            let decimals: i32 = if args.len() == 2 {
                let d_ibig = extract_exact_ibig(&args[1])?;
                let d_i32 = i32::try_from(&d_ibig).map_err(|_| CalcError::DomainError)?;
                if !(-1000..=1000).contains(&d_i32) {
                    return Err(CalcError::ResourceLimitExceeded {
                        kind: ResourceLimitKind::ExponentTooLarge,
                    });
                }
                d_i32
            } else {
                0
            };
            let rounded = round_rbig_decimals(&r, decimals, limits)?;
            NumericValue::Exact(rounded)
        }
        "sign" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    if c.is_zero() {
                        NumericValue::Exact(RBig::ZERO)
                    } else {
                        let mag = c_abs(c, wp, limits, cancel, steps)?;
                        NumericValue::from_complex(
                            c_div(c, &ComplexBig::real(mag), wp, limits)?,
                            wp,
                        )
                    }
                }
                NumericValue::Exact(r) => {
                    if r.is_zero() {
                        NumericValue::Exact(RBig::ZERO)
                    } else if r.sign() == Sign::Negative {
                        NumericValue::Exact(-RBig::ONE)
                    } else {
                        NumericValue::Exact(RBig::ONE)
                    }
                }
                other => {
                    let d = other.clone().into_dbig(wp)?;
                    if d.repr().significand().is_zero() {
                        NumericValue::Exact(RBig::ZERO)
                    } else if d.sign() == Sign::Negative {
                        NumericValue::Exact(-RBig::ONE)
                    } else {
                        NumericValue::Exact(RBig::ONE)
                    }
                }
            }
        }
        "ncr" => {
            expect_arity(name, args, 2)?;
            eval_ncr(&args[0], &args[1], limits, cancel, steps)?
        }
        "npr" => {
            expect_arity(name, args, 2)?;
            eval_npr(&args[0], &args[1], limits, cancel, steps)?
        }
        "gcd" => {
            expect_arity(name, args, 2)?;
            eval_gcd(&args[0], &args[1], limits, cancel, steps)?
        }
        "lcm" => {
            expect_arity(name, args, 2)?;
            eval_lcm(&args[0], &args[1], limits, cancel, steps)?
        }
        "mod" => {
            expect_arity(name, args, 2)?;
            eval_mod(&args[0], &args[1], wp, limits)?
        }
        "exp" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    NumericValue::from_complex(c_exp(c, wp, limits, cancel, steps)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    NumericValue::Approx(exp_real(&x, wp, limits, cancel, steps)?)
                }
            }
        }
        "sqrt" => {
            expect_arity(name, args, 1)?;
            eval_sqrt(args[0].clone(), wp, limits, cancel, steps)?
        }
        "cbrt" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Quantity { si_value, dim, .. } => {
                    let root_dim = dim
                        .root_int(3)
                        .ok_or_else(|| CalcError::DimensionMismatch {
                            expected: "D^3".to_string(),
                            found: dim.format_dim_signature(),
                        })?;
                    let x = si_value.as_ref().clone().into_dbig(wp)?;
                    let r = cbrt_real(&x, wp, limits, cancel, steps)?;
                    NumericValue::Quantity {
                        si_value: Box::new(NumericValue::Approx(r)),
                        dim: root_dim,
                        display_unit: None,
                        display_scale: None,
                        affine_temp: None,
                    }
                }
                NumericValue::Complex(c) => {
                    let third = fp_div(&fctx, &DBig::ONE, &DBig::from(3), limits)?;
                    NumericValue::from_complex(
                        c_pow(c, &ComplexBig::real(third), wp, limits, cancel, steps)?,
                        wp,
                    )
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    NumericValue::Approx(cbrt_real(&x, wp, limits, cancel, steps)?)
                }
            }
        }
        "abs" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Exact(r) => NumericValue::Exact(r.clone().abs()),
                NumericValue::Approx(d) => NumericValue::Approx(d.clone().abs()),
                NumericValue::Complex(c) => {
                    NumericValue::Approx(c_abs(c, wp, limits, cancel, steps)?)
                }
                NumericValue::Quantity {
                    si_value,
                    dim,
                    display_unit,
                    display_scale,
                    affine_temp,
                } => {
                    let abs_inner = match si_value.as_ref() {
                        NumericValue::Exact(r) => NumericValue::Exact(r.clone().abs()),
                        NumericValue::Approx(d) => NumericValue::Approx(d.clone().abs()),
                        NumericValue::Complex(c) => {
                            NumericValue::Approx(c_abs(c, wp, limits, cancel, steps)?)
                        }
                        NumericValue::Quantity { .. }
                        | NumericValue::Symbolic(_)
                        | NumericValue::IndefiniteSymbolic(_)
                        | NumericValue::Matrix(_)
                        | NumericValue::Boolean(_) => unreachable!(),
                    };
                    NumericValue::Quantity {
                        si_value: Box::new(abs_inner),
                        dim: *dim,
                        display_unit: display_unit.clone(),
                        display_scale: display_scale.clone(),
                        affine_temp: *affine_temp,
                    }
                }
                NumericValue::Symbolic(sym) | NumericValue::IndefiniteSymbolic(sym) => {
                    NumericValue::Symbolic(SymExpr::Call("abs".to_string(), vec![sym.clone()]))
                }
                NumericValue::Matrix(_) => return Err(CalcError::InvalidMatrixDimensions),
                NumericValue::Boolean(_) => return Err(CalcError::DomainError),
            }
        }
        "factorial" => {
            expect_arity(name, args, 1)?;
            eval_factorial(args[0].clone(), wp, limits, cancel, steps)?
        }
        "gamma" => {
            expect_arity(name, args, 1)?;
            let x = args[0].clone().into_dbig(wp)?;
            NumericValue::Approx(gamma_real(&x, wp, limits, cancel, steps)?)
        }
        "re" => {
            expect_arity(name, args, 1)?;
            let c = args[0].clone().into_complex(wp)?;
            NumericValue::Approx(c.re)
        }
        "im" => {
            expect_arity(name, args, 1)?;
            let c = args[0].clone().into_complex(wp)?;
            NumericValue::Approx(c.im)
        }
        "arg" => {
            expect_arity(name, args, 1)?;
            let c = args[0].clone().into_complex(wp)?;
            let rad = c_arg(&c, wp, limits, cancel, steps)?;
            NumericValue::Approx(radians_to_angle(
                &rad,
                ctx.angle_mode,
                wp,
                limits,
                cancel,
                steps,
            )?)
        }
        "conj" => {
            expect_arity(name, args, 1)?;
            let c = args[0].clone().into_complex(wp)?;
            NumericValue::from_complex(ComplexBig::new(c.re, -c.im), wp)
        }
        "transpose" => {
            expect_arity(name, args, 1)?;
            let NumericValue::Matrix(m) = &args[0] else {
                return Err(CalcError::InvalidMatrixDimensions);
            };
            NumericValue::Matrix(mat_transpose(m, limits, cancel, steps)?)
        }
        "trace" => {
            expect_arity(name, args, 1)?;
            let NumericValue::Matrix(m) = &args[0] else {
                return Err(CalcError::InvalidMatrixDimensions);
            };
            mat_trace(m, limits, cancel, steps)?
        }
        "det" => {
            expect_arity(name, args, 1)?;
            let NumericValue::Matrix(m) = &args[0] else {
                return Err(CalcError::InvalidMatrixDimensions);
            };
            mat_det(m, limits, cancel, steps)?
        }
        "inv" => {
            expect_arity(name, args, 1)?;
            let NumericValue::Matrix(m) = &args[0] else {
                return Err(CalcError::InvalidMatrixDimensions);
            };
            NumericValue::Matrix(mat_inv(m, limits, cancel, steps)?)
        }
        "rref" => {
            expect_arity(name, args, 1)?;
            let NumericValue::Matrix(m) = &args[0] else {
                return Err(CalcError::InvalidMatrixDimensions);
            };
            let (reduced, _) = mat_rref(m, limits, cancel, steps)?;
            NumericValue::Matrix(reduced)
        }
        "rank" => {
            expect_arity(name, args, 1)?;
            let NumericValue::Matrix(m) = &args[0] else {
                return Err(CalcError::InvalidMatrixDimensions);
            };
            let (_, r) = mat_rref(m, limits, cancel, steps)?;
            NumericValue::Exact(RBig::from(r))
        }
        "linsolve" => {
            expect_arity(name, args, 2)?;
            let (NumericValue::Matrix(a), NumericValue::Matrix(b)) = (&args[0], &args[1]) else {
                return Err(CalcError::InvalidMatrixDimensions);
            };
            NumericValue::Matrix(mat_linsolve(a, b, limits, cancel, steps)?)
        }
        "eigenvals" => {
            expect_arity(name, args, 1)?;
            let NumericValue::Matrix(m) = &args[0] else {
                return Err(CalcError::InvalidMatrixDimensions);
            };
            NumericValue::Matrix(mat_eigenvals(m, limits, cancel, steps)?)
        }
        "norm" => {
            expect_arity(name, args, 1)?;
            let NumericValue::Matrix(m) = &args[0] else {
                return Err(CalcError::InvalidMatrixDimensions);
            };
            matrix_frobenius_norm(m, limits, cancel)?
        }
        "cond" => {
            expect_arity(name, args, 1)?;
            let NumericValue::Matrix(m) = &args[0] else {
                return Err(CalcError::InvalidMatrixDimensions);
            };
            matrix_condition_number(m, limits, cancel)?
        }
        "mean" => {
            let data = extract_f64_data(args)?;
            f64_to_numeric(stats_mean(&data, limits, cancel, steps)?)?
        }
        "median" => {
            let data = extract_f64_data(args)?;
            f64_to_numeric(stats_median(&data, limits, cancel, steps)?)?
        }
        "mode" => {
            let data = extract_f64_data(args)?;
            let m = stats_mode(&data, limits, cancel, steps)?.ok_or(CalcError::DomainError)?;
            f64_to_numeric(m)?
        }
        "variance" => {
            let data = extract_f64_data(args)?;
            f64_to_numeric(stats_variance(&data, limits, cancel, steps)?)?
        }
        "stdev" => {
            let data = extract_f64_data(args)?;
            f64_to_numeric(stats_stdev(&data, limits, cancel, steps)?)?
        }
        "pop_stdev" => {
            let data = extract_f64_data(args)?;
            f64_to_numeric(stats_pop_stdev(&data, limits, cancel, steps)?)?
        }
        "quartiles" => {
            let data = extract_f64_data(args)?;
            let (q1, q2, q3) = stats_quartiles(&data, limits, cancel, steps)?;
            let cells = vec![
                f64_to_numeric(q1)?,
                f64_to_numeric(q2)?,
                f64_to_numeric(q3)?,
            ];
            NumericValue::Matrix(MatrixBig::new(1, 3, cells, limits)?)
        }
        "iqr" => {
            let data = extract_f64_data(args)?;
            f64_to_numeric(stats_iqr(&data, limits, cancel, steps)?)?
        }
        "linreg" => {
            expect_arity(name, args, 2)?;
            let xs = extract_f64_vector(&args[0])?;
            let ys = extract_f64_vector(&args[1])?;
            let reg = stats_linreg(&xs, &ys, limits, cancel, steps)?;
            // Return [slope, intercept, R^2]
            let cells = vec![
                f64_to_numeric(reg.coefficients[1])?,
                f64_to_numeric(reg.coefficients[0])?,
                f64_to_numeric(reg.r_squared)?,
            ];
            NumericValue::Matrix(MatrixBig::new(1, 3, cells, limits)?)
        }
        "polyreg" => {
            expect_arity(name, args, 3)?;
            let xs = extract_f64_vector(&args[0])?;
            let ys = extract_f64_vector(&args[1])?;
            let deg = numeric_to_i64(&args[2])?;
            if deg <= 0 {
                return Err(CalcError::DomainError);
            }
            let reg = stats_polyreg(&xs, &ys, deg as usize, limits, cancel, steps)?;
            let mut cells = Vec::with_capacity(reg.coefficients.len() + 1);
            for c in reg.coefficients {
                cells.push(f64_to_numeric(c)?);
            }
            cells.push(f64_to_numeric(reg.r_squared)?);
            let cols = cells.len();
            NumericValue::Matrix(MatrixBig::new(1, cols, cells, limits)?)
        }
        "expreg" => {
            expect_arity(name, args, 2)?;
            let xs = extract_f64_vector(&args[0])?;
            let ys = extract_f64_vector(&args[1])?;
            let reg = expreg(&xs, &ys, limits, cancel, steps)?;
            let cells = vec![
                f64_to_numeric(reg.coefficients[0])?,
                f64_to_numeric(reg.coefficients[1])?,
                f64_to_numeric(reg.r_squared)?,
            ];
            NumericValue::Matrix(MatrixBig::new(1, 3, cells, limits)?)
        }
        "normal_pdf" => {
            let (x, mean, sd) = match args.len() {
                1 => (numeric_to_f64(&args[0])?, 0.0, 1.0),
                3 => (
                    numeric_to_f64(&args[0])?,
                    numeric_to_f64(&args[1])?,
                    numeric_to_f64(&args[2])?,
                ),
                _ => {
                    return Err(CalcError::WrongArgumentCount {
                        name: name.to_string(),
                        expected: 3,
                        found: args.len(),
                    })
                }
            };
            f64_to_numeric(normal_pdf(x, mean, sd)?)?
        }
        "normal_cdf" => {
            let (x, mean, sd) = match args.len() {
                1 => (numeric_to_f64(&args[0])?, 0.0, 1.0),
                3 => (
                    numeric_to_f64(&args[0])?,
                    numeric_to_f64(&args[1])?,
                    numeric_to_f64(&args[2])?,
                ),
                _ => {
                    return Err(CalcError::WrongArgumentCount {
                        name: name.to_string(),
                        expected: 3,
                        found: args.len(),
                    })
                }
            };
            f64_to_numeric(normal_cdf(x, mean, sd)?)?
        }
        "binomial_pmf" => {
            expect_arity(name, args, 3)?;
            let k = numeric_to_i64(&args[0])?;
            let n = numeric_to_i64(&args[1])?;
            let p = numeric_to_f64(&args[2])?;
            if k < 0 || n < 0 {
                return Err(CalcError::DomainError);
            }
            f64_to_numeric(binomial_pmf(k as u64, n as u64, p)?)?
        }
        "poisson_pmf" => {
            expect_arity(name, args, 2)?;
            let k = numeric_to_i64(&args[0])?;
            let lambda = numeric_to_f64(&args[1])?;
            if k < 0 {
                return Err(CalcError::DomainError);
            }
            f64_to_numeric(poisson_pmf(k as u64, lambda)?)?
        }
        _ => return Ok(None),
    };

    Ok(Some(res))
}

fn extract_f64_vector(val: &NumericValue) -> Result<Vec<f64>, CalcError> {
    match val {
        NumericValue::Matrix(m) => m.data.iter().map(numeric_to_f64).collect(),
        other => Ok(vec![numeric_to_f64(other)?]),
    }
}

fn extract_f64_data(args: &[NumericValue]) -> Result<Vec<f64>, CalcError> {
    if args.is_empty() {
        return Err(CalcError::DomainError);
    }
    if args.len() == 1 {
        if let NumericValue::Matrix(m) = &args[0] {
            return m.data.iter().map(numeric_to_f64).collect();
        }
    }
    args.iter().map(numeric_to_f64).collect()
}

fn eval_sqrt(
    val: NumericValue,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    match val {
        NumericValue::Quantity { si_value, dim, .. } => {
            let root_dim = dim
                .root_int(2)
                .ok_or_else(|| CalcError::DimensionMismatch {
                    expected: "D^2".to_string(),
                    found: dim.format_dim_signature(),
                })?;
            let inner = eval_sqrt(*si_value, wp, limits, cancel, steps)?;
            Ok(NumericValue::Quantity {
                si_value: Box::new(inner),
                dim: root_dim,
                display_unit: None,
                display_scale: None,
                affine_temp: None,
            })
        }
        NumericValue::Complex(c) => Ok(NumericValue::from_complex(
            c_sqrt(&c, wp, limits, cancel, steps)?,
            wp,
        )),
        real => {
            let x = real.into_dbig(wp)?;
            if x.sign() == Sign::Negative {
                let im = sqrt_real(&x.abs(), wp, limits, cancel, steps)?;
                Ok(NumericValue::from_complex(
                    ComplexBig::new(DBig::ZERO, im),
                    wp,
                ))
            } else {
                Ok(NumericValue::Approx(sqrt_real(
                    &x, wp, limits, cancel, steps,
                )?))
            }
        }
    }
}

fn eval_factorial(
    val: NumericValue,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    if let NumericValue::Exact(r) = &val {
        if r.is_int() {
            if r.sign() == Sign::Negative {
                return Err(CalcError::DomainError);
            }
            let n = u64::try_from(r.numerator().unsigned_abs()).map_err(|_| {
                CalcError::ResourceLimitExceeded {
                    kind: ResourceLimitKind::OperandTooLarge,
                }
            })?;
            if n > 2_000 {
                return Err(CalcError::ResourceLimitExceeded {
                    kind: ResourceLimitKind::OperandTooLarge,
                });
            }
            let mut acc = IBig::ONE;
            for k in 2..=n {
                tick_step(steps, limits, cancel)?;
                acc *= IBig::from(k);
                if acc.bit_len() > limits.max_operand_bits {
                    return Err(CalcError::ResourceLimitExceeded {
                        kind: ResourceLimitKind::OperandTooLarge,
                    });
                }
            }
            return Ok(NumericValue::Exact(RBig::from(acc)));
        }
    }

    let x = val.into_dbig(wp)?;
    let max_real = DBig::from(2_000);
    if x.clone().abs() > max_real {
        return Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::OperandTooLarge,
        });
    }
    let fctx = fp_ctx(wp);
    let x_plus_1 = crate::transcendental::fp_add(&fctx, &x, &DBig::ONE, limits)?;
    let g = gamma_real(&x_plus_1, wp, limits, cancel, steps)?;
    Ok(NumericValue::Approx(g))
}

pub(crate) fn to_eval_value(
    val: NumericValue,
    angle_mode: AngleMode,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> EvalValue {
    match val {
        NumericValue::Exact(r) => match DBig::try_from(r.clone()) {
            Ok(dbig) => EvalValue::Scalar {
                formatted: format_dbig(dbig, limits.display_precision),
                exact_rational: None,
            },
            Err(_) => {
                let dbig = r.to_float::<HalfAway, 10>(limits.display_precision).value();
                let num_str = r.numerator().to_string();
                let den_str = r.denominator().to_string();
                let exact_rational =
                    if num_str.trim_start_matches('-').len() <= 10 && den_str.len() <= 10 {
                        Some((num_str, den_str))
                    } else {
                        None
                    };
                EvalValue::Scalar {
                    formatted: format_dbig(dbig, limits.display_precision),
                    exact_rational,
                }
            }
        },
        NumericValue::Approx(dbig) => EvalValue::Scalar {
            formatted: format_dbig(dbig, limits.display_precision),
            exact_rational: None,
        },
        NumericValue::Complex(c) => {
            let wp = working_prec(limits);
            let cleaned = c.clean(wp);
            let re_str = format_dbig(cleaned.re.clone(), limits.display_precision);
            let im_str = format_dbig(cleaned.im.clone(), limits.display_precision);
            if im_str == "0" {
                return EvalValue::Scalar {
                    formatted: re_str,
                    exact_rational: None,
                };
            }
            let formatted_rect = format_complex_rect(&re_str, &im_str);
            let mag = c_abs(&cleaned, wp, limits, cancel, steps).unwrap_or(DBig::ZERO);
            let arg_rad = c_arg(&cleaned, wp, limits, cancel, steps).unwrap_or(DBig::ZERO);
            let arg_mode = radians_to_angle(&arg_rad, angle_mode, wp, limits, cancel, steps)
                .unwrap_or(arg_rad);
            let mag_str = format_dbig(mag, limits.display_precision);
            let angle_str = format_dbig(arg_mode, limits.display_precision);
            let formatted_polar = format_complex_polar(&mag_str, &angle_str, angle_mode);

            EvalValue::Complex {
                re: re_str,
                im: im_str,
                formatted_rect,
                formatted_polar,
                magnitude: mag_str,
                angle: angle_str,
            }
        }
        NumericValue::Quantity {
            si_value,
            dim,
            display_unit,
            display_scale,
            affine_temp,
        } => {
            if dim.is_dimensionless() {
                return to_eval_value(*si_value, angle_mode, limits, cancel, steps);
            }
            let wp = working_prec(limits);
            let unit_str = display_unit.unwrap_or_else(|| dim.format_si_unit());
            let shown_num = if let Some(temp) = affine_temp {
                from_kelvin(*si_value, temp, wp, limits, cancel, steps)
                    .unwrap_or(NumericValue::Exact(RBig::ZERO))
            } else if let Some(scale) = display_scale {
                eval_binary(BinOp::Div, *si_value, *scale, wp, limits, cancel, steps)
                    .unwrap_or(NumericValue::Exact(RBig::ZERO))
            } else {
                *si_value
            };

            let value_str = match to_eval_value(shown_num, angle_mode, limits, cancel, steps) {
                EvalValue::Scalar { formatted, .. } => formatted,
                EvalValue::Complex { formatted_rect, .. } => format!("({formatted_rect})"),
                EvalValue::Quantity { formatted, .. } => formatted,
                EvalValue::Symbolic { pretty, .. } => pretty,
                EvalValue::Matrix { rows, cols, .. } => format!("[{rows}×{cols}]"),
                EvalValue::Boolean(b) => b.to_string(),
            };
            let formatted = format!("{value_str} {unit_str}");
            EvalValue::Quantity {
                value: value_str,
                unit: unit_str,
                formatted,
                dimension: dim.format_dim_signature(),
                compatible_units: compatible_units_for(&dim),
            }
        }
        NumericValue::Symbolic(sym) => {
            let plain = sym.format_plain();
            EvalValue::Symbolic {
                expression: plain.clone(),
                pretty: sym.format_pretty(),
                plottable_expression: plain,
                variables: sym.free_variables(),
            }
        }
        NumericValue::IndefiniteSymbolic(sym) => {
            let plain = sym.format_plain();
            let pretty = sym.format_pretty();
            EvalValue::Symbolic {
                expression: format!("{plain} + C"),
                pretty: format!("{pretty} + C"),
                plottable_expression: plain,
                variables: sym.free_variables(),
            }
        }
        NumericValue::Matrix(m) => {
            let cells = m
                .data
                .into_iter()
                .map(
                    |cell| match to_eval_value(cell, angle_mode, limits, cancel, steps) {
                        EvalValue::Scalar { formatted, .. } => formatted,
                        EvalValue::Complex { formatted_rect, .. } => formatted_rect,
                        EvalValue::Quantity { formatted, .. } => formatted,
                        EvalValue::Symbolic { pretty, .. } => pretty,
                        EvalValue::Matrix { rows, cols, .. } => format!("[{rows}×{cols}]"),
                        EvalValue::Boolean(b) => b.to_string(),
                    },
                )
                .collect();
            EvalValue::Matrix {
                rows: m.rows,
                cols: m.cols,
                cells,
            }
        }
        NumericValue::Boolean(b) => EvalValue::Boolean(b),
    }
}

#[allow(clippy::too_many_arguments)]
fn eval_logical(
    op: LogicOp,
    lhs: &Expr,
    rhs: &Expr,
    src: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    call_depth: usize,
    wp: usize,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    let _ = wp;
    tick_step(steps, ctx.limits, ctx.cancel)?;
    let lval = eval_expr_mode(lhs, src, ctx, locals, call_depth, false, steps)?;
    let lb = match lval {
        NumericValue::Boolean(b) => b,
        _ => return Err(CalcError::DomainError),
    };
    match op {
        LogicOp::And if !lb => return Ok(NumericValue::Boolean(false)),
        LogicOp::Or if lb => return Ok(NumericValue::Boolean(true)),
        _ => {}
    }
    let rval = eval_expr_mode(rhs, src, ctx, locals, call_depth, false, steps)?;
    let rb = match rval {
        NumericValue::Boolean(b) => b,
        _ => return Err(CalcError::DomainError),
    };
    let out = match op {
        LogicOp::And => lb && rb,
        LogicOp::Or => lb || rb,
        LogicOp::Xor => lb ^ rb,
    };
    Ok(NumericValue::Boolean(out))
}

#[allow(clippy::too_many_arguments)]
fn eval_chained_comparison(
    operands: &[Expr],
    ops: &[CmpOp],
    src: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    call_depth: usize,
    wp: usize,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    if operands.len() < 2 || ops.len() + 1 != operands.len() {
        return Err(CalcError::DomainError);
    }

    let eval_operand = |e: &Expr, steps: &mut usize| -> Result<Option<NumericValue>, CalcError> {
        match eval_expr_mode(e, src, ctx, locals, call_depth, false, steps) {
            Ok(NumericValue::Symbolic(_) | NumericValue::IndefiniteSymbolic(_)) => Ok(None),
            Ok(v) => Ok(Some(v)),
            Err(CalcError::UndefinedIdentifier { .. }) if !expr_has_unknown_call(e, src, ctx) => {
                Ok(None)
            }
            Err(err) => Err(err),
        }
    };

    let mut left_val = eval_operand(&operands[0], steps)?;
    for (i, &op) in ops.iter().enumerate() {
        tick_step(steps, ctx.limits, ctx.cancel)?;
        let right_val = eval_operand(&operands[i + 1], steps)?;
        let passed = match (&left_val, &right_val) {
            (Some(lv), Some(rv)) => compare_values(op, lv, rv, wp, ctx.limits, ctx.cancel, steps)?,
            _ => {
                if !matches!(op, CmpOp::Eq | CmpOp::Ne) {
                    return Err(CalcError::UnboundVariableInInequality);
                }
                compare_symbolic_identity(op, &operands[i], &operands[i + 1], src, ctx, steps)?
            }
        };
        if !passed {
            return Ok(NumericValue::Boolean(false));
        }
        left_val = right_val;
    }

    Ok(NumericValue::Boolean(true))
}

fn compare_symbolic_identity(
    op: CmpOp,
    lhs_expr: &Expr,
    rhs_expr: &Expr,
    src: &str,
    ctx: &EvalContext<'_>,
    steps: &mut usize,
) -> Result<bool, CalcError> {
    let lhs_sym = SymExpr::from_ast(lhs_expr, src, ctx.variables, ctx.limits, ctx.cancel, steps)?;
    let rhs_sym = SymExpr::from_ast(rhs_expr, src, ctx.variables, ctx.limits, ctx.cancel, steps)?;
    let diff = SymExpr::Add(vec![lhs_sym, SymExpr::Neg(Box::new(rhs_sym))]);
    let simplified = cas_simplify(diff, ctx.limits, ctx.cancel, steps)?;

    let is_zero = if simplified.is_zero() {
        true
    } else if matches!(simplified, SymExpr::Const(_)) {
        false
    } else {
        let mut verified_zero = false;
        if let Ok(expanded) = cas_expand(simplified.clone(), ctx.limits, ctx.cancel, steps) {
            let re_simplified = cas_simplify(expanded, ctx.limits, ctx.cancel, steps)?;
            if re_simplified.is_zero() {
                verified_zero = true;
            }
        }
        if !verified_zero {
            // Phase 2: Canonical hyperbolic/exponential rewrite (`cosh(u) -> (e^u + e^-u)/2`,
            // `sinh(u) -> (e^u - e^-u)/2`, `exp(u) -> e^u`) to prove identities like
            // `cosh(x) + senh(x) == e^x` symbolically.
            let rewritten = rewrite_hyperbolic_to_exp(simplified, ctx.limits, ctx.cancel, steps)?;
            let rw_simp = cas_simplify(rewritten, ctx.limits, ctx.cancel, steps)?;
            if rw_simp.is_zero() {
                verified_zero = true;
            } else if let Ok(rw_exp) = cas_expand(rw_simp, ctx.limits, ctx.cancel, steps) {
                let rw_final = cas_simplify(rw_exp, ctx.limits, ctx.cancel, steps)?;
                if rw_final.is_zero() {
                    verified_zero = true;
                }
            }
        }
        if !verified_zero {
            // Phase 3: Deterministic multi-point high-precision identity probe across
            // transcendental sample points for trig/hyperbolic/log/rational identities.
            verified_zero = probe_identity_numerically(lhs_expr, rhs_expr, src, ctx, steps)?;
        }
        verified_zero
    };
    Ok(match op {
        CmpOp::Eq => is_zero,
        CmpOp::Ne => !is_zero,
        _ => unreachable!(),
    })
}

fn rewrite_hyperbolic_to_exp(
    expr: SymExpr,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    tick_step(steps, limits, cancel)?;
    match expr {
        SymExpr::Const(_) | SymExpr::Var(_) => Ok(expr),
        SymExpr::Neg(u) => Ok(SymExpr::Neg(Box::new(rewrite_hyperbolic_to_exp(
            *u, limits, cancel, steps,
        )?))),
        SymExpr::Add(terms) => {
            let mut out = Vec::with_capacity(terms.len());
            for t in terms {
                out.push(rewrite_hyperbolic_to_exp(t, limits, cancel, steps)?);
            }
            Ok(SymExpr::Add(out))
        }
        SymExpr::Mul(factors) => {
            let mut out = Vec::with_capacity(factors.len());
            for f in factors {
                out.push(rewrite_hyperbolic_to_exp(f, limits, cancel, steps)?);
            }
            Ok(SymExpr::Mul(out))
        }
        SymExpr::Pow(b, e) => Ok(SymExpr::Pow(
            Box::new(rewrite_hyperbolic_to_exp(*b, limits, cancel, steps)?),
            Box::new(rewrite_hyperbolic_to_exp(*e, limits, cancel, steps)?),
        )),
        SymExpr::Call(name, args) => {
            let mut rargs = Vec::with_capacity(args.len());
            for a in args {
                rargs.push(rewrite_hyperbolic_to_exp(a, limits, cancel, steps)?);
            }
            if rargs.len() == 1 {
                let u = rargs[0].clone();
                let exp_pos =
                    SymExpr::Pow(Box::new(SymExpr::Var("e".to_string())), Box::new(u.clone()));
                let exp_neg = SymExpr::Pow(
                    Box::new(SymExpr::Var("e".to_string())),
                    Box::new(SymExpr::Neg(Box::new(u))),
                );
                let half = SymExpr::Const(RBig::from_parts(1.into(), 2u32.into()));
                match name.as_str() {
                    "exp" => return Ok(exp_pos),
                    "cosh" => {
                        return Ok(SymExpr::Mul(vec![
                            half,
                            SymExpr::Add(vec![exp_pos, exp_neg]),
                        ]));
                    }
                    "sinh" => {
                        return Ok(SymExpr::Mul(vec![
                            half,
                            SymExpr::Add(vec![exp_pos, SymExpr::Neg(Box::new(exp_neg))]),
                        ]));
                    }
                    _ => {}
                }
            }
            Ok(SymExpr::Call(name, rargs))
        }
    }
}

fn collect_free_vars(expr: &Expr, src: &str, ctx: &EvalContext<'_>, out: &mut Vec<String>) {
    match expr {
        Expr::Number { .. } => {}
        Expr::Ident {
            byte_start,
            byte_len,
        } => {
            let name = &src[*byte_start..(*byte_start + *byte_len)];
            let is_builtin_or_const = matches!(
                name,
                "true"
                    | "false"
                    | "pi"
                    | "\u{03C0}"
                    | "tau"
                    | "\u{03C4}"
                    | "e"
                    | "phi"
                    | "\u{03C6}"
                    | "i"
                    | "ans"
            ) || (name.len() >= 2 && name.bytes().all(|b| b == b'i'))
                || ctx.variables.contains_key(name)
                || lookup_physical_constant(name).is_some()
                || lookup_unit(name).is_some();
            if !is_builtin_or_const && !out.iter().any(|v| v == name) {
                out.push(name.to_string());
            }
        }
        Expr::Unary { rhs, .. } => collect_free_vars(rhs, src, ctx, out),
        Expr::Postfix { lhs, .. } => collect_free_vars(lhs, src, ctx, out),
        Expr::Binary { lhs, rhs, .. } | Expr::Logical { lhs, rhs, .. } => {
            collect_free_vars(lhs, src, ctx, out);
            collect_free_vars(rhs, src, ctx, out);
        }
        Expr::Convert { lhs, .. } => collect_free_vars(lhs, src, ctx, out),
        Expr::Call { args, .. } | Expr::List(args) => {
            for a in args {
                collect_free_vars(a, src, ctx, out);
            }
        }
        Expr::ChainedComparison { operands, .. } => {
            for op in operands {
                collect_free_vars(op, src, ctx, out);
            }
        }
        Expr::InlineCalculus(_) => {}
    }
}

fn probe_identity_numerically(
    lhs_expr: &Expr,
    rhs_expr: &Expr,
    src: &str,
    ctx: &EvalContext<'_>,
    steps: &mut usize,
) -> Result<bool, CalcError> {
    let mut vars = Vec::new();
    collect_free_vars(lhs_expr, src, ctx, &mut vars);
    collect_free_vars(rhs_expr, src, ctx, &mut vars);
    if vars.is_empty() || vars.len() > 4 {
        return Ok(false);
    }

    // 7 deterministic non-special sample tuples (positive & negative) so identities hold
    // across domains (including log/sqrt on positive samples) without false positives.
    const SAMPLE_TUPLES: [[&str; 4]; 7] = [
        ["0.371234567", "0.618273645", "1.141592653", "0.829174635"],
        ["1.194827361", "0.437192846", "0.782341925", "1.529384716"],
        ["2.418372915", "1.319284756", "0.519283746", "0.918273645"],
        ["0.739182746", "1.829374615", "2.192837465", "0.419283746"],
        ["1.837461925", "0.918273641", "1.428571429", "2.091827364"],
        ["-0.629148273", "0.837261549", "-0.418273645", "1.293847561"],
        [
            "-1.482736194",
            "-0.719283746",
            "0.938475612",
            "-0.518273645",
        ],
    ];

    let wp = working_prec(ctx.limits);
    let mut valid_matches = 0usize;

    for tuple in SAMPLE_TUPLES {
        tick_step(steps, ctx.limits, ctx.cancel)?;
        let mut locals = BTreeMap::new();
        for (idx, var_name) in vars.iter().enumerate() {
            if let Ok(rb) = parse_literal(tuple[idx], ctx.limits) {
                locals.insert(var_name.clone(), NumericValue::Exact(rb));
            }
        }
        let lres = eval_expr_mode(lhs_expr, src, ctx, Some(&locals), 0, false, steps);
        let rres = eval_expr_mode(rhs_expr, src, ctx, Some(&locals), 0, false, steps);
        match (lres, rres) {
            (Err(CalcError::Cancelled), _) | (_, Err(CalcError::Cancelled)) => {
                return Err(CalcError::Cancelled);
            }
            (Err(CalcError::ResourceLimitExceeded { kind }), _)
            | (_, Err(CalcError::ResourceLimitExceeded { kind })) => {
                return Err(CalcError::ResourceLimitExceeded { kind });
            }
            (Ok(lv), Ok(rv)) => {
                if let (Ok(ld), Ok(rd)) = (lv.into_dbig(wp), rv.into_dbig(wp)) {
                    if compare_dbigs_with_tol(&ld, &rd, wp, ctx.limits)?
                        == std::cmp::Ordering::Equal
                    {
                        valid_matches += 1;
                    } else {
                        return Ok(false);
                    }
                }
            }
            // Point outside function domain (e.g. `ln(x)` at negative `x`) -> skip sample
            _ => {}
        }
    }

    Ok(valid_matches >= 4)
}

fn is_zero_scalar(val: &NumericValue) -> bool {
    match val {
        NumericValue::Exact(r) => r.is_zero(),
        NumericValue::Approx(d) => d.repr().significand().is_zero(),
        _ => false,
    }
}

fn compare_dbigs_with_tol(
    a: &DBig,
    b: &DBig,
    wp: usize,
    limits: &EvalLimits,
) -> Result<std::cmp::Ordering, CalcError> {
    let fctx = fp_ctx(wp);
    let diff = fp_sub(&fctx, a, b, limits)?;
    let abs_diff = diff.abs();
    let abs_a = a.clone().abs();
    let abs_b = b.clone().abs();
    let max_ab = if abs_a >= abs_b { abs_a } else { abs_b };
    let one = DBig::ONE;
    let scale = if max_ab >= one { max_ab } else { one };
    let tol_exp = -((wp.saturating_sub(8)).min(14) as isize);
    let eps = DBig::from_parts(1.into(), tol_exp);
    let tol = fp_mul(&fctx, &scale, &eps, limits)?;
    if abs_diff <= tol {
        Ok(std::cmp::Ordering::Equal)
    } else {
        Ok(a.cmp(b))
    }
}

fn ordering_matches(ord: std::cmp::Ordering, op: CmpOp) -> bool {
    match op {
        CmpOp::Eq => ord == std::cmp::Ordering::Equal,
        CmpOp::Ne => ord != std::cmp::Ordering::Equal,
        CmpOp::Lt => ord == std::cmp::Ordering::Less,
        CmpOp::Le => ord != std::cmp::Ordering::Greater,
        CmpOp::Gt => ord == std::cmp::Ordering::Greater,
        CmpOp::Ge => ord != std::cmp::Ordering::Less,
    }
}

fn compare_values(
    op: CmpOp,
    lhs: &NumericValue,
    rhs: &NumericValue,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<bool, CalcError> {
    tick_step(steps, limits, cancel)?;

    match (lhs, rhs) {
        (NumericValue::Boolean(a), NumericValue::Boolean(b)) => match op {
            CmpOp::Eq => Ok(a == b),
            CmpOp::Ne => Ok(a != b),
            _ => Err(CalcError::OrderingUndefinedForType),
        },
        (NumericValue::Boolean(_), _) | (_, NumericValue::Boolean(_)) => {
            Err(CalcError::DomainError)
        }
        (NumericValue::Matrix(a), NumericValue::Matrix(b)) => {
            if !matches!(op, CmpOp::Eq | CmpOp::Ne) {
                return Err(CalcError::OrderingUndefinedForType);
            }
            if a.rows != b.rows || a.cols != b.cols {
                return Ok(op == CmpOp::Ne);
            }
            for (ca, cb) in a.data.iter().zip(b.data.iter()) {
                tick_step(steps, limits, cancel)?;
                if !compare_values(CmpOp::Eq, ca, cb, wp, limits, cancel, steps)? {
                    return Ok(op == CmpOp::Ne);
                }
            }
            Ok(op == CmpOp::Eq)
        }
        (NumericValue::Matrix(_), _) | (_, NumericValue::Matrix(_)) => {
            if !matches!(op, CmpOp::Eq | CmpOp::Ne) {
                Err(CalcError::OrderingUndefinedForType)
            } else {
                Ok(op == CmpOp::Ne)
            }
        }
        (
            NumericValue::Quantity {
                si_value: la,
                dim: da,
                ..
            },
            NumericValue::Quantity {
                si_value: rb,
                dim: db,
                ..
            },
        ) => {
            if da != db {
                return Err(CalcError::DimensionMismatch {
                    expected: da.format_dim_signature(),
                    found: db.format_dim_signature(),
                });
            }
            compare_values(op, la, rb, wp, limits, cancel, steps)
        }
        (
            NumericValue::Quantity {
                si_value,
                dim,
                affine_temp,
                ..
            },
            other,
        ) => {
            if dim.is_dimensionless() {
                return compare_values(op, si_value, other, wp, limits, cancel, steps);
            }
            if affine_temp.is_none() && is_zero_scalar(other) {
                return compare_values(op, si_value, other, wp, limits, cancel, steps);
            }
            Err(CalcError::DimensionMismatch {
                expected: dim.format_dim_signature(),
                found: Dimension::DIMENSIONLESS.format_dim_signature(),
            })
        }
        (
            other,
            NumericValue::Quantity {
                si_value,
                dim,
                affine_temp,
                ..
            },
        ) => {
            if dim.is_dimensionless() {
                return compare_values(op, other, si_value, wp, limits, cancel, steps);
            }
            if affine_temp.is_none() && is_zero_scalar(other) {
                return compare_values(op, other, si_value, wp, limits, cancel, steps);
            }
            Err(CalcError::DimensionMismatch {
                expected: Dimension::DIMENSIONLESS.format_dim_signature(),
                found: dim.format_dim_signature(),
            })
        }
        (NumericValue::Complex(_), _) | (_, NumericValue::Complex(_)) => {
            if !matches!(op, CmpOp::Eq | CmpOp::Ne) {
                return Err(CalcError::OrderingUndefinedForType);
            }
            let a = lhs.clone().into_complex(wp)?;
            let b = rhs.clone().into_complex(wp)?;
            let re_eq =
                compare_dbigs_with_tol(&a.re, &b.re, wp, limits)? == std::cmp::Ordering::Equal;
            let im_eq =
                compare_dbigs_with_tol(&a.im, &b.im, wp, limits)? == std::cmp::Ordering::Equal;
            let eq = re_eq && im_eq;
            Ok(if op == CmpOp::Eq { eq } else { !eq })
        }
        (NumericValue::Exact(a), NumericValue::Exact(b)) => Ok(ordering_matches(a.cmp(b), op)),
        (
            NumericValue::Exact(_) | NumericValue::Approx(_),
            NumericValue::Exact(_) | NumericValue::Approx(_),
        ) => {
            let a = lhs.clone().into_dbig(wp)?;
            let b = rhs.clone().into_dbig(wp)?;
            let ord = compare_dbigs_with_tol(&a, &b, wp, limits)?;
            Ok(ordering_matches(ord, op))
        }
        _ => Err(CalcError::DomainError),
    }
}

fn eval_binary(
    op: BinOp,
    lhs: NumericValue,
    rhs: NumericValue,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    if matches!(lhs, NumericValue::Matrix(_)) || matches!(rhs, NumericValue::Matrix(_)) {
        return eval_binary_matrix(op, lhs, rhs, wp, limits, cancel, steps);
    }

    if matches!(lhs, NumericValue::Quantity { .. }) || matches!(rhs, NumericValue::Quantity { .. })
    {
        return eval_binary_quantity(op, lhs, rhs, wp, limits, cancel, steps);
    }

    if op == BinOp::Pow {
        return eval_power(lhs, rhs, wp, limits, cancel, steps);
    }

    if matches!(lhs, NumericValue::Complex(_)) || matches!(rhs, NumericValue::Complex(_)) {
        let a = lhs.into_complex(wp)?;
        let b = rhs.into_complex(wp)?;
        let c = match op {
            BinOp::Add => c_add(&a, &b, wp, limits)?,
            BinOp::Sub => c_sub(&a, &b, wp, limits)?,
            BinOp::Mul => c_mul(&a, &b, wp, limits)?,
            BinOp::Div => c_div(&a, &b, wp, limits)?,
            BinOp::Pow | BinOp::PolarAngle => unreachable!(),
        };
        return Ok(NumericValue::from_complex(c, wp));
    }

    match (lhs, rhs) {
        (NumericValue::Exact(a), NumericValue::Exact(b)) => {
            let res = match op {
                BinOp::Add => a + b,
                BinOp::Sub => a - b,
                BinOp::Mul => a * b,
                BinOp::Div => {
                    if b.is_zero() {
                        return Err(CalcError::DivisionByZero);
                    }
                    a / b
                }
                BinOp::Pow | BinOp::PolarAngle => unreachable!(),
            };
            check_rbig_bits(&res, limits)?;
            Ok(NumericValue::Exact(res))
        }
        (lhs_any, rhs_any) => {
            let a = lhs_any.into_dbig(wp)?;
            let b = rhs_any.into_dbig(wp)?;
            let ctx = fp_ctx(wp);
            let res = match op {
                BinOp::Add => crate::transcendental::fp_add(&ctx, &a, &b, limits)?,
                BinOp::Sub => fp_sub(&ctx, &a, &b, limits)?,
                BinOp::Mul => fp_mul(&ctx, &a, &b, limits)?,
                BinOp::Div => fp_div(&ctx, &a, &b, limits)?,
                BinOp::Pow | BinOp::PolarAngle => unreachable!(),
            };
            Ok(NumericValue::Approx(snap_zero(res, wp)))
        }
    }
}

#[inline(never)]
fn eval_polar_angle(
    r_val: NumericValue,
    theta_val: NumericValue,
    angle_mode: AngleMode,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    let r = r_val.into_dbig(wp)?;
    let theta_rad = match theta_val {
        NumericValue::Quantity {
            si_value,
            dim: Dimension::ANGLE,
            ..
        } => si_value.into_dbig(wp)?,
        NumericValue::Quantity { dim, .. } => {
            return Err(CalcError::DimensionMismatch {
                expected: Dimension::ANGLE.format_dim_signature(),
                found: dim.format_dim_signature(),
            });
        }
        other => {
            let angle = other.into_dbig(wp)?;
            angle_to_radians(&angle, angle_mode, wp, limits, cancel, steps)?
        }
    };

    let (sin_t, cos_t) = sin_cos_rad(&theta_rad, wp, limits, cancel, steps)?;
    let fctx = fp_ctx(wp);
    let re = snap_zero(fp_mul(&fctx, &r, &cos_t, limits)?, wp);
    let im = snap_zero(fp_mul(&fctx, &r, &sin_t, limits)?, wp);
    Ok(NumericValue::from_complex(ComplexBig::new(re, im), wp))
}

fn eval_binary_matrix(
    op: BinOp,
    lhs: NumericValue,
    rhs: NumericValue,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    match (op, lhs, rhs) {
        (BinOp::Add, NumericValue::Matrix(a), NumericValue::Matrix(b)) => Ok(NumericValue::Matrix(
            mat_add(&a, &b, 1, limits, cancel, steps)?,
        )),
        (BinOp::Sub, NumericValue::Matrix(a), NumericValue::Matrix(b)) => Ok(NumericValue::Matrix(
            mat_add(&a, &b, -1, limits, cancel, steps)?,
        )),
        (BinOp::Mul, NumericValue::Matrix(a), NumericValue::Matrix(b)) => Ok(NumericValue::Matrix(
            mat_mul(&a, &b, limits, cancel, steps)?,
        )),
        (BinOp::Mul, NumericValue::Matrix(m), scalar)
        | (BinOp::Mul, scalar, NumericValue::Matrix(m)) => Ok(NumericValue::Matrix(mat_scale(
            &m, &scalar, limits, cancel, steps,
        )?)),
        (BinOp::Div, NumericValue::Matrix(m), scalar) => {
            let inv_s = eval_binary(
                BinOp::Div,
                NumericValue::Exact(RBig::ONE),
                scalar,
                wp,
                limits,
                cancel,
                steps,
            )?;
            Ok(NumericValue::Matrix(mat_scale(
                &m, &inv_s, limits, cancel, steps,
            )?))
        }
        (BinOp::Pow, NumericValue::Matrix(m), exp) => {
            let e = numeric_to_i64(&exp)?;
            Ok(NumericValue::Matrix(mat_pow(&m, e, limits, cancel, steps)?))
        }
        _ => Err(CalcError::InvalidMatrixDimensions),
    }
}

fn eval_binary_quantity(
    op: BinOp,
    lhs: NumericValue,
    rhs: NumericValue,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    // Special case: dimensionless scalar * affine temperature unit (e.g. `100 °C`, `-40 °F`)
    if op == BinOp::Mul {
        if let (
            scalar,
            NumericValue::Quantity {
                dim: Dimension::TEMPERATURE,
                affine_temp: Some(temp),
                display_unit,
                ..
            },
        ) = (&lhs, &rhs)
        {
            if scalar.dimension().is_dimensionless() {
                let kelvin = to_kelvin(lhs.clone(), *temp, wp, limits, cancel, steps)?;
                return Ok(NumericValue::Quantity {
                    si_value: Box::new(kelvin),
                    dim: Dimension::TEMPERATURE,
                    display_unit: display_unit.clone(),
                    display_scale: None,
                    affine_temp: Some(*temp),
                });
            }
        }
    }

    match op {
        BinOp::Add | BinOp::Sub => {
            let ldim = lhs.dimension();
            let rdim = rhs.dimension();
            if ldim != rdim {
                return Err(CalcError::DimensionMismatch {
                    expected: ldim.format_dim_signature(),
                    found: rdim.format_dim_signature(),
                });
            }
            let lsi = match lhs {
                NumericValue::Quantity { si_value, .. } => *si_value,
                other => other,
            };
            let rsi = match rhs {
                NumericValue::Quantity { si_value, .. } => *si_value,
                other => other,
            };
            let combined = eval_binary(op, lsi, rsi, wp, limits, cancel, steps)?;
            Ok(NumericValue::Quantity {
                si_value: Box::new(combined),
                dim: ldim,
                display_unit: None,
                display_scale: None,
                affine_temp: None,
            })
        }
        BinOp::Mul | BinOp::Div => {
            let (lsi, ldim) = match lhs {
                NumericValue::Quantity { si_value, dim, .. } => (*si_value, dim),
                other => (other, Dimension::DIMENSIONLESS),
            };
            let (rsi, rdim) = match rhs {
                NumericValue::Quantity { si_value, dim, .. } => (*si_value, dim),
                other => (other, Dimension::DIMENSIONLESS),
            };
            let new_dim = if op == BinOp::Mul {
                ldim.checked_mul(rdim)
            } else {
                ldim.checked_div(rdim)
            }
            .ok_or(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::ExponentTooLarge,
            })?;

            let new_val = eval_binary(op, lsi, rsi, wp, limits, cancel, steps)?;
            if new_dim.is_dimensionless() {
                Ok(new_val)
            } else {
                Ok(NumericValue::Quantity {
                    si_value: Box::new(new_val),
                    dim: new_dim,
                    display_unit: None,
                    display_scale: None,
                    affine_temp: None,
                })
            }
        }
        BinOp::Pow => {
            if !rhs.dimension().is_dimensionless() {
                return Err(CalcError::DimensionMismatch {
                    expected: Dimension::DIMENSIONLESS.format_dim_signature(),
                    found: rhs.dimension().format_dim_signature(),
                });
            }
            let (lsi, ldim) = match lhs {
                NumericValue::Quantity { si_value, dim, .. } => (*si_value, dim),
                other => (other, Dimension::DIMENSIONLESS),
            };
            let exp_int: i32 = match &rhs {
                NumericValue::Exact(r) if r.is_int() => {
                    i32::try_from(r.numerator()).map_err(|_| CalcError::ResourceLimitExceeded {
                        kind: ResourceLimitKind::ExponentTooLarge,
                    })?
                }
                _ => {
                    return Err(CalcError::DimensionMismatch {
                        expected: "int".to_string(),
                        found: "non-int".to_string(),
                    })
                }
            };
            let new_dim = ldim
                .pow_int(exp_int)
                .ok_or(CalcError::ResourceLimitExceeded {
                    kind: ResourceLimitKind::ExponentTooLarge,
                })?;
            let new_val = eval_power(lsi, rhs, wp, limits, cancel, steps)?;
            if new_dim.is_dimensionless() {
                Ok(new_val)
            } else {
                Ok(NumericValue::Quantity {
                    si_value: Box::new(new_val),
                    dim: new_dim,
                    display_unit: None,
                    display_scale: None,
                    affine_temp: None,
                })
            }
        }
        BinOp::PolarAngle => Err(CalcError::DomainError),
    }
}

fn eval_power(
    lhs: NumericValue,
    rhs: NumericValue,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    if matches!(lhs, NumericValue::Complex(_)) || matches!(rhs, NumericValue::Complex(_)) {
        let a = lhs.into_complex(wp)?;
        let b = rhs.into_complex(wp)?;
        let c = c_pow(&a, &b, wp, limits, cancel, steps)?;
        return Ok(NumericValue::from_complex(c, wp));
    }

    match (lhs, rhs) {
        (NumericValue::Exact(base), NumericValue::Exact(exp)) => {
            eval_power_exact(base, exp, wp, limits, cancel, steps)
        }
        (lhs_any, rhs_any) => {
            let a = lhs_any.into_dbig(wp)?;
            let b = rhs_any.into_dbig(wp)?;
            eval_power_approx(a, b, wp, limits, cancel, steps)
        }
    }
}

fn eval_power_exact(
    base: RBig,
    exp: RBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    if exp.is_int() {
        if exp.numerator().bit_len() > 64 {
            return Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::ExponentTooLarge,
            });
        }
        let abs_exp = u64::try_from(exp.numerator().unsigned_abs()).map_err(|_| {
            CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::ExponentTooLarge,
            }
        })?;
        if abs_exp > limits.max_exponent_abs {
            return Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::ExponentTooLarge,
            });
        }

        if base.is_zero() {
            if abs_exp == 0 {
                return Err(CalcError::IndeterminateOrNonReal);
            }
            if exp.sign() == Sign::Negative {
                return Err(CalcError::DivisionByZero);
            }
            return Ok(NumericValue::Exact(RBig::ZERO));
        }

        if abs_exp == 0 {
            return Ok(NumericValue::Exact(RBig::ONE));
        }

        let mut pow = if exp.sign() == Sign::Negative {
            RBig::ONE / base
        } else {
            base
        };
        check_rbig_bits(&pow, limits)?;

        let mut acc = RBig::ONE;
        let mut e = abs_exp;
        while e > 0 {
            tick_step(steps, limits, cancel)?;
            if e & 1 == 1 {
                acc *= &pow;
                check_rbig_bits(&acc, limits)?;
            }
            e >>= 1;
            if e > 0 {
                pow = &pow * &pow;
                check_rbig_bits(&pow, limits)?;
            }
        }
        return Ok(NumericValue::Exact(acc));
    }

    if exp.clone().abs() > RBig::from(limits.max_exponent_abs) {
        return Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::ExponentTooLarge,
        });
    }

    if base.is_zero() {
        if exp.sign() == Sign::Negative {
            return Err(CalcError::DivisionByZero);
        }
        return Ok(NumericValue::Exact(RBig::ZERO));
    }

    let base_f = base.to_float::<HalfAway, 10>(wp).value();
    let exp_f = exp.to_float::<HalfAway, 10>(wp).value();
    if base.sign() == Sign::Negative {
        let c = c_pow(
            &ComplexBig::real(base_f),
            &ComplexBig::real(exp_f),
            wp,
            limits,
            cancel,
            steps,
        )?;
        return Ok(NumericValue::from_complex(c, wp));
    }

    let ln_b = ln_real(&base_f, wp, limits, cancel, steps)?;
    let fctx = fp_ctx(wp);
    let prod = fp_mul(&fctx, &exp_f, &ln_b, limits)?;
    let res = exp_real(&prod, wp, limits, cancel, steps)?;
    Ok(NumericValue::Approx(res))
}

fn eval_power_approx(
    a: DBig,
    b: DBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    if b.repr().significand().is_zero() {
        if a.repr().significand().is_zero() {
            return Err(CalcError::IndeterminateOrNonReal);
        }
        return Ok(NumericValue::Exact(RBig::ONE));
    }

    if a.repr().significand().is_zero() {
        if b.sign() == Sign::Negative {
            return Err(CalcError::DivisionByZero);
        }
        return Ok(NumericValue::Exact(RBig::ZERO));
    }

    let max_exp = DBig::from(limits.max_exponent_abs);
    if b.clone().abs() > max_exp {
        return Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::ExponentTooLarge,
        });
    }

    if a.sign() == Sign::Negative {
        let c = c_pow(
            &ComplexBig::real(a),
            &ComplexBig::real(b),
            wp,
            limits,
            cancel,
            steps,
        )?;
        return Ok(NumericValue::from_complex(c, wp));
    }

    let ln_a = ln_real(&a, wp, limits, cancel, steps)?;
    let fctx = fp_ctx(wp);
    let prod = fp_mul(&fctx, &b, &ln_a, limits)?;
    let res = exp_real(&prod, wp, limits, cancel, steps)?;
    Ok(NumericValue::Approx(res))
}

fn parse_literal(lit: &str, limits: &EvalLimits) -> Result<RBig, CalcError> {
    let normalized: std::borrow::Cow<'_, str> = if lit.contains(',') {
        std::borrow::Cow::Owned(lit.replace(',', "."))
    } else {
        std::borrow::Cow::Borrowed(lit)
    };
    let lit = normalized.as_ref();
    let (mantissa, exp_opt) = match lit.split_once(['e', 'E']) {
        Some((m, e)) => (m, Some(e)),
        None => (lit, None),
    };

    let mut sig_digits = 0usize;
    let mut all_zero = true;
    for b in mantissa.bytes() {
        if b.is_ascii_digit() {
            sig_digits += 1;
            if b != b'0' {
                all_zero = false;
            }
        }
    }

    if all_zero {
        return Ok(RBig::ZERO);
    }

    let abs_exp: u128 = if let Some(exp_str) = exp_opt {
        let exp_val = exp_str
            .parse::<i128>()
            .map_err(|_| CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::OperandTooLarge,
            })?;
        exp_val.unsigned_abs()
    } else {
        0
    };

    let total_scale_digits = (sig_digits as u128).saturating_add(abs_exp);
    let est_bits = total_scale_digits.saturating_mul(3322) / 1000;
    if est_bits > limits.max_operand_bits as u128 {
        return Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::OperandTooLarge,
        });
    }

    let dbig = DBig::from_str(lit).map_err(|_| CalcError::Syntax {
        kind: SyntaxErrorKind::InvalidNumber,
        position: 0,
        length: lit.chars().count(),
    })?;

    let rbig = RBig::try_from(dbig).map_err(|_| CalcError::ResourceLimitExceeded {
        kind: ResourceLimitKind::OperandTooLarge,
    })?;

    check_rbig_bits(&rbig, limits)?;
    Ok(rbig)
}

fn check_rbig_bits(r: &RBig, limits: &EvalLimits) -> Result<(), CalcError> {
    if r.numerator().bit_len() > limits.max_operand_bits
        || r.denominator().bit_len() > limits.max_operand_bits
    {
        return Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::OperandTooLarge,
        });
    }
    Ok(())
}

fn extract_exact_ibig(val: &NumericValue) -> Result<IBig, CalcError> {
    match val {
        NumericValue::Exact(r) if r.is_int() => Ok(r.numerator().clone()),
        NumericValue::Approx(d) => {
            let r = RBig::try_from(d.clone()).map_err(|_| CalcError::DomainError)?;
            if r.is_int() {
                Ok(r.numerator().clone())
            } else {
                Err(CalcError::DomainError)
            }
        }
        _ => Err(CalcError::DomainError),
    }
}

fn numeric_to_rbig_for_rounding(
    val: &NumericValue,
    wp: usize,
    limits: &EvalLimits,
) -> Result<RBig, CalcError> {
    match val {
        NumericValue::Exact(r) => Ok(r.clone()),
        NumericValue::Approx(d) => {
            let r = RBig::try_from(d.clone()).map_err(|_| CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::OperandTooLarge,
            })?;
            check_rbig_bits(&r, limits)?;
            Ok(r)
        }
        other => {
            let d = other.clone().into_dbig(wp)?;
            let r = RBig::try_from(d).map_err(|_| CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::OperandTooLarge,
            })?;
            check_rbig_bits(&r, limits)?;
            Ok(r)
        }
    }
}

fn floor_rbig(r: &RBig) -> IBig {
    let n = r.numerator();
    let d = IBig::from(r.denominator().clone());
    let q = n / &d;
    let rem = n % &d;
    if !rem.is_zero() && rem.sign() == Sign::Negative {
        q - IBig::ONE
    } else {
        q
    }
}

fn ceil_rbig(r: &RBig) -> IBig {
    let n = r.numerator();
    let d = IBig::from(r.denominator().clone());
    let q = n / &d;
    let rem = n % &d;
    if !rem.is_zero() && rem.sign() == Sign::Positive {
        q + IBig::ONE
    } else {
        q
    }
}

fn round_rbig_decimals(r: &RBig, decimals: i32, limits: &EvalLimits) -> Result<RBig, CalcError> {
    let pow10 = IBig::from(10u32).pow(decimals.unsigned_abs() as usize);
    let scale = if decimals >= 0 {
        RBig::from(pow10)
    } else {
        RBig::ONE / RBig::from(pow10)
    };
    let scaled = r * &scale;
    // Half-away-from-zero rounding
    let half = RBig::from_parts(1.into(), 2u32.into());
    let rounded_int = if scaled.sign() == Sign::Negative {
        ceil_rbig(&(scaled - half))
    } else {
        floor_rbig(&(scaled + half))
    };
    let out = RBig::from(rounded_int) / scale;
    check_rbig_bits(&out, limits)?;
    Ok(out)
}

fn eval_ncr(
    n_val: &NumericValue,
    k_val: &NumericValue,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    let n_ibig = extract_exact_ibig(n_val)?;
    let k_ibig = extract_exact_ibig(k_val)?;
    if n_ibig.sign() == Sign::Negative || k_ibig.sign() == Sign::Negative {
        return Err(CalcError::DomainError);
    }
    if k_ibig > n_ibig {
        return Ok(NumericValue::Exact(RBig::ZERO));
    }
    let n_minus_k = &n_ibig - &k_ibig;
    let k_eff_ibig = if k_ibig <= n_minus_k {
        k_ibig
    } else {
        n_minus_k
    };
    let k_eff = u64::try_from(&k_eff_ibig).map_err(|_| CalcError::ResourceLimitExceeded {
        kind: ResourceLimitKind::StepBudget,
    })?;
    if k_eff == 0 {
        return Ok(NumericValue::Exact(RBig::ONE));
    }
    let mut acc = IBig::ONE;
    for i in 1..=k_eff {
        tick_step(steps, limits, cancel)?;
        let factor = &n_ibig - IBig::from(k_eff - i);
        acc = (acc * factor) / IBig::from(i);
        if acc.bit_len() > limits.max_operand_bits {
            return Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::OperandTooLarge,
            });
        }
    }
    Ok(NumericValue::Exact(RBig::from(acc)))
}

fn eval_npr(
    n_val: &NumericValue,
    k_val: &NumericValue,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    let n_ibig = extract_exact_ibig(n_val)?;
    let k_ibig = extract_exact_ibig(k_val)?;
    if n_ibig.sign() == Sign::Negative || k_ibig.sign() == Sign::Negative {
        return Err(CalcError::DomainError);
    }
    if k_ibig > n_ibig {
        return Ok(NumericValue::Exact(RBig::ZERO));
    }
    let k_u64 = u64::try_from(&k_ibig).map_err(|_| CalcError::ResourceLimitExceeded {
        kind: ResourceLimitKind::StepBudget,
    })?;
    let mut acc = IBig::ONE;
    for i in 0..k_u64 {
        tick_step(steps, limits, cancel)?;
        acc *= &n_ibig - IBig::from(i);
        if acc.bit_len() > limits.max_operand_bits {
            return Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::OperandTooLarge,
            });
        }
    }
    Ok(NumericValue::Exact(RBig::from(acc)))
}

fn ibig_gcd(
    mut a: IBig,
    mut b: IBig,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<IBig, CalcError> {
    a = a.abs();
    b = b.abs();
    while !b.is_zero() {
        tick_step(steps, limits, cancel)?;
        let r = &a % &b;
        a = b;
        b = r;
    }
    Ok(a)
}

fn eval_gcd(
    a_val: &NumericValue,
    b_val: &NumericValue,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    let a = extract_exact_ibig(a_val)?;
    let b = extract_exact_ibig(b_val)?;
    let g = ibig_gcd(a, b, limits, cancel, steps)?;
    Ok(NumericValue::Exact(RBig::from(g)))
}

fn eval_lcm(
    a_val: &NumericValue,
    b_val: &NumericValue,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    let a = extract_exact_ibig(a_val)?.abs();
    let b = extract_exact_ibig(b_val)?.abs();
    if a.is_zero() || b.is_zero() {
        return Ok(NumericValue::Exact(RBig::ZERO));
    }
    let g = ibig_gcd(a.clone(), b.clone(), limits, cancel, steps)?;
    let res = (a / g) * b;
    if res.bit_len() > limits.max_operand_bits {
        return Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::OperandTooLarge,
        });
    }
    Ok(NumericValue::Exact(RBig::from(res)))
}

fn eval_mod(
    a_val: &NumericValue,
    b_val: &NumericValue,
    wp: usize,
    limits: &EvalLimits,
) -> Result<NumericValue, CalcError> {
    let a = numeric_to_rbig_for_rounding(a_val, wp, limits)?;
    let b = numeric_to_rbig_for_rounding(b_val, wp, limits)?;
    if b.is_zero() {
        return Err(CalcError::DivisionByZero);
    }
    let q = floor_rbig(&(&a / &b));
    let rem = a - b * RBig::from(q);
    check_rbig_bits(&rem, limits)?;
    Ok(NumericValue::Exact(rem))
}

#[derive(Debug, Clone, Copy)]
enum LimitTarget {
    Finite(f64),
    PosInf,
    NegInf,
}

fn eval_limit_target(
    expr: &Expr,
    src: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    call_depth: usize,
    steps: &mut usize,
) -> Result<LimitTarget, CalcError> {
    match expr {
        Expr::Ident {
            byte_start,
            byte_len,
        } => {
            let name = &src[*byte_start..(*byte_start + *byte_len)];
            if name.eq_ignore_ascii_case("inf") || name == "∞" {
                return Ok(LimitTarget::PosInf);
            }
        }
        Expr::Unary {
            op: UnaryOp::Neg,
            rhs,
        } => {
            if let Expr::Ident {
                byte_start,
                byte_len,
            } = rhs.as_ref()
            {
                let name = &src[*byte_start..(*byte_start + *byte_len)];
                if name.eq_ignore_ascii_case("inf") || name == "∞" {
                    return Ok(LimitTarget::NegInf);
                }
            }
        }
        _ => {}
    }
    let val = eval_expr_mode(expr, src, ctx, locals, call_depth, false, steps)?;
    let f = numeric_to_f64(&val)?;
    if f.is_infinite() {
        Ok(if f.is_sign_positive() {
            LimitTarget::PosInf
        } else {
            LimitTarget::NegInf
        })
    } else if f.is_finite() {
        Ok(LimitTarget::Finite(f))
    } else {
        Err(CalcError::IndeterminateOrNonReal)
    }
}

fn eval_limit_direction(
    expr: &Expr,
    src: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    call_depth: usize,
    steps: &mut usize,
) -> Result<i8, CalcError> {
    if let Expr::Ident {
        byte_start,
        byte_len,
    } = expr
    {
        let name = &src[*byte_start..(*byte_start + *byte_len)];
        if name.eq_ignore_ascii_case("right") || name == "r" {
            return Ok(1);
        }
        if name.eq_ignore_ascii_case("left") || name == "l" {
            return Ok(-1);
        }
    }
    let val = eval_expr_mode(expr, src, ctx, locals, call_depth, false, steps)?;
    let f = numeric_to_f64(&val)?;
    if f > 0.0 {
        Ok(1)
    } else if f < 0.0 {
        Ok(-1)
    } else {
        Ok(0)
    }
}

#[allow(clippy::too_many_arguments)]
fn eval_one_sided_limit_finite(
    expr: &Expr,
    var: &str,
    a: f64,
    sign: f64,
    src: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    steps: &mut usize,
) -> Result<f64, CalcError> {
    let mut samples = Vec::with_capacity(8);
    let mut h = 1e-1_f64;
    for _ in 0..8 {
        tick_step(steps, ctx.limits, ctx.cancel)?;
        let x = a + sign * h;
        if let Ok(y) = eval_ast_f64(
            expr, src, ctx, var, x, locals, ctx.limits, ctx.cancel, steps,
        ) {
            if y.is_finite() {
                samples.push(y);
            }
        }
        h *= 0.1;
    }
    if samples.len() < 3 {
        return Err(CalcError::IndeterminateOrNonReal);
    }
    // Check convergence over last samples, using Richardson extrapolation on the best pair
    let mut best: Option<f64> = None;
    let mut best_diff = f64::INFINITY;
    for win in samples.windows(2) {
        let prev = win[0];
        let curr = win[1];
        let diff = (curr - prev).abs();
        let scale = curr.abs().max(1.0);
        if diff < best_diff && diff <= 1e-4 * scale {
            best_diff = diff;
            best = Some((10.0 * curr - prev) / 9.0);
        }
    }
    best.ok_or(CalcError::IndeterminateOrNonReal)
}

fn eval_limit_at_infinity(
    expr: &Expr,
    var: &str,
    sign: f64,
    src: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    steps: &mut usize,
) -> Result<f64, CalcError> {
    let mut samples = Vec::with_capacity(7);
    let mut mag = 100.0_f64;
    for _ in 0..7 {
        tick_step(steps, ctx.limits, ctx.cancel)?;
        let x = sign * mag;
        if let Ok(y) = eval_ast_f64(
            expr, src, ctx, var, x, locals, ctx.limits, ctx.cancel, steps,
        ) {
            if y.is_finite() {
                samples.push(y);
            }
        }
        mag *= 10.0;
    }
    if samples.len() < 3 {
        return Err(CalcError::IndeterminateOrNonReal);
    }
    let mut best: Option<f64> = None;
    let mut best_diff = f64::INFINITY;
    for win in samples.windows(2) {
        let prev = win[0];
        let curr = win[1];
        let diff = (curr - prev).abs();
        let scale = curr.abs().max(1.0);
        if diff < best_diff && diff <= 1e-4 * scale {
            best_diff = diff;
            best = Some((10.0 * curr - prev) / 9.0);
        }
    }
    best.ok_or(CalcError::IndeterminateOrNonReal)
}

#[allow(clippy::too_many_arguments)]
fn eval_limit_expr(
    expr: &Expr,
    var: &str,
    target: LimitTarget,
    direction: i8,
    src: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    let result_f64 = match target {
        LimitTarget::PosInf => eval_limit_at_infinity(expr, var, 1.0, src, ctx, locals, steps)?,
        LimitTarget::NegInf => eval_limit_at_infinity(expr, var, -1.0, src, ctx, locals, steps)?,
        LimitTarget::Finite(a) => {
            // Try bounded symbolic L'Hôpital for explicit quotients `num / den` with 0/0 form
            if direction == 0 {
                if let Expr::Binary {
                    op: BinOp::Div,
                    lhs,
                    rhs,
                    ..
                } = expr
                {
                    if let (Ok(mut num_s), Ok(mut den_s)) = (
                        SymExpr::from_ast(lhs, src, ctx.variables, ctx.limits, ctx.cancel, steps),
                        SymExpr::from_ast(rhs, src, ctx.variables, ctx.limits, ctx.cancel, steps),
                    ) {
                        for _ in 0..3 {
                            let n_val = eval_sym_f64(&num_s, var, a, ctx.angle_mode);
                            let d_val = eval_sym_f64(&den_s, var, a, ctx.angle_mode);
                            if let (Some(nv), Some(dv)) = (n_val, d_val) {
                                if nv.abs() < 1e-11 && dv.abs() < 1e-11 {
                                    num_s =
                                        differentiate(&num_s, var, ctx.limits, ctx.cancel, steps)?;
                                    den_s =
                                        differentiate(&den_s, var, ctx.limits, ctx.cancel, steps)?;
                                    continue;
                                } else if dv.abs() > 1e-11 && (nv / dv).is_finite() {
                                    return snap_limit_numeric(nv / dv);
                                }
                            }
                            break;
                        }
                    }
                }
            }

            if direction > 0 {
                eval_one_sided_limit_finite(expr, var, a, 1.0, src, ctx, locals, steps)?
            } else if direction < 0 {
                eval_one_sided_limit_finite(expr, var, a, -1.0, src, ctx, locals, steps)?
            } else {
                let left =
                    eval_one_sided_limit_finite(expr, var, a, -1.0, src, ctx, locals, steps)?;
                let right =
                    eval_one_sided_limit_finite(expr, var, a, 1.0, src, ctx, locals, steps)?;
                let tol = 1e-3 * left.abs().max(right.abs()).max(1.0);
                if (left - right).abs() > tol {
                    return Err(CalcError::IndeterminateOrNonReal);
                }
                0.5 * (left + right)
            }
        }
    };
    snap_limit_numeric(result_f64)
}

fn snap_limit_numeric(v: f64) -> Result<NumericValue, CalcError> {
    if !v.is_finite() {
        return Err(CalcError::IndeterminateOrNonReal);
    }
    let cleaned = if v.abs() < 1e-10 { 0.0 } else { v };
    let rounded = cleaned.round();
    if (cleaned - rounded).abs() < 1e-7 && rounded.abs() < 1e12 {
        return Ok(NumericValue::Exact(RBig::from(rounded as i64)));
    }
    f64_to_numeric(cleaned)
}

fn eval_sym_f64(sym: &SymExpr, var: &str, x: f64, angle_mode: AngleMode) -> Option<f64> {
    let to_rad = |v: f64| match angle_mode {
        AngleMode::Radians => v,
        AngleMode::Degrees => v.to_radians(),
        AngleMode::Gradians => v * std::f64::consts::PI / 200.0,
    };
    match sym {
        SymExpr::Const(rb) => Some(rb.to_f64().value()),
        SymExpr::Var(name) => {
            if name == var {
                Some(x)
            } else {
                match name.as_str() {
                    "pi" | "π" => Some(std::f64::consts::PI),
                    "e" => Some(std::f64::consts::E),
                    "tau" | "τ" => Some(std::f64::consts::TAU),
                    _ => None,
                }
            }
        }
        SymExpr::Neg(u) => eval_sym_f64(u, var, x, angle_mode).map(|v| -v),
        SymExpr::Add(items) => {
            let mut sum = 0.0;
            for item in items {
                sum += eval_sym_f64(item, var, x, angle_mode)?;
            }
            Some(sum)
        }
        SymExpr::Mul(items) => {
            let mut prod = 1.0;
            for item in items {
                prod *= eval_sym_f64(item, var, x, angle_mode)?;
            }
            Some(prod)
        }
        SymExpr::Pow(b, e) => {
            let bv = eval_sym_f64(b, var, x, angle_mode)?;
            let ev = eval_sym_f64(e, var, x, angle_mode)?;
            let res = bv.powf(ev);
            res.is_finite().then_some(res)
        }
        SymExpr::Call(name, args) => {
            if args.len() != 1 {
                return None;
            }
            let v = eval_sym_f64(&args[0], var, x, angle_mode)?;
            let res = match name.as_str() {
                "sin" => to_rad(v).sin(),
                "cos" => to_rad(v).cos(),
                "tan" => to_rad(v).tan(),
                "exp" => v.exp(),
                "ln" => v.ln(),
                "log" => v.log10(),
                "sqrt" => v.sqrt(),
                "abs" => v.abs(),
                "sinh" => v.sinh(),
                "cosh" => v.cosh(),
                "tanh" => v.tanh(),
                "asin" => v.asin(),
                "acos" => v.acos(),
                "atan" => v.atan(),
                _ => return None,
            };
            res.is_finite().then_some(res)
        }
    }
}

fn f64_to_clean_rbig(v: f64) -> Option<RBig> {
    if !v.is_finite() {
        return None;
    }
    if v.abs() < 1e-11 {
        return Some(RBig::ZERO);
    }
    let rounded = v.round();
    if (v - rounded).abs() < 1e-9 && rounded.abs() < 1e12 {
        return Some(RBig::from(rounded as i64));
    }
    // Rational approximation with small denominator (1..=1000)
    for den in 2..=1000_i64 {
        let num = (v * den as f64).round();
        if (v - num / den as f64).abs() < 1e-9 && num.abs() < 1e12 {
            return Some(RBig::from(num as i64) / RBig::from(den));
        }
    }
    let db = format!("{v:.8}").parse::<DBig>().ok()?;
    RBig::try_from(db).ok()
}

#[allow(clippy::too_many_arguments)]
fn compute_taylor_polynomial(
    sym: &SymExpr,
    var: &str,
    center: f64,
    order: usize,
    angle_mode: AngleMode,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    let center_rb = f64_to_clean_rbig(center).ok_or(CalcError::IndeterminateOrNonReal)?;
    let shifted_var = if center_rb.is_zero() {
        SymExpr::Var(var.to_string())
    } else {
        SymExpr::Add(vec![
            SymExpr::Var(var.to_string()),
            SymExpr::Const(-center_rb),
        ])
    };

    let mut current = sym.clone();
    let mut terms = Vec::new();
    let mut fact: i64 = 1;

    for k in 0..=order {
        tick_step(steps, limits, cancel)?;
        if k > 0 {
            fact = fact.saturating_mul(k as i64);
            current = differentiate(&current, var, limits, cancel, steps)?;
        }
        let deriv_at_a = eval_sym_f64(&current, var, center, angle_mode)
            .ok_or(CalcError::IndeterminateOrNonReal)?;
        if !deriv_at_a.is_finite() {
            return Err(CalcError::IndeterminateOrNonReal);
        }
        if deriv_at_a.abs() < 1e-11 {
            continue;
        }
        let deriv_rb = f64_to_clean_rbig(deriv_at_a).ok_or(CalcError::IndeterminateOrNonReal)?;
        let coeff = deriv_rb / RBig::from(fact);
        if coeff.is_zero() {
            continue;
        }
        let term = if k == 0 {
            SymExpr::Const(coeff)
        } else if k == 1 {
            SymExpr::Mul(vec![SymExpr::Const(coeff), shifted_var.clone()])
        } else {
            SymExpr::Mul(vec![
                SymExpr::Const(coeff),
                SymExpr::Pow(
                    Box::new(shifted_var.clone()),
                    Box::new(SymExpr::int(k as i64)),
                ),
            ])
        };
        terms.push(term);
    }

    let poly = if terms.is_empty() {
        SymExpr::zero()
    } else {
        SymExpr::Add(terms)
    };
    cas_simplify(poly, limits, cancel, steps)
}

#[cfg(test)]
mod false_exact_tests {
    use crate::{CalcSession, CancellationToken, EvalValue};

    #[test]
    fn fine_structure_constant_does_not_emit_false_exact_rational() {
        let session = CalcSession::new();
        let cancel = CancellationToken::new();
        let val = session
            .evaluate_preview("(q_e**2)/(2*h*c*eps_0)", &cancel)
            .expect("fine-structure constant should evaluate");
        match val {
            EvalValue::Scalar {
                formatted,
                exact_rational,
            } => {
                assert!(
                    formatted.starts_with("0.007297352"),
                    "unexpected alpha value: {formatted}"
                );
                assert!(
                    exact_rational.is_none(),
                    "measured physical constant formula must not emit false exact rational: {exact_rational:?}"
                );
            }
            other => panic!("expected scalar, got {other:?}"),
        }
    }

    #[test]
    fn simple_fraction_still_emits_exact_rational_while_huge_ratio_is_suppressed() {
        let session = CalcSession::new();
        let cancel = CancellationToken::new();

        let simple = session
            .evaluate_preview("1/3", &cancel)
            .expect("1/3 should evaluate");
        match simple {
            EvalValue::Scalar { exact_rational, .. } => {
                assert_eq!(exact_rational, Some(("1".to_string(), "3".to_string())));
            }
            other => panic!("expected scalar, got {other:?}"),
        }

        let huge = session
            .evaluate_preview("12345678901/98765432107", &cancel)
            .expect("huge ratio should evaluate");
        match huge {
            EvalValue::Scalar { exact_rational, .. } => {
                assert!(
                    exact_rational.is_none(),
                    "11+ digit ratio should not emit unreadable exact rational"
                );
            }
            other => panic!("expected scalar, got {other:?}"),
        }
    }

    #[test]
    fn limits_evaluate_removable_infinity_and_one_sided() {
        let session = CalcSession::new();
        let cancel = CancellationToken::new();

        // Classic sin(x)/x as x -> 0 = 1
        let r1 = session
            .evaluate_preview("lim(sin(x)/x, x, 0)", &cancel)
            .expect("sin(x)/x limit should succeed");
        match r1 {
            EvalValue::Scalar { formatted, .. } => assert_eq!(formatted, "1"),
            other => panic!("expected 1, got {other:?}"),
        }

        // Limit at infinity: (2x + 1) / (x + 5) as x -> inf = 2
        let r2 = session
            .evaluate_preview("lim((2*x + 1)/(x + 5), x, inf)", &cancel)
            .expect("limit at infinity should succeed");
        match r2 {
            EvalValue::Scalar { formatted, .. } => assert_eq!(formatted, "2"),
            other => panic!("expected 2, got {other:?}"),
        }

        // Non-existent bilateral limit of 1/x at 0 must fail
        assert!(session.evaluate_preview("lim(1/x, x, 0)", &cancel).is_err());
    }

    #[test]
    fn taylor_maclaurin_series_builds_plottable_polynomial() {
        let session = CalcSession::new();
        let cancel = CancellationToken::new();

        let res = session
            .evaluate_preview("taylor(sin(x), x, 5)", &cancel)
            .expect("taylor(sin(x), x, 5) should succeed");
        match res {
            EvalValue::Symbolic {
                expression,
                plottable_expression,
                ..
            } => {
                assert!(
                    expression.contains("x^3"),
                    "expected x^3 term in {expression}"
                );
                assert!(
                    expression.contains("x^5"),
                    "expected x^5 term in {expression}"
                );
                assert!(!plottable_expression.is_empty());
            }
            other => panic!("expected symbolic polynomial, got {other:?}"),
        }
    }

    #[test]
    fn matrix_norm_and_cond_evaluate_cleanly() {
        let session = CalcSession::new();
        let cancel = CancellationToken::new();
        let norm = session
            .evaluate_preview("norm([[3, 0], [0, 4]])", &cancel)
            .expect("norm should evaluate");
        match norm {
            EvalValue::Scalar { formatted, .. } => assert_eq!(formatted, "5"),
            other => panic!("expected 5, got {other:?}"),
        }
        let cond = session
            .evaluate_preview("cond([[4, 0], [0, 2]])", &cancel)
            .expect("cond should evaluate");
        match cond {
            EvalValue::Scalar { formatted, .. } => assert_eq!(formatted, "2"),
            other => panic!("expected 2, got {other:?}"),
        }
    }
}
