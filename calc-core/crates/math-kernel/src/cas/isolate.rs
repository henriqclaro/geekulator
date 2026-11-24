use dashu_base::{Sign, UnsignedAbs};
use dashu_ratio::RBig;

use crate::cas::{expand, simplify, SymExpr};
use crate::error::CalcError;
use crate::limits::{tick_step, CancellationToken, EvalLimits};
use crate::parser::Expr;

/// Physical / mathematical domain constraint for a variable during symbolic isolation.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum VarDomainHint {
    Real,
    Positive,
    NonNegative,
}

/// Result of symbolically isolating a target variable in an equation `lhs = rhs`.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct IsolatedSolution {
    pub primary: SymExpr,
    pub secondary: Option<SymExpr>,
}

/// Deterministically and boundedly isolates `target_var` in `lhs = rhs` (AST entry point).
#[allow(dead_code)]
pub(crate) fn isolate_ast_variable(
    lhs: &Expr,
    rhs: &Expr,
    src: &str,
    target_var: &str,
    domain_hints: &[(&str, VarDomainHint)],
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<IsolatedSolution, CalcError> {
    let mut steps = 0usize;
    let empty_vars = std::collections::BTreeMap::new();
    let sym_lhs = SymExpr::from_ast(lhs, src, &empty_vars, limits, cancel, &mut steps)?;
    let sym_rhs = SymExpr::from_ast(rhs, src, &empty_vars, limits, cancel, &mut steps)?;
    isolate_variable(&sym_lhs, &sym_rhs, target_var, domain_hints, limits, cancel)
}

/// Deterministically and boundedly isolates `target_var` in `lhs = rhs`.
///
/// Supports:
/// - Linear equations (single or multiple occurrences)
/// - Products, quotients, and reciprocal equations (`1/f = 1/p + 1/p'`)
/// - Powers and roots honoring `VarDomainHint::Positive` / `NonNegative`
/// - Quadratic and biquadratic equations (e.g., MRUV time `t`, Law of Cosines, Heron's formula)
/// - Exponential, logarithmic, and basic trigonometric / hyperbolic inversions
pub fn isolate_variable(
    lhs: &SymExpr,
    rhs: &SymExpr,
    target_var: &str,
    domain_hints: &[(&str, VarDomainHint)],
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<IsolatedSolution, CalcError> {
    let mut steps = 0usize;
    tick_step(&mut steps, limits, cancel)?;

    let hint = domain_hints
        .iter()
        .find(|(v, _)| *v == target_var)
        .map(|(_, h)| *h)
        .unwrap_or(VarDomainHint::Real);

    let s_lhs = simplify(lhs.clone(), limits, cancel, &mut steps)?;
    let s_rhs = simplify(rhs.clone(), limits, cancel, &mut steps)?;

    let lhs_occ = count_var(&s_lhs, target_var);
    let rhs_occ = count_var(&s_rhs, target_var);

    if lhs_occ == 0 && rhs_occ == 0 {
        return Err(CalcError::UndefinedIdentifier {
            name: target_var.to_string(),
        });
    }

    // Strategy 1: Single-occurrence peel-off (produces the cleanest textbook-style rearrangements)
    if lhs_occ == 1 && rhs_occ == 0 {
        if let Ok(sol) = peel_single_occurrence(
            &s_lhs, &s_rhs, target_var, hint, 0, limits, cancel, &mut steps,
        ) {
            return Ok(sol);
        }
    } else if rhs_occ == 1 && lhs_occ == 0 {
        if let Ok(sol) = peel_single_occurrence(
            &s_rhs, &s_lhs, target_var, hint, 0, limits, cancel, &mut steps,
        ) {
            return Ok(sol);
        }
    }

    // Strategy 2: Algebraic polynomial / quadratic / biquadratic isolation on `lhs - rhs = 0`
    let diff = SymExpr::Add(vec![s_lhs.clone(), SymExpr::Neg(Box::new(s_rhs.clone()))]);
    let expanded = expand(diff, limits, cancel, &mut steps)?;

    // Also try squaring both sides if `target_var` is trapped inside a single outer `sqrt(...)`
    // (e.g., Heron's formula `A = 0.25 * sqrt((a+b+c)*(-a+b+c)*(a-b+c)*(a+b-c))`)
    if let Some(sol) =
        solve_polynomial_in_var(&expanded, target_var, hint, limits, cancel, &mut steps)?
    {
        return Ok(sol);
    }

    // Strategy 3: Unwrap outer constant factor + single `sqrt(...)` containing multiple occurrences
    // of `target_var`, square both sides, and solve the resulting polynomial / biquadratic.
    let (var_side, other_side) = if lhs_occ > 0 && rhs_occ == 0 {
        (&s_lhs, &s_rhs)
    } else if rhs_occ > 0 && lhs_occ == 0 {
        (&s_rhs, &s_lhs)
    } else {
        return Err(CalcError::DomainError);
    };

    if let Some((inner_radicand, squared_rhs)) =
        unwrap_outer_sqrt_equation(var_side, other_side, target_var, limits, cancel, &mut steps)?
    {
        let sq_diff = SymExpr::Add(vec![inner_radicand, SymExpr::Neg(Box::new(squared_rhs))]);
        let sq_expanded = expand(sq_diff, limits, cancel, &mut steps)?;
        if let Some(sol) =
            solve_polynomial_in_var(&sq_expanded, target_var, hint, limits, cancel, &mut steps)?
        {
            return Ok(sol);
        }
    }

    Err(CalcError::DomainError)
}

fn count_var(expr: &SymExpr, var: &str) -> usize {
    match expr {
        SymExpr::Const(_) => 0,
        SymExpr::Var(v) => usize::from(v == var),
        SymExpr::Neg(u) => count_var(u, var),
        SymExpr::Add(items) | SymExpr::Mul(items) => items.iter().map(|e| count_var(e, var)).sum(),
        SymExpr::Pow(b, e) => count_var(b, var) + count_var(e, var),
        SymExpr::Call(_, args) => args.iter().map(|a| count_var(a, var)).sum(),
    }
}

#[allow(clippy::too_many_arguments)]
fn peel_single_occurrence(
    lhs: &SymExpr,
    rhs: &SymExpr,
    target_var: &str,
    hint: VarDomainHint,
    depth: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<IsolatedSolution, CalcError> {
    tick_step(steps, limits, cancel)?;
    if depth > limits.max_ast_depth {
        return Err(CalcError::DomainError);
    }

    match lhs {
        SymExpr::Var(v) if v == target_var => {
            let clean = simplify(rhs.clone(), limits, cancel, steps)?;
            Ok(IsolatedSolution {
                primary: clean,
                secondary: None,
            })
        }
        SymExpr::Neg(inner) => {
            let new_rhs = simplify(SymExpr::Neg(Box::new(rhs.clone())), limits, cancel, steps)?;
            peel_single_occurrence(
                inner,
                &new_rhs,
                target_var,
                hint,
                depth + 1,
                limits,
                cancel,
                steps,
            )
        }
        SymExpr::Add(terms) => {
            let mut var_term: Option<&SymExpr> = None;
            let mut others = Vec::new();
            for t in terms {
                if t.contains_var(target_var) {
                    if var_term.is_some() {
                        return Err(CalcError::DomainError);
                    }
                    var_term = Some(t);
                } else {
                    others.push(SymExpr::Neg(Box::new(t.clone())));
                }
            }
            let target_term = var_term.ok_or(CalcError::DomainError)?;
            let mut rhs_terms = Vec::with_capacity(others.len() + 1);
            rhs_terms.push(rhs.clone());
            rhs_terms.extend(others);
            let new_rhs = simplify(SymExpr::Add(rhs_terms), limits, cancel, steps)?;
            peel_single_occurrence(
                target_term,
                &new_rhs,
                target_var,
                hint,
                depth + 1,
                limits,
                cancel,
                steps,
            )
        }
        SymExpr::Mul(factors) => {
            let mut var_factor: Option<&SymExpr> = None;
            let mut others = Vec::new();
            for f in factors {
                if f.contains_var(target_var) {
                    if var_factor.is_some() {
                        return Err(CalcError::DomainError);
                    }
                    var_factor = Some(f);
                } else {
                    others.push(SymExpr::Pow(
                        Box::new(f.clone()),
                        Box::new(SymExpr::int(-1)),
                    ));
                }
            }
            let target_factor = var_factor.ok_or(CalcError::DomainError)?;
            let mut rhs_factors = Vec::with_capacity(others.len() + 1);
            rhs_factors.push(rhs.clone());
            rhs_factors.extend(others);
            let new_rhs = simplify(SymExpr::Mul(rhs_factors), limits, cancel, steps)?;
            peel_single_occurrence(
                target_factor,
                &new_rhs,
                target_var,
                hint,
                depth + 1,
                limits,
                cancel,
                steps,
            )
        }
        SymExpr::Pow(base, exp) => {
            let in_base = base.contains_var(target_var);
            let in_exp = exp.contains_var(target_var);
            if in_base && !in_exp {
                match exp.as_ref() {
                    SymExpr::Const(r) if *r == RBig::from(-1) => {
                        let inv = simplify(
                            SymExpr::Pow(Box::new(rhs.clone()), Box::new(SymExpr::int(-1))),
                            limits,
                            cancel,
                            steps,
                        )?;
                        peel_single_occurrence(
                            base,
                            &inv,
                            target_var,
                            hint,
                            depth + 1,
                            limits,
                            cancel,
                            steps,
                        )
                    }
                    SymExpr::Const(r) if *r == RBig::from(2) => {
                        let root_pos = simplify(
                            SymExpr::Call("sqrt".to_string(), vec![rhs.clone()]),
                            limits,
                            cancel,
                            steps,
                        )?;
                        let sol_pos = peel_single_occurrence(
                            base,
                            &root_pos,
                            target_var,
                            hint,
                            depth + 1,
                            limits,
                            cancel,
                            steps,
                        )?;
                        let secondary = if hint == VarDomainHint::Real
                            && matches!(base.as_ref(), SymExpr::Var(v) if v == target_var)
                        {
                            Some(simplify(
                                SymExpr::Neg(Box::new(root_pos)),
                                limits,
                                cancel,
                                steps,
                            )?)
                        } else {
                            sol_pos.secondary
                        };
                        Ok(IsolatedSolution {
                            primary: sol_pos.primary,
                            secondary,
                        })
                    }
                    SymExpr::Const(r) if *r == RBig::from(-2) => {
                        let inv = simplify(
                            SymExpr::Pow(Box::new(rhs.clone()), Box::new(SymExpr::int(-1))),
                            limits,
                            cancel,
                            steps,
                        )?;
                        let root = simplify(
                            SymExpr::Call("sqrt".to_string(), vec![inv]),
                            limits,
                            cancel,
                            steps,
                        )?;
                        peel_single_occurrence(
                            base,
                            &root,
                            target_var,
                            hint,
                            depth + 1,
                            limits,
                            cancel,
                            steps,
                        )
                    }
                    SymExpr::Const(r) if *r == RBig::from(3) => {
                        let root = simplify(
                            SymExpr::Call("cbrt".to_string(), vec![rhs.clone()]),
                            limits,
                            cancel,
                            steps,
                        )?;
                        peel_single_occurrence(
                            base,
                            &root,
                            target_var,
                            hint,
                            depth + 1,
                            limits,
                            cancel,
                            steps,
                        )
                    }
                    SymExpr::Const(r) if *r == RBig::from(-3) => {
                        let inv = simplify(
                            SymExpr::Pow(Box::new(rhs.clone()), Box::new(SymExpr::int(-1))),
                            limits,
                            cancel,
                            steps,
                        )?;
                        let root = simplify(
                            SymExpr::Call("cbrt".to_string(), vec![inv]),
                            limits,
                            cancel,
                            steps,
                        )?;
                        peel_single_occurrence(
                            base,
                            &root,
                            target_var,
                            hint,
                            depth + 1,
                            limits,
                            cancel,
                            steps,
                        )
                    }
                    SymExpr::Const(r) if !r.is_zero() => {
                        let inv_exp = RBig::ONE / r.clone();
                        let new_rhs = simplify(
                            SymExpr::Pow(Box::new(rhs.clone()), Box::new(SymExpr::Const(inv_exp))),
                            limits,
                            cancel,
                            steps,
                        )?;
                        peel_single_occurrence(
                            base,
                            &new_rhs,
                            target_var,
                            hint,
                            depth + 1,
                            limits,
                            cancel,
                            steps,
                        )
                    }
                    _ => {
                        // General exponent not depending on target_var: base = rhs^(1/exp)
                        let inv_exp = SymExpr::Pow(exp.clone(), Box::new(SymExpr::int(-1)));
                        let new_rhs = simplify(
                            SymExpr::Pow(Box::new(rhs.clone()), Box::new(inv_exp)),
                            limits,
                            cancel,
                            steps,
                        )?;
                        peel_single_occurrence(
                            base,
                            &new_rhs,
                            target_var,
                            hint,
                            depth + 1,
                            limits,
                            cancel,
                            steps,
                        )
                    }
                }
            } else if in_exp && !in_base {
                // Exponential equation: base^exp = rhs -> exp = ln(rhs) / ln(base)
                let ln_rhs = SymExpr::Call("ln".to_string(), vec![rhs.clone()]);
                let new_rhs = if matches!(base.as_ref(), SymExpr::Var(v) if v == "e") {
                    simplify(ln_rhs, limits, cancel, steps)?
                } else {
                    let ln_base = SymExpr::Call("ln".to_string(), vec![(**base).clone()]);
                    simplify(
                        SymExpr::Mul(vec![
                            ln_rhs,
                            SymExpr::Pow(Box::new(ln_base), Box::new(SymExpr::int(-1))),
                        ]),
                        limits,
                        cancel,
                        steps,
                    )?
                };
                peel_single_occurrence(
                    exp,
                    &new_rhs,
                    target_var,
                    hint,
                    depth + 1,
                    limits,
                    cancel,
                    steps,
                )
            } else {
                Err(CalcError::DomainError)
            }
        }
        SymExpr::Call(name, args) if args.len() == 1 => {
            let arg = &args[0];
            let new_rhs = match name.as_str() {
                "sqrt" => simplify(
                    SymExpr::Pow(Box::new(rhs.clone()), Box::new(SymExpr::int(2))),
                    limits,
                    cancel,
                    steps,
                )?,
                "cbrt" => simplify(
                    SymExpr::Pow(Box::new(rhs.clone()), Box::new(SymExpr::int(3))),
                    limits,
                    cancel,
                    steps,
                )?,
                "abs" => rhs.clone(),
                "exp" => SymExpr::Call("ln".to_string(), vec![rhs.clone()]),
                "ln" => SymExpr::Call("exp".to_string(), vec![rhs.clone()]),
                "log" | "log10" => SymExpr::Pow(Box::new(SymExpr::int(10)), Box::new(rhs.clone())),
                "sin" => SymExpr::Call("asin".to_string(), vec![rhs.clone()]),
                "cos" => SymExpr::Call("acos".to_string(), vec![rhs.clone()]),
                "tan" => SymExpr::Call("atan".to_string(), vec![rhs.clone()]),
                "asin" => SymExpr::Call("sin".to_string(), vec![rhs.clone()]),
                "acos" => SymExpr::Call("cos".to_string(), vec![rhs.clone()]),
                "atan" => SymExpr::Call("tan".to_string(), vec![rhs.clone()]),
                "sinh" => SymExpr::Call("asinh".to_string(), vec![rhs.clone()]),
                "cosh" => SymExpr::Call("acosh".to_string(), vec![rhs.clone()]),
                "tanh" => SymExpr::Call("atanh".to_string(), vec![rhs.clone()]),
                _ => return Err(CalcError::DomainError),
            };
            peel_single_occurrence(
                arg,
                &new_rhs,
                target_var,
                hint,
                depth + 1,
                limits,
                cancel,
                steps,
            )
        }
        _ => Err(CalcError::DomainError),
    }
}

/// Unwraps `c * sqrt(radicand) = rhs` into `(radicand, (rhs / c)^2)`.
fn unwrap_outer_sqrt_equation(
    var_side: &SymExpr,
    other_side: &SymExpr,
    target_var: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<Option<(SymExpr, SymExpr)>, CalcError> {
    match var_side {
        SymExpr::Call(name, args) if name == "sqrt" && args.len() == 1 => {
            let sq = simplify(
                SymExpr::Pow(Box::new(other_side.clone()), Box::new(SymExpr::int(2))),
                limits,
                cancel,
                steps,
            )?;
            Ok(Some((args[0].clone(), sq)))
        }
        SymExpr::Mul(factors) => {
            let mut sqrt_arg: Option<SymExpr> = None;
            let mut inv_others = Vec::new();
            for f in factors {
                if f.contains_var(target_var) {
                    if let SymExpr::Call(name, args) = f {
                        if name == "sqrt" && args.len() == 1 && sqrt_arg.is_none() {
                            sqrt_arg = Some(args[0].clone());
                            continue;
                        }
                    }
                    return Ok(None);
                } else {
                    inv_others.push(SymExpr::Pow(
                        Box::new(f.clone()),
                        Box::new(SymExpr::int(-1)),
                    ));
                }
            }
            if let Some(radicand) = sqrt_arg {
                let mut div_factors = vec![other_side.clone()];
                div_factors.extend(inv_others);
                let divided = simplify(SymExpr::Mul(div_factors), limits, cancel, steps)?;
                let sq = simplify(
                    SymExpr::Pow(Box::new(divided), Box::new(SymExpr::int(2))),
                    limits,
                    cancel,
                    steps,
                )?;
                Ok(Some((radicand, sq)))
            } else {
                Ok(None)
            }
        }
        _ => Ok(None),
    }
}

/// Solves polynomial equations of degree 1 (linear), degree 2 (quadratic), or degree 4 with
/// zero odd coefficients (biquadratic, e.g. Heron's formula) in `target_var`.
fn solve_polynomial_in_var(
    expanded: &SymExpr,
    target_var: &str,
    hint: VarDomainHint,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<Option<IsolatedSolution>, CalcError> {
    let mut c0 = Vec::new();
    let mut c1 = Vec::new();
    let mut c2 = Vec::new();
    let mut c3 = Vec::new();
    let mut c4 = Vec::new();

    let terms: &[SymExpr] = match expanded {
        SymExpr::Add(ts) => ts.as_slice(),
        single => std::slice::from_ref(single),
    };

    for term in terms {
        tick_step(steps, limits, cancel)?;
        let Some((deg, coeff)) = extract_var_degree_and_coeff(term, target_var) else {
            return Ok(None);
        };
        match deg {
            0 => c0.push(coeff),
            1 => c1.push(coeff),
            2 => c2.push(coeff),
            3 => c3.push(coeff),
            4 => c4.push(coeff),
            _ => return Ok(None),
        }
    }

    let k0 = simplify(SymExpr::Add(c0), limits, cancel, steps)?;
    let k1 = simplify(SymExpr::Add(c1), limits, cancel, steps)?;
    let k2 = simplify(SymExpr::Add(c2), limits, cancel, steps)?;
    let k3 = simplify(SymExpr::Add(c3), limits, cancel, steps)?;
    let k4 = simplify(SymExpr::Add(c4), limits, cancel, steps)?;

    // Linear: k1 * x + k0 = 0 -> x = -k0 / k1
    if k4.is_zero() && k3.is_zero() && k2.is_zero() {
        if k1.is_zero() {
            return Ok(None);
        }
        let res = simplify(
            SymExpr::Mul(vec![
                SymExpr::Neg(Box::new(k0)),
                SymExpr::Pow(Box::new(k1), Box::new(SymExpr::int(-1))),
            ]),
            limits,
            cancel,
            steps,
        )?;
        return Ok(Some(IsolatedSolution {
            primary: res,
            secondary: None,
        }));
    }

    // Quadratic: k2 * x^2 + k1 * x + k0 = 0
    if k4.is_zero() && k3.is_zero() && !k2.is_zero() {
        let disc = simplify(
            SymExpr::Add(vec![
                SymExpr::Pow(Box::new(k1.clone()), Box::new(SymExpr::int(2))),
                SymExpr::Mul(vec![SymExpr::int(-4), k2.clone(), k0.clone()]),
            ]),
            limits,
            cancel,
            steps,
        )?;
        let sqrt_disc = SymExpr::Call("sqrt".to_string(), vec![disc]);
        let two_a = simplify(
            SymExpr::Mul(vec![SymExpr::int(2), k2.clone()]),
            limits,
            cancel,
            steps,
        )?;
        let inv_two_a = SymExpr::Pow(Box::new(two_a), Box::new(SymExpr::int(-1)));

        let r_plus = simplify(
            SymExpr::Mul(vec![
                SymExpr::Add(vec![SymExpr::Neg(Box::new(k1.clone())), sqrt_disc.clone()]),
                inv_two_a.clone(),
            ]),
            limits,
            cancel,
            steps,
        )?;
        let r_minus = simplify(
            SymExpr::Mul(vec![
                SymExpr::Add(vec![
                    SymExpr::Neg(Box::new(k1)),
                    SymExpr::Neg(Box::new(sqrt_disc)),
                ]),
                inv_two_a,
            ]),
            limits,
            cancel,
            steps,
        )?;

        let (primary, secondary) = if leading_const_negative(&k2) && hint != VarDomainHint::Real {
            (r_minus, Some(r_plus))
        } else {
            (r_plus, Some(r_minus))
        };
        return Ok(Some(IsolatedSolution { primary, secondary }));
    }

    // Biquadratic: k4 * x^4 + k2 * x^2 + k0 = 0 (e.g. Heron's formula)
    if !k4.is_zero() && k3.is_zero() && k1.is_zero() {
        let disc = simplify(
            SymExpr::Add(vec![
                SymExpr::Pow(Box::new(k2.clone()), Box::new(SymExpr::int(2))),
                SymExpr::Mul(vec![SymExpr::int(-4), k4.clone(), k0.clone()]),
            ]),
            limits,
            cancel,
            steps,
        )?;
        let sqrt_disc = SymExpr::Call("sqrt".to_string(), vec![disc]);
        let two_a = simplify(
            SymExpr::Mul(vec![SymExpr::int(2), k4.clone()]),
            limits,
            cancel,
            steps,
        )?;
        let inv_two_a = SymExpr::Pow(Box::new(two_a), Box::new(SymExpr::int(-1)));

        let u_plus = simplify(
            SymExpr::Mul(vec![
                SymExpr::Add(vec![SymExpr::Neg(Box::new(k2.clone())), sqrt_disc.clone()]),
                inv_two_a.clone(),
            ]),
            limits,
            cancel,
            steps,
        )?;
        let u_minus = simplify(
            SymExpr::Mul(vec![
                SymExpr::Add(vec![
                    SymExpr::Neg(Box::new(k2)),
                    SymExpr::Neg(Box::new(sqrt_disc)),
                ]),
                inv_two_a,
            ]),
            limits,
            cancel,
            steps,
        )?;
        let (u_primary, u_secondary) = if leading_const_negative(&k4) {
            (u_minus, u_plus)
        } else {
            (u_plus, u_minus)
        };
        let x_primary = simplify(
            SymExpr::Call("sqrt".to_string(), vec![u_primary]),
            limits,
            cancel,
            steps,
        )?;
        let x_secondary = simplify(
            SymExpr::Call("sqrt".to_string(), vec![u_secondary]),
            limits,
            cancel,
            steps,
        )?;
        return Ok(Some(IsolatedSolution {
            primary: x_primary,
            secondary: Some(x_secondary),
        }));
    }

    Ok(None)
}

fn leading_const_negative(expr: &SymExpr) -> bool {
    match expr {
        SymExpr::Const(r) => r.sign() == Sign::Negative,
        SymExpr::Neg(_) => true,
        SymExpr::Mul(factors) => factors
            .first()
            .is_some_and(|f| matches!(f, SymExpr::Const(r) if r.sign() == Sign::Negative)),
        _ => false,
    }
}

fn extract_var_degree_and_coeff(term: &SymExpr, target_var: &str) -> Option<(u32, SymExpr)> {
    if !term.contains_var(target_var) {
        return Some((0, term.clone()));
    }
    match term {
        SymExpr::Var(v) if v == target_var => Some((1, SymExpr::one())),
        SymExpr::Neg(u) => {
            let (deg, c) = extract_var_degree_and_coeff(u, target_var)?;
            Some((deg, SymExpr::Neg(Box::new(c))))
        }
        SymExpr::Pow(base, exp) => {
            if matches!(base.as_ref(), SymExpr::Var(v) if v == target_var) {
                if let SymExpr::Const(r) = exp.as_ref() {
                    if r.is_int() && r.sign() == Sign::Positive {
                        let d = u32::try_from(r.numerator().unsigned_abs()).ok()?;
                        return Some((d, SymExpr::one()));
                    }
                }
            }
            None
        }
        SymExpr::Mul(factors) => {
            let mut total_deg = 0u32;
            let mut coeff_factors = Vec::new();
            for f in factors {
                if !f.contains_var(target_var) {
                    coeff_factors.push(f.clone());
                } else {
                    let (d, c) = extract_var_degree_and_coeff(f, target_var)?;
                    total_deg = total_deg.checked_add(d)?;
                    if !c.is_one() {
                        coeff_factors.push(c);
                    }
                }
            }
            let coeff = if coeff_factors.is_empty() {
                SymExpr::one()
            } else if coeff_factors.len() == 1 {
                coeff_factors.into_iter().next().unwrap()
            } else {
                SymExpr::Mul(coeff_factors)
            };
            Some((total_deg, coeff))
        }
        _ => None,
    }
}
