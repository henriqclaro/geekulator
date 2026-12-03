use std::str::FromStr;

use dashu_float::DBig;

use crate::error::CalcError;
use crate::limits::{tick_step, CancellationToken, EvalLimits};
use crate::value::{format_engineering_dbig, format_scientific_dbig};

/// Formats a scalar decimal string into scientific notation (`a.bcde+N`).
/// Returns `None` if the input is not a valid finite scalar.
pub fn format_scientific_str(input: &str, display_precision: usize) -> Option<String> {
    let trimmed = input.trim();
    if trimmed.is_empty() {
        return None;
    }
    let dbig = DBig::from_str(trimmed).ok()?;
    Some(format_scientific_dbig(dbig, display_precision))
}

/// Formats a scalar decimal string into engineering notation (`a.bcde+3k`, exponent multiple of 3).
/// Returns `None` if the input is not a valid finite scalar.
pub fn format_engineering_str(input: &str, display_precision: usize) -> Option<String> {
    let trimmed = input.trim();
    if trimmed.is_empty() {
        return None;
    }
    let dbig = DBig::from_str(trimmed).ok()?;
    Some(format_engineering_dbig(dbig, display_precision))
}

/// Computes bounded prime factorization of an integer string (`<= 10^15` for instant UI responsiveness).
/// Returns `None` if the input is not an integer `>= 2` or exceeds the safe trial-division bound.
pub fn prime_factorize_str(
    input: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Option<String>, CalcError> {
    let trimmed = input.trim();
    let Ok(n_signed) = trimmed.parse::<i128>() else {
        return Ok(None);
    };
    let is_neg = n_signed < 0;
    let mut n = n_signed.unsigned_abs();
    if !(2..=1_000_000_000_000_000u128).contains(&n) {
        return Ok(None);
    }

    let mut steps = 0usize;
    let mut factors: Vec<(u128, u32)> = Vec::new();

    let mut count2 = 0u32;
    while n % 2 == 0 {
        tick_step(&mut steps, limits, cancel)?;
        n /= 2;
        count2 += 1;
    }
    if count2 > 0 {
        factors.push((2, count2));
    }

    let mut d = 3u128;
    while d * d <= n {
        if d % 1024 == 1 {
            tick_step(&mut steps, limits, cancel)?;
        }
        let mut count = 0u32;
        while n % d == 0 {
            n /= d;
            count += 1;
        }
        if count > 0 {
            factors.push((d, count));
        }
        d += 2;
    }

    if n > 1 {
        factors.push((n, 1));
    }

    let parts: Vec<String> = factors
        .into_iter()
        .map(|(p, exp)| {
            if exp == 1 {
                p.to_string()
            } else {
                format!("{p}^{exp}")
            }
        })
        .collect();

    let body = parts.join(" × ");
    if is_neg {
        Ok(Some(format!("-({body})")))
    } else {
        Ok(Some(body))
    }
}
