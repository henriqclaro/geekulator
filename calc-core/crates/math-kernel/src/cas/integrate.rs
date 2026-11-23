use dashu_ratio::RBig;

use crate::cas::expr::SymExpr;
use crate::cas::simplify::{expand, simplify};
use crate::error::CalcError;
use crate::limits::{tick_step, CancellationToken, EvalLimits};

/// Bounded, deterministic, table-driven symbolic indefinite integrator (`∫ f(x) dx`).
///
/// Covers linearity, constant/power/reciprocal rules, exponential & logarithmic rules,
/// trigonometric & hyperbolic rules, inverse-trig rational/radical forms (`atan`, `asin`),
/// linear inner substitution `f(a*x + b)`, and canonical integration by parts
/// (`x*e^(a*x)`, `x*sin(a*x)`, `x*cos(a*x)`, `x*ln(x)`).
///
/// Returns the principal antiderivative (without `+ C`); callers attach `+ C` for display
/// while exposing the principal antiderivative as `plottable_expression`.
pub fn integrate_symbolic(
    expr: &SymExpr,
    var: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    let simplified = simplify(expr.clone(), limits, cancel, steps)?;
    let raw = integrate_inner(&simplified, var, false, limits, cancel, steps)?;
    simplify(raw, limits, cancel, steps)
}

fn integrate_inner(
    expr: &SymExpr,
    var: &str,
    tried_expand: bool,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    tick_step(steps, limits, cancel)?;

    // 1. Constant rule: ∫ c dx = c * x
    if !expr.contains_var(var) {
        return Ok(SymExpr::Mul(vec![
            expr.clone(),
            SymExpr::Var(var.to_string()),
        ]));
    }

    match expr {
        SymExpr::Const(_) => Ok(SymExpr::Mul(vec![
            expr.clone(),
            SymExpr::Var(var.to_string()),
        ])),

        // 2. Variable rule: ∫ x dx = (1/2) * x^2
        SymExpr::Var(v) if v == var => Ok(SymExpr::Mul(vec![
            SymExpr::Const(RBig::from_parts(1.into(), 2u32.into())),
            SymExpr::Pow(
                Box::new(SymExpr::Var(var.to_string())),
                Box::new(SymExpr::int(2)),
            ),
        ])),
        SymExpr::Var(_) => Ok(SymExpr::Mul(vec![
            expr.clone(),
            SymExpr::Var(var.to_string()),
        ])),

        // 3. Linearity: negation & sums
        SymExpr::Neg(u) => {
            let iu = integrate_inner(u, var, tried_expand, limits, cancel, steps)?;
            Ok(SymExpr::Neg(Box::new(iu)))
        }
        SymExpr::Add(terms) => {
            let mut out = Vec::with_capacity(terms.len());
            for t in terms {
                out.push(integrate_inner(
                    t,
                    var,
                    tried_expand,
                    limits,
                    cancel,
                    steps,
                )?);
            }
            Ok(SymExpr::Add(out))
        }

        // 4. Products: pull constant factors out, check canonical IBP, or expand once
        SymExpr::Mul(factors) => {
            let mut const_factors = Vec::new();
            let mut var_factors = Vec::new();
            for f in factors {
                if f.contains_var(var) {
                    var_factors.push(f.clone());
                } else {
                    const_factors.push(f.clone());
                }
            }

            if var_factors.is_empty() {
                return Ok(SymExpr::Mul(vec![
                    expr.clone(),
                    SymExpr::Var(var.to_string()),
                ]));
            }

            if !const_factors.is_empty() {
                let var_part = if var_factors.len() == 1 {
                    var_factors.into_iter().next().unwrap()
                } else {
                    SymExpr::Mul(var_factors)
                };
                let integrated =
                    integrate_inner(&var_part, var, tried_expand, limits, cancel, steps)?;
                const_factors.push(integrated);
                return Ok(SymExpr::Mul(const_factors));
            }

            // Canonical integration by parts for 2 var-dependent factors
            if var_factors.len() == 2 {
                if let Some(ibp) = try_integration_by_parts(
                    &var_factors[0],
                    &var_factors[1],
                    var,
                    limits,
                    cancel,
                    steps,
                )? {
                    return Ok(ibp);
                }
                if let Some(ibp) = try_integration_by_parts(
                    &var_factors[1],
                    &var_factors[0],
                    var,
                    limits,
                    cancel,
                    steps,
                )? {
                    return Ok(ibp);
                }
            }

            // Bounded single-pass polynomial expansion fallback
            if !tried_expand {
                let expanded = expand(expr.clone(), limits, cancel, steps)?;
                if expanded != *expr {
                    return integrate_inner(&expanded, var, true, limits, cancel, steps);
                }
            }

            Err(CalcError::NoClosedFormAntiderivative)
        }

        // 5. Powers: linear-base power rule, reciprocal, exponential, sec^2, 1/(1+x^2), 1/sqrt(1-x^2)
        SymExpr::Pow(base, exp) => {
            integrate_pow(base, exp, var, tried_expand, limits, cancel, steps)
        }

        // 6. Elementary calls with linear inner substitution f(a*x + b)
        SymExpr::Call(name, args) => {
            if args.len() != 1 {
                return Err(CalcError::NoClosedFormAntiderivative);
            }
            integrate_call(name, &args[0], var, limits, cancel, steps)
        }
    }
}

