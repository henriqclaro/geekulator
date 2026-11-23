use std::collections::BTreeMap;

use crate::error::CalcError;
use crate::eval::{EvalContext, NumericValue};
use crate::limits::{tick_step, CancellationToken, EvalLimits};
use crate::parser::{BinOp, Expr, PostfixOp, UnaryOp};
use crate::value::AngleMode;

/// Fast `f64` AST evaluator for budgeted numerical calculus (`nderiv`, `integrate`, `solve`),
/// enforcing cooperative cancellation and step budgets on every AST node.
#[allow(clippy::too_many_arguments)]
pub(crate) fn eval_ast_f64(
    expr: &Expr,
    src: &str,
    ctx: &EvalContext<'_>,
    var_name: &str,
    var_val: f64,
    locals: Option<&BTreeMap<String, NumericValue>>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<f64, CalcError> {
    tick_step(steps, limits, cancel)?;

    match expr {
        Expr::Number {
            byte_start,
            byte_len,
        } => {
            let lit = &src[*byte_start..(*byte_start + *byte_len)];
            lit.parse::<f64>().map_err(|_| CalcError::DomainError)
        }
        Expr::Ident {
            byte_start,
            byte_len,
        } => {
            let name = &src[*byte_start..(*byte_start + *byte_len)];
            if name == var_name {
                return Ok(var_val);
            }
            if let Some(lmap) = locals {
                if let Some(v) = lmap.get(name) {
                    return numeric_to_f64(v);
                }
            }
            match name {
                "pi" | "\u{03C0}" => Ok(std::f64::consts::PI),
                "tau" | "\u{03C4}" => Ok(std::f64::consts::TAU),
                "e" => Ok(std::f64::consts::E),
                "phi" | "\u{03C6}" => Ok(1.618033988749895),
                "ans" => match ctx.last_value {
                    Some(v) => numeric_to_f64(v),
                    None => Ok(0.0),
                },
                _ => {
                    if let Some(v) = ctx.variables.get(name) {
                        numeric_to_f64(v)
                    } else {
                        Err(CalcError::UndefinedIdentifier {
                            name: name.to_string(),
                        })
                    }
                }
            }
        }
        Expr::Unary { op, rhs } => {
            let v = eval_ast_f64(
                rhs, src, ctx, var_name, var_val, locals, limits, cancel, steps,
            )?;
            match op {
                UnaryOp::Plus => Ok(v),
                UnaryOp::Neg => Ok(-v),
                UnaryOp::Sqrt => {
                    if v < 0.0 {
                        Err(CalcError::DomainError)
                    } else {
                        Ok(v.sqrt())
                    }
                }
                UnaryOp::Not => Err(CalcError::DomainError),
            }
        }
        Expr::Postfix { op, lhs } => {
            let v = eval_ast_f64(
                lhs, src, ctx, var_name, var_val, locals, limits, cancel, steps,
            )?;
            match op {
                PostfixOp::Factorial => {
                    if v < 0.0 || v > 170.0 || (v.fract() != 0.0) {
                        Err(CalcError::DomainError)
                    } else {
                        let mut acc = 1.0f64;
                        for k in 2..=(v as u64) {
                            acc *= k as f64;
                        }
                        Ok(acc)
                    }
                }
                PostfixOp::Percent => Ok(v / 100.0),
                PostfixOp::PerMille => Ok(v / 1000.0),
            }
        }
        Expr::Binary { op, lhs, rhs, .. } => {
            let l = eval_ast_f64(
                lhs, src, ctx, var_name, var_val, locals, limits, cancel, steps,
            )?;
            let r = eval_ast_f64(
                rhs, src, ctx, var_name, var_val, locals, limits, cancel, steps,
            )?;
            let out = match op {
                BinOp::Add => l + r,
                BinOp::Sub => l - r,
                BinOp::Mul => l * r,
                BinOp::Div => {
                    if r == 0.0 {
                        return Err(CalcError::DivisionByZero);
                    }
                    l / r
                }
                BinOp::Pow => l.powf(r),
            };
            if !out.is_finite() {
                return Err(CalcError::DomainError);
            }
            Ok(out)
        }
        Expr::Convert { lhs, .. } => eval_ast_f64(
            lhs, src, ctx, var_name, var_val, locals, limits, cancel, steps,
        ),
        Expr::Call {
            name_start,
            name_len,
            args,
        } => {
            let name = &src[*name_start..(*name_start + *name_len)];
            let mut vals = Vec::with_capacity(args.len());
            for a in args {
                vals.push(eval_ast_f64(
                    a, src, ctx, var_name, var_val, locals, limits, cancel, steps,
                )?);
            }
            eval_builtin_f64(name, &vals, ctx.angle_mode)
        }
        Expr::ChainedComparison { .. } | Expr::Logical { .. } => Err(CalcError::DomainError),
        Expr::List(_) | Expr::InlineCalculus(_) => Err(CalcError::InvalidMatrixDimensions),
    }
}

fn to_rad(x: f64, mode: AngleMode) -> f64 {
    match mode {
        AngleMode::Radians => x,
        AngleMode::Degrees => x * std::f64::consts::PI / 180.0,
        AngleMode::Gradians => x * std::f64::consts::PI / 200.0,
    }
}

fn from_rad(r: f64, mode: AngleMode) -> f64 {
    match mode {
        AngleMode::Radians => r,
        AngleMode::Degrees => r * 180.0 / std::f64::consts::PI,
        AngleMode::Gradians => r * 200.0 / std::f64::consts::PI,
    }
}

fn eval_builtin_f64(name: &str, args: &[f64], mode: AngleMode) -> Result<f64, CalcError> {
    let v = match name {
        "sin" if args.len() == 1 => to_rad(args[0], mode).sin(),
        "cos" if args.len() == 1 => to_rad(args[0], mode).cos(),
        "tan" if args.len() == 1 => to_rad(args[0], mode).tan(),
        "asin" if args.len() == 1 => from_rad(args[0].asin(), mode),
        "acos" if args.len() == 1 => from_rad(args[0].acos(), mode),
        "atan" if args.len() == 1 => from_rad(args[0].atan(), mode),
        "atan2" if args.len() == 2 => from_rad(args[0].atan2(args[1]), mode),
        "sinh" if args.len() == 1 => args[0].sinh(),
        "cosh" if args.len() == 1 => args[0].cosh(),
        "tanh" if args.len() == 1 => args[0].tanh(),
        "ln" if args.len() == 1 => args[0].ln(),
        "log10" if args.len() == 1 => args[0].log10(),
        "log" if args.len() == 1 => args[0].log10(),
        "log" if args.len() == 2 => args[1].ln() / args[0].ln(),
        "exp" if args.len() == 1 => args[0].exp(),
        "sqrt" if args.len() == 1 => args[0].sqrt(),
        "cbrt" if args.len() == 1 => args[0].cbrt(),
        "abs" if args.len() == 1 => args[0].abs(),
        _ => {
            return Err(CalcError::UndefinedIdentifier {
                name: name.to_string(),
            })
        }
    };
    if !v.is_finite() {
        return Err(CalcError::DomainError);
    }
    Ok(v)
}

pub(crate) fn numeric_to_f64(val: &NumericValue) -> Result<f64, CalcError> {
    match val {
        NumericValue::Exact(r) => r
            .to_f64()
            .value()
            .is_finite()
            .then(|| r.to_f64().value())
            .ok_or(CalcError::DomainError),
        NumericValue::Approx(d) => d
            .to_string()
            .parse::<f64>()
            .ok()
            .filter(|v| v.is_finite())
            .ok_or(CalcError::DomainError),
        _ => Err(CalcError::IndeterminateOrNonReal),
    }
}
