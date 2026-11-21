use dashu_float::DBig;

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
