use std::collections::BTreeMap;
use std::str::FromStr;

use dashu_base::{Abs, BitTest, Sign, UnsignedAbs};
use dashu_float::round::mode::HalfAway;
use dashu_float::DBig;
use dashu_int::IBig;
use dashu_ratio::RBig;
use serde::{Deserialize, Serialize};

use crate::complex::{
    c_abs, c_acos, c_add, c_arg, c_asin, c_atan, c_cos, c_cosh, c_div, c_exp, c_ln, c_mul, c_pow,
    c_sin, c_sinh, c_sqrt, c_sub, c_tan, c_tanh, ComplexBig,
};
use crate::error::{CalcError, ResourceLimitKind, SyntaxErrorKind};
use crate::lexer;
use crate::limits::{tick_step, CancellationToken, EvalLimits};
use crate::parser::{self, BinOp, Expr, ParseMode, PostfixOp, UnaryOp};
use crate::transcendental::{
    angle_to_radians, atan2_rad, atan_rad, cbrt_real, cosh_real, e_dbig, exp_real, fp_ctx, fp_div,
    fp_mul, fp_sub, gamma_real, ln_real, phi_dbig, pi_dbig, radians_to_angle, sin_cos_rad,
    sinh_real, snap_zero, sqrt_real, tanh_real, working_prec,
};
use crate::value::{format_complex_polar, format_complex_rect, format_dbig, AngleMode, EvalValue};

#[derive(Debug, Clone)]
pub(crate) enum NumericValue {
    Exact(RBig),
    Approx(DBig),
    Complex(ComplexBig),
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
    Exact { numer: String, denom: String },
    Approx { value: String },
    Complex { re: String, im: String },
}

impl NumericValue {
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
        }
    }

    pub(crate) fn into_complex(self, wp: usize) -> ComplexBig {
        match self {
            Self::Exact(r) => ComplexBig::real(r.to_float::<HalfAway, 10>(wp).value()),
            Self::Approx(d) => ComplexBig::real(d),
            Self::Complex(c) => c,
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
        }
    }
}

pub(crate) struct EvalContext<'a> {
    pub(crate) angle_mode: AngleMode,
    pub(crate) variables: &'a BTreeMap<String, NumericValue>,
    pub(crate) functions: &'a BTreeMap<String, UserFunction>,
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
            | "sin"
            | "cos"
            | "tan"
            | "asin"
            | "acos"
            | "atan"
            | "atan2"
            | "sinh"
            | "cosh"
            | "tanh"
            | "ln"
            | "log"
            | "log10"
            | "exp"
            | "sqrt"
            | "cbrt"
            | "abs"
            | "factorial"
            | "gamma"
            | "re"
            | "im"
            | "arg"
            | "conj"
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
            resolve_ident(name, ctx, locals, wp, steps)
        }
        Expr::Unary { op, rhs } => {
            let val = eval_expr(rhs, src, ctx, locals, call_depth, steps)?;
            match op {
                UnaryOp::Plus => Ok(val),
                UnaryOp::Neg => match val {
                    NumericValue::Exact(r) => {
                        let neg = -r;
                        check_rbig_bits(&neg, ctx.limits)?;
                        Ok(NumericValue::Exact(neg))
                    }
                    NumericValue::Approx(d) => Ok(NumericValue::Approx(-d)),
                    NumericValue::Complex(c) => Ok(NumericValue::from_complex(
                        ComplexBig::new(-c.re, -c.im),
                        wp,
                    )),
                },
                UnaryOp::Sqrt => eval_sqrt(val, wp, ctx.limits, ctx.cancel, steps),
            }
        }
        Expr::Postfix { op, lhs } => {
            let val = eval_expr(lhs, src, ctx, locals, call_depth, steps)?;
            match op {
                PostfixOp::Factorial => eval_factorial(val, wp, ctx.limits, ctx.cancel, steps),
            }
        }
        Expr::Binary { op, lhs, rhs } => {
            let lval = eval_expr(lhs, src, ctx, locals, call_depth, steps)?;
            let rval = eval_expr(rhs, src, ctx, locals, call_depth, steps)?;
            eval_binary(*op, lval, rval, wp, ctx.limits, ctx.cancel, steps)
        }
        Expr::Call {
            name_start,
            name_len,
            args,
        } => {
            let name = &src[*name_start..(*name_start + *name_len)];
            let mut eval_args = Vec::with_capacity(args.len());
            for arg in args {
                eval_args.push(eval_expr(arg, src, ctx, locals, call_depth, steps)?);
            }
            eval_call(name, eval_args, ctx, locals, call_depth, wp, steps)
        }
    }
}

