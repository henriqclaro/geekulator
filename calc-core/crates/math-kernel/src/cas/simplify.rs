use dashu_base::{Abs, Sign};
use dashu_ratio::RBig;

use crate::cas::expr::SymExpr;
use crate::error::{CalcError, ResourceLimitKind};
use crate::limits::{tick_step, CancellationToken, EvalLimits};

const MAX_REWRITE_PASSES: usize = 8;
const MAX_EXPAND_TERMS: usize = 256;
const MAX_EXPAND_POWER: u32 = 12;

/// Bounded, terminating algebraic simplification with rewrite-step cap and cooperative cancellation.
pub fn simplify(
    mut expr: SymExpr,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    for _ in 0..MAX_REWRITE_PASSES {
        tick_step(steps, limits, cancel)?;
        let next = simplify_once(expr.clone(), limits, cancel, steps)?;
        if next == expr {
            return Ok(next);
        }
        expr = next;
    }
    Ok(expr)
}

fn simplify_once(
    expr: SymExpr,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    tick_step(steps, limits, cancel)?;
    match expr {
        SymExpr::Const(_) | SymExpr::Var(_) => Ok(expr),
        SymExpr::Neg(u) => {
            let su = simplify_once(*u, limits, cancel, steps)?;
            match su {
                SymExpr::Const(r) => Ok(SymExpr::Const(-r)),
                SymExpr::Neg(inner) => Ok(*inner),
                SymExpr::Mul(mut fs) => {
                    fs.insert(0, SymExpr::int(-1));
                    simplify_mul(fs, limits, cancel, steps)
                }
                other => Ok(SymExpr::Mul(vec![SymExpr::int(-1), other])),
            }
        }
        SymExpr::Add(items) => {
            let mut flat = Vec::with_capacity(items.len());
            for item in items {
                let s = simplify_once(item, limits, cancel, steps)?;
                if let SymExpr::Add(sub) = s {
                    flat.extend(sub);
                } else {
                    flat.push(s);
                }
            }
            simplify_add(flat, limits, cancel, steps)
        }
        SymExpr::Mul(items) => {
            let mut flat = Vec::with_capacity(items.len());
            for item in items {
                let s = simplify_once(item, limits, cancel, steps)?;
                if let SymExpr::Mul(sub) = s {
                    flat.extend(sub);
                } else {
                    flat.push(s);
                }
            }
            simplify_mul(flat, limits, cancel, steps)
        }
        SymExpr::Pow(base, exp) => {
            let sb = simplify_once(*base, limits, cancel, steps)?;
            let se = simplify_once(*exp, limits, cancel, steps)?;
            simplify_pow(sb, se)
        }
        SymExpr::Call(name, args) => {
            let mut sargs = Vec::with_capacity(args.len());
            for a in args {
                sargs.push(simplify_once(a, limits, cancel, steps)?);
            }
            Ok(simplify_call(name, sargs))
        }
    }
}

