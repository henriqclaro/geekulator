use std::str::FromStr;

use dashu_float::DBig;
use dashu_int::IBig;
use dashu_ratio::RBig;

use crate::units::dimension::Dimension;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AffineTemp {
    Celsius,
    Fahrenheit,
}

#[derive(Debug, Clone)]
pub struct UnitDef {
    pub symbol: String,
    pub dim: Dimension,
    /// Exact rational scale factor to SI base units (when available).
    pub scale_exact: Option<RBig>,
    /// Approximate scale factor to SI base units (e.g., for `deg` = pi/180).
    pub scale_pi_ratio: Option<RBig>,
    pub affine_temp: Option<AffineTemp>,
}

#[derive(Debug, Clone)]
pub struct PhysicalConstant {
    pub symbol: &'static str,
    pub value_str: &'static str,
    pub dim: Dimension,
    /// If true, multiply value by `1 / (2*pi)` (used for `hbar`).
    pub divide_by_two_pi: bool,
    /// True only for constants exact by SI definition (`c`, `h`, `k_B`, `N_A`, `q_e`, `g_0`, `I_0`).
    /// Experimental / measured constants (`G`, `eps_0`, `mu_0`, `k_0`, `R_gas`, `sigma_sb`) must
    /// stay approximate so formulas like fine-structure constant never produce "false exact" ratios.
    pub is_exact: bool,
}

fn exact_unit(symbol: impl Into<String>, dim: Dimension, numer: i128, denom: u128) -> UnitDef {
    UnitDef {
        symbol: symbol.into(),
        dim,
        scale_exact: Some(RBig::from_parts(IBig::from(numer), denom.into())),
        scale_pi_ratio: None,
        affine_temp: None,
    }
}

fn exact_unit_str(symbol: impl Into<String>, dim: Dimension, decimal_str: &str) -> UnitDef {
    let db = DBig::from_str(decimal_str).expect("valid constant decimal");
    let rb = RBig::try_from(db).expect("finite decimal to RBig");
    UnitDef {
        symbol: symbol.into(),
        dim,
        scale_exact: Some(rb),
        scale_pi_ratio: None,
        affine_temp: None,
    }
}

fn pi_unit(symbol: impl Into<String>, dim: Dimension, numer: i128, denom: u128) -> UnitDef {
    UnitDef {
        symbol: symbol.into(),
        dim,
        scale_exact: None,
        scale_pi_ratio: Some(RBig::from_parts(IBig::from(numer), denom.into())),
        affine_temp: None,
    }
}