fn resolve_ident(
    name: &str,
    ctx: &EvalContext<'_>,
    locals: Option<&BTreeMap<String, NumericValue>>,
    wp: usize,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    if let Some(local_map) = locals {
        if let Some(v) = local_map.get(name) {
            return Ok(v.clone());
        }
    }

    match name {
        "pi" | "\u{03C0}" => Ok(NumericValue::Approx(pi_dbig(
            wp, ctx.limits, ctx.cancel, steps,
        )?)),
        "tau" | "\u{03C4}" => {
            let pi = pi_dbig(wp, ctx.limits, ctx.cancel, steps)?;
            let fctx = fp_ctx(wp);
            Ok(NumericValue::Approx(fp_mul(
                &fctx,
                &DBig::from(2),
                &pi,
                ctx.limits,
            )?))
        }
        "e" => Ok(NumericValue::Approx(e_dbig(
            wp, ctx.limits, ctx.cancel, steps,
        )?)),
        "phi" | "\u{03C6}" => Ok(NumericValue::Approx(phi_dbig(
            wp, ctx.limits, ctx.cancel, steps,
        )?)),
        "i" => Ok(NumericValue::Complex(ComplexBig::new(
            DBig::ZERO,
            DBig::ONE,
        ))),
        "ans" => match ctx.last_value {
            Some(v) => Ok(v.clone()),
            None => Ok(NumericValue::Exact(RBig::ZERO)),
        },
        _ => {
            if let Some(v) = ctx.variables.get(name) {
                Ok(v.clone())
            } else {
                Err(CalcError::UndefinedIdentifier {
                    name: name.to_string(),
                })
            }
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
    // User-defined function takes priority over implicit multiplication, after built-ins
    if let Some(res) = try_eval_builtin(name, &args, ctx, wp, steps)? {
        return Ok(res);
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

    // Implicit multiplication fallback when an identifier is a variable/constant followed by `(expr)`, e.g. `i(2+3)` or `x(4)`
    if args.len() == 1 {
        if let Ok(var_val) = resolve_ident(name, ctx, locals, wp, steps) {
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

    let res = match name {
        "sin" => {
            expect_arity(name, args, 1)?;
            match &args[0] {
                NumericValue::Complex(c) => {
                    NumericValue::from_complex(c_sin(c, wp, limits, cancel, steps)?, wp)
                }
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    let rad = angle_to_radians(&x, ctx.angle_mode, wp, limits, cancel, steps)?;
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
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    let rad = angle_to_radians(&x, ctx.angle_mode, wp, limits, cancel, steps)?;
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
                real => {
                    let x = real.clone().into_dbig(wp)?;
                    let rad = angle_to_radians(&x, ctx.angle_mode, wp, limits, cancel, steps)?;
                    let (s, c) = sin_cos_rad(&rad, wp, limits, cancel, steps)?;
                    if c.repr().significand().is_zero() {
                        return Err(CalcError::DomainError);
                    }
                    let t = snap_zero(fp_div(&fctx, &s, &c, limits)?, wp);
                    NumericValue::Approx(t)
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
        "log" => {
            if args.len() == 1 {
                let ln10 = ln_real(&DBig::from(10), wp, limits, cancel, steps)?;
                let l = c_ln(&args[0].clone().into_complex(wp), wp, limits, cancel, steps)?;
                NumericValue::from_complex(c_div(&l, &ComplexBig::real(ln10), wp, limits)?, wp)
            } else if args.len() == 2 {
                let base_c = args[0].clone().into_complex(wp);
                let val_c = args[1].clone().into_complex(wp);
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
            let c = args[0].clone().into_complex(wp);
            NumericValue::Approx(c.re)
        }
        "im" => {
            expect_arity(name, args, 1)?;
            let c = args[0].clone().into_complex(wp);
            NumericValue::Approx(c.im)
        }
        "arg" => {
            expect_arity(name, args, 1)?;
            let c = args[0].clone().into_complex(wp);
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
            let c = args[0].clone().into_complex(wp);
            NumericValue::from_complex(ComplexBig::new(c.re, -c.im), wp)
        }
        _ => return Ok(None),
    };

    Ok(Some(res))
}

fn eval_sqrt(
    val: NumericValue,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    match val {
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
                EvalValue::Scalar {
                    formatted: format_dbig(dbig, limits.display_precision),
                    exact_rational: Some((r.numerator().to_string(), r.denominator().to_string())),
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
    if op == BinOp::Pow {
        return eval_power(lhs, rhs, wp, limits, cancel, steps);
    }

    if matches!(lhs, NumericValue::Complex(_)) || matches!(rhs, NumericValue::Complex(_)) {
        let a = lhs.into_complex(wp);
        let b = rhs.into_complex(wp);
        let c = match op {
            BinOp::Add => c_add(&a, &b, wp, limits)?,
            BinOp::Sub => c_sub(&a, &b, wp, limits)?,
            BinOp::Mul => c_mul(&a, &b, wp, limits)?,
            BinOp::Div => c_div(&a, &b, wp, limits)?,
            BinOp::Pow => unreachable!(),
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
                BinOp::Pow => unreachable!(),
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
                BinOp::Pow => unreachable!(),
            };
            Ok(NumericValue::Approx(snap_zero(res, wp)))
        }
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
        let a = lhs.into_complex(wp);
        let b = rhs.into_complex(wp);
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
