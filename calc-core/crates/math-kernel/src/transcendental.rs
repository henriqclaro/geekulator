use dashu_base::{Abs, BitTest, Sign};
use dashu_float::round::mode::HalfAway;
use dashu_float::{Context, DBig, FpError};
use dashu_int::IBig;

use crate::error::{CalcError, ResourceLimitKind};
use crate::limits::{tick_step, CancellationToken, EvalLimits};
use crate::value::AngleMode;

pub(crate) fn working_prec(limits: &EvalLimits) -> usize {
    limits.working_precision.max(32).saturating_add(16)
}

pub(crate) fn fp_ctx(wp: usize) -> Context<HalfAway> {
    Context::<HalfAway>::new(wp)
}

pub(crate) fn map_fp(
    res: dashu_float::FpResult<DBig>,
    limits: &EvalLimits,
) -> Result<DBig, CalcError> {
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
            Ok(dbig)
        }
        Err(FpError::OutOfDomain)
        | Err(FpError::Indeterminate)
        | Err(FpError::InfiniteInput)
        | Err(FpError::ZivRetryLimitExceeded) => Err(CalcError::IndeterminateOrNonReal),
        Err(FpError::Overflow(_)) => Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::ExponentTooLarge,
        }),
        Err(FpError::Underflow(_)) => Ok(DBig::ZERO),
    }
}

pub(crate) fn fp_add(
    ctx: &Context<HalfAway>,
    a: &DBig,
    b: &DBig,
    limits: &EvalLimits,
) -> Result<DBig, CalcError> {
    map_fp(ctx.add(a.repr(), b.repr()), limits)
}

pub(crate) fn fp_sub(
    ctx: &Context<HalfAway>,
    a: &DBig,
    b: &DBig,
    limits: &EvalLimits,
) -> Result<DBig, CalcError> {
    map_fp(ctx.sub(a.repr(), b.repr()), limits)
}

pub(crate) fn fp_mul(
    ctx: &Context<HalfAway>,
    a: &DBig,
    b: &DBig,
    limits: &EvalLimits,
) -> Result<DBig, CalcError> {
    map_fp(ctx.mul(a.repr(), b.repr()), limits)
}

pub(crate) fn fp_div(
    ctx: &Context<HalfAway>,
    a: &DBig,
    b: &DBig,
    limits: &EvalLimits,
) -> Result<DBig, CalcError> {
    if b.repr().significand().is_zero() {
        return Err(CalcError::DivisionByZero);
    }
    map_fp(ctx.div(a.repr(), b.repr()), limits)
}

pub(crate) fn dbig_msd_exp(x: &DBig) -> Option<isize> {
    if x.repr().significand().is_zero() {
        return None;
    }
    let digits = isize::try_from(x.digits()).unwrap_or(isize::MAX);
    Some(x.repr().exponent().saturating_add(digits.saturating_sub(1)))
}

pub(crate) fn is_tiny(x: &DBig, threshold_exp: isize) -> bool {
    match dbig_msd_exp(x) {
        None => true,
        Some(msd) => msd < threshold_exp,
    }
}

pub(crate) fn snap_zero(x: DBig, wp: usize) -> DBig {
    let thresh = -(wp as isize) + 16;
    if is_tiny(&x, thresh) {
        DBig::ZERO
    } else {
        x
    }
}

/// Computes `atan(1 / m)` for integer `m >= 2` via Taylor series.
fn atan_inv_int(
    m: i64,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    let ctx = fp_ctx(wp);
    let m_db = DBig::from(m);
    let m2_db = DBig::from(m * m);
    let mut term = fp_div(&ctx, &DBig::ONE, &m_db, limits)?;
    let mut sum = term.clone();
    let threshold = -(wp as isize) - 4;

    let mut k = 1i64;
    loop {
        tick_step(steps, limits, cancel)?;
        term = fp_div(&ctx, &term, &m2_db, limits)?;
        let denom = DBig::from(2 * k + 1);
        let contrib = fp_div(&ctx, &term, &denom, limits)?;
        if is_tiny(&contrib, threshold) {
            break;
        }
        sum = if k % 2 == 1 {
            fp_sub(&ctx, &sum, &contrib, limits)?
        } else {
            fp_add(&ctx, &sum, &contrib, limits)?
        };
        k += 1;
    }
    Ok(sum)
}