/// Looks up built-in physical constants (`c`, `G`, `h`, `hbar`, `k_B`, `N_A`, `q_e`/`e_0`, `eps_0`, `mu_0`).
/// Note: `e` remains Euler's number (`2.71828...`) so `e^(i*pi) + 1 == 0` stays unambiguous.
pub fn lookup_physical_constant(name: &str) -> Option<PhysicalConstant> {
    match name {
        "c" => Some(PhysicalConstant {
            symbol: "c",
            value_str: "299792458",
            dim: Dimension::VELOCITY,
            divide_by_two_pi: false,
            is_exact: true,
        }),
        "G" => Some(PhysicalConstant {
            symbol: "G",
            value_str: "6.67430e-11",
            dim: Dimension {
                exps: [3, -1, -2, 0, 0, 0, 0, 0, 0],
            },
            divide_by_two_pi: false,
            is_exact: false,
        }),
        "h" | "h_planck" => Some(PhysicalConstant {
            symbol: "h",
            value_str: "6.62607015e-34",
            dim: Dimension {
                exps: [2, 1, -1, 0, 0, 0, 0, 0, 0],
            },
            divide_by_two_pi: false,
            is_exact: true,
        }),
        "hbar" | "\u{0127}" => Some(PhysicalConstant {
            symbol: "ħ",
            value_str: "6.62607015e-34",
            dim: Dimension {
                exps: [2, 1, -1, 0, 0, 0, 0, 0, 0],
            },
            divide_by_two_pi: true,
            is_exact: false,
        }),
        "k_B" => Some(PhysicalConstant {
            symbol: "k_B",
            value_str: "1.380649e-23",
            dim: Dimension {
                exps: [2, 1, -2, 0, -1, 0, 0, 0, 0],
            },
            divide_by_two_pi: false,
            is_exact: true,
        }),
        "N_A" => Some(PhysicalConstant {
            symbol: "N_A",
            value_str: "6.02214076e23",
            dim: Dimension {
                exps: [0, 0, 0, 0, 0, -1, 0, 0, 0],
            },
            divide_by_two_pi: false,
            is_exact: true,
        }),
        "q_e" | "e_0" => Some(PhysicalConstant {
            symbol: "q_e",
            value_str: "1.602176634e-19",
            dim: Dimension::CHARGE,
            divide_by_two_pi: false,
            is_exact: true,
        }),
        "eps_0" => Some(PhysicalConstant {
            symbol: "eps_0",
            value_str: "8.8541878128e-12",
            dim: Dimension {
                exps: [-3, -1, 4, 2, 0, 0, 0, 0, 0],
            },
            divide_by_two_pi: false,
            is_exact: false,
        }),
        "mu_0" => Some(PhysicalConstant {
            symbol: "mu_0",
            value_str: "1.25663706212e-6",
            dim: Dimension {
                exps: [1, 1, -2, -2, 0, 0, 0, 0, 0],
            },
            divide_by_two_pi: false,
            is_exact: false,
        }),
        "g_0" => Some(PhysicalConstant {
            symbol: "g_0",
            value_str: "9.80665",
            dim: Dimension::ACCELERATION,
            divide_by_two_pi: false,
            is_exact: true,
        }),
        "k_0" => Some(PhysicalConstant {
            symbol: "k_0",
            value_str: "8.9875517923e9",
            dim: Dimension {
                exps: [3, 1, -4, -2, 0, 0, 0, 0, 0],
            },
            divide_by_two_pi: false,
            is_exact: false,
        }),
        "R_gas" => Some(PhysicalConstant {
            symbol: "R_gas",
            value_str: "8.314462618",
            dim: Dimension {
                exps: [2, 1, -2, 0, -1, -1, 0, 0, 0],
            },
            divide_by_two_pi: false,
            is_exact: false,
        }),
        "sigma_sb" => Some(PhysicalConstant {
            symbol: "sigma_sb",
            value_str: "5.670374419e-8",
            dim: Dimension {
                exps: [0, 1, -3, 0, -4, 0, 0, 0, 0],
            },
            divide_by_two_pi: false,
            is_exact: false,
        }),
        "I_0" => Some(PhysicalConstant {
            symbol: "I_0",
            value_str: "1e-12",
            dim: Dimension {
                exps: [0, 1, -3, 0, 0, 0, 0, 0, 0],
            },
            divide_by_two_pi: false,
            is_exact: true,
        }),
        _ => None,
    }
}