fn simplify_add(
    terms: Vec<SymExpr>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    let mut const_sum = RBig::ZERO;
    let mut buckets: Vec<(SymExpr, RBig)> = Vec::new();

    for term in terms {
        tick_step(steps, limits, cancel)?;
        match term {
            SymExpr::Const(r) => {
                const_sum += r;
            }
            other => {
                let (coeff, base) = split_coeff(other);
                if coeff.is_zero() {
                    continue;
                }
                if let Some((_, existing)) = buckets.iter_mut().find(|(b, _)| *b == base) {
                    *existing += coeff;
                } else {
                    buckets.push((base, coeff));
                }
            }
        }
    }

    // Pythagorean & hyperbolic squared identities:
    // k*sin(u)^2 + k*cos(u)^2 -> k
    // k*cosh(u)^2 - k*sinh(u)^2 -> k
    // k*sec(u)^2 - k*tan(u)^2 -> k
    // k*csc(u)^2 - k*cot(u)^2 -> k
    let mut used = vec![false; buckets.len()];
    for i in 0..buckets.len() {
        if used[i] || buckets[i].1.is_zero() {
            continue;
        }
        if let Some((fn_i, arg_i)) = match_named_sq(&buckets[i].0) {
            for j in (i + 1)..buckets.len() {
                if used[j] || buckets[j].1.is_zero() {
                    continue;
                }
                if let Some((fn_j, arg_j)) = match_named_sq(&buckets[j].0) {
                    if arg_i != arg_j {
                        continue;
                    }
                    let matched_delta = match (fn_i, fn_j) {
                        ("sin", "cos") | ("cos", "sin") if buckets[i].1 == buckets[j].1 => {
                            Some(buckets[i].1.clone())
                        }
                        ("cosh", "sinh") | ("sec", "tan") | ("csc", "cot")
                            if buckets[i].1 == -buckets[j].1.clone() =>
                        {
                            Some(buckets[i].1.clone())
                        }
                        ("sinh", "cosh") | ("tan", "sec") | ("cot", "csc")
                            if buckets[i].1 == -buckets[j].1.clone() =>
                        {
                            Some(buckets[j].1.clone())
                        }
                        _ => None,
                    };
                    if let Some(delta) = matched_delta {
                        const_sum += delta;
                        used[i] = true;
                        used[j] = true;
                        break;
                    }
                }
            }
        }
    }

    let mut result_terms = Vec::new();
    for (idx, (base, coeff)) in buckets.into_iter().enumerate() {
        if used[idx] || coeff.is_zero() {
            continue;
        }
        if coeff == RBig::ONE {
            result_terms.push(base);
        } else {
            let mut factors = vec![SymExpr::Const(coeff)];
            if let SymExpr::Mul(sub) = base {
                factors.extend(sub);
            } else {
                factors.push(base);
            }
            result_terms.push(SymExpr::Mul(factors));
        }
    }

    if !const_sum.is_zero() {
        result_terms.push(SymExpr::Const(const_sum));
    }

    match result_terms.len() {
        0 => Ok(SymExpr::zero()),
        1 => Ok(result_terms.into_iter().next().unwrap()),
        _ => Ok(SymExpr::Add(result_terms)),
    }
}

fn simplify_mul(
    factors: Vec<SymExpr>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    let mut const_prod = RBig::ONE;
    let mut bases: Vec<(SymExpr, SymExpr)> = Vec::new();

    for factor in factors {
        tick_step(steps, limits, cancel)?;
        match factor {
            SymExpr::Const(r) => {
                if r.is_zero() {
                    return Ok(SymExpr::zero());
                }
                const_prod *= r;
            }
            SymExpr::Neg(u) => {
                const_prod = -const_prod;
                let (b, e) = split_power(*u);
                merge_factor(&mut bases, b, e);
            }
            other => {
                let (b, e) = split_power(other);
                merge_factor(&mut bases, b, e);
            }
        }
    }

    if const_prod.is_zero() {
        return Ok(SymExpr::zero());
    }

    let mut out = Vec::new();
    if const_prod != RBig::ONE {
        out.push(SymExpr::Const(const_prod));
    }

    for (base, exp) in bases {
        if exp.is_zero() {
            continue;
        }
        if exp.is_one() {
            out.push(base);
        } else {
            out.push(SymExpr::Pow(Box::new(base), Box::new(exp)));
        }
    }

    match out.len() {
        0 => Ok(SymExpr::one()),
        1 => Ok(out.into_iter().next().unwrap()),
        _ => Ok(SymExpr::Mul(out)),
    }
}

fn merge_factor(bases: &mut Vec<(SymExpr, SymExpr)>, base: SymExpr, exp: SymExpr) {
    if let Some((_, existing_exp)) = bases.iter_mut().find(|(b, _)| *b == base) {
        if let (SymExpr::Const(a), SymExpr::Const(b)) = (&*existing_exp, &exp) {
            *existing_exp = SymExpr::Const(a + b);
        } else {
            *existing_exp = SymExpr::Add(vec![existing_exp.clone(), exp]);
        }
    } else {
        bases.push((base, exp));
    }
}