fn integrate_pow(
    base: &SymExpr,
    exp: &SymExpr,
    var: &str,
    tried_expand: bool,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    tick_step(steps, limits, cancel)?;

    let base_has = base.contains_var(var);
    let exp_has = exp.contains_var(var);

    // Case A: base^(const_exp)
    if base_has && !exp_has {
        // A1. Linear base: (a*x + b)^n
        if let Some((a, _b)) = extract_linear(base, var, limits, cancel, steps)? {
            let inv_a = recip(a);
            if *exp == SymExpr::int(-1) {
                // ∫ (a*x + b)^(-1) dx = (1/a) * ln(abs(a*x + b))
                return Ok(SymExpr::Mul(vec![
                    inv_a,
                    SymExpr::Call(
                        "ln".to_string(),
                        vec![SymExpr::Call("abs".to_string(), vec![base.clone()])],
                    ),
                ]));
            }
            let n_plus_1 = simplify(
                SymExpr::Add(vec![exp.clone(), SymExpr::one()]),
                limits,
                cancel,
                steps,
            )?;
            if n_plus_1.is_zero() {
                return Ok(SymExpr::Mul(vec![
                    inv_a,
                    SymExpr::Call(
                        "ln".to_string(),
                        vec![SymExpr::Call("abs".to_string(), vec![base.clone()])],
                    ),
                ]));
            }
            return Ok(SymExpr::Mul(vec![
                inv_a,
                recip(n_plus_1.clone()),
                SymExpr::Pow(Box::new(base.clone()), Box::new(n_plus_1)),
            ]));
        }

        // A2. sec(a*x + b)^2 -> (1/a) * tan(a*x + b)
        if *exp == SymExpr::int(2) {
            if let SymExpr::Call(name, args) = base {
                if name == "sec" && args.len() == 1 {
                    if let Some((a, _b)) = extract_linear(&args[0], var, limits, cancel, steps)? {
                        return Ok(SymExpr::Mul(vec![
                            recip(a),
                            SymExpr::Call("tan".to_string(), vec![args[0].clone()]),
                        ]));
                    }
                }
            }
        }

        // A3. cos(a*x + b)^(-2) -> (1/a) * tan(a*x + b), cosh(a*x + b)^(-2) -> (1/a) * tanh(a*x + b)
        if *exp == SymExpr::int(-2) {
            if let SymExpr::Call(name, args) = base {
                if args.len() == 1 {
                    if let Some((a, _b)) = extract_linear(&args[0], var, limits, cancel, steps)? {
                        if name == "cos" {
                            return Ok(SymExpr::Mul(vec![
                                recip(a),
                                SymExpr::Call("tan".to_string(), vec![args[0].clone()]),
                            ]));
                        }
                        if name == "cosh" {
                            return Ok(SymExpr::Mul(vec![
                                recip(a),
                                SymExpr::Call("tanh".to_string(), vec![args[0].clone()]),
                            ]));
                        }
                    }
                }
            }
        }

        // A4. 1 / (1 + u^2) -> (1/a) * atan(u) where u = a*x + b
        if *exp == SymExpr::int(-1) {
            if let Some((a, u)) = match_one_plus_linear_sq(base, var, limits, cancel, steps)? {
                return Ok(SymExpr::Mul(vec![
                    recip(a),
                    SymExpr::Call("atan".to_string(), vec![u]),
                ]));
            }
            // 1 / sqrt(1 - u^2) -> (1/a) * asin(u)
            if let SymExpr::Call(name, args) = base {
                if name == "sqrt" && args.len() == 1 {
                    if let Some((a, u)) =
                        match_one_minus_linear_sq(&args[0], var, limits, cancel, steps)?
                    {
                        return Ok(SymExpr::Mul(vec![
                            recip(a),
                            SymExpr::Call("asin".to_string(), vec![u]),
                        ]));
                    }
                }
            }
        }

        // A5. (1 - u^2)^(-1/2) -> (1/a) * asin(u)
        if *exp == SymExpr::Const(RBig::from_parts((-1).into(), 2u32.into())) {
            if let Some((a, u)) = match_one_minus_linear_sq(base, var, limits, cancel, steps)? {
                return Ok(SymExpr::Mul(vec![
                    recip(a),
                    SymExpr::Call("asin".to_string(), vec![u]),
                ]));
            }
        }

        // A6. Polynomial power expansion fallback (e.g., (x^2 + 1)^2)
        if !tried_expand {
            if let SymExpr::Const(r) = exp {
                if r.denominator().is_one() {
                    if let Ok(n) = i64::try_from(r.numerator()) {
                        if (2..=6).contains(&n) {
                            let expanded = expand(
                                SymExpr::Pow(Box::new(base.clone()), Box::new(exp.clone())),
                                limits,
                                cancel,
                                steps,
                            )?;
                            if expanded
                                != SymExpr::Pow(Box::new(base.clone()), Box::new(exp.clone()))
                            {
                                return integrate_inner(
                                    &expanded, var, true, limits, cancel, steps,
                                );
                            }
                        }
                    }
                }
            }
        }

        return Err(CalcError::NoClosedFormAntiderivative);
    }

    // Case B: const_base^(linear_exp) -> e^(a*x + b) or c^(a*x + b)
    if !base_has && exp_has {
        if let Some((a, _b)) = extract_linear(exp, var, limits, cancel, steps)? {
            let pow_expr = SymExpr::Pow(Box::new(base.clone()), Box::new(exp.clone()));
            if *base == SymExpr::Var("e".to_string()) {
                return Ok(SymExpr::Mul(vec![recip(a), pow_expr]));
            }
            let denom = SymExpr::Mul(vec![a, SymExpr::Call("ln".to_string(), vec![base.clone()])]);
            return Ok(SymExpr::Mul(vec![recip(denom), pow_expr]));
        }
    }

    Err(CalcError::NoClosedFormAntiderivative)
}