/// Computes `pi` to `wp` decimal digits via Machin's formula:
/// `pi = 16 * atan(1/5) - 4 * atan(1/239)`.
pub(crate) fn pi_dbig(
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    let calc_wp = wp.saturating_add(6);
    let ctx = fp_ctx(calc_wp);
    let a1 = atan_inv_int(5, calc_wp, limits, cancel, steps)?;
    let a2 = atan_inv_int(239, calc_wp, limits, cancel, steps)?;
    let t1 = fp_mul(&ctx, &DBig::from(16), &a1, limits)?;
    let t2 = fp_mul(&ctx, &DBig::from(4), &a2, limits)?;
    let pi = fp_sub(&ctx, &t1, &t2, limits)?;
    Ok(pi.with_precision(wp).value())
}

/// Computes `e = exp(1)` to `wp` decimal digits.
pub(crate) fn e_dbig(
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    exp_real(&DBig::ONE, wp, limits, cancel, steps)
}

/// Computes `phi = (1 + sqrt(5)) / 2` to `wp` decimal digits.
pub(crate) fn phi_dbig(
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    let ctx = fp_ctx(wp);
    let s5 = sqrt_real(&DBig::from(5), wp, limits, cancel, steps)?;
    let num = fp_add(&ctx, &DBig::ONE, &s5, limits)?;
    fp_div(&ctx, &num, &DBig::from(2), limits)
}

/// Computes `sqrt(x)` for real `x >= 0` via Newton-Raphson with cooperative cancellation.
pub(crate) fn sqrt_real(
    x: &DBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    if x.repr().significand().is_zero() {
        return Ok(DBig::ZERO);
    }
    if x.sign() == Sign::Negative {
        return Err(CalcError::DomainError);
    }

    let calc_wp = wp.saturating_add(6);
    let ctx = fp_ctx(calc_wp);
    let two = DBig::from(2);

    let msd = dbig_msd_exp(x).unwrap_or(0);
    let half_e = msd.div_euclid(2);
    let rem = msd - 2 * half_e;
    let seed_sig = if rem == 1 { 3i64 } else { 1i64 };
    let mut y = DBig::from_parts(IBig::from(seed_sig), half_e);

    let tol_exp = half_e.saturating_sub(calc_wp as isize - 3);
    for _ in 0..256 {
        tick_step(steps, limits, cancel)?;
        let q = fp_div(&ctx, x, &y, limits)?;
        let sum = fp_add(&ctx, &y, &q, limits)?;
        let next = fp_div(&ctx, &sum, &two, limits)?;
        let diff = fp_sub(&ctx, &next, &y, limits)?;
        y = next;
        if is_tiny(&diff, tol_exp) {
            break;
        }
    }
    Ok(y.with_precision(wp).value())
}

/// Computes real cube root `cbrt(x)` for any real `x` (including negative values).
pub(crate) fn cbrt_real(
    x: &DBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    if x.repr().significand().is_zero() {
        return Ok(DBig::ZERO);
    }
    let neg = x.sign() == Sign::Negative;
    let ax = x.clone().abs();

    let calc_wp = wp.saturating_add(6);
    let ctx = fp_ctx(calc_wp);
    let two = DBig::from(2);
    let three = DBig::from(3);

    let msd = dbig_msd_exp(&ax).unwrap_or(0);
    let third_e = msd.div_euclid(3);
    let rem = msd - 3 * third_e;
    let seed_sig = match rem {
        0 => 1i64,
        1 => 2i64,
        _ => 5i64,
    };
    let mut y = DBig::from_parts(IBig::from(seed_sig), third_e);

    let tol_exp = third_e.saturating_sub(calc_wp as isize - 3);
    for _ in 0..256 {
        tick_step(steps, limits, cancel)?;
        let y2 = fp_mul(&ctx, &y, &y, limits)?;
        let q = fp_div(&ctx, &ax, &y2, limits)?;
        let two_y = fp_mul(&ctx, &two, &y, limits)?;
        let num = fp_add(&ctx, &two_y, &q, limits)?;
        let next = fp_div(&ctx, &num, &three, limits)?;
        let diff = fp_sub(&ctx, &next, &y, limits)?;
        y = next;
        if is_tiny(&diff, tol_exp) {
            break;
        }
    }
    let out = y.with_precision(wp).value();
    Ok(if neg { -out } else { out })
}