fn simplify_pow(base: SymExpr, exp: SymExpr) -> Result<SymExpr, CalcError> {
    if exp.is_zero() {
        return Ok(SymExpr::one());
    }
    if exp.is_one() || base.is_one() {
        return Ok(base);
    }
    if base.is_zero() {
        if let SymExpr::Const(r) = &exp {
            if r.sign() == Sign::Positive {
                return Ok(SymExpr::zero());
            }
        }
    }
    if let (SymExpr::Const(b), SymExpr::Const(e)) = (&base, &exp) {
        if e.is_int() {
            if let Ok(ei) = i32::try_from(e.numerator()) {
                if ei.unsigned_abs() <= 64 {
                    if ei < 0 && b.is_zero() {
                        return Err(CalcError::DivisionByZero);
                    }
                    let res = pow_rbig_i32(b, ei);
                    return Ok(SymExpr::Const(res));
                }
            }
        }
    }
    if let SymExpr::Pow(inner_b, inner_e) = base {
        if let (SymExpr::Const(e1), SymExpr::Const(e2)) = (inner_e.as_ref(), &exp) {
            if e1.is_int() && e2.is_int() {
                return Ok(SymExpr::Pow(inner_b, Box::new(SymExpr::Const(e1 * e2))));
            }
        }
        return Ok(SymExpr::Pow(
            Box::new(SymExpr::Pow(inner_b, inner_e)),
            Box::new(exp),
        ));
    }
    Ok(SymExpr::Pow(Box::new(base), Box::new(exp)))
}

fn simplify_call(name: String, args: Vec<SymExpr>) -> SymExpr {
    if args.len() == 1 {
        if let SymExpr::Const(r) = &args[0] {
            match name.as_str() {
                "sin" | "tan" | "sinh" | "tanh" | "asin" | "atan" if r.is_zero() => {
                    return SymExpr::zero();
                }
                "cos" | "cosh" | "exp" | "sec" | "sech" if r.is_zero() => return SymExpr::one(),
                "ln" | "log" | "log10" if *r == RBig::ONE => return SymExpr::zero(),
                "log" | "log10" if *r == RBig::from(10) => return SymExpr::one(),
                "sqrt" | "cbrt" if r.is_zero() => return SymExpr::zero(),
                "sqrt" | "cbrt" if *r == RBig::ONE => return SymExpr::one(),
                "abs" => return SymExpr::Const(r.clone().abs()),
                _ => {}
            }
        }
        match name.as_str() {
            "ln" => match &args[0] {
                SymExpr::Var(v) if v == "e" => return SymExpr::one(),
                SymExpr::Call(inner, iargs) if inner == "exp" && iargs.len() == 1 => {
                    return iargs[0].clone();
                }
                SymExpr::Pow(b, e) if matches!(b.as_ref(), SymExpr::Var(v) if v == "e") => {
                    return (**e).clone();
                }
                _ => {}
            },
            "exp" => {
                if let SymExpr::Call(inner, iargs) = &args[0] {
                    if inner == "ln" && iargs.len() == 1 {
                        return iargs[0].clone();
                    }
                }
            }
            _ => {}
        }
    }
    SymExpr::Call(name, args)
}

fn split_coeff(expr: SymExpr) -> (RBig, SymExpr) {
    match expr {
        SymExpr::Const(r) => (r, SymExpr::one()),
        SymExpr::Neg(u) => {
            let (c, b) = split_coeff(*u);
            (-c, b)
        }
        SymExpr::Mul(mut fs) => {
            let mut coeff = RBig::ONE;
            fs.retain(|f| {
                if let SymExpr::Const(r) = f {
                    coeff *= r;
                    false
                } else {
                    true
                }
            });
            let base = match fs.len() {
                0 => SymExpr::one(),
                1 => fs.into_iter().next().unwrap(),
                _ => SymExpr::Mul(fs),
            };
            (coeff, base)
        }
        other => (RBig::ONE, other),
    }
}

fn split_power(expr: SymExpr) -> (SymExpr, SymExpr) {
    match expr {
        SymExpr::Pow(b, e) => (*b, *e),
        other => (other, SymExpr::one()),
    }
}