fn integrate_call(
    name: &str,
    arg: &SymExpr,
    var: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    tick_step(steps, limits, cancel)?;

    let Some((a, _b)) = extract_linear(arg, var, limits, cancel, steps)? else {
        return Err(CalcError::NoClosedFormAntiderivative);
    };
    let inv_a = recip(a);
    let u = arg.clone();

    match name {
        "sin" => Ok(SymExpr::Mul(vec![
            SymExpr::Neg(Box::new(inv_a)),
            SymExpr::Call("cos".to_string(), vec![u]),
        ])),
        "cos" => Ok(SymExpr::Mul(vec![
            inv_a,
            SymExpr::Call("sin".to_string(), vec![u]),
        ])),
        "sinh" => Ok(SymExpr::Mul(vec![
            inv_a,
            SymExpr::Call("cosh".to_string(), vec![u]),
        ])),
        "cosh" => Ok(SymExpr::Mul(vec![
            inv_a,
            SymExpr::Call("sinh".to_string(), vec![u]),
        ])),
        "exp" => Ok(SymExpr::Mul(vec![
            inv_a,
            SymExpr::Call("exp".to_string(), vec![u]),
        ])),
        "ln" => {
            // ∫ ln(u) dx = (1/a) * (u * ln(u) - u)
            let inner = SymExpr::Add(vec![
                SymExpr::Mul(vec![
                    u.clone(),
                    SymExpr::Call("ln".to_string(), vec![u.clone()]),
                ]),
                SymExpr::Neg(Box::new(u)),
            ]);
            Ok(SymExpr::Mul(vec![inv_a, inner]))
        }
        "sqrt" => {
            // ∫ sqrt(u) dx = (2 / (3*a)) * u^(3/2)
            let coeff = SymExpr::Mul(vec![
                SymExpr::Const(RBig::from_parts(2.into(), 3u32.into())),
                inv_a,
            ]);
            Ok(SymExpr::Mul(vec![
                coeff,
                SymExpr::Pow(
                    Box::new(u),
                    Box::new(SymExpr::Const(RBig::from_parts(3.into(), 2u32.into()))),
                ),
            ]))
        }
        "cbrt" => {
            let coeff = SymExpr::Mul(vec![
                SymExpr::Const(RBig::from_parts(3.into(), 4u32.into())),
                inv_a,
            ]);
            Ok(SymExpr::Mul(vec![
                coeff,
                SymExpr::Pow(
                    Box::new(u),
                    Box::new(SymExpr::Const(RBig::from_parts(4.into(), 3u32.into()))),
                ),
            ]))
        }
        _ => Err(CalcError::NoClosedFormAntiderivative),
    }
}