/// Computes `exp(x)` for real `x` using halving range reduction + Taylor series + repeated squaring.
pub(crate) fn exp_real(
    x: &DBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    if x.repr().significand().is_zero() {
        return Ok(DBig::ONE);
    }

    // Guard against huge exponents: exp(x) ~ 10^(x / 2.302585)
    let max_arg = DBig::from(limits.max_exponent_abs.saturating_mul(3).max(20));
    if x.clone().abs() > max_arg {
        return if x.sign() == Sign::Negative {
            Ok(DBig::ZERO)
        } else {
            Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::ExponentTooLarge,
            })
        };
    }

    // Halve x `halvings` times until |r| < 0.05
    let msd = dbig_msd_exp(x).unwrap_or(-10);
    let halvings: u32 = if msd >= -1 {
        ((msd + 2) as u32).saturating_mul(4).min(60)
    } else {
        0
    };

    let calc_wp = wp
        .saturating_add(10)
        .saturating_add((halvings as usize) / 3);
    let ctx = fp_ctx(calc_wp);
    let two = DBig::from(2);

    let mut r = x.clone().with_precision(calc_wp).value();
    let mut actual_halvings = 0u32;
    while dbig_msd_exp(&r).is_some_and(|e| e >= -2) && actual_halvings < 64 {
        tick_step(steps, limits, cancel)?;
        r = fp_div(&ctx, &r, &two, limits)?;
        actual_halvings += 1;
    }

    let mut term = DBig::ONE;
    let mut sum = DBig::ONE;
    let threshold = -(calc_wp as isize) - 4;
    let mut n = 1i64;
    loop {
        tick_step(steps, limits, cancel)?;
        term = fp_mul(&ctx, &term, &r, limits)?;
        term = fp_div(&ctx, &term, &DBig::from(n), limits)?;
        if is_tiny(&term, threshold) {
            break;
        }
        sum = fp_add(&ctx, &sum, &term, limits)?;
        n += 1;
    }

    let mut res = sum;
    for _ in 0..actual_halvings {
        tick_step(steps, limits, cancel)?;
        res = fp_mul(&ctx, &res, &res, limits)?;
    }

    Ok(res.with_precision(wp).value())
}

/// Computes `ln(y)` for `y` close to 1 using repeated square roots + `atanh` series.
fn ln_reduced(
    y_in: &DBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    let calc_wp = wp.saturating_add(10);
    let ctx = fp_ctx(calc_wp);
    let mut y = y_in.clone().with_precision(calc_wp).value();

    let mut sqrts = 0u32;
    for _ in 0..8 {
        tick_step(steps, limits, cancel)?;
        y = sqrt_real(&y, calc_wp, limits, cancel, steps)?;
        sqrts += 1;
    }

    let num = fp_sub(&ctx, &y, &DBig::ONE, limits)?;
    let den = fp_add(&ctx, &y, &DBig::ONE, limits)?;
    let t = fp_div(&ctx, &num, &den, limits)?;
    let t2 = fp_mul(&ctx, &t, &t, limits)?;

    let mut term = t.clone();
    let mut sum = term.clone();
    let threshold = -(calc_wp as isize) - 4;
    let mut k = 1i64;
    loop {
        tick_step(steps, limits, cancel)?;
        term = fp_mul(&ctx, &term, &t2, limits)?;
        let contrib = fp_div(&ctx, &term, &DBig::from(2 * k + 1), limits)?;
        if is_tiny(&contrib, threshold) {
            break;
        }
        sum = fp_add(&ctx, &sum, &contrib, limits)?;
        k += 1;
    }

    // ln(y_in) = 2^(sqrts + 1) * sum
    let scale = DBig::from(1u64 << (sqrts + 1));
    let res = fp_mul(&ctx, &scale, &sum, limits)?;
    Ok(res.with_precision(wp).value())
}

