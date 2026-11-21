use dashu_float::DBig;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum AngleMode {
    #[default]
    Radians,
    Degrees,
    Gradians,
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
        variables: Vec<String>,
    },
    Matrix {
        rows: usize,
        cols: usize,
        cells: Vec<String>,
    },
}

pub trait ExtensionDomain: Send + Sync {
    fn kind(&self) -> DomainKind;

    fn format_override(&self, value: &EvalValue) -> Option<String> {
        let _ = value;
        None
    }
}

#[derive(Debug, Clone, Copy, Default)]
pub struct StandardDomain;

impl ExtensionDomain for StandardDomain {
    fn kind(&self) -> DomainKind {
        DomainKind::Standard
    }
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