/// Resolves a unit symbol (including SI metric prefixes and IEC binary prefixes).
pub fn lookup_unit(name: &str) -> Option<UnitDef> {
    if let Some(u) = lookup_exact_unprefixed(name) {
        return Some(u);
    }

    // IEC binary prefixes for information units (`KiB`, `MiB`, `GiB`, `TiB`, `PiB`, `EiB`, `Kib`, ...)
    const IEC_PREFIXES: [(&str, u32); 6] = [
        ("Ki", 10),
        ("Mi", 20),
        ("Gi", 30),
        ("Ti", 40),
        ("Pi", 50),
        ("Ei", 60),
    ];
    for (prefix, shift) in IEC_PREFIXES {
        if let Some(base) = name.strip_prefix(prefix) {
            if let Some(mut base_unit) = lookup_iec_prefixable_base(base) {
                let factor = RBig::from(1u128 << shift);
                base_unit.scale_exact = base_unit.scale_exact.map(|s| s * factor);
                base_unit.symbol = name.to_string();
                return Some(base_unit);
            }
        }
    }

    // SI metric prefixes (complete official SI 2022 set: 10^-30 quecto .. 10^30 quetta)
    const SI_PREFIXES: [(&str, i32); 27] = [
        ("da", 1),
        ("q", -30),
        ("r", -27),
        ("y", -24),
        ("z", -21),
        ("a", -18),
        ("f", -15),
        ("p", -12),
        ("n", -9),
        ("u", -6),
        ("\u{00B5}", -6), // micro µ
        ("\u{03BC}", -6), // greek mu μ
        ("m", -3),
        ("c", -2),
        ("d", -1),
        ("h", 2),
        ("k", 3),
        ("K", 3),
        ("M", 6),
        ("G", 9),
        ("T", 12),
        ("P", 15),
        ("E", 18),
        ("Z", 21),
        ("Y", 24),
        ("R", 27),
        ("Q", 30),
    ];
    for (prefix, exp10) in SI_PREFIXES {
        if let Some(base) = name.strip_prefix(prefix) {
            if base.is_empty() {
                continue;
            }
            if let Some(mut base_unit) = lookup_si_prefixable_base(base) {
                let factor = pow10_rbig(exp10);
                base_unit.scale_exact = base_unit.scale_exact.map(|s| s * factor);
                base_unit.symbol = name.to_string();
                return Some(base_unit);
            }
        }
    }

    None
}

fn pow10_rbig(exp10: i32) -> RBig {
    if exp10 >= 0 {
        let p = IBig::from(10u8).pow(exp10 as usize);
        RBig::from(p)
    } else {
        let p = IBig::from(10u8).pow((-exp10) as usize);
        RBig::from_parts(IBig::ONE, p.into_parts().1)
    }
}

