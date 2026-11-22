use serde::{Deserialize, Serialize};

/// 9-component physical dimension exponent vector:
/// `[Length, Mass, Time, ElectricCurrent, Temperature, AmountOfSubstance, LuminousIntensity, Angle, Information]`
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Default, Serialize, Deserialize)]
pub struct Dimension {
    pub exps: [i8; 9],
}

impl Dimension {
    pub const DIMENSIONLESS: Self = Self { exps: [0; 9] };
    pub const LENGTH: Self = Self::base(0);
    pub const MASS: Self = Self::base(1);
    pub const TIME: Self = Self::base(2);
    pub const CURRENT: Self = Self::base(3);
    pub const TEMPERATURE: Self = Self::base(4);
    pub const AMOUNT: Self = Self::base(5);
    pub const LUMINOSITY: Self = Self::base(6);
    pub const ANGLE: Self = Self::base(7);
    pub const INFORMATION: Self = Self::base(8);

    pub const AREA: Self = Self {
        exps: [2, 0, 0, 0, 0, 0, 0, 0, 0],
    };
    pub const VOLUME: Self = Self {
        exps: [3, 0, 0, 0, 0, 0, 0, 0, 0],
    };
    pub const VELOCITY: Self = Self {
        exps: [1, 0, -1, 0, 0, 0, 0, 0, 0],
    };
    pub const ACCELERATION: Self = Self {
        exps: [1, 0, -2, 0, 0, 0, 0, 0, 0],
    };
    pub const FREQUENCY: Self = Self {
        exps: [0, 0, -1, 0, 0, 0, 0, 0, 0],
    };
    pub const FORCE: Self = Self {
        exps: [1, 1, -2, 0, 0, 0, 0, 0, 0],
    };
    pub const ENERGY: Self = Self {
        exps: [2, 1, -2, 0, 0, 0, 0, 0, 0],
    };
    pub const POWER: Self = Self {
        exps: [2, 1, -3, 0, 0, 0, 0, 0, 0],
    };
    pub const PRESSURE: Self = Self {
        exps: [-1, 1, -2, 0, 0, 0, 0, 0, 0],
    };
    pub const CHARGE: Self = Self {
        exps: [0, 0, 1, 1, 0, 0, 0, 0, 0],
    };
    pub const VOLTAGE: Self = Self {
        exps: [2, 1, -3, -1, 0, 0, 0, 0, 0],
    };
    pub const RESISTANCE: Self = Self {
        exps: [2, 1, -3, -2, 0, 0, 0, 0, 0],
    };
    pub const CAPACITANCE: Self = Self {
        exps: [-2, -1, 4, 2, 0, 0, 0, 0, 0],
    };
    pub const MAGNETIC_FLUX: Self = Self {
        exps: [2, 1, -2, -1, 0, 0, 0, 0, 0],
    };
    pub const MAGNETIC_FIELD: Self = Self {
        exps: [0, 1, -2, -1, 0, 0, 0, 0, 0],
    };
    pub const INDUCTANCE: Self = Self {
        exps: [2, 1, -2, -2, 0, 0, 0, 0, 0],
    };
    pub const DATA_RATE: Self = Self {
        exps: [0, 0, -1, 0, 0, 0, 0, 0, 1],
    };

    const fn base(idx: usize) -> Self {
        let mut exps = [0i8; 9];
        exps[idx] = 1;
        Self { exps }
    }

    pub fn is_dimensionless(&self) -> bool {
        self.exps == [0; 9]
    }

    pub fn checked_mul(self, rhs: Self) -> Option<Self> {
        let mut out = [0i8; 9];
        for i in 0..9 {
            out[i] = self.exps[i].checked_add(rhs.exps[i])?;
        }
        Some(Self { exps: out })
    }

    pub fn checked_div(self, rhs: Self) -> Option<Self> {
        let mut out = [0i8; 9];
        for i in 0..9 {
            out[i] = self.exps[i].checked_sub(rhs.exps[i])?;
        }
        Some(Self { exps: out })
    }

    pub fn pow_int(self, exp: i32) -> Option<Self> {
        let mut out = [0i8; 9];
        for i in 0..9 {
            let v = (self.exps[i] as i32).checked_mul(exp)?;
            out[i] = i8::try_from(v).ok()?;
        }
        Some(Self { exps: out })
    }

    pub fn root_int(self, n: i32) -> Option<Self> {
        if n == 0 {
            return None;
        }
        let mut out = [0i8; 9];
        for i in 0..9 {
            let v = self.exps[i] as i32;
            if v % n != 0 {
                return None;
            }
            out[i] = i8::try_from(v / n).ok()?;
        }
        Some(Self { exps: out })
    }

    /// Formats the canonical SI unit symbol, auto-simplifying standard derived SI units.
    pub fn format_si_unit(&self) -> String {
        if self.is_dimensionless() {
            return String::new();
        }
        match *self {
            Self::FORCE => return "N".to_string(),
            Self::ENERGY => return "J".to_string(),
            Self::POWER => return "W".to_string(),
            Self::PRESSURE => return "Pa".to_string(),
            Self::FREQUENCY => return "Hz".to_string(),
            Self::CHARGE => return "C".to_string(),
            Self::VOLTAGE => return "V".to_string(),
            Self::RESISTANCE => return "Ω".to_string(),
            Self::CAPACITANCE => return "F".to_string(),
            Self::MAGNETIC_FLUX => return "Wb".to_string(),
            Self::MAGNETIC_FIELD => return "T".to_string(),
            Self::INDUCTANCE => return "H".to_string(),
            Self::VELOCITY => return "m/s".to_string(),
            Self::ACCELERATION => return "m/s^2".to_string(),
            Self::LENGTH => return "m".to_string(),
            Self::MASS => return "kg".to_string(),
            Self::TIME => return "s".to_string(),
            Self::CURRENT => return "A".to_string(),
            Self::TEMPERATURE => return "K".to_string(),
            Self::AMOUNT => return "mol".to_string(),
            Self::LUMINOSITY => return "cd".to_string(),
            Self::ANGLE => return "rad".to_string(),
            Self::INFORMATION => return "bit".to_string(),
            _ => {}
        }

        const SYMBOLS: [&str; 9] = ["m", "kg", "s", "A", "K", "mol", "cd", "rad", "bit"];
        format_exponent_vector(&self.exps, &SYMBOLS)
    }

    /// Compact dimension signature for structured `DimensionMismatch` errors (language-invariant).
    pub fn format_dim_signature(&self) -> String {
        if self.is_dimensionless() {
            return "1".to_string();
        }
        const TAGS: [&str; 9] = ["L", "M", "T", "I", "Θ", "N", "J", "Ang", "Info"];
        format_exponent_vector(&self.exps, &TAGS)
    }
}

fn format_exponent_vector(exps: &[i8; 9], symbols: &[&str; 9]) -> String {
    let mut num = Vec::new();
    let mut den = Vec::new();
    for i in 0..9 {
        let e = exps[i];
        if e > 0 {
            if e == 1 {
                num.push(symbols[i].to_string());
            } else {
                num.push(format!("{}^{}", symbols[i], e));
            }
        } else if e < 0 {
            let ae = -e;
            if ae == 1 {
                den.push(symbols[i].to_string());
            } else {
                den.push(format!("{}^{}", symbols[i], ae));
            }
        }
    }

    let num_str = if num.is_empty() {
        "1".to_string()
    } else {
        num.join("*")
    };

    if den.is_empty() {
        num_str
    } else if den.len() == 1 {
        format!("{num_str}/{}", den[0])
    } else {
        format!("{num_str}/({})", den.join("*"))
    }
}