/// Computes `ln(x)` for real `x > 0`.
pub(crate) fn ln_real(
    x: &DBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    if x.repr().significand().is_zero() || x.sign() == Sign::Negative {
        return Err(CalcError::DomainError);
    }
    if *x == DBig::ONE {
        return Ok(DBig::ZERO);
    }

    let calc_wp = wp.saturating_add(8);
    let ctx = fp_ctx(calc_wp);

    let k = dbig_msd_exp(x).unwrap_or(0);
    let mantissa = DBig::from_parts(
        x.repr().significand().clone(),
        x.repr().exponent().saturating_sub(k),
    );

    let ln_m = ln_reduced(&mantissa, calc_wp, limits, cancel, steps)?;
    if k == 0 {
        return Ok(ln_m.with_precision(wp).value());
    }

    let ln_10 = ln_reduced(&DBig::from(10), calc_wp, limits, cancel, steps)?;
    let k_ln10 = fp_mul(&ctx, &DBig::from(k), &ln_10, limits)?;
    let total = fp_add(&ctx, &ln_m, &k_ln10, limits)?;
    Ok(total.with_precision(wp).value())
}

/// Converts an angle from the given `AngleMode` into radians.
pub(crate) fn angle_to_radians(
    x: &DBig,
    mode: AngleMode,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    match mode {
        AngleMode::Radians => Ok(x.clone().with_precision(wp).value()),
        AngleMode::Degrees => {
            let ctx = fp_ctx(wp);
            let pi = pi_dbig(wp, limits, cancel, steps)?;
            let prod = fp_mul(&ctx, x, &pi, limits)?;
            fp_div(&ctx, &prod, &DBig::from(180), limits)
        }
        AngleMode::Gradians => {
            let ctx = fp_ctx(wp);
            let pi = pi_dbig(wp, limits, cancel, steps)?;
            let prod = fp_mul(&ctx, x, &pi, limits)?;
            fp_div(&ctx, &prod, &DBig::from(200), limits)
        }
    }
}

/// Converts an angle from radians into the given `AngleMode`.
pub(crate) fn radians_to_angle(
    rad: &DBig,
    mode: AngleMode,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    match mode {
        AngleMode::Radians => Ok(rad.clone().with_precision(wp).value()),
        AngleMode::Degrees => {
            let ctx = fp_ctx(wp);
            let pi = pi_dbig(wp, limits, cancel, steps)?;
            let prod = fp_mul(&ctx, rad, &DBig::from(180), limits)?;
            fp_div(&ctx, &prod, &pi, limits)
        }
        AngleMode::Gradians => {
            let ctx = fp_ctx(wp);
            let pi = pi_dbig(wp, limits, cancel, steps)?;
            let prod = fp_mul(&ctx, rad, &DBig::from(200), limits)?;
            fp_div(&ctx, &prod, &pi, limits)
        }
    }
}