fn lookup_exact_unprefixed(name: &str) -> Option<UnitDef> {
    match name {
        // Length
        "m" => Some(exact_unit("m", Dimension::LENGTH, 1, 1)),
        "inch" | "inches" => Some(exact_unit_str("inch", Dimension::LENGTH, "0.0254")),
        "ft" => Some(exact_unit_str("ft", Dimension::LENGTH, "0.3048")),
        "yd" => Some(exact_unit_str("yd", Dimension::LENGTH, "0.9144")),
        "mi" => Some(exact_unit_str("mi", Dimension::LENGTH, "1609.344")),
        "nmi" => Some(exact_unit("nmi", Dimension::LENGTH, 1852, 1)),
        "au" => Some(exact_unit("au", Dimension::LENGTH, 149_597_870_700, 1)),
        "ly" => Some(exact_unit(
            "ly",
            Dimension::LENGTH,
            9_460_730_472_580_800,
            1,
        )),
        "pc" => Some(exact_unit(
            "pc",
            Dimension::LENGTH,
            30_856_775_814_913_673,
            1,
        )),
        "\u{00C5}" | "angstrom" => Some(exact_unit_str("Å", Dimension::LENGTH, "1e-10")),

        // Mass (base SI is kg, so gram is 1/1000 kg)
        "g" => Some(exact_unit("g", Dimension::MASS, 1, 1000)),
        "t" | "tonne" => Some(exact_unit("t", Dimension::MASS, 1000, 1)),
        "lb" => Some(exact_unit_str("lb", Dimension::MASS, "0.45359237")),
        "oz" => Some(exact_unit_str("oz", Dimension::MASS, "0.028349523125")),
        "st" => Some(exact_unit_str("st", Dimension::MASS, "6.35029318")),
        "u" | "Da" => Some(exact_unit_str("u", Dimension::MASS, "1.66053906660e-27")),

        // Time
        "s" | "sec" => Some(exact_unit("s", Dimension::TIME, 1, 1)),
        "min" => Some(exact_unit("min", Dimension::TIME, 60, 1)),
        "h" | "hr" => Some(exact_unit("h", Dimension::TIME, 3600, 1)),
        "d" | "day" | "days" => Some(exact_unit("d", Dimension::TIME, 86400, 1)),
        "wk" => Some(exact_unit("wk", Dimension::TIME, 604800, 1)),
        "yr" => Some(exact_unit("yr", Dimension::TIME, 31_557_600, 1)),

        // Velocity shortcuts
        "mph" => Some(exact_unit("mph", Dimension::VELOCITY, 1_609_344, 3_600_000)),
        "kph" | "kmh" => Some(exact_unit("km/h", Dimension::VELOCITY, 1000, 3600)),
        "knot" | "knots" | "kn" => Some(exact_unit("knots", Dimension::VELOCITY, 1852, 3600)),
        "Mach" | "mach" => Some(exact_unit_str("Mach", Dimension::VELOCITY, "340.29")),

        // Area & Volume
        "ha" => Some(exact_unit("ha", Dimension::AREA, 10_000, 1)),
        "ac" | "acre" => Some(exact_unit_str("ac", Dimension::AREA, "4046.8564224")),
        "L" | "l" => Some(exact_unit("L", Dimension::VOLUME, 1, 1000)),
        "tsp" => Some(exact_unit_str(
            "tsp",
            Dimension::VOLUME,
            "0.00000492892159375",
        )),
        "tbsp" => Some(exact_unit_str(
            "tbsp",
            Dimension::VOLUME,
            "0.00001478676478125",
        )),
        "fl_oz" => Some(exact_unit_str(
            "fl oz",
            Dimension::VOLUME,
            "0.0000295735295625",
        )),
        "cup" => Some(exact_unit_str("cup", Dimension::VOLUME, "0.0002365882365")),
        "pt" => Some(exact_unit_str("pt", Dimension::VOLUME, "0.000473176473")),
        "qt" => Some(exact_unit_str("qt", Dimension::VOLUME, "0.000946352946")),
        "gal" => Some(exact_unit_str("gal", Dimension::VOLUME, "0.003785411784")),
        "gal_uk" => Some(exact_unit_str("gal (UK)", Dimension::VOLUME, "0.00454609")),

        // Force, Energy, Power, Pressure, Frequency
        "N" => Some(exact_unit("N", Dimension::FORCE, 1, 1)),
        "dyn" => Some(exact_unit("dyn", Dimension::FORCE, 1, 100_000)),
        "lbf" => Some(exact_unit_str("lbf", Dimension::FORCE, "4.4482216152605")),
        "kgf" => Some(exact_unit_str("kgf", Dimension::FORCE, "9.80665")),
        "J" => Some(exact_unit("J", Dimension::ENERGY, 1, 1)),
        "cal" => Some(exact_unit_str("cal", Dimension::ENERGY, "4.184")),
        "kcal" => Some(exact_unit("kcal", Dimension::ENERGY, 4184, 1)),
        "Wh" => Some(exact_unit("Wh", Dimension::ENERGY, 3600, 1)),
        "kWh" => Some(exact_unit("kWh", Dimension::ENERGY, 3_600_000, 1)),
        "eV" => Some(exact_unit_str("eV", Dimension::ENERGY, "1.602176634e-19")),
        "BTU" => Some(exact_unit_str("BTU", Dimension::ENERGY, "1055.05585262")),
        "ft_lbf" => Some(exact_unit_str(
            "ft·lbf",
            Dimension::ENERGY,
            "1.3558179483314004",
        )),
        "W" => Some(exact_unit("W", Dimension::POWER, 1, 1)),
        "hp" => Some(exact_unit_str("hp", Dimension::POWER, "745.69987158227022")),
        "hp_m" => Some(exact_unit_str("hp (metric)", Dimension::POWER, "735.49875")),
        "Pa" => Some(exact_unit("Pa", Dimension::PRESSURE, 1, 1)),
        "bar" => Some(exact_unit("bar", Dimension::PRESSURE, 100_000, 1)),
        "atm" => Some(exact_unit("atm", Dimension::PRESSURE, 101_325, 1)),
        "psi" => Some(exact_unit_str(
            "psi",
            Dimension::PRESSURE,
            "6894.757293168361",
        )),
        "Torr" | "torr" | "mmHg" => Some(exact_unit("Torr", Dimension::PRESSURE, 101_325, 760)),
        "Hz" => Some(exact_unit("Hz", Dimension::FREQUENCY, 1, 1)),
        "rpm" => Some(exact_unit("rpm", Dimension::FREQUENCY, 1, 60)),

        // Electromagnetism, Amount, Luminosity
        "A" => Some(exact_unit("A", Dimension::CURRENT, 1, 1)),
        "C" => Some(exact_unit("C", Dimension::CHARGE, 1, 1)),
        "V" => Some(exact_unit("V", Dimension::VOLTAGE, 1, 1)),
        "ohm" | "\u{03A9}" => Some(exact_unit("Ω", Dimension::RESISTANCE, 1, 1)),
        "F" => Some(exact_unit("F", Dimension::CAPACITANCE, 1, 1)),
        "T" => Some(exact_unit("T", Dimension::MAGNETIC_FIELD, 1, 1)),
        "Wb" => Some(exact_unit("Wb", Dimension::MAGNETIC_FLUX, 1, 1)),
        "H" => Some(exact_unit("H", Dimension::INDUCTANCE, 1, 1)),
        "mol" => Some(exact_unit("mol", Dimension::AMOUNT, 1, 1)),
        "cd" => Some(exact_unit("cd", Dimension::LUMINOSITY, 1, 1)),

        // Temperature (K, Rankine + affine °C / °F)
        "K" => Some(exact_unit("K", Dimension::TEMPERATURE, 1, 1)),
        "\u{00B0}R" | "degR" => Some(exact_unit("°R", Dimension::TEMPERATURE, 5, 9)),
        "\u{00B0}C" | "degC" => Some(UnitDef {
            symbol: "°C".to_string(),
            dim: Dimension::TEMPERATURE,
            scale_exact: Some(RBig::ONE),
            scale_pi_ratio: None,
            affine_temp: Some(AffineTemp::Celsius),
        }),
        "\u{00B0}F" | "degF" => Some(UnitDef {
            symbol: "°F".to_string(),
            dim: Dimension::TEMPERATURE,
            scale_exact: Some(RBig::from_parts(IBig::from(5), 9u32.into())),
            scale_pi_ratio: None,
            affine_temp: Some(AffineTemp::Fahrenheit),
        }),

        // Angle
        "rad" => Some(exact_unit("rad", Dimension::ANGLE, 1, 1)),
        "deg" | "\u{00B0}" => Some(pi_unit("deg", Dimension::ANGLE, 1, 180)),
        "grad" => Some(pi_unit("grad", Dimension::ANGLE, 1, 200)),
        "arcmin" => Some(pi_unit("arcmin", Dimension::ANGLE, 1, 10_800)),
        "arcsec" => Some(pi_unit("arcsec", Dimension::ANGLE, 1, 648_000)),
        "turn" | "rev" => Some(pi_unit("turn", Dimension::ANGLE, 2, 1)),

        // Information (base = bit) & Data Transfer Rate (base = bps = bit/s)
        "b" | "bit" | "bits" => Some(exact_unit("b", Dimension::INFORMATION, 1, 1)),
        "nibble" => Some(exact_unit("nibble", Dimension::INFORMATION, 4, 1)),
        "B" | "byte" | "bytes" => Some(exact_unit("B", Dimension::INFORMATION, 8, 1)),
        "bps" => Some(exact_unit("bps", Dimension::DATA_RATE, 1, 1)),
        "Bps" => Some(exact_unit("B/s", Dimension::DATA_RATE, 8, 1)),

        _ => None,
    }
}

