use std::str::FromStr;

use dashu_base::{Abs, BitTest, Sign, UnsignedAbs};
use dashu_float::round::mode::HalfAway;
use dashu_float::{Context, DBig, FpError};
use dashu_ratio::RBig;

use crate::error::{CalcError, ResourceLimitKind, SyntaxErrorKind};
use crate::limits::{tick_step, CancellationToken, EvalLimits};
use crate::parser::{BinOp, Expr, UnaryOp};
use crate::value::{format_dbig, EvalValue};

#[derive(Debug, Clone)]
pub(crate) enum NumericValue {
    Exact(RBig),
    Approx(DBig),
}

impl NumericValue {
    fn into_dbig(self, working_precision: usize) -> DBig {
        match self {
            Self::Exact(r) => r.to_float::<HalfAway, 10>(working_precision).value(),
            Self::Approx(d) => d,
        }
    }
}

pub(crate) fn eval_expr(
    expr: &Expr,
    src: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    tick_step(steps, limits, cancel)?;

    match expr {
        Expr::Number {
            byte_start,
            byte_len,
        } => {
            let lit = &src[*byte_start..(*byte_start + *byte_len)];
            let rbig = parse_literal(lit, limits)?;
            Ok(NumericValue::Exact(rbig))
        }
        Expr::Unary { op, rhs } => {
            let val = eval_expr(rhs, src, limits, cancel, steps)?;
            match op {
                UnaryOp::Plus => Ok(val),
                UnaryOp::Neg => match val {
                    NumericValue::Exact(r) => {
                        let neg = -r;
                        check_rbig_bits(&neg, limits)?;
                        Ok(NumericValue::Exact(neg))
                    }
                    NumericValue::Approx(d) => Ok(NumericValue::Approx(-d)),
                },
            }
        }
        Expr::Binary { op, lhs, rhs } => {
            let lval = eval_expr(lhs, src, limits, cancel, steps)?;
            let rval = eval_expr(rhs, src, limits, cancel, steps)?;
            eval_binary(*op, lval, rval, limits, cancel, steps)
        }
    }
}

pub(crate) fn to_eval_value(val: NumericValue, limits: &EvalLimits) -> EvalValue {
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
    }
}

fn eval_binary(
    op: BinOp,
    lhs: NumericValue,
    rhs: NumericValue,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    if op == BinOp::Pow {
        return eval_power(lhs, rhs, limits, cancel, steps);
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
            let a = lhs_any.into_dbig(limits.working_precision);
            let b = rhs_any.into_dbig(limits.working_precision);
            let ctx = Context::<HalfAway>::new(limits.working_precision);
            let fp_res = match op {
                BinOp::Add => ctx.add(a.repr(), b.repr()),
                BinOp::Sub => ctx.sub(a.repr(), b.repr()),
                BinOp::Mul => ctx.mul(a.repr(), b.repr()),
                BinOp::Div => {
                    if b.repr().significand().is_zero() {
                        return Err(CalcError::DivisionByZero);
                    }
                    ctx.div(a.repr(), b.repr())
                }
                BinOp::Pow => unreachable!(),
            };
            map_fp_result(fp_res, limits)
        }
    }
}

fn eval_power(
    lhs: NumericValue,
    rhs: NumericValue,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    match (lhs, rhs) {
        (NumericValue::Exact(base), NumericValue::Exact(exp)) => {
            eval_power_exact(base, exp, limits, cancel, steps)
        }
        (lhs_any, rhs_any) => {
            let a = lhs_any.into_dbig(limits.working_precision);
            let b = rhs_any.into_dbig(limits.working_precision);
            eval_power_approx(a, b, limits)
        }
    }
}

fn eval_power_exact(
    base: RBig,
    exp: RBig,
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

    if base.sign() == Sign::Negative {
        return Err(CalcError::IndeterminateOrNonReal);
    }

    let base_f = base
        .to_float::<HalfAway, 10>(limits.working_precision)
        .value();
    let exp_f = exp
        .to_float::<HalfAway, 10>(limits.working_precision)
        .value();
    let ctx = Context::<HalfAway>::new(limits.working_precision);
    map_fp_result(ctx.powf(base_f.repr(), exp_f.repr(), None), limits)
}

fn eval_power_approx(a: DBig, b: DBig, limits: &EvalLimits) -> Result<NumericValue, CalcError> {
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

    let ctx = Context::<HalfAway>::new(limits.working_precision);
    if a.sign() == Sign::Negative {
        if let Ok(exp_rbig) = RBig::try_from(b.clone()) {
            if exp_rbig.is_int() {
                return map_fp_result(ctx.powi(a.repr(), exp_rbig.numerator().clone()), limits);
            }
        }
        return Err(CalcError::IndeterminateOrNonReal);
    }

    map_fp_result(ctx.powf(a.repr(), b.repr(), None), limits)
}

fn map_fp_result(
    res: dashu_float::FpResult<DBig>,
    limits: &EvalLimits,
) -> Result<NumericValue, CalcError> {
    match res {
        Ok(rounded) => {
            let dbig = rounded.value();
            if dbig.repr().is_infinite() {
                return Err(CalcError::ResourceLimitExceeded {
                    kind: ResourceLimitKind::ExponentTooLarge,
                });
            }
            if dbig.repr().significand().bit_len() > limits.max_operand_bits {
                return Err(CalcError::ResourceLimitExceeded {
                    kind: ResourceLimitKind::OperandTooLarge,
                });
            }
            Ok(NumericValue::Approx(dbig))
        }
        Err(FpError::OutOfDomain)
        | Err(FpError::Indeterminate)
        | Err(FpError::InfiniteInput)
        | Err(FpError::ZivRetryLimitExceeded) => Err(CalcError::IndeterminateOrNonReal),
        Err(FpError::Overflow(_)) => Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::ExponentTooLarge,
        }),
        Err(FpError::Underflow(_)) => Ok(NumericValue::Exact(RBig::ZERO)),
    }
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
