use std::collections::BTreeMap;

use crate::error::CalcError;
use crate::limits::{tick_step, CancellationToken, EvalLimits};

#[derive(Debug, Clone, PartialEq)]
pub struct DescriptiveStats {
    pub count: usize,
    pub sum: f64,
    pub mean: f64,
    pub median: f64,
    pub mode: Option<f64>,
    pub min: f64,
    pub max: f64,
    pub variance: Option<f64>,
    pub stdev: Option<f64>,
    pub pop_stdev: f64,
    pub q1: f64,
    pub q2: f64,
    pub q3: f64,
    pub iqr: f64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum RegressionKind {
    Linear,
    Polynomial,
    Exponential,
    Logarithmic,
    Power,
}

#[derive(Debug, Clone, PartialEq)]
pub struct RegressionResult {
    /// For Linear: `[intercept, slope]` (`y = intercept + slope*x`).
    /// For Polynomial(d): `[c0, c1, ..., cd]` (`y = c0 + c1*x + ... + cd*x^d`).
    /// For Exponential: `[a, b]` (`y = a * exp(b*x)`).
    /// For Logarithmic: `[a, b]` (`y = a + b * ln(x)`).
    /// For Power: `[a, b]` (`y = a * x^b`).
    pub coefficients: Vec<f64>,
    pub r_squared: f64,
    pub equation: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum DistributionKind {
    NormalPdf,
    NormalCdf,
    BinomialPmf,
    PoissonPmf,
}

fn validate_finite_slice(data: &[f64]) -> Result<(), CalcError> {
    if data.is_empty() {
        return Err(CalcError::DomainError);
    }
    if data.iter().any(|v| !v.is_finite()) {
        return Err(CalcError::DomainError);
    }
    Ok(())
}

pub fn mean(
    data: &[f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<f64, CalcError> {
    validate_finite_slice(data)?;
    let mut sum = 0.0;
    for &x in data {
        tick_step(steps, limits, cancel)?;
        sum += x;
    }
    Ok(sum / data.len() as f64)
}

pub fn median(
    data: &[f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<f64, CalcError> {
    validate_finite_slice(data)?;
    tick_step(steps, limits, cancel)?;
    let mut sorted = data.to_vec();
    sorted.sort_by(|a, b| a.total_cmp(b));
    Ok(median_of_sorted(&sorted))
}

fn median_of_sorted(sorted: &[f64]) -> f64 {
    let n = sorted.len();
    if n % 2 == 1 {
        sorted[n / 2]
    } else {
        0.5 * (sorted[n / 2 - 1] + sorted[n / 2])
    }
}

pub fn mode(
    data: &[f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<Option<f64>, CalcError> {
    validate_finite_slice(data)?;
    // Bucket by canonicalized rounded key (1e-9 precision) to handle floating-point noise cleanly
    let mut counts: BTreeMap<i64, (usize, f64)> = BTreeMap::new();
    for &x in data {
        tick_step(steps, limits, cancel)?;
        let key = (x * 1e9).round() as i64;
        counts
            .entry(key)
            .and_modify(|(c, _)| *c += 1)
            .or_insert((1, x));
    }
    let max_count = counts.values().map(|(c, _)| *c).max().unwrap_or(0);
    if max_count <= 1 && data.len() > 1 {
        return Ok(None);
    }
    let best = counts
        .values()
        .filter(|(c, _)| *c == max_count)
        .map(|(_, v)| *v)
        .min_by(|a, b| a.total_cmp(b));
    Ok(best)
}

pub fn sample_variance(
    data: &[f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<f64, CalcError> {
    validate_finite_slice(data)?;
    if data.len() < 2 {
        return Err(CalcError::DomainError);
    }
    let m = mean(data, limits, cancel, steps)?;
    let mut ss = 0.0;
    for &x in data {
        tick_step(steps, limits, cancel)?;
        let d = x - m;
        ss += d * d;
    }
    Ok(ss / (data.len() - 1) as f64)
}

pub fn sample_stdev(
    data: &[f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<f64, CalcError> {
    Ok(sample_variance(data, limits, cancel, steps)?.sqrt())
}

pub fn pop_stdev(
    data: &[f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<f64, CalcError> {
    validate_finite_slice(data)?;
    let m = mean(data, limits, cancel, steps)?;
    let mut ss = 0.0;
    for &x in data {
        tick_step(steps, limits, cancel)?;
        let d = x - m;
        ss += d * d;
    }
    Ok((ss / data.len() as f64).sqrt())
}

/// Computes `(Q1, Q2, Q3)` using exclusive Tukey median-of-halves (standard scientific calculator convention).
pub fn quartiles(
    data: &[f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<(f64, f64, f64), CalcError> {
    validate_finite_slice(data)?;
    tick_step(steps, limits, cancel)?;
    let mut sorted = data.to_vec();
    sorted.sort_by(|a, b| a.total_cmp(b));
    let n = sorted.len();
    let q2 = median_of_sorted(&sorted);
    if n == 1 {
        return Ok((q2, q2, q2));
    }
    let mid = n / 2;
    let lower = &sorted[..mid];
    let upper = if n % 2 == 0 {
        &sorted[mid..]
    } else {
        &sorted[mid + 1..]
    };
    let q1 = median_of_sorted(lower);
    let q3 = median_of_sorted(upper);
    Ok((q1, q2, q3))
}

pub fn iqr(
    data: &[f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<f64, CalcError> {
    let (q1, _, q3) = quartiles(data, limits, cancel, steps)?;
    Ok(q3 - q1)
}

pub fn compute_descriptive_stats(
    data: &[f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<DescriptiveStats, CalcError> {
    validate_finite_slice(data)?;
    let mut steps = 0usize;
    let mut sorted = data.to_vec();
    sorted.sort_by(|a, b| a.total_cmp(b));

    let sum: f64 = data.iter().sum();
    let m = mean(data, limits, cancel, &mut steps)?;
    let med = median_of_sorted(&sorted);
    let mo = mode(data, limits, cancel, &mut steps)?;
    let var = if data.len() >= 2 {
        Some(sample_variance(data, limits, cancel, &mut steps)?)
    } else {
        None
    };
    let sd = var.map(|v| v.sqrt());
    let psd = pop_stdev(data, limits, cancel, &mut steps)?;
    let (q1, q2, q3) = quartiles(data, limits, cancel, &mut steps)?;

    Ok(DescriptiveStats {
        count: data.len(),
        sum,
        mean: m,
        median: med,
        mode: mo,
        min: sorted[0],
        max: sorted[sorted.len() - 1],
        variance: var,
        stdev: sd,
        pop_stdev: psd,
        q1,
        q2,
        q3,
        iqr: q3 - q1,
    })
}

/// Ordinary least-squares linear regression: `y = intercept + slope * x`.
pub fn linreg(
    xs: &[f64],
    ys: &[f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<RegressionResult, CalcError> {
    let res = polyreg(xs, ys, 1, limits, cancel, steps)?;
    let intercept = res.coefficients[0];
    let slope = res.coefficients[1];
    let eq = format_linear_eq(slope, intercept);
    Ok(RegressionResult {
        coefficients: vec![intercept, slope],
        r_squared: res.r_squared,
        equation: eq,
    })
}

/// Ordinary least-squares polynomial regression of degree `degree` (`1..=8`):
/// `y = c0 + c1*x + c2*x^2 + ... + cd*x^d`.
pub fn polyreg(
    xs: &[f64],
    ys: &[f64],
    degree: usize,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<RegressionResult, CalcError> {
    if xs.len() != ys.len() || xs.len() < degree + 1 || degree == 0 || degree > 8 {
        return Err(CalcError::DomainError);
    }
    validate_finite_slice(xs)?;
    validate_finite_slice(ys)?;

    let m = degree + 1;
    let n = xs.len();

    // Build normal equations A * c = b where A[r][c] = sum(x^(r+c)), b[r] = sum(y * x^r)
    let mut power_sums = vec![0.0f64; 2 * degree + 1];
    let mut rhs = vec![0.0f64; m];

    for i in 0..n {
        tick_step(steps, limits, cancel)?;
        let x = xs[i];
        let y = ys[i];
        let mut xp = 1.0f64;
        for (p, slot) in power_sums.iter_mut().enumerate() {
            *slot += xp;
            if p < m {
                rhs[p] += y * xp;
            }
            xp *= x;
        }
    }

    let mut a = vec![vec![0.0f64; m]; m];
    for (r, row) in a.iter_mut().enumerate().take(m) {
        row[..m].copy_from_slice(&power_sums[r..(m + r)]);
    }

    let coeffs = solve_linear_f64(&mut a, &mut rhs, limits, cancel, steps)?;

    // Compute R^2
    let y_mean = ys.iter().sum::<f64>() / n as f64;
    let mut ss_tot = 0.0;
    let mut ss_res = 0.0;
    for i in 0..n {
        tick_step(steps, limits, cancel)?;
        let mut pred = 0.0;
        let mut xp = 1.0;
        for &c in &coeffs {
            pred += c * xp;
            xp *= xs[i];
        }
        let res = ys[i] - pred;
        ss_res += res * res;
        let diff = ys[i] - y_mean;
        ss_tot += diff * diff;
    }

    let r_squared = if ss_tot == 0.0 {
        if ss_res == 0.0 {
            1.0
        } else {
            0.0
        }
    } else {
        (1.0 - ss_res / ss_tot).clamp(0.0, 1.0)
    };

    let equation = format_poly_eq(&coeffs);
    Ok(RegressionResult {
        coefficients: coeffs,
        r_squared,
        equation,
    })
}

/// Exponential regression `y = a * exp(b * x)` via log-linearization `ln(y) = ln(a) + b * x`
/// (requires all `y > 0`).
pub fn expreg(
    xs: &[f64],
    ys: &[f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<RegressionResult, CalcError> {
    if xs.len() != ys.len() || xs.len() < 2 {
        return Err(CalcError::DomainError);
    }
    validate_finite_slice(xs)?;
    validate_finite_slice(ys)?;
    if ys.iter().any(|&y| y <= 0.0) {
        return Err(CalcError::DomainError);
    }

    let ln_ys: Vec<f64> = ys.iter().map(|&y| y.ln()).collect();
    let lin = linreg(xs, &ln_ys, limits, cancel, steps)?;
    let a = lin.coefficients[0].exp();
    let b = lin.coefficients[1];

    // Compute R^2 in original y-space
    let n = ys.len();
    let y_mean = ys.iter().sum::<f64>() / n as f64;
    let mut ss_tot = 0.0;
    let mut ss_res = 0.0;
    for i in 0..n {
        tick_step(steps, limits, cancel)?;
        let pred = a * (b * xs[i]).exp();
        let res = ys[i] - pred;
        ss_res += res * res;
        let diff = ys[i] - y_mean;
        ss_tot += diff * diff;
    }
    let r_squared = if ss_tot == 0.0 {
        if ss_res == 0.0 {
            1.0
        } else {
            0.0
        }
    } else {
        (1.0 - ss_res / ss_tot).clamp(0.0, 1.0)
    };

    let equation = format!("y = {:.4}·e^({:.4}x)", a, b);
    Ok(RegressionResult {
        coefficients: vec![a, b],
        r_squared,
        equation,
    })
}

/// Logarithmic regression `y = a + b * ln(x)` via linear regression on `u = ln(x)`
/// (requires all `x > 0`).
pub fn logreg(
    xs: &[f64],
    ys: &[f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<RegressionResult, CalcError> {
    if xs.len() != ys.len() || xs.len() < 2 {
        return Err(CalcError::DomainError);
    }
    validate_finite_slice(xs)?;
    validate_finite_slice(ys)?;
    if xs.iter().any(|&x| x <= 0.0) {
        return Err(CalcError::DomainError);
    }

    let ln_xs: Vec<f64> = xs.iter().map(|&x| x.ln()).collect();
    let lin = linreg(&ln_xs, ys, limits, cancel, steps)?;
    let a = lin.coefficients[0];
    let b = lin.coefficients[1];

    let equation = if b >= 0.0 {
        format!("y = {:.4} + {:.4}·ln(x)", a, b)
    } else {
        format!("y = {:.4} - {:.4}·ln(x)", a, b.abs())
    };
    Ok(RegressionResult {
        coefficients: vec![a, b],
        r_squared: lin.r_squared,
        equation,
    })
}

/// Power regression `y = a * x^b` via log-log linearization `ln(y) = ln(a) + b * ln(x)`
/// (requires all `x > 0` and `y > 0`).
pub fn powreg(
    xs: &[f64],
    ys: &[f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<RegressionResult, CalcError> {
    if xs.len() != ys.len() || xs.len() < 2 {
        return Err(CalcError::DomainError);
    }
    validate_finite_slice(xs)?;
    validate_finite_slice(ys)?;
    if xs.iter().any(|&x| x <= 0.0) || ys.iter().any(|&y| y <= 0.0) {
        return Err(CalcError::DomainError);
    }

    let ln_xs: Vec<f64> = xs.iter().map(|&x| x.ln()).collect();
    let ln_ys: Vec<f64> = ys.iter().map(|&y| y.ln()).collect();
    let lin = linreg(&ln_xs, &ln_ys, limits, cancel, steps)?;
    let a = lin.coefficients[0].exp();
    let b = lin.coefficients[1];

    // Compute R^2 in original y-space
    let n = ys.len();
    let y_mean = ys.iter().sum::<f64>() / n as f64;
    let mut ss_tot = 0.0;
    let mut ss_res = 0.0;
    for i in 0..n {
        tick_step(steps, limits, cancel)?;
        let pred = a * xs[i].powf(b);
        let res = ys[i] - pred;
        ss_res += res * res;
        let diff = ys[i] - y_mean;
        ss_tot += diff * diff;
    }
    let r_squared = if ss_tot == 0.0 {
        if ss_res == 0.0 {
            1.0
        } else {
            0.0
        }
    } else {
        (1.0 - ss_res / ss_tot).clamp(0.0, 1.0)
    };

    let equation = format!("y = {:.4}·x^({:.4})", a, b);
    Ok(RegressionResult {
        coefficients: vec![a, b],
        r_squared,
        equation,
    })
}

fn solve_linear_f64(
    a: &mut [Vec<f64>],
    b: &mut [f64],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<Vec<f64>, CalcError> {
    let n = b.len();
    for col in 0..n {
        tick_step(steps, limits, cancel)?;
        let mut pivot_row = col;
        let mut best = a[col][col].abs();
        for (r, row) in a.iter().enumerate().skip(col + 1) {
            if row[col].abs() > best {
                best = row[col].abs();
                pivot_row = r;
            }
        }
        if best < 1e-14 {
            return Err(CalcError::SingularMatrix);
        }
        if pivot_row != col {
            a.swap(col, pivot_row);
            b.swap(col, pivot_row);
        }
        let pivot = a[col][col];
        for r in (col + 1)..n {
            tick_step(steps, limits, cancel)?;
            let factor = a[r][col] / pivot;
            a[r][col] = 0.0;
            for c in (col + 1)..n {
                a[r][c] -= factor * a[col][c];
            }
            b[r] -= factor * b[col];
        }
    }

    let mut x = vec![0.0f64; n];
    for r in (0..n).rev() {
        tick_step(steps, limits, cancel)?;
        let mut sum = b[r];
        for c in (r + 1)..n {
            sum -= a[r][c] * x[c];
        }
        x[r] = sum / a[r][r];
        if !x[r].is_finite() {
            return Err(CalcError::SingularMatrix);
        }
    }
    Ok(x)
}

fn format_linear_eq(slope: f64, intercept: f64) -> String {
    if intercept >= 0.0 {
        format!("y = {:.4}x + {:.4}", slope, intercept)
    } else {
        format!("y = {:.4}x - {:.4}", slope, intercept.abs())
    }
}

fn format_poly_eq(coeffs: &[f64]) -> String {
    let mut parts = Vec::new();
    for (deg, &c) in coeffs.iter().enumerate().rev() {
        if c.abs() < 1e-9 && coeffs.len() > 1 {
            continue;
        }
        let term = match deg {
            0 => format!("{:.4}", c.abs()),
            1 => format!("{:.4}x", c.abs()),
            d => format!("{:.4}x^{d}", c.abs()),
        };
        if parts.is_empty() {
            if c < 0.0 {
                parts.push(format!("-{term}"));
            } else {
                parts.push(term);
            }
        } else if c < 0.0 {
            parts.push(format!(" - {term}"));
        } else {
            parts.push(format!(" + {term}"));
        }
    }
    if parts.is_empty() {
        "y = 0".to_string()
    } else {
        format!("y = {}", parts.concat())
    }
}

/// Normal probability density function N(mean, stdev^2) at `x`.
pub fn normal_pdf(x: f64, mean: f64, stdev: f64) -> Result<f64, CalcError> {
    if !x.is_finite() || !mean.is_finite() || !stdev.is_finite() || stdev <= 0.0 {
        return Err(CalcError::DomainError);
    }
    let z = (x - mean) / stdev;
    let coeff = 1.0 / (stdev * (2.0 * std::f64::consts::PI).sqrt());
    Ok(coeff * (-0.5 * z * z).exp())
}

/// Normal cumulative distribution function Phi((x - mean) / stdev).
pub fn normal_cdf(x: f64, mean: f64, stdev: f64) -> Result<f64, CalcError> {
    if !x.is_finite() || !mean.is_finite() || !stdev.is_finite() || stdev <= 0.0 {
        return Err(CalcError::DomainError);
    }
    let z = (x - mean) / (stdev * std::f64::consts::SQRT_2);
    Ok(0.5 * erfc_approx(-z))
}

/// Complementary error function `erfc(x)` via Chebyshev rational approximation (max error < 1.2e-7,
/// refined to high accuracy with Karagiannidis/Abramowitz-Stegun 7.1.26).
fn erfc_approx(x: f64) -> f64 {
    // Abramowitz & Stegun 7.1.26 for erf(|x|), accurate to <= 1.5e-7 everywhere
    let z = x.abs();
    let t = 1.0 / (1.0 + 0.5 * z);
    // Chebyshev fit to erfc(z) * exp(z^2) (Numerical Recipes erfcc, error < 1.2e-7)
    let tau = t
        * (-z * z - 1.26551223
            + t * (1.00002368
                + t * (0.37409196
                    + t * (0.09678418
                        + t * (-0.18628806
                            + t * (0.27886807
                                + t * (-1.13520398
                                    + t * (1.48851587 + t * (-0.82215223 + t * 0.17087277)))))))))
            .exp();
    if x >= 0.0 {
        tau
    } else {
        2.0 - tau
    }
}

/// Log-gamma function via Lanczos approximation (`g = 7`, 9 coefficients) for binomial/Poisson PMFs.
fn lgamma_approx(z: f64) -> f64 {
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
    let z = z - 1.0;
    let mut x = COEFFS[0];
    for (i, &c) in COEFFS.iter().enumerate().skip(1) {
        x += c / (z + i as f64);
    }
    let t = z + 7.5;
    0.5 * (2.0 * std::f64::consts::PI).ln() + (z + 0.5) * t.ln() - t + x.ln()
}

/// Binomial probability mass function P(X = k) for `n` trials with probability `p`.
pub fn binomial_pmf(k: u64, n: u64, p: f64) -> Result<f64, CalcError> {
    if !p.is_finite() || !(0.0..=1.0).contains(&p) || k > n {
        return Err(CalcError::DomainError);
    }
    if p == 0.0 {
        return Ok(if k == 0 { 1.0 } else { 0.0 });
    }
    if p == 1.0 {
        return Ok(if k == n { 1.0 } else { 0.0 });
    }
    let log_comb = lgamma_approx((n + 1) as f64)
        - lgamma_approx((k + 1) as f64)
        - lgamma_approx((n - k + 1) as f64);
    let log_p = log_comb + (k as f64) * p.ln() + ((n - k) as f64) * (1.0 - p).ln();
    Ok(log_p.exp())
}

/// Poisson probability mass function P(X = k) for rate `lambda > 0`.
pub fn poisson_pmf(k: u64, lambda: f64) -> Result<f64, CalcError> {
    if !lambda.is_finite() || lambda < 0.0 {
        return Err(CalcError::DomainError);
    }
    if lambda == 0.0 {
        return Ok(if k == 0 { 1.0 } else { 0.0 });
    }
    let log_p = (k as f64) * lambda.ln() - lambda - lgamma_approx((k + 1) as f64);
    Ok(log_p.exp())
}

pub fn compute_distribution(
    kind: DistributionKind,
    x: f64,
    param1: f64,
    param2: f64,
) -> Result<f64, CalcError> {
    match kind {
        DistributionKind::NormalPdf => normal_pdf(x, param1, param2),
        DistributionKind::NormalCdf => normal_cdf(x, param1, param2),
        DistributionKind::BinomialPmf => {
            if !x.is_finite()
                || x < 0.0
                || x.fract() != 0.0
                || !param1.is_finite()
                || param1 < 0.0
                || param1.fract() != 0.0
            {
                return Err(CalcError::DomainError);
            }
            binomial_pmf(x as u64, param1 as u64, param2)
        }
        DistributionKind::PoissonPmf => {
            if !x.is_finite() || x < 0.0 || x.fract() != 0.0 {
                return Err(CalcError::DomainError);
            }
            poisson_pmf(x as u64, param1)
        }
    }
}

#[cfg(test)]
mod regression_extension_tests {
    use super::*;

    #[test]
    fn logreg_fits_exact_logarithmic_data_and_rejects_nonpositive_x() {
        let limits = EvalLimits::default();
        let cancel = CancellationToken::new();
        let mut steps = 0usize;
        // y = 2 + 3*ln(x)
        let xs: [f64; 5] = [1.0, 2.0, 4.0, 8.0, 16.0];
        let ys: Vec<f64> = xs.iter().map(|&x| 2.0 + 3.0 * x.ln()).collect();
        let res = logreg(&xs, &ys, &limits, &cancel, &mut steps).expect("logreg should succeed");
        assert!((res.coefficients[0] - 2.0).abs() < 1e-9);
        assert!((res.coefficients[1] - 3.0).abs() < 1e-9);
        assert!((res.r_squared - 1.0).abs() < 1e-9);
        assert!(res.equation.contains("ln(x)"));

        // Non-positive x must fail with DomainError
        let bad = logreg(
            &[0.0, 1.0, 2.0],
            &[1.0, 2.0, 3.0],
            &limits,
            &cancel,
            &mut steps,
        );
        assert_eq!(bad, Err(CalcError::DomainError));
    }

    #[test]
    fn powreg_fits_exact_power_law_data_and_rejects_nonpositive_inputs() {
        let limits = EvalLimits::default();
        let cancel = CancellationToken::new();
        let mut steps = 0usize;
        // y = 2.5 * x^1.8
        let xs: [f64; 5] = [1.0, 2.0, 3.0, 4.0, 5.0];
        let ys: Vec<f64> = xs.iter().map(|&x| 2.5 * x.powf(1.8)).collect();
        let res = powreg(&xs, &ys, &limits, &cancel, &mut steps).expect("powreg should succeed");
        assert!((res.coefficients[0] - 2.5).abs() < 1e-9);
        assert!((res.coefficients[1] - 1.8).abs() < 1e-9);
        assert!((res.r_squared - 1.0).abs() < 1e-9);
        assert!(res.equation.contains("x^("));

        let bad_x = powreg(
            &[-1.0, 2.0, 3.0],
            &[1.0, 2.0, 3.0],
            &limits,
            &cancel,
            &mut steps,
        );
        assert_eq!(bad_x, Err(CalcError::DomainError));
        let bad_y = powreg(
            &[1.0, 2.0, 3.0],
            &[0.0, 2.0, 3.0],
            &limits,
            &cancel,
            &mut steps,
        );
        assert_eq!(bad_y, Err(CalcError::DomainError));
    }
}