fn lookup_iec_prefixable_base(base: &str) -> Option<UnitDef> {
    match base {
        "bit" | "b" => Some(exact_unit("b", Dimension::INFORMATION, 1, 1)),
        "B" | "byte" => Some(exact_unit("B", Dimension::INFORMATION, 8, 1)),
        "bps" => Some(exact_unit("bps", Dimension::DATA_RATE, 1, 1)),
        "Bps" => Some(exact_unit("B/s", Dimension::DATA_RATE, 8, 1)),
        _ => None,
    }
}

fn lookup_si_prefixable_base(base: &str) -> Option<UnitDef> {
    match base {
        "m" | "g" | "s" | "L" | "N" | "J" | "cal" | "W" | "Pa" | "bar" | "Hz" | "A" | "C" | "V"
        | "ohm" | "\u{03A9}" | "F" | "T" | "Wb" | "H" | "mol" | "cd" | "eV" | "Wh" | "bit"
        | "b" | "B" | "bps" | "Bps" => lookup_exact_unprefixed(base),
        _ => None,
    }
}

/// Returns compatible conversion target units for the Android progressive-disclosure badge menu.
pub fn compatible_units_for(dim: &Dimension) -> Vec<String> {
    let list: &[&str] = match *dim {
        Dimension::LENGTH => &["m", "km", "cm", "mm", "mi", "ft", "inch"],
        Dimension::MASS => &["kg", "g", "mg", "lb", "oz", "t"],
        Dimension::TIME => &["s", "ms", "min", "h", "day"],
        Dimension::VELOCITY => &["m/s", "km/h", "mph", "knots"],
        Dimension::ACCELERATION => &["m/s^2", "ft/s^2"],
        Dimension::TEMPERATURE => &["K", "°C", "°F"],
        Dimension::FORCE => &["N", "kN", "lbf", "dyn"],
        Dimension::ENERGY => &["J", "kJ", "MJ", "kWh", "cal", "kcal", "eV"],
        Dimension::POWER => &["W", "kW", "MW", "hp"],
        Dimension::PRESSURE => &["Pa", "kPa", "MPa", "bar", "atm", "psi"],
        Dimension::FREQUENCY => &["Hz", "kHz", "MHz", "GHz", "rpm"],
        Dimension::AREA => &["m^2", "cm^2", "km^2", "ha", "ft^2"],
        Dimension::VOLUME => &["m^3", "L", "mL", "cm^3", "gal"],
        Dimension::ANGLE => &["rad", "deg", "grad"],
        Dimension::INFORMATION => &["bit", "B", "kB", "MB", "GB", "KiB", "MiB", "GiB"],
        _ => &[],
    };
    list.iter().map(|s| (*s).to_string()).collect()
}

