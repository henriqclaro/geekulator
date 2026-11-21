use dashu_ratio::RBig;

use crate::cas::expr::SymExpr;
use crate::cas::simplify::simplify;
use crate::error::CalcError;
use crate::limits::{tick_step, CancellationToken, EvalLimits};

/// Exact symbolic differentiation (`diff(expr; var)`) using power, product, quotient, and chain rules.
pub fn differentiate(
    expr: &SymExpr,
    var: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    let raw = diff_raw(expr, var, limits, cancel, steps)?;
    simplify(raw, limits, cancel, steps)
}

fn diff_raw(
    expr: &SymExpr,
    var: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    tick_step(steps, limits, cancel)?;
    if !expr.contains_var(var) {
        return Ok(SymExpr::zero());
    }

    match expr {
        SymExpr::Const(_) => Ok(SymExpr::zero()),
        SymExpr::Var(v) => Ok(if v == var {
            SymExpr::one()
        } else {
            SymExpr::zero()
        }),
        SymExpr::Neg(u) => Ok(SymExpr::Neg(Box::new(diff_raw(
            u, var, limits, cancel, steps,
        )?))),
        SymExpr::Add(terms) => {
            let mut dterms = Vec::with_capacity(terms.len());
            for t in terms {
                dterms.push(diff_raw(t, var, limits, cancel, steps)?);
            }
            Ok(SymExpr::Add(dterms))
        }
        SymExpr::Mul(factors) => {
            let mut sum_terms = Vec::with_capacity(factors.len());
            for i in 0..factors.len() {
                let df = diff_raw(&factors[i], var, limits, cancel, steps)?;
                if df.is_zero() {
                    continue;
                }
                let mut prod = Vec::with_capacity(factors.len());
                prod.push(df);
                for (j, f) in factors.iter().enumerate() {
                    if i != j {
                        prod.push(f.clone());
                    }
                }
                sum_terms.push(SymExpr::Mul(prod));
            }
            Ok(SymExpr::Add(sum_terms))
        }
        SymExpr::Pow(u, v) => {
            let u_has = u.contains_var(var);
            let v_has = v.contains_var(var);
            match (u_has, v_has) {
                (false, false) => Ok(SymExpr::zero()),
                (true, false) => {
                    // Power rule + chain rule: v * u^(v - 1) * u'
                    let du = diff_raw(u, var, limits, cancel, steps)?;
                    let v_minus_1 = SymExpr::Add(vec![(**v).clone(), SymExpr::int(-1)]);
                    Ok(SymExpr::Mul(vec![
                        (**v).clone(),
                        SymExpr::Pow(u.clone(), Box::new(v_minus_1)),
                        du,
                    ]))
                }
                (false, true) => {
                    // Exponential rule + chain rule: u^v * ln(u) * v'
                    let dv = diff_raw(v, var, limits, cancel, steps)?;
                    let ln_u = if **u == SymExpr::Var("e".to_string()) {
                        SymExpr::one()
                    } else {
                        SymExpr::Call("ln".to_string(), vec![(**u).clone()])
                    };
                    Ok(SymExpr::Mul(vec![
                        SymExpr::Pow(u.clone(), v.clone()),
                        ln_u,
                        dv,
                    ]))
                }
                (true, true) => {
                    // General rule: u^v * (v' * ln(u) + v * u' / u)
                    let du = diff_raw(u, var, limits, cancel, steps)?;
                    let dv = diff_raw(v, var, limits, cancel, steps)?;
                    let term1 = SymExpr::Mul(vec![
                        dv,
                        SymExpr::Call("ln".to_string(), vec![(**u).clone()]),
                    ]);
                    let term2 = SymExpr::Mul(vec![
                        (**v).clone(),
                        du,
                        SymExpr::Pow(u.clone(), Box::new(SymExpr::int(-1))),
                    ]);
                    Ok(SymExpr::Mul(vec![
                        SymExpr::Pow(u.clone(), v.clone()),
                        SymExpr::Add(vec![term1, term2]),
                    ]))
                }
            }
        }
        SymExpr::Call(name, args) => {
            if args.len() != 1 {
                return Err(CalcError::DomainError);
            }
            let u = &args[0];
            let du = diff_raw(u, var, limits, cancel, steps)?;
            let outer_deriv = match name.as_str() {
                "sin" => SymExpr::Call("cos".to_string(), vec![u.clone()]),
                "cos" => SymExpr::Neg(Box::new(SymExpr::Call("sin".to_string(), vec![u.clone()]))),
                "tan" => SymExpr::Pow(
                    Box::new(SymExpr::Call("cos".to_string(), vec![u.clone()])),
                    Box::new(SymExpr::int(-2)),
                ),
                "asin" => SymExpr::Pow(
                    Box::new(SymExpr::Add(vec![
                        SymExpr::one(),
                        SymExpr::Neg(Box::new(SymExpr::Pow(
                            Box::new(u.clone()),
                            Box::new(SymExpr::int(2)),
                        ))),
                    ])),
                    Box::new(SymExpr::Const(RBig::from_parts((-1).into(), 2u32.into()))),
                ),
                "acos" => SymExpr::Neg(Box::new(SymExpr::Pow(
                    Box::new(SymExpr::Add(vec![
                        SymExpr::one(),
                        SymExpr::Neg(Box::new(SymExpr::Pow(
                            Box::new(u.clone()),
                            Box::new(SymExpr::int(2)),
                        ))),
                    ])),
                    Box::new(SymExpr::Const(RBig::from_parts((-1).into(), 2u32.into()))),
                ))),
                "atan" => SymExpr::Pow(
                    Box::new(SymExpr::Add(vec![
                        SymExpr::one(),
                        SymExpr::Pow(Box::new(u.clone()), Box::new(SymExpr::int(2))),
                    ])),
                    Box::new(SymExpr::int(-1)),
                ),
                "sinh" => SymExpr::Call("cosh".to_string(), vec![u.clone()]),
                "cosh" => SymExpr::Call("sinh".to_string(), vec![u.clone()]),
                "tanh" => SymExpr::Pow(
                    Box::new(SymExpr::Call("cosh".to_string(), vec![u.clone()])),
                    Box::new(SymExpr::int(-2)),
                ),
                "exp" => SymExpr::Call("exp".to_string(), vec![u.clone()]),
                "ln" => SymExpr::Pow(Box::new(u.clone()), Box::new(SymExpr::int(-1))),
                "log10" | "log" => SymExpr::Pow(
                    Box::new(SymExpr::Mul(vec![
                        u.clone(),
                        SymExpr::Call("ln".to_string(), vec![SymExpr::int(10)]),
                    ])),
                    Box::new(SymExpr::int(-1)),
                ),
                "sqrt" => SymExpr::Mul(vec![
                    SymExpr::Const(RBig::from_parts(1.into(), 2u32.into())),
                    SymExpr::Pow(
                        Box::new(SymExpr::Call("sqrt".to_string(), vec![u.clone()])),
                        Box::new(SymExpr::int(-1)),
                    ),
                ]),
                "cbrt" => SymExpr::Mul(vec![
                    SymExpr::Const(RBig::from_parts(1.into(), 3u32.into())),
                    SymExpr::Pow(
                        Box::new(u.clone()),
                        Box::new(SymExpr::Const(RBig::from_parts((-2).into(), 3u32.into()))),
                    ),
                ]),
                _ => return Err(CalcError::DomainError),
            };
            Ok(SymExpr::Mul(vec![outer_deriv, du]))
        }
    }
}
