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
            let normalized: std::borrow::Cow<'_, str> = if lit.contains(',') {
                std::borrow::Cow::Owned(lit.replace(',', "."))
            } else {
                std::borrow::Cow::Borrowed(lit)
            };
            normalized
                .parse::<f64>()
                .map_err(|_| CalcError::DomainError)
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
                UnaryOp::Cbrt => Ok(v.cbrt()),
                UnaryOp::Not => Err(CalcError::DomainError),
            }
        }
        Expr::Postfix { op, lhs } => {
            let v = eval_ast_f64(
                lhs, src, ctx, var_name, var_val, locals, limits, cancel, steps,
            )?;
            match op {
                PostfixOp::Factorial => factorial_f64(v),
                PostfixOp::PowInt(exp) => {
                    let out = v.powi(*exp);
                    if out.is_finite() {
                        Ok(out)
                    } else {
                        Err(CalcError::DomainError)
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
                BinOp::PolarAngle => return Err(CalcError::DomainError),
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

fn gamma_f64(z: f64) -> Result<f64, CalcError> {
    if !z.is_finite() || z > 171.6 || z < -170.5 {
        return Err(CalcError::DomainError);
    }
    // Poles at non-positive integers: 0, -1, -2, ...
    if z <= 0.0 && (z - z.round()).abs() < 1e-12 {
        return Err(CalcError::DomainError);
    }
    if z < 0.5 {
        let s = (std::f64::consts::PI * z).sin();
        if s.abs() < 1e-15 {
            return Err(CalcError::DomainError);
        }
        let g = gamma_f64(1.0 - z)?;
        let res = std::f64::consts::PI / (s * g);
        return if res.is_finite() {
            Ok(res)
        } else {
            Err(CalcError::DomainError)
        };
    }

    // Lanczos approximation (g = 7, n = 9)
    const COEFFS: [f64; 9] = [
        0.999_999_999_999_809_9,
        676.520_368_121_885_1,
        -1_259.139_216_722_402_8,
        771.323_428_777_653_1,
        -176.615_029_162_140_6,
        12.507_343_278_686_905,
        -0.138_571_095_265_720_12,
        9.984_369_578_019_572e-6,
        1.505_632_735_149_311_6e-7,
    ];
    let z_shift = z - 1.0;
    let mut x = COEFFS[0];
    for (i, &c) in COEFFS.iter().enumerate().skip(1) {
        x += c / (z_shift + i as f64);
    }
    let t = z_shift + 7.5;
    let res = (2.0 * std::f64::consts::PI).sqrt() * t.powf(z_shift + 0.5) * (-t).exp() * x;
    if res.is_finite() {
        Ok(res)
    } else {
        Err(CalcError::DomainError)
    }
}

fn factorial_f64(v: f64) -> Result<f64, CalcError> {
    if !v.is_finite() || v > 170.6 || v < -170.5 {
        return Err(CalcError::DomainError);
    }
    if (0.0..=20.0).contains(&v) && v.fract() == 0.0 {
        let mut acc = 1.0f64;
        for k in 2..=(v as u64) {
            acc *= k as f64;
        }
        return Ok(acc);
    }
    gamma_f64(v + 1.0)
}

fn eval_builtin_f64(name: &str, args: &[f64], mode: AngleMode) -> Result<f64, CalcError> {
    let canonical = crate::eval::canonical_builtin_name(name);
    let v = match canonical {
        "sin" if args.len() == 1 => to_rad(args[0], mode).sin(),
        "cos" if args.len() == 1 => to_rad(args[0], mode).cos(),
        "tan" if args.len() == 1 => to_rad(args[0], mode).tan(),
        "csc" if args.len() == 1 => {
            let s = to_rad(args[0], mode).sin();
            if s == 0.0 {
                return Err(CalcError::DomainError);
            }
            1.0 / s
        }
        "sec" if args.len() == 1 => {
            let c = to_rad(args[0], mode).cos();
            if c == 0.0 {
                return Err(CalcError::DomainError);
            }
            1.0 / c
        }
        "cot" if args.len() == 1 => {
            let r = to_rad(args[0], mode);
            let s = r.sin();
            if s == 0.0 {
                return Err(CalcError::DomainError);
            }
            r.cos() / s
        }
        "asin" if args.len() == 1 => from_rad(args[0].asin(), mode),
        "acos" if args.len() == 1 => from_rad(args[0].acos(), mode),
        "atan" if args.len() == 1 => from_rad(args[0].atan(), mode),
        "atan2" if args.len() == 2 => from_rad(args[0].atan2(args[1]), mode),
        "acsc" if args.len() == 1 => {
            if args[0] == 0.0 {
                return Err(CalcError::DomainError);
            }
            from_rad((1.0 / args[0]).asin(), mode)
        }
        "asec" if args.len() == 1 => {
            if args[0] == 0.0 {
                return Err(CalcError::DomainError);
            }
            from_rad((1.0 / args[0]).acos(), mode)
        }
        "acot" if args.len() == 1 => from_rad(std::f64::consts::FRAC_PI_2 - args[0].atan(), mode),
        "sinh" if args.len() == 1 => args[0].sinh(),
        "cosh" if args.len() == 1 => args[0].cosh(),
        "tanh" if args.len() == 1 => args[0].tanh(),
        "csch" if args.len() == 1 => {
            let s = args[0].sinh();
            if s == 0.0 {
                return Err(CalcError::DomainError);
            }
            1.0 / s
        }
        "sech" if args.len() == 1 => 1.0 / args[0].cosh(),
        "coth" if args.len() == 1 => {
            let s = args[0].sinh();
            if s == 0.0 {
                return Err(CalcError::DomainError);
            }
            args[0].cosh() / s
        }
        "asinh" if args.len() == 1 => args[0].asinh(),
        "acosh" if args.len() == 1 => args[0].acosh(),
        "atanh" if args.len() == 1 => args[0].atanh(),
        "acsch" if args.len() == 1 => {
            if args[0] == 0.0 {
                return Err(CalcError::DomainError);
            }
            (1.0 / args[0]).asinh()
        }
        "asech" if args.len() == 1 => {
            if args[0] == 0.0 {
                return Err(CalcError::DomainError);
            }
            (1.0 / args[0]).acosh()
        }
        "acoth" if args.len() == 1 => {
            if args[0] == 0.0 {
                return Err(CalcError::DomainError);
            }
            (1.0 / args[0]).atanh()
        }
        "factorial" if args.len() == 1 => factorial_f64(args[0])?,
        "gamma" if args.len() == 1 => gamma_f64(args[0])?,
        "ln" if args.len() == 1 => args[0].ln(),
        "log10" if args.len() == 1 => args[0].log10(),
        "log2" if args.len() == 1 => args[0].log2(),
        "log" if args.len() == 1 => args[0].log10(),
        "log" if args.len() == 2 => args[0].ln() / args[1].ln(),
        "exp" if args.len() == 1 => args[0].exp(),
        "sqrt" if args.len() == 1 => args[0].sqrt(),
        "cbrt" if args.len() == 1 => args[0].cbrt(),
        "abs" if args.len() == 1 => args[0].abs(),
        "floor" if args.len() == 1 => args[0].floor(),
        "ceil" if args.len() == 1 => args[0].ceil(),
        "round" if args.len() == 1 => args[0].round(),
        "round" if args.len() == 2 => {
            let factor = 10f64.powf(args[1].round());
            (args[0] * factor).round() / factor
        }
        "sign" if args.len() == 1 => {
            if args[0] > 0.0 {
                1.0
            } else if args[0] < 0.0 {
                -1.0
            } else {
                0.0
            }
        }
        "mod" if args.len() == 2 => {
            if args[1] == 0.0 {
                return Err(CalcError::DivisionByZero);
            }
            args[0] - args[1] * (args[0] / args[1]).floor()
        }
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
