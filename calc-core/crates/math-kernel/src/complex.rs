use dashu_base::{Abs, Sign};
use dashu_float::DBig;

use crate::error::{CalcError, ResourceLimitKind};
use crate::limits::{tick_step, CancellationToken, EvalLimits};
use crate::transcendental::{
    atan2_rad, dbig_msd_exp, exp_real, fp_add, fp_ctx, fp_div, fp_mul, fp_sub, is_tiny, ln_real,
    pi_dbig, sin_cos_rad, snap_zero, sqrt_real,
};

#[derive(Debug, Clone)]
pub(crate) struct ComplexBig {
    pub(crate) re: DBig,
    pub(crate) im: DBig,
}

impl ComplexBig {
    pub(crate) fn new(re: DBig, im: DBig) -> Self {
        Self { re, im }
    }

    pub(crate) fn real(re: DBig) -> Self {
        Self { re, im: DBig::ZERO }
    }

    pub(crate) fn is_zero(&self) -> bool {
        self.re.repr().significand().is_zero() && self.im.repr().significand().is_zero()
    }

    pub(crate) fn clean(self, wp: usize) -> Self {
        let re_scale = dbig_msd_exp(&self.re).unwrap_or(-100);
        let im_scale = dbig_msd_exp(&self.im).unwrap_or(-100);
        let scale = re_scale.max(im_scale).max(0);
        let thresh = scale - (wp as isize) + 18;

        let re = if is_tiny(&self.re, thresh) {
            DBig::ZERO
        } else {
            snap_zero(self.re, wp)
        };
        let im = if is_tiny(&self.im, thresh) {
            DBig::ZERO
        } else {
            snap_zero(self.im, wp)
        };
        Self { re, im }
    }
}

pub(crate) fn c_add(
    a: &ComplexBig,
    b: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
) -> Result<ComplexBig, CalcError> {
    let ctx = fp_ctx(wp);
    let re = fp_add(&ctx, &a.re, &b.re, limits)?;
    let im = fp_add(&ctx, &a.im, &b.im, limits)?;
    Ok(ComplexBig::new(re, im).clean(wp))
}

pub(crate) fn c_sub(
    a: &ComplexBig,
    b: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
) -> Result<ComplexBig, CalcError> {
    let ctx = fp_ctx(wp);
    let re = fp_sub(&ctx, &a.re, &b.re, limits)?;
    let im = fp_sub(&ctx, &a.im, &b.im, limits)?;
    Ok(ComplexBig::new(re, im).clean(wp))
}

pub(crate) fn c_mul(
    a: &ComplexBig,
    b: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
) -> Result<ComplexBig, CalcError> {
    let ctx = fp_ctx(wp);
    let ac = fp_mul(&ctx, &a.re, &b.re, limits)?;
    let bd = fp_mul(&ctx, &a.im, &b.im, limits)?;
    let ad = fp_mul(&ctx, &a.re, &b.im, limits)?;
    let bc = fp_mul(&ctx, &a.im, &b.re, limits)?;
    let re = fp_sub(&ctx, &ac, &bd, limits)?;
    let im = fp_add(&ctx, &ad, &bc, limits)?;
    Ok(ComplexBig::new(re, im).clean(wp))
}

pub(crate) fn c_div(
    a: &ComplexBig,
    b: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
) -> Result<ComplexBig, CalcError> {
    if b.is_zero() {
        return Err(CalcError::DivisionByZero);
    }
    let ctx = fp_ctx(wp);
    let c2 = fp_mul(&ctx, &b.re, &b.re, limits)?;
    let d2 = fp_mul(&ctx, &b.im, &b.im, limits)?;
    let denom = fp_add(&ctx, &c2, &d2, limits)?;
    if denom.repr().significand().is_zero() {
        return Err(CalcError::DivisionByZero);
    }
    let ac = fp_mul(&ctx, &a.re, &b.re, limits)?;
    let bd = fp_mul(&ctx, &a.im, &b.im, limits)?;
    let bc = fp_mul(&ctx, &a.im, &b.re, limits)?;
    let ad = fp_mul(&ctx, &a.re, &b.im, limits)?;
    let num_re = fp_add(&ctx, &ac, &bd, limits)?;
    let num_im = fp_sub(&ctx, &bc, &ad, limits)?;
    let re = fp_div(&ctx, &num_re, &denom, limits)?;
    let im = fp_div(&ctx, &num_im, &denom, limits)?;
    Ok(ComplexBig::new(re, im).clean(wp))
}

pub(crate) fn c_abs(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    if z.im.repr().significand().is_zero() {
        return Ok(z.re.clone().abs());
    }
    if z.re.repr().significand().is_zero() {
        return Ok(z.im.clone().abs());
    }
    let ctx = fp_ctx(wp);
    let r2 = fp_mul(&ctx, &z.re, &z.re, limits)?;
    let i2 = fp_mul(&ctx, &z.im, &z.im, limits)?;
    let sum = fp_add(&ctx, &r2, &i2, limits)?;
    sqrt_real(&sum, wp, limits, cancel, steps)
}