fn match_named_sq(expr: &SymExpr) -> Option<(&str, &SymExpr)> {
    if let SymExpr::Pow(base, exp) = expr {
        if *exp.as_ref() == SymExpr::int(2) {
            if let SymExpr::Call(name, args) = base.as_ref() {
                if args.len() == 1
                    && matches!(
                        name.as_str(),
                        "sin" | "cos" | "tan" | "sec" | "csc" | "cot" | "sinh" | "cosh"
                    )
                {
                    return Some((name.as_str(), &args[0]));
                }
            }
        }
    }
    None
}

fn pow_rbig_i32(base: &RBig, exp: i32) -> RBig {
    let mut acc = RBig::ONE;
    let mut p = if exp < 0 {
        RBig::ONE / base
    } else {
        base.clone()
    };
    let mut e = exp.unsigned_abs();
    while e > 0 {
        if e & 1 == 1 {
            acc *= &p;
        }
        e >>= 1;
        if e > 0 {
            p = &p * &p;
        }
    }
    acc
}

/// Bounded polynomial expansion (`expand(...)`) with strict term-count and power limits.
pub fn expand(
    expr: SymExpr,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    let expanded = expand_inner(expr, limits, cancel, steps)?;
    simplify(expanded, limits, cancel, steps)
}

fn expand_inner(
    expr: SymExpr,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<SymExpr, CalcError> {
    tick_step(steps, limits, cancel)?;
    match expr {
        SymExpr::Const(_) | SymExpr::Var(_) => Ok(expr),
        SymExpr::Neg(u) => {
            let eu = expand_inner(*u, limits, cancel, steps)?;
            Ok(match eu {
                SymExpr::Add(ts) => {
                    SymExpr::Add(ts.into_iter().map(|t| SymExpr::Neg(Box::new(t))).collect())
                }
                other => SymExpr::Neg(Box::new(other)),
            })
        }
        SymExpr::Add(ts) => {
            let mut out = Vec::new();
            for t in ts {
                let et = expand_inner(t, limits, cancel, steps)?;
                if let SymExpr::Add(sub) = et {
                    out.extend(sub);
                } else {
                    out.push(et);
                }
                if out.len() > MAX_EXPAND_TERMS {
                    return Err(CalcError::ResourceLimitExceeded {
                        kind: ResourceLimitKind::StepBudget,
                    });
                }
            }
            Ok(SymExpr::Add(out))
        }
        SymExpr::Mul(fs) => {
            let mut acc = vec![SymExpr::one()];
            for f in fs {
                let ef = expand_inner(f, limits, cancel, steps)?;
                let rhs_terms = match ef {
                    SymExpr::Add(sub) => sub,
                    other => vec![other],
                };
                if acc.len().saturating_mul(rhs_terms.len()) > MAX_EXPAND_TERMS {
                    return Err(CalcError::ResourceLimitExceeded {
                        kind: ResourceLimitKind::StepBudget,
                    });
                }
                let mut next = Vec::with_capacity(acc.len() * rhs_terms.len());
                for a in &acc {
                    for b in &rhs_terms {
                        tick_step(steps, limits, cancel)?;
                        next.push(SymExpr::Mul(vec![a.clone(), b.clone()]));
                    }
                }
                acc = next;
            }
            if acc.len() == 1 {
                Ok(acc.into_iter().next().unwrap())
            } else {
                Ok(SymExpr::Add(acc))
            }
        }
        SymExpr::Pow(base, exp) => {
            let eb = expand_inner(*base, limits, cancel, steps)?;
            let ee = expand_inner(*exp, limits, cancel, steps)?;
            if let SymExpr::Const(r) = &ee {
                if r.is_int() && r.sign() == Sign::Positive {
                    if let Ok(n) = u32::try_from(r.numerator()) {
                        if (2..=MAX_EXPAND_POWER).contains(&n) && matches!(eb, SymExpr::Add(_)) {
                            let factors = vec![eb; n as usize];
                            return expand_inner(SymExpr::Mul(factors), limits, cancel, steps);
                        }
                    }
                }
            }
            Ok(SymExpr::Pow(Box::new(eb), Box::new(ee)))
        }
        SymExpr::Call(name, args) => {
            let mut eargs = Vec::with_capacity(args.len());
            for a in args {
                eargs.push(expand_inner(a, limits, cancel, steps)?);
            }
            Ok(SymExpr::Call(name, eargs))
        }
    }
}