/// Computes `(sin(x), cos(x))` for real `x` in radians with full quadrant reduction.
pub(crate) fn sin_cos_rad(
    x: &DBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<(DBig, DBig), CalcError> {
    if x.repr().significand().is_zero() {
        return Ok((DBig::ZERO, DBig::ONE));
    }

    let extra_digits = dbig_msd_exp(x)
        .map(|e| if e > 0 { (e as usize).min(128) } else { 0 })
        .unwrap_or(0);
    let calc_wp = wp.saturating_add(extra_digits).saturating_add(12);
    let ctx = fp_ctx(calc_wp);

    let pi = pi_dbig(calc_wp, limits, cancel, steps)?;
    let half_pi = fp_div(&ctx, &pi, &DBig::from(2), limits)?;
    let q_float = fp_div(&ctx, x, &half_pi, limits)?;
    let q_int: IBig = q_float.round().to_int().value();
    let q_dbig = DBig::from(q_int.clone()).with_precision(calc_wp).value();
    let q_half_pi = fp_mul(&ctx, &q_dbig, &half_pi, limits)?;
    let u = fp_sub(&ctx, x, &q_half_pi, limits)?;

    // Taylor series for sin(u) and cos(u) where |u| <= pi/4
    let u2 = fp_mul(&ctx, &u, &u, limits)?;
    let threshold = -(calc_wp as isize) - 4;

    let mut sin_sum = u.clone();
    let mut sin_term = u.clone();
    let mut cos_sum = DBig::ONE;
    let mut cos_term = DBig::ONE;

    let mut k = 1i64;
    loop {
        tick_step(steps, limits, cancel)?;
        let d_cos = DBig::from((2 * k - 1) * (2 * k));
        cos_term = fp_mul(&ctx, &cos_term, &u2, limits)?;
        cos_term = fp_div(&ctx, &cos_term, &d_cos, limits)?;
        cos_term = -cos_term;
        cos_sum = fp_add(&ctx, &cos_sum, &cos_term, limits)?;

        let d_sin = DBig::from((2 * k) * (2 * k + 1));
        sin_term = fp_mul(&ctx, &sin_term, &u2, limits)?;
        sin_term = fp_div(&ctx, &sin_term, &d_sin, limits)?;
        sin_term = -sin_term;
        sin_sum = fp_add(&ctx, &sin_sum, &sin_term, limits)?;

        if is_tiny(&cos_term, threshold) && is_tiny(&sin_term, threshold) {
            break;
        }
        k += 1;
    }

    let rem: i32 = &q_int % 4i32;
    let quad = rem.rem_euclid(4);
    let (raw_s, raw_c) = match quad {
        0 => (sin_sum, cos_sum),
        1 => (cos_sum, -sin_sum),
        2 => (-sin_sum, -cos_sum),
        _ => (-cos_sum, sin_sum),
    };

    let s = snap_zero(raw_s.with_precision(wp).value(), wp);
    let c = snap_zero(raw_c.with_precision(wp).value(), wp);
    Ok((s, c))
}

/// Computes `atan(x)` in radians for any real `x`.
pub(crate) fn atan_rad(
    x: &DBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    if x.repr().significand().is_zero() {
        return Ok(DBig::ZERO);
    }

    let neg = x.sign() == Sign::Negative;
    let ax = x.clone().abs();

    let calc_wp = wp.saturating_add(10);
    let ctx = fp_ctx(calc_wp);

    let (mut u, inverted) = if ax > DBig::ONE {
        (fp_div(&ctx, &DBig::ONE, &ax, limits)?, true)
    } else {
        (ax.with_precision(calc_wp).value(), false)
    };

    // Half-angle reduction 4 times: atan(u) = 2 * atan(u / (1 + sqrt(1 + u^2)))
    let reductions = 4u32;
    for _ in 0..reductions {
        tick_step(steps, limits, cancel)?;
        let u2 = fp_mul(&ctx, &u, &u, limits)?;
        let one_plus_u2 = fp_add(&ctx, &DBig::ONE, &u2, limits)?;
        let root = sqrt_real(&one_plus_u2, calc_wp, limits, cancel, steps)?;
        let denom = fp_add(&ctx, &DBig::ONE, &root, limits)?;
        u = fp_div(&ctx, &u, &denom, limits)?;
    }

    let u2 = fp_mul(&ctx, &u, &u, limits)?;
    let mut term = u.clone();
    let mut sum = term.clone();
    let threshold = -(calc_wp as isize) - 4;
    let mut k = 1i64;
    loop {
        tick_step(steps, limits, cancel)?;
        term = fp_mul(&ctx, &term, &u2, limits)?;
        let contrib = fp_div(&ctx, &term, &DBig::from(2 * k + 1), limits)?;
        if is_tiny(&contrib, threshold) {
            break;
        }
        sum = if k % 2 == 1 {
            fp_sub(&ctx, &sum, &contrib, limits)?
        } else {
            fp_add(&ctx, &sum, &contrib, limits)?
        };
        k += 1;
    }

    let mut res = fp_mul(&ctx, &DBig::from(1u64 << reductions), &sum, limits)?;
    if inverted {
        let pi = pi_dbig(calc_wp, limits, cancel, steps)?;
        let half_pi = fp_div(&ctx, &pi, &DBig::from(2), limits)?;
        res = fp_sub(&ctx, &half_pi, &res, limits)?;
    }
    let out = res.with_precision(wp).value();
    Ok(if neg { -out } else { out })
}

/// Computes `atan2(y, x)` in radians.
pub(crate) fn atan2_rad(
    y: &DBig,
    x: &DBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    let x_zero = x.repr().significand().is_zero();
    let y_zero = y.repr().significand().is_zero();
    if x_zero && y_zero {
        return Err(CalcError::DomainError);
    }

    let ctx = fp_ctx(wp);
    if x_zero {
        let pi = pi_dbig(wp, limits, cancel, steps)?;
        let half_pi = fp_div(&ctx, &pi, &DBig::from(2), limits)?;
        return Ok(if y.sign() == Sign::Negative {
            -half_pi
        } else {
            half_pi
        });
    }

    if y_zero {
        return if x.sign() == Sign::Negative {
            pi_dbig(wp, limits, cancel, steps)
        } else {
            Ok(DBig::ZERO)
        };
    }

    let ratio = fp_div(&ctx, y, x, limits)?;
    let base = atan_rad(&ratio, wp, limits, cancel, steps)?;
    if x.sign() == Sign::Positive {
        Ok(base)
    } else {
        let pi = pi_dbig(wp, limits, cancel, steps)?;
        if y.sign() == Sign::Negative {
            fp_sub(&ctx, &base, &pi, limits)
        } else {
            fp_add(&ctx, &base, &pi, limits)
        }
    }
}

/// Computes `sinh(x)` for real `x`.
pub(crate) fn sinh_real(
    x: &DBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    if x.repr().significand().is_zero() {
        return Ok(DBig::ZERO);
    }
    let calc_wp = wp.saturating_add(8);
    let ctx = fp_ctx(calc_wp);

    // Small |x|: use Taylor series x + x^3/3! + x^5/5! + ... to avoid cancellation
    if dbig_msd_exp(x).is_some_and(|e| e < -3) {
        let x2 = fp_mul(&ctx, x, x, limits)?;
        let mut term = x.clone().with_precision(calc_wp).value();
        let mut sum = term.clone();
        let threshold = -(calc_wp as isize) - 4;
        let mut k = 1i64;
        loop {
            tick_step(steps, limits, cancel)?;
            term = fp_mul(&ctx, &term, &x2, limits)?;
            term = fp_div(&ctx, &term, &DBig::from((2 * k) * (2 * k + 1)), limits)?;
            if is_tiny(&term, threshold) {
                break;
            }
            sum = fp_add(&ctx, &sum, &term, limits)?;
            k += 1;
        }
        return Ok(sum.with_precision(wp).value());
    }

    let ep = exp_real(x, calc_wp, limits, cancel, steps)?;
    let em = fp_div(&ctx, &DBig::ONE, &ep, limits)?;
    let diff = fp_sub(&ctx, &ep, &em, limits)?;
    let res = fp_div(&ctx, &diff, &DBig::from(2), limits)?;
    Ok(res.with_precision(wp).value())
}

/// Computes `cosh(x)` for real `x`.
pub(crate) fn cosh_real(
    x: &DBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    if x.repr().significand().is_zero() {
        return Ok(DBig::ONE);
    }
    let calc_wp = wp.saturating_add(8);
    let ctx = fp_ctx(calc_wp);
    let ep = exp_real(x, calc_wp, limits, cancel, steps)?;
    let em = fp_div(&ctx, &DBig::ONE, &ep, limits)?;
    let sum = fp_add(&ctx, &ep, &em, limits)?;
    let res = fp_div(&ctx, &sum, &DBig::from(2), limits)?;
    Ok(res.with_precision(wp).value())
}

/// Computes `tanh(x)` for real `x`.
pub(crate) fn tanh_real(
    x: &DBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    if x.repr().significand().is_zero() {
        return Ok(DBig::ZERO);
    }
    let cutoff = DBig::from((wp as u64).saturating_mul(2).max(80));
    if x.clone().abs() > cutoff {
        return Ok(if x.sign() == Sign::Negative {
            -DBig::ONE
        } else {
            DBig::ONE
        });
    }
    let calc_wp = wp.saturating_add(8);
    let ctx = fp_ctx(calc_wp);
    let s = sinh_real(x, calc_wp, limits, cancel, steps)?;
    let c = cosh_real(x, calc_wp, limits, cancel, steps)?;
    let res = fp_div(&ctx, &s, &c, limits)?;
    Ok(res.with_precision(wp).value())
}

/// Computes `Gamma(z)` for real `z` via Spouge's approximation + reflection formula.
pub(crate) fn gamma_real(
    z: &DBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    // Check poles at non-positive integers
    if (z.sign() == Sign::Negative || z.repr().significand().is_zero())
        && z.fract().repr().significand().is_zero()
    {
        return Err(CalcError::DomainError);
    }

    let half = DBig::from_parts(IBig::from(5), -1); // 0.5
    if *z < half {
        // Reflection formula: Gamma(z) = pi / (sin(pi * z) * Gamma(1 - z))
        let calc_wp = wp.saturating_add(12);
        let ctx = fp_ctx(calc_wp);
        let pi = pi_dbig(calc_wp, limits, cancel, steps)?;
        let pi_z = fp_mul(&ctx, &pi, z, limits)?;
        let (sin_piz, _) = sin_cos_rad(&pi_z, calc_wp, limits, cancel, steps)?;
        if sin_piz.repr().significand().is_zero() {
            return Err(CalcError::DomainError);
        }
        let one_minus_z = fp_sub(&ctx, &DBig::ONE, z, limits)?;
        let g_comp = gamma_real(&one_minus_z, calc_wp, limits, cancel, steps)?;
        let denom = fp_mul(&ctx, &sin_piz, &g_comp, limits)?;
        let res = fp_div(&ctx, &pi, &denom, limits)?;
        return Ok(res.with_precision(wp).value());
    }

    // Spouge's approximation for Gamma(z) = Gamma((z - 1) + 1)
    let a: usize = 40;
    let calc_wp = wp.saturating_add(36).max(96);
    let ctx = fp_ctx(calc_wp);

    let z_shift = fp_sub(&ctx, z, &DBig::ONE, limits)?;
    let pi = pi_dbig(calc_wp, limits, cancel, steps)?;
    let two_pi = fp_mul(&ctx, &DBig::from(2), &pi, limits)?;
    let mut acc = sqrt_real(&two_pi, calc_wp, limits, cancel, steps)?;

    let mut fact = DBig::ONE;
    for k in 1..a {
        tick_step(steps, limits, cancel)?;
        if k > 1 {
            fact = fp_mul(&ctx, &fact, &DBig::from((k - 1) as i64), limits)?;
        }
        let base = DBig::from((a - k) as i64);
        // base^(k - 0.5) = base^(k - 1) * sqrt(base)
        let root_base = sqrt_real(&base, calc_wp, limits, cancel, steps)?;
        let pow_int = pow_dbig_u32(&base, (k - 1) as u32, &ctx, limits, cancel, steps)?;
        let base_pow = fp_mul(&ctx, &pow_int, &root_base, limits)?;
        let exp_part = exp_real(&base, calc_wp, limits, cancel, steps)?;
        let num = fp_mul(&ctx, &base_pow, &exp_part, limits)?;
        let mut ck = fp_div(&ctx, &num, &fact, limits)?;
        if k % 2 == 0 {
            ck = -ck;
        }

        let denom = fp_add(&ctx, &z_shift, &DBig::from(k as i64), limits)?;
        let term = fp_div(&ctx, &ck, &denom, limits)?;
        acc = fp_add(&ctx, &acc, &term, limits)?;
    }

    // (z_shift + a)^(z_shift + 0.5) * exp(-(z_shift + a)) * acc
    let z_plus_a = fp_add(&ctx, &z_shift, &DBig::from(a as i64), limits)?;
    let ln_zpa = ln_real(&z_plus_a, calc_wp, limits, cancel, steps)?;
    let exp_p = fp_add(&ctx, &z_shift, &half, limits)?;
    let log_prefactor = fp_mul(&ctx, &exp_p, &ln_zpa, limits)?;
    let exponent = fp_sub(&ctx, &log_prefactor, &z_plus_a, limits)?;
    let prefactor = exp_real(&exponent, calc_wp, limits, cancel, steps)?;
    let res = fp_mul(&ctx, &prefactor, &acc, limits)?;
    Ok(res.with_precision(wp).value())
}

fn pow_dbig_u32(
    base: &DBig,
    mut exp: u32,
    ctx: &Context<HalfAway>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    let mut acc = DBig::ONE;
    let mut b = base.clone();
    while exp > 0 {
        tick_step(steps, limits, cancel)?;
        if exp & 1 == 1 {
            acc = fp_mul(ctx, &acc, &b, limits)?;
        }
        exp >>= 1;
        if exp > 0 {
            b = fp_mul(ctx, &b, &b, limits)?;
        }
    }
    Ok(acc)
}