pub(crate) fn c_arg(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<DBig, CalcError> {
    if z.is_zero() {
        return Ok(DBig::ZERO);
    }
    atan2_rad(&z.im, &z.re, wp, limits, cancel, steps)
}

pub(crate) fn c_exp(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<ComplexBig, CalcError> {
    let ctx = fp_ctx(wp);
    let ea = exp_real(&z.re, wp, limits, cancel, steps)?;
    if z.im.repr().significand().is_zero() {
        return Ok(ComplexBig::real(ea));
    }
    let (s, c) = sin_cos_rad(&z.im, wp, limits, cancel, steps)?;
    let re = fp_mul(&ctx, &ea, &c, limits)?;
    let im = fp_mul(&ctx, &ea, &s, limits)?;
    Ok(ComplexBig::new(re, im).clean(wp))
}

pub(crate) fn c_ln(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<ComplexBig, CalcError> {
    if z.is_zero() {
        return Err(CalcError::DomainError);
    }
    let r = c_abs(z, wp, limits, cancel, steps)?;
    let re = ln_real(&r, wp, limits, cancel, steps)?;
    let im = c_arg(z, wp, limits, cancel, steps)?;
    Ok(ComplexBig::new(re, im).clean(wp))
}

pub(crate) fn c_sqrt(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<ComplexBig, CalcError> {
    if z.is_zero() {
        return Ok(ComplexBig::real(DBig::ZERO));
    }
    if z.im.repr().significand().is_zero() {
        if z.re.sign() == Sign::Positive {
            return Ok(ComplexBig::real(sqrt_real(
                &z.re, wp, limits, cancel, steps,
            )?));
        } else {
            let im = sqrt_real(&z.re.clone().abs(), wp, limits, cancel, steps)?;
            return Ok(ComplexBig::new(DBig::ZERO, im));
        }
    }
    let ctx = fp_ctx(wp);
    let r = c_abs(z, wp, limits, cancel, steps)?;
    let two = DBig::from(2);
    let u_sq = fp_div(&ctx, &fp_add(&ctx, &r, &z.re, limits)?, &two, limits)?;
    let v_sq = fp_div(&ctx, &fp_sub(&ctx, &r, &z.re, limits)?, &two, limits)?;
    let u = sqrt_real(&u_sq.abs(), wp, limits, cancel, steps)?;
    let mut v = sqrt_real(&v_sq.abs(), wp, limits, cancel, steps)?;
    if z.im.sign() == Sign::Negative {
        v = -v;
    }
    Ok(ComplexBig::new(u, v).clean(wp))
}

pub(crate) fn c_pow(
    base: &ComplexBig,
    exp: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<ComplexBig, CalcError> {
    if exp.is_zero() {
        if base.is_zero() {
            return Err(CalcError::IndeterminateOrNonReal);
        }
        return Ok(ComplexBig::real(DBig::ONE));
    }
    if base.is_zero() {
        if exp.re.sign() == Sign::Positive {
            return Ok(ComplexBig::real(DBig::ZERO));
        }
        return Err(CalcError::DivisionByZero);
    }

    let max_exp = DBig::from(limits.max_exponent_abs);
    if exp.re.clone().abs() > max_exp || exp.im.clone().abs() > max_exp {
        return Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::ExponentTooLarge,
        });
    }

    // Fast path for exact integer real exponents via binary exponentiation
    if exp.im.repr().significand().is_zero() && exp.re.fract().repr().significand().is_zero() {
        if let Ok(exp_i64) = i64::try_from(exp.re.to_int().value()) {
            let abs_e = exp_i64.unsigned_abs();
            if abs_e <= limits.max_exponent_abs {
                let mut acc = ComplexBig::real(DBig::ONE);
                let mut p = if exp_i64 < 0 {
                    c_div(&ComplexBig::real(DBig::ONE), base, wp, limits)?
                } else {
                    base.clone()
                };
                let mut e = abs_e;
                while e > 0 {
                    tick_step(steps, limits, cancel)?;
                    if e & 1 == 1 {
                        acc = c_mul(&acc, &p, wp, limits)?;
                    }
                    e >>= 1;
                    if e > 0 {
                        p = c_mul(&p, &p, wp, limits)?;
                    }
                }
                return Ok(acc.clean(wp));
            }
        }
    }

    // General complex power: z^w = exp(w * ln(z))
    let ln_b = c_ln(base, wp, limits, cancel, steps)?;
    let prod = c_mul(exp, &ln_b, wp, limits)?;
    c_exp(&prod, wp, limits, cancel, steps)
}

pub(crate) fn c_sin(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<ComplexBig, CalcError> {
    // sin(a + bi) = sin(a)cosh(b) + i cos(a)sinh(b)
    let ctx = fp_ctx(wp);
    let (sa, ca) = sin_cos_rad(&z.re, wp, limits, cancel, steps)?;
    let sb = crate::transcendental::sinh_real(&z.im, wp, limits, cancel, steps)?;
    let cb = crate::transcendental::cosh_real(&z.im, wp, limits, cancel, steps)?;
    let re = fp_mul(&ctx, &sa, &cb, limits)?;
    let im = fp_mul(&ctx, &ca, &sb, limits)?;
    Ok(ComplexBig::new(re, im).clean(wp))
}

pub(crate) fn c_cos(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<ComplexBig, CalcError> {
    // cos(a + bi) = cos(a)cosh(b) - i sin(a)sinh(b)
    let ctx = fp_ctx(wp);
    let (sa, ca) = sin_cos_rad(&z.re, wp, limits, cancel, steps)?;
    let sb = crate::transcendental::sinh_real(&z.im, wp, limits, cancel, steps)?;
    let cb = crate::transcendental::cosh_real(&z.im, wp, limits, cancel, steps)?;
    let re = fp_mul(&ctx, &ca, &cb, limits)?;
    let im = -fp_mul(&ctx, &sa, &sb, limits)?;
    Ok(ComplexBig::new(re, im).clean(wp))
}

pub(crate) fn c_tan(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<ComplexBig, CalcError> {
    let s = c_sin(z, wp, limits, cancel, steps)?;
    let c = c_cos(z, wp, limits, cancel, steps)?;
    c_div(&s, &c, wp, limits)
}

pub(crate) fn c_sinh(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<ComplexBig, CalcError> {
    // sinh(a + bi) = sinh(a)cos(b) + i cosh(a)sin(b)
    let ctx = fp_ctx(wp);
    let sa = crate::transcendental::sinh_real(&z.re, wp, limits, cancel, steps)?;
    let ca = crate::transcendental::cosh_real(&z.re, wp, limits, cancel, steps)?;
    let (sb, cb) = sin_cos_rad(&z.im, wp, limits, cancel, steps)?;
    let re = fp_mul(&ctx, &sa, &cb, limits)?;
    let im = fp_mul(&ctx, &ca, &sb, limits)?;
    Ok(ComplexBig::new(re, im).clean(wp))
}

pub(crate) fn c_cosh(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<ComplexBig, CalcError> {
    // cosh(a + bi) = cosh(a)cos(b) + i sinh(a)sin(b)
    let ctx = fp_ctx(wp);
    let sa = crate::transcendental::sinh_real(&z.re, wp, limits, cancel, steps)?;
    let ca = crate::transcendental::cosh_real(&z.re, wp, limits, cancel, steps)?;
    let (sb, cb) = sin_cos_rad(&z.im, wp, limits, cancel, steps)?;
    let re = fp_mul(&ctx, &ca, &cb, limits)?;
    let im = fp_mul(&ctx, &sa, &sb, limits)?;
    Ok(ComplexBig::new(re, im).clean(wp))
}

pub(crate) fn c_tanh(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<ComplexBig, CalcError> {
    let s = c_sinh(z, wp, limits, cancel, steps)?;
    let c = c_cosh(z, wp, limits, cancel, steps)?;
    c_div(&s, &c, wp, limits)
}

pub(crate) fn c_asin(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<ComplexBig, CalcError> {
    // asin(z) = -i * ln(i*z + sqrt(1 - z^2))
    let i_unit = ComplexBig::new(DBig::ZERO, DBig::ONE);
    let neg_i = ComplexBig::new(DBig::ZERO, -DBig::ONE);
    let iz = c_mul(&i_unit, z, wp, limits)?;
    let z2 = c_mul(z, z, wp, limits)?;
    let one_minus_z2 = c_sub(&ComplexBig::real(DBig::ONE), &z2, wp, limits)?;
    let root = c_sqrt(&one_minus_z2, wp, limits, cancel, steps)?;
    let inside = c_add(&iz, &root, wp, limits)?;
    let l = c_ln(&inside, wp, limits, cancel, steps)?;
    c_mul(&neg_i, &l, wp, limits)
}

pub(crate) fn c_acos(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<ComplexBig, CalcError> {
    let ctx = fp_ctx(wp);
    let pi = pi_dbig(wp, limits, cancel, steps)?;
    let half_pi = fp_div(&ctx, &pi, &DBig::from(2), limits)?;
    let a = c_asin(z, wp, limits, cancel, steps)?;
    c_sub(&ComplexBig::real(half_pi), &a, wp, limits)
}

pub(crate) fn c_atan(
    z: &ComplexBig,
    wp: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<ComplexBig, CalcError> {
    // atan(z) = (i/2) * ln((1 - i*z) / (1 + i*z))
    let ctx = fp_ctx(wp);
    let half = fp_div(&ctx, &DBig::ONE, &DBig::from(2), limits)?;
    let i_unit = ComplexBig::new(DBig::ZERO, DBig::ONE);
    let half_i = ComplexBig::new(DBig::ZERO, half);
    let iz = c_mul(&i_unit, z, wp, limits)?;
    let num = c_sub(&ComplexBig::real(DBig::ONE), &iz, wp, limits)?;
    let den = c_add(&ComplexBig::real(DBig::ONE), &iz, wp, limits)?;
    let ratio = c_div(&num, &den, wp, limits)?;
    let l = c_ln(&ratio, wp, limits, cancel, steps)?;
    c_mul(&half_i, &l, wp, limits)
}
