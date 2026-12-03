use dashu_float::DBig;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum AngleMode {
    #[default]
    Radians,
    Degrees,
    Gradians,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum PercentageMode {
    /// Standard calculator relative semantics: `A + B%` -> `A + A * (B / 100)`.
    #[default]
    Relative,
    /// Pure literal numeric semantics: `B%` -> `B / 100`, so `9 + 5%` -> `9.05`.
    Literal,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum DomainKind {
    Standard,
    Programmer,
    Financial,
}

#[non_exhaustive]
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum EvalValue {
    Scalar {
        formatted: String,
        exact_rational: Option<(String, String)>,
    },
    Complex {
        re: String,
        im: String,
        formatted_rect: String,
        formatted_polar: String,
        magnitude: String,
        angle: String,
    },
    Quantity {
        value: String,
        unit: String,
        formatted: String,
        dimension: String,
        compatible_units: Vec<String>,
    },
    Symbolic {
        expression: String,
        pretty: String,
        plottable_expression: String,
        variables: Vec<String>,
    },
    Matrix {
        rows: usize,
        cols: usize,
        cells: Vec<String>,
    },
    Boolean(bool),
}

pub(crate) fn format_dbig(dbig: DBig, display_precision: usize) -> String {
    if dbig.repr().significand().is_zero() {
        return "0".to_string();
    }

    let prec = display_precision.max(1);
    let rounded = if dbig.digits() > prec {
        dbig.with_precision(prec).value()
    } else {
        dbig
    };

    if rounded.repr().significand().is_zero() {
        return "0".to_string();
    }

    let digits = rounded.digits();
    let exp = rounded.repr().exponent();
    let msd = exp.saturating_add(
        isize::try_from(digits)
            .unwrap_or(isize::MAX)
            .saturating_sub(1),
    );

    let plain_len = if exp >= 0 {
        digits.saturating_add(exp as usize)
    } else if msd >= 0 {
        digits.saturating_add(1)
    } else {
        2usize.saturating_add(exp.unsigned_abs())
    };

    let raw = if plain_len > prec.saturating_add(8) {
        format!("{rounded:e}")
    } else {
        rounded.to_string()
    };

    canonicalize_formatted(&raw)
}

pub(crate) fn format_scientific_dbig(dbig: DBig, display_precision: usize) -> String {
    if dbig.repr().significand().is_zero() {
        return "0".to_string();
    }
    let prec = display_precision.max(1);
    let rounded = if dbig.digits() > prec {
        dbig.with_precision(prec).value()
    } else {
        dbig
    };
    if rounded.repr().significand().is_zero() {
        return "0".to_string();
    }
    let raw = format!("{rounded:e}");
    canonicalize_formatted(&raw)
}

pub(crate) fn format_engineering_dbig(dbig: DBig, display_precision: usize) -> String {
    if dbig.repr().significand().is_zero() {
        return "0".to_string();
    }
    let sci = format_scientific_dbig(dbig, display_precision);
    if sci == "0" {
        return sci;
    }
    let (neg, unsigned) = match sci.strip_prefix('-') {
        Some(rest) => (true, rest),
        None => (false, sci.as_str()),
    };
    let (mantissa, exp_str) = match unsigned.split_once('e') {
        Some((m, e)) => (m, e),
        None => return sci,
    };
    let Ok(exp) = exp_str.parse::<i64>() else {
        return sci;
    };
    let eng_exp = exp.div_euclid(3) * 3;
    let shift = exp.rem_euclid(3) as usize; // 0, 1, or 2

    let digits: String = mantissa.chars().filter(|c| c.is_ascii_digit()).collect();
    if digits.is_empty() {
        return sci;
    }
    let int_len = shift + 1;
    let mut formatted_mantissa = if digits.len() <= int_len {
        let mut s = digits;
        for _ in 0..(int_len - s.len()) {
            s.push('0');
        }
        s
    } else {
        let (int_part, frac_part) = digits.split_at(int_len);
        let frac_trimmed = frac_part.trim_end_matches('0');
        if frac_trimmed.is_empty() {
            int_part.to_string()
        } else {
            format!("{int_part}.{frac_trimmed}")
        }
    };
    if neg {
        formatted_mantissa.insert(0, '-');
    }
    format!("{formatted_mantissa}e{eng_exp}")
}

pub(crate) fn format_complex_rect(re_str: &str, im_str: &str) -> String {
    let re_zero = re_str == "0";
    let im_zero = im_str == "0";
    if im_zero {
        return re_str.to_string();
    }

    let (im_neg, im_abs) = match im_str.strip_prefix('-') {
        Some(rest) => (true, rest),
        None => (false, im_str),
    };

    let im_term = if im_abs == "1" {
        "i".to_string()
    } else {
        format!("{im_abs}i")
    };

    if re_zero {
        if im_neg {
            format!("-{im_term}")
        } else {
            im_term
        }
    } else if im_neg {
        format!("{re_str} - {im_term}")
    } else {
        format!("{re_str} + {im_term}")
    }
}

pub(crate) fn format_complex_polar(mag_str: &str, angle_str: &str, mode: AngleMode) -> String {
    let suffix = match mode {
        AngleMode::Radians => " rad",
        AngleMode::Degrees => "°",
        AngleMode::Gradians => " grad",
    };
    format!("{mag_str} ∠ {angle_str}{suffix}")
}

fn canonicalize_formatted(raw: &str) -> String {
    let trimmed = if let Some((mantissa, exp_part)) = raw.split_once('e') {
        let clean_mantissa = strip_trailing_decimal_zeros(mantissa);
        format!("{clean_mantissa}e{exp_part}")
    } else {
        strip_trailing_decimal_zeros(raw).to_string()
    };

    if trimmed == "-0" {
        "0".to_string()
    } else {
        trimmed
    }
}

fn strip_trailing_decimal_zeros(s: &str) -> &str {
    if s.contains('.') {
        s.trim_end_matches('0').trim_end_matches('.')
    } else {
        s
    }
}