#[cfg(test)]
mod si_prefix_tests {
    use super::*;

    #[test]
    fn resolves_complete_si_2022_prefix_set_without_collisions() {
        let prefixes = [
            ("Q", 30),
            ("R", 27),
            ("Y", 24),
            ("Z", 21),
            ("E", 18),
            ("P", 15),
            ("T", 12),
            ("G", 9),
            ("M", 6),
            ("k", 3),
            ("h", 2),
            ("da", 1),
            ("d", -1),
            ("c", -2),
            ("m", -3),
            ("u", -6),
            ("µ", -6),
            ("n", -9),
            ("p", -12),
            ("f", -15),
            ("a", -18),
            ("z", -21),
            ("y", -24),
            ("r", -27),
            ("q", -30),
        ];

        for (prefix, exp10) in prefixes {
            let symbol = format!("{prefix}m");
            let def = lookup_unit(&symbol).unwrap_or_else(|| panic!("missing unit {symbol}"));
            assert_eq!(def.dim, Dimension::LENGTH);
            assert_eq!(def.scale_exact, Some(pow10_rbig(exp10)));
        }

        // Verify prefixed calorie and ohm work cleanly
        assert!(lookup_unit("Mcal").is_some());
        assert!(lookup_unit("kohm").is_some());
        assert!(lookup_unit("aF").is_some());
        assert!(lookup_unit("qJ").is_some());

        // Verify unprefixed units are never shadowed by single-letter prefixes
        assert_eq!(lookup_unit("rad").unwrap().dim, Dimension::ANGLE);
        assert_eq!(lookup_unit("atm").unwrap().dim, Dimension::PRESSURE);
        assert_eq!(lookup_unit("cal").unwrap().dim, Dimension::ENERGY);
    }
}
