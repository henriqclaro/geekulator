pub(crate) mod eval_f64;

use crate::error::{CalcError, ResourceLimitKind};
use crate::limits::{tick_step, CancellationToken, EvalLimits};

/// 7-point Gauss / 15-point Kronrod abscissas on `[0, 1]` (symmetric around 0).
const GK_X: [f64; 8] = [
    0.0,
    0.2077849550078985,
    0.4058451513773972,
    0.5860872354676911,
    0.7415311855993945,
    0.8648644233597691,
    0.9491079123427585,
    0.9914553711208126,
];

/// 15-point Kronrod weights corresponding to `GK_X`.
const GK_W15: [f64; 8] = [
    0.20948214108472782,
    0.20443294007529889,
    0.19035057806478541,
    0.1690047266392679,
    0.14065325971552592,
    0.10479001032225018,
    0.06309209262997856,
    0.022935322010529224,
];

/// 7-point Gauss weights corresponding to odd indices `0, 2, 4, 6` of `GK_X`.
const GK_W7: [f64; 4] = [
    0.4179591836734694,
    0.3818300505051189,
    0.27970539148927664,
    0.1294849661688697,
];

/// Numerical derivative at `point` via Ridders' extrapolated central-difference method.
pub fn ridders_derivative<F>(
    mut f: F,
    point: f64,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<f64, CalcError>
where
    F: FnMut(f64, &mut usize) -> Result<f64, CalcError>,
{
    const NTAB: usize = 10;
    const CON: f64 = 1.4;
    const CON2: f64 = CON * CON;
    const SAFE: f64 = 2.0;

    let mut hh = 1e-2 * point.abs().max(1.0);
    let mut a = [[0.0f64; NTAB]; NTAB];

    tick_step(steps, limits, cancel)?;
    a[0][0] = (f(point + hh, steps)? - f(point - hh, steps)?) / (2.0 * hh);
    if !a[0][0].is_finite() {
        return Err(CalcError::DomainError);
    }

    let mut best_err = f64::INFINITY;
    let mut ans = a[0][0];

    for i in 1..NTAB {
        tick_step(steps, limits, cancel)?;
        hh /= CON;
        a[0][i] = (f(point + hh, steps)? - f(point - hh, steps)?) / (2.0 * hh);
        if !a[0][i].is_finite() {
            break;
        }
        let mut fac = CON2;
        for j in 1..=i {
            a[j][i] = (a[j - 1][i] * fac - a[j - 1][i - 1]) / (fac - 1.0);
            fac *= CON2;
            let errt = (a[j][i] - a[j - 1][i])
                .abs()
                .max((a[j][i] - a[j - 1][i - 1]).abs());
            if errt <= best_err {
                best_err = errt;
                ans = a[j][i];
            }
        }
        if (a[i][i] - a[i - 1][i - 1]).abs() >= SAFE * best_err {
            break;
        }
    }

    if !ans.is_finite() {
        return Err(CalcError::DomainError);
    }
    Ok(ans)
}

/// Adaptive 15-point Gauss-Kronrod quadrature on `[a, b]` with strict subdivision and cancellation caps.
pub fn adaptive_gauss_kronrod<F>(
    mut f: F,
    a: f64,
    b: f64,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<f64, CalcError>
where
    F: FnMut(f64, &mut usize) -> Result<f64, CalcError>,
{
    if !a.is_finite() || !b.is_finite() {
        return Err(CalcError::DomainError);
    }
    if (a - b).abs() == 0.0 {
        return Ok(0.0);
    }

    let (lo, hi, sign) = if a < b { (a, b, 1.0) } else { (b, a, -1.0) };

    let max_subdivisions = (limits.max_steps / 32).clamp(16, 256);
    let abs_tol: f64 = 1e-11;
    let rel_tol: f64 = 1e-10;

    let (val0, err0) = gk15_panel(&mut f, lo, hi, limits, cancel, steps)?;
    let mut intervals = vec![(lo, hi, val0, err0)];
    let mut total_val = val0;
    let mut total_err = err0;

    let mut subdivisions = 0usize;
    while total_err > abs_tol.max(rel_tol * total_val.abs()) {
        tick_step(steps, limits, cancel)?;
        subdivisions += 1;
        if subdivisions > max_subdivisions {
            return Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::StepBudget,
            });
        }

        // Pick interval with largest error estimate
        let (worst_idx, _) = intervals
            .iter()
            .enumerate()
            .max_by(|(_, x), (_, y)| x.3.total_cmp(&y.3))
            .unwrap();
        let (l, r, old_v, old_e) = intervals.swap_remove(worst_idx);
        let mid = 0.5 * (l + r);
        if mid == l || mid == r {
            intervals.push((l, r, old_v, 0.0));
            total_err -= old_e;
            continue;
        }

        let (vl, el) = gk15_panel(&mut f, l, mid, limits, cancel, steps)?;
        let (vr, er) = gk15_panel(&mut f, mid, r, limits, cancel, steps)?;
        total_val = total_val - old_v + vl + vr;
        total_err = (total_err - old_e + el + er).max(0.0);
        intervals.push((l, mid, vl, el));
        intervals.push((mid, r, vr, er));
    }

    Ok(sign * total_val)
}