/// Canonical integration by parts for `x * e^(a*x + b)`, `x * exp(a*x + b)`,
/// `x * sin(a*x + b)`, `x * cos(a*x + b)`, and `x * ln(x)`.
fn try_integration_by_parts(
    first: &SymExpr,
    second: &SymExpr,
    var: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<Option<SymExpr>, CalcError> {
    if *first != SymExpr::Var(var.to_string()) {
        return Ok(None);
    }
    let x = SymExpr::Var(var.to_string());

    // x * e^(a*x + b)
    if let SymExpr::Pow(base, exp) = second {
        if **base == SymExpr::Var("e".to_string()) {
            if let Some((a, _b)) = extract_linear(exp, var, limits, cancel, steps)? {
                let a2 = SymExpr::Pow(Box::new(a.clone()), Box::new(SymExpr::int(2)));
                let poly = SymExpr::Add(vec![
                    SymExpr::Mul(vec![x, recip(a)]),
                    SymExpr::Neg(Box::new(recip(a2))),
                ]);
                return Ok(Some(SymExpr::Mul(vec![poly, second.clone()])));
            }
        }
    }

    if let SymExpr::Call(name, args) = second {
        if args.len() != 1 {
            return Ok(None);
        }
        let u = &args[0];
        if let Some((a, b)) = extract_linear(u, var, limits, cancel, steps)? {
            let a2 = SymExpr::Pow(Box::new(a.clone()), Box::new(SymExpr::int(2)));
            match name.as_str() {
                "exp" => {
                    let poly = SymExpr::Add(vec![
                        SymExpr::Mul(vec![x, recip(a)]),
                        SymExpr::Neg(Box::new(recip(a2))),
                    ]);
                    return Ok(Some(SymExpr::Mul(vec![poly, second.clone()])));
                }
                "sin" => {
                    // ∫ x*sin(a*x + b) dx = -(x/a)*cos(a*x + b) + (1/a^2)*sin(a*x + b)
                    let term1 = SymExpr::Neg(Box::new(SymExpr::Mul(vec![
                        x,
                        recip(a),
                        SymExpr::Call("cos".to_string(), vec![u.clone()]),
                    ])));
                    let term2 = SymExpr::Mul(vec![
                        recip(a2),
                        SymExpr::Call("sin".to_string(), vec![u.clone()]),
                    ]);
                    return Ok(Some(SymExpr::Add(vec![term1, term2])));
                }
                "cos" => {
                    // ∫ x*cos(a*x + b) dx = (x/a)*sin(a*x + b) + (1/a^2)*cos(a*x + b)
                    let term1 = SymExpr::Mul(vec![
                        x,
                        recip(a),
                        SymExpr::Call("sin".to_string(), vec![u.clone()]),
                    ]);
                    let term2 = SymExpr::Mul(vec![
                        recip(a2),
                        SymExpr::Call("cos".to_string(), vec![u.clone()]),
                    ]);
                    return Ok(Some(SymExpr::Add(vec![term1, term2])));
                }
                "ln" if a.is_one() && b.is_zero() => {
                    // ∫ x*ln(x) dx = (1/2)*x^2*ln(x) - (1/4)*x^2
                    let x2 = SymExpr::Pow(Box::new(x), Box::new(SymExpr::int(2)));
                    let term1 = SymExpr::Mul(vec![
                        SymExpr::Const(RBig::from_parts(1.into(), 2u32.into())),
                        x2.clone(),
                        SymExpr::Call("ln".to_string(), vec![u.clone()]),
                    ]);
                    let term2 = SymExpr::Neg(Box::new(SymExpr::Mul(vec![
                        SymExpr::Const(RBig::from_parts(1.into(), 4u32.into())),
                        x2,
                    ])));
                    return Ok(Some(SymExpr::Add(vec![term1, term2])));
                }
                _ => {}
            }
        }
    }

    Ok(None)
}

/// Extracts `(a, b)` if `expr` is strictly linear in `var` (`a*var + b`) with `a != 0`
/// and both `a`, `b` independent of `var`.
fn extract_linear(
    expr: &SymExpr,
    var: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<Option<(SymExpr, SymExpr)>, CalcError> {
    tick_step(steps, limits, cancel)?;
    if !expr.contains_var(var) {
        return Ok(None);
    }

    match expr {
        SymExpr::Var(v) if v == var => Ok(Some((SymExpr::one(), SymExpr::zero()))),
        SymExpr::Neg(u) => {
            if let Some((a, b)) = extract_linear(u, var, limits, cancel, steps)? {
                let na = simplify(SymExpr::Neg(Box::new(a)), limits, cancel, steps)?;
                let nb = simplify(SymExpr::Neg(Box::new(b)), limits, cancel, steps)?;
                Ok(Some((na, nb)))
            } else {
                Ok(None)
            }
        }
        SymExpr::Mul(factors) => {
            let mut const_part = Vec::new();
            let mut var_part = Vec::new();
            for f in factors {
                if f.contains_var(var) {
                    var_part.push(f.clone());
                } else {
                    const_part.push(f.clone());
                }
            }
            if var_part.len() != 1 {
                return Ok(None);
            }
            if let Some((a, b)) = extract_linear(&var_part[0], var, limits, cancel, steps)? {
                let mut a_factors = const_part.clone();
                a_factors.push(a);
                let new_a = simplify(SymExpr::Mul(a_factors), limits, cancel, steps)?;
                if new_a.is_zero() {
                    return Ok(None);
                }
                let new_b = if b.is_zero() {
                    SymExpr::zero()
                } else {
                    let mut b_factors = const_part;
                    b_factors.push(b);
                    simplify(SymExpr::Mul(b_factors), limits, cancel, steps)?
                };
                Ok(Some((new_a, new_b)))
            } else {
                Ok(None)
            }
        }
        SymExpr::Add(terms) => {
            let mut a_terms = Vec::new();
            let mut b_terms = Vec::new();
            for t in terms {
                if !t.contains_var(var) {
                    b_terms.push(t.clone());
                } else if let Some((ta, tb)) = extract_linear(t, var, limits, cancel, steps)? {
                    a_terms.push(ta);
                    if !tb.is_zero() {
                        b_terms.push(tb);
                    }
                } else {
                    return Ok(None);
                }
            }
            let a = simplify(SymExpr::Add(a_terms), limits, cancel, steps)?;
            if a.is_zero() || a.contains_var(var) {
                return Ok(None);
            }
            let b = if b_terms.is_empty() {
                SymExpr::zero()
            } else {
                simplify(SymExpr::Add(b_terms), limits, cancel, steps)?
            };
            if b.contains_var(var) {
                return Ok(None);
            }
            Ok(Some((a, b)))
        }
        _ => Ok(None),
    }
}

/// Matches `1 + u^2` (in either term order) where `u = a*var + b`, returning `(a, u)`.
fn match_one_plus_linear_sq(
    expr: &SymExpr,
    var: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<Option<(SymExpr, SymExpr)>, CalcError> {
    let SymExpr::Add(terms) = expr else {
        return Ok(None);
    };
    if terms.len() != 2 {
        return Ok(None);
    }
    let (c, sq) = if terms[0].is_one() {
        (&terms[0], &terms[1])
    } else if terms[1].is_one() {
        (&terms[1], &terms[0])
    } else {
        return Ok(None);
    };
    let _ = c;
    if let SymExpr::Pow(u, exp) = sq {
        if **exp == SymExpr::int(2) {
            if let Some((a, _)) = extract_linear(u, var, limits, cancel, steps)? {
                return Ok(Some((a, (**u).clone())));
            }
        }
    }
    Ok(None)
}

/// Matches `1 - u^2` (in either term order) where `u = a*var + b`, returning `(a, u)`.
fn match_one_minus_linear_sq(
    expr: &SymExpr,
    var: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<Option<(SymExpr, SymExpr)>, CalcError> {
    let SymExpr::Add(terms) = expr else {
        return Ok(None);
    };
    if terms.len() != 2 {
        return Ok(None);
    }
    let neg_sq = if terms[0].is_one() {
        &terms[1]
    } else if terms[1].is_one() {
        &terms[0]
    } else {
        return Ok(None);
    };

    // Match `-u^2` or `(-1) * u^2`
    let inner_sq = match neg_sq {
        SymExpr::Neg(inner) => Some(inner.as_ref()),
        SymExpr::Mul(fs) if fs.len() == 2 && fs[0] == SymExpr::int(-1) => Some(&fs[1]),
        SymExpr::Mul(fs) if fs.len() == 2 && fs[1] == SymExpr::int(-1) => Some(&fs[0]),
        _ => None,
    };

    if let Some(SymExpr::Pow(u, exp)) = inner_sq {
        if **exp == SymExpr::int(2) {
            if let Some((a, _)) = extract_linear(u, var, limits, cancel, steps)? {
                return Ok(Some((a, (**u).clone())));
            }
        }
    }
    Ok(None)
}

fn recip(expr: SymExpr) -> SymExpr {
    SymExpr::Pow(Box::new(expr), Box::new(SymExpr::int(-1)))
}