fn gk15_panel<F>(
    f: &mut F,
    a: f64,
    b: f64,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<(f64, f64), CalcError>
where
    F: FnMut(f64, &mut usize) -> Result<f64, CalcError>,
{
    tick_step(steps, limits, cancel)?;
    let half = 0.5 * (b - a);
    let mid = 0.5 * (a + b);

    let f_mid = f(mid, steps)?;
    if !f_mid.is_finite() {
        return Err(CalcError::DomainError);
    }

    let mut res_k = GK_W15[0] * f_mid;
    let mut res_g = GK_W7[0] * f_mid;

    for i in 1..8 {
        tick_step(steps, limits, cancel)?;
        let dx = half * GK_X[i];
        let fl = f(mid - dx, steps)?;
        let fr = f(mid + dx, steps)?;
        if !fl.is_finite() || !fr.is_finite() {
            return Err(CalcError::DomainError);
        }
        let fsum = fl + fr;
        res_k += GK_W15[i] * fsum;
        if i % 2 == 0 {
            res_g += GK_W7[i / 2] * fsum;
        }
    }

    let val_k = res_k * half;
    let val_g = res_g * half;
    let err = (val_k - val_g).abs();
    Ok((val_k, err))
}

/// Root finding (`solve(expr; var; guess)`) via hybrid damped Newton-Raphson + Brent's method.
pub fn find_root<F>(
    mut f: F,
    guess: f64,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<f64, CalcError>
where
    F: FnMut(f64, &mut usize) -> Result<f64, CalcError>,
{
    let tol = 1e-12;
    let max_newton = 48usize;

    let mut x = guess;
    for _ in 0..max_newton {
        tick_step(steps, limits, cancel)?;
        let fx = f(x, steps)?;
        if !fx.is_finite() {
            break;
        }
        if fx.abs() <= tol {
            return Ok(x);
        }
        let h = 1e-6 * x.abs().max(1.0);
        let fp = (f(x + h, steps)? - f(x - h, steps)?) / (2.0 * h);
        if !fp.is_finite() || fp.abs() < 1e-14 {
            break;
        }
        let step = (fx / fp).clamp(-1e6, 1e6);
        let next = x - step;
        if (next - x).abs() <= tol * x.abs().max(1.0) && f(next, steps)?.abs() <= 1e-9 {
            return Ok(next);
        }
        x = next;
    }

    // Fallback: bracket a sign change around `guess` and run Brent's method
    let mut delta = 0.25 * guess.abs().max(1.0);
    let mut bracket: Option<(f64, f64, f64, f64)> = None;
    for _ in 0..40 {
        tick_step(steps, limits, cancel)?;
        let a = guess - delta;
        let b = guess + delta;
        if let (Ok(fa), Ok(fb)) = (f(a, steps), f(b, steps)) {
            if fa.is_finite() && fb.is_finite() {
                if fa.abs() <= tol {
                    return Ok(a);
                }
                if fb.abs() <= tol {
                    return Ok(b);
                }
                if (fa > 0.0 && fb < 0.0) || (fa < 0.0 && fb > 0.0) {
                    bracket = Some((a, b, fa, fb));
                    break;
                }
            }
        }
        delta *= 1.6;
        if delta > 1e12 {
            break;
        }
    }

    let Some((mut a, mut b, mut fa, mut fb)) = bracket else {
        return Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::StepBudget,
        });
    };

    // Brent's method on [a, b]
    let mut c = a;
    let mut fc = fa;
    let mut d = b - a;
    let mut e = d;

    for _ in 0..100 {
        tick_step(steps, limits, cancel)?;
        if (fb > 0.0 && fc > 0.0) || (fb < 0.0 && fc < 0.0) {
            c = a;
            fc = fa;
            d = b - a;
            e = d;
        }
        if fc.abs() < fb.abs() {
            a = b;
            b = c;
            c = a;
            fa = fb;
            fb = fc;
            fc = fa;
        }

        let tol1 = 2.0 * f64::EPSILON * b.abs() + 0.5 * tol;
        let xm = 0.5 * (c - b);
        if xm.abs() <= tol1 || fb.abs() <= tol {
            return Ok(b);
        }

        if e.abs() >= tol1 && fa.abs() > fb.abs() {
            let s = fb / fa;
            let (p, q) = if (a - c).abs() < f64::EPSILON {
                (2.0 * xm * s, 1.0 - s)
            } else {
                let q0 = fa / fc;
                let r = fb / fc;
                (
                    s * (2.0 * xm * q0 * (q0 - r) - (b - a) * (r - 1.0)),
                    (q0 - 1.0) * (r - 1.0) * (s - 1.0),
                )
            };
            let (p, q) = if p > 0.0 { (p, -q) } else { (-p, q) };
            if 2.0 * p < (3.0 * xm * q - (tol1 * q).abs()).min((e * q).abs()) {
                e = d;
                d = p / q;
            } else {
                d = xm;
                e = d;
            }
        } else {
            d = xm;
            e = d;
        }

        a = b;
        fa = fb;
        b += if d.abs() > tol1 { d } else { tol1.copysign(xm) };
        fb = f(b, steps)?;
    }

    Err(CalcError::ResourceLimitExceeded {
        kind: ResourceLimitKind::StepBudget,
    })
}
