use std::str::FromStr;

use dashu_float::round::mode::HalfAway;
use dashu_float::DBig;
use dashu_int::IBig;
use dashu_ratio::RBig;

use crate::error::CalcError;
use crate::limits::{CancellationToken, EvalLimits};
use crate::transcendental::{fp_ctx, fp_div, fp_mul, pi_dbig};
use crate::value::format_dbig;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum UnitCategory {
    DigitalStorage,
    DataTransferRate,
    Length,
    Mass,
    Time,
    Frequency,
    Area,
    Volume,
    Speed,
    Temperature,
    Pressure,
    Energy,
    Power,
    Force,
    Angle,
    FuelEconomy,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ConvertedUnitItem {
    pub unit_id: String,
    pub symbol: String,
    pub expr_token: String,
    pub formatted_value: String,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ConversionBatchResult {
    pub category: UnitCategory,
    pub from_unit_id: String,
    pub items: Vec<ConvertedUnitItem>,
}

#[derive(Debug, Clone, Copy)]
enum TempScale {
    Celsius,
    Fahrenheit,
    Kelvin,
    Rankine,
}

#[derive(Debug, Clone, Copy)]
enum FuelScale {
    KmPerLiter,
    LitersPer100Km,
    MpgUs,
    MpgUk,
}

#[derive(Debug, Clone)]
enum UnitConv {
    /// Exact rational factor `value_in_base = value * factor`.
    Linear(RBig),
    /// Exact rational multiple of `pi` to radians (`value_in_rad = value * ratio * pi`).
    AnglePi(RBig),
    /// Exact radians (`value_in_rad = value`).
    AngleRad,
    Temp(TempScale),
    Fuel(FuelScale),
}

struct CatalogUnit {
    id: &'static str,
    symbol: &'static str,
    expr_token: &'static str,
    conv: UnitConv,
}

fn r_int(n: i128) -> RBig {
    RBig::from(n)
}

fn r_frac(n: i128, d: u128) -> RBig {
    RBig::from_parts(IBig::from(n), d.into())
}

fn r_dec(s: &str) -> RBig {
    let db = DBig::from_str(s).expect("valid decimal constant");
    RBig::try_from(db).expect("finite decimal to RBig")
}

fn r_pow10(exp: i32) -> RBig {
    if exp >= 0 {
        RBig::from(10u128.pow(exp as u32))
    } else {
        RBig::from_parts(IBig::ONE, 10u128.pow((-exp) as u32).into())
    }
}

fn r_pow2(shift: u32) -> RBig {
    RBig::from(1u128 << shift)
}

fn unit_lin(
    id: &'static str,
    symbol: &'static str,
    expr: &'static str,
    factor: RBig,
) -> CatalogUnit {
    CatalogUnit {
        id,
        symbol,
        expr_token: expr,
        conv: UnitConv::Linear(factor),
    }
}

fn catalog_for(category: UnitCategory) -> Vec<CatalogUnit> {
    match category {
        // Base: 1 bit
        UnitCategory::DigitalStorage => vec![
            unit_lin("b", "b", "b", r_int(1)),
            unit_lin("nibble", "nibble", "nibble", r_int(4)),
            unit_lin("B", "B", "B", r_int(8)),
            unit_lin("KB", "KB", "KB", r_int(8) * r_pow10(3)),
            unit_lin("MB", "MB", "MB", r_int(8) * r_pow10(6)),
            unit_lin("GB", "GB", "GB", r_int(8) * r_pow10(9)),
            unit_lin("TB", "TB", "TB", r_int(8) * r_pow10(12)),
            unit_lin("PB", "PB", "PB", r_int(8) * r_pow10(15)),
            unit_lin("EB", "EB", "EB", r_int(8) * r_pow10(18)),
            unit_lin("KiB", "KiB", "KiB", r_int(8) * r_pow2(10)),
            unit_lin("MiB", "MiB", "MiB", r_int(8) * r_pow2(20)),
            unit_lin("GiB", "GiB", "GiB", r_int(8) * r_pow2(30)),
            unit_lin("TiB", "TiB", "TiB", r_int(8) * r_pow2(40)),
            unit_lin("PiB", "PiB", "PiB", r_int(8) * r_pow2(50)),
            unit_lin("EiB", "EiB", "EiB", r_int(8) * r_pow2(60)),
            unit_lin("Kb", "Kb", "Kb", r_pow10(3)),
            unit_lin("Mb", "Mb", "Mb", r_pow10(6)),
            unit_lin("Gb", "Gb", "Gb", r_pow10(9)),
            unit_lin("Kib", "Kib", "Kib", r_pow2(10)),
            unit_lin("Mib", "Mib", "Mib", r_pow2(20)),
            unit_lin("Gib", "Gib", "Gib", r_pow2(30)),
        ],
        // Base: 1 bps (bit/s)
        UnitCategory::DataTransferRate => vec![
            unit_lin("bps", "bps", "bps", r_int(1)),
            unit_lin("Kbps", "Kbps", "Kbps", r_pow10(3)),
            unit_lin("Mbps", "Mbps", "Mbps", r_pow10(6)),
            unit_lin("Gbps", "Gbps", "Gbps", r_pow10(9)),
            unit_lin("B_s", "B/s", "B/s", r_int(8)),
            unit_lin("KB_s", "KB/s", "KB/s", r_int(8) * r_pow10(3)),
            unit_lin("MB_s", "MB/s", "MB/s", r_int(8) * r_pow10(6)),
            unit_lin("GB_s", "GB/s", "GB/s", r_int(8) * r_pow10(9)),
            unit_lin("MiB_s", "MiB/s", "MiB/s", r_int(8) * r_pow2(20)),
            unit_lin("GiB_s", "GiB/s", "GiB/s", r_int(8) * r_pow2(30)),
        ],
        // Base: 1 m
        UnitCategory::Length => vec![
            unit_lin("nm", "nm", "nm", r_pow10(-9)),
            unit_lin("um", "µm", "µm", r_pow10(-6)),
            unit_lin("mm", "mm", "mm", r_pow10(-3)),
            unit_lin("cm", "cm", "cm", r_pow10(-2)),
            unit_lin("m", "m", "m", r_int(1)),
            unit_lin("km", "km", "km", r_pow10(3)),
            unit_lin("in", "in", "inch", r_dec("0.0254")),
            unit_lin("ft", "ft", "ft", r_dec("0.3048")),
            unit_lin("yd", "yd", "yd", r_dec("0.9144")),
            unit_lin("mi", "mi", "mi", r_dec("1609.344")),
            unit_lin("nmi", "nmi", "nmi", r_int(1852)),
            unit_lin("au", "au", "au", r_int(149_597_870_700)),
            unit_lin("ly", "ly", "ly", r_int(9_460_730_472_580_800)),
            unit_lin("pc", "pc", "pc", r_int(30_856_775_814_913_673)),
        ],
        // Base: 1 kg
        UnitCategory::Mass => vec![
            unit_lin("ug", "µg", "µg", r_pow10(-9)),
            unit_lin("mg", "mg", "mg", r_pow10(-6)),
            unit_lin("g", "g", "g", r_pow10(-3)),
            unit_lin("kg", "kg", "kg", r_int(1)),
            unit_lin("t", "t", "t", r_int(1000)),
            unit_lin("oz", "oz", "oz", r_dec("0.028349523125")),
            unit_lin("lb", "lb", "lb", r_dec("0.45359237")),
            unit_lin("st", "st", "st", r_dec("6.35029318")),
            unit_lin("u", "u", "u", r_dec("1.66053906660e-27")),
        ],
        // Base: 1 s
        UnitCategory::Time => vec![
            unit_lin("ns", "ns", "ns", r_pow10(-9)),
            unit_lin("us", "µs", "µs", r_pow10(-6)),
            unit_lin("ms", "ms", "ms", r_pow10(-3)),
            unit_lin("s", "s", "s", r_int(1)),
            unit_lin("min", "min", "min", r_int(60)),
            unit_lin("h", "h", "h", r_int(3600)),
            unit_lin("d", "d", "d", r_int(86_400)),
            unit_lin("wk", "wk", "wk", r_int(604_800)),
            unit_lin("yr", "yr", "yr", r_int(31_557_600)),
        ],
        // Base: 1 Hz
        UnitCategory::Frequency => vec![
            unit_lin("Hz", "Hz", "Hz", r_int(1)),
            unit_lin("kHz", "kHz", "kHz", r_pow10(3)),
            unit_lin("MHz", "MHz", "MHz", r_pow10(6)),
            unit_lin("GHz", "GHz", "GHz", r_pow10(9)),
            unit_lin("rpm", "rpm", "rpm", r_frac(1, 60)),
        ],
        // Base: 1 m²
        UnitCategory::Area => vec![
            unit_lin("mm2", "mm²", "mm^2", r_pow10(-6)),
            unit_lin("cm2", "cm²", "cm^2", r_pow10(-4)),
            unit_lin("m2", "m²", "m^2", r_int(1)),
            unit_lin("ha", "ha", "ha", r_int(10_000)),
            unit_lin("km2", "km²", "km^2", r_pow10(6)),
            unit_lin("in2", "in²", "inch^2", r_dec("0.00064516")),
            unit_lin("ft2", "ft²", "ft^2", r_dec("0.09290304")),
            unit_lin("yd2", "yd²", "yd^2", r_dec("0.83612736")),
            unit_lin("ac", "ac", "ac", r_dec("4046.8564224")),
            unit_lin("mi2", "mi²", "mi^2", r_dec("2589988.110336")),
        ],
        // Base: 1 m³
        UnitCategory::Volume => vec![
            unit_lin("mL", "mL", "mL", r_pow10(-6)),
            unit_lin("cL", "cL", "cL", r_pow10(-5)),
            unit_lin("dL", "dL", "dL", r_pow10(-4)),
            unit_lin("L", "L", "L", r_pow10(-3)),
            unit_lin("m3", "m³", "m^3", r_int(1)),
            unit_lin("cm3", "cm³", "cm^3", r_pow10(-6)),
            unit_lin("tsp", "tsp", "tsp", r_dec("0.00000492892159375")),
            unit_lin("tbsp", "tbsp", "tbsp", r_dec("0.00001478676478125")),
            unit_lin("fl_oz", "fl oz", "fl_oz", r_dec("0.0000295735295625")),
            unit_lin("cup", "cup", "cup", r_dec("0.0002365882365")),
            unit_lin("pt", "pt", "pt", r_dec("0.000473176473")),
            unit_lin("qt", "qt", "qt", r_dec("0.000946352946")),
            unit_lin("gal_us", "gal (US)", "gal", r_dec("0.003785411784")),
            unit_lin("gal_uk", "gal (UK)", "gal_uk", r_dec("0.00454609")),
            unit_lin("ft3", "ft³", "ft^3", r_dec("0.028316846592")),
            unit_lin("in3", "in³", "inch^3", r_dec("0.000016387064")),
        ],
        // Base: 1 m/s
        UnitCategory::Speed => vec![
            unit_lin("m_s", "m/s", "m/s", r_int(1)),
            unit_lin("km_h", "km/h", "km/h", r_frac(1000, 3600)),
            unit_lin("mph", "mph", "mph", r_frac(1_609_344, 3_600_000)),
            unit_lin("ft_s", "ft/s", "ft/s", r_dec("0.3048")),
            unit_lin("kn", "kn", "kn", r_frac(1852, 3600)),
            unit_lin("Mach", "Mach", "Mach", r_dec("340.29")),
            unit_lin("c", "c", "c", r_int(299_792_458)),
        ],
        // Base: Kelvin (exact affine rational formulas)
        UnitCategory::Temperature => vec![
            CatalogUnit {
                id: "C",
                symbol: "°C",
                expr_token: "°C",
                conv: UnitConv::Temp(TempScale::Celsius),
            },
            CatalogUnit {
                id: "F",
                symbol: "°F",
                expr_token: "°F",
                conv: UnitConv::Temp(TempScale::Fahrenheit),
            },
            CatalogUnit {
                id: "K",
                symbol: "K",
                expr_token: "K",
                conv: UnitConv::Temp(TempScale::Kelvin),
            },
            CatalogUnit {
                id: "R",
                symbol: "°R",
                expr_token: "°R",
                conv: UnitConv::Temp(TempScale::Rankine),
            },
        ],
        // Base: 1 Pa
        UnitCategory::Pressure => vec![
            unit_lin("Pa", "Pa", "Pa", r_int(1)),
            unit_lin("hPa", "hPa", "hPa", r_int(100)),
            unit_lin("kPa", "kPa", "kPa", r_int(1000)),
            unit_lin("MPa", "MPa", "MPa", r_pow10(6)),
            unit_lin("bar", "bar", "bar", r_int(100_000)),
            unit_lin("mbar", "mbar", "mbar", r_int(100)),
            unit_lin("atm", "atm", "atm", r_int(101_325)),
            unit_lin("Torr", "Torr", "Torr", r_frac(101_325, 760)),
            unit_lin("mmHg", "mmHg", "mmHg", r_frac(101_325, 760)),
            unit_lin("psi", "psi", "psi", r_dec("6894.757293168361")),
        ],
        // Base: 1 J
        UnitCategory::Energy => vec![
            unit_lin("J", "J", "J", r_int(1)),
            unit_lin("kJ", "kJ", "kJ", r_pow10(3)),
            unit_lin("MJ", "MJ", "MJ", r_pow10(6)),
            unit_lin("GJ", "GJ", "GJ", r_pow10(9)),
            unit_lin("cal", "cal", "cal", r_dec("4.184")),
            unit_lin("kcal", "kcal", "kcal", r_int(4184)),
            unit_lin("Wh", "Wh", "Wh", r_int(3600)),
            unit_lin("kWh", "kWh", "kWh", r_int(3_600_000)),
            unit_lin("MWh", "MWh", "MWh", r_int(3_600_000_000)),
            unit_lin("eV", "eV", "eV", r_dec("1.602176634e-19")),
            unit_lin("keV", "keV", "keV", r_dec("1.602176634e-16")),
            unit_lin("MeV", "MeV", "MeV", r_dec("1.602176634e-13")),
            unit_lin("BTU", "BTU", "BTU", r_dec("1055.05585262")),
            unit_lin("ft_lbf", "ft·lbf", "ft_lbf", r_dec("1.3558179483314004")),
        ],
        // Base: 1 W
        UnitCategory::Power => vec![
            unit_lin("mW", "mW", "mW", r_pow10(-3)),
            unit_lin("W", "W", "W", r_int(1)),
            unit_lin("kW", "kW", "kW", r_pow10(3)),
            unit_lin("MW", "MW", "MW", r_pow10(6)),
            unit_lin("GW", "GW", "GW", r_pow10(9)),
            unit_lin("hp", "hp", "hp", r_dec("745.69987158227022")),
            unit_lin("hp_m", "hp (m)", "hp_m", r_dec("735.49875")),
            unit_lin(
                "BTU_h",
                "BTU/h",
                "BTU/h",
                r_dec("1055.05585262") / r_int(3600),
            ),
        ],
        // Base: 1 N
        UnitCategory::Force => vec![
            unit_lin("N", "N", "N", r_int(1)),
            unit_lin("kN", "kN", "kN", r_pow10(3)),
            unit_lin("MN", "MN", "MN", r_pow10(6)),
            unit_lin("dyn", "dyn", "dyn", r_pow10(-5)),
            unit_lin("lbf", "lbf", "lbf", r_dec("4.4482216152605")),
            unit_lin("kgf", "kgf", "kgf", r_dec("9.80665")),
        ],
        // Base: 1 rad
        UnitCategory::Angle => vec![
            CatalogUnit {
                id: "rad",
                symbol: "rad",
                expr_token: "rad",
                conv: UnitConv::AngleRad,
            },
            CatalogUnit {
                id: "deg",
                symbol: "°",
                expr_token: "deg",
                conv: UnitConv::AnglePi(r_frac(1, 180)),
            },
            CatalogUnit {
                id: "grad",
                symbol: "grad",
                expr_token: "grad",
                conv: UnitConv::AnglePi(r_frac(1, 200)),
            },
            CatalogUnit {
                id: "arcmin",
                symbol: "′",
                expr_token: "arcmin",
                conv: UnitConv::AnglePi(r_frac(1, 10_800)),
            },
            CatalogUnit {
                id: "arcsec",
                symbol: "″",
                expr_token: "arcsec",
                conv: UnitConv::AnglePi(r_frac(1, 648_000)),
            },
            CatalogUnit {
                id: "turn",
                symbol: "turn",
                expr_token: "turn",
                conv: UnitConv::AnglePi(r_int(2)),
            },
        ],
        // Base: km/L (with exact reciprocal L/100km)
        UnitCategory::FuelEconomy => vec![
            CatalogUnit {
                id: "km_L",
                symbol: "km/L",
                expr_token: "km/L",
                conv: UnitConv::Fuel(FuelScale::KmPerLiter),
            },
            CatalogUnit {
                id: "L_100km",
                symbol: "L/100km",
                expr_token: "L/100km",
                conv: UnitConv::Fuel(FuelScale::LitersPer100Km),
            },
            CatalogUnit {
                id: "mpg_us",
                symbol: "mpg (US)",
                expr_token: "mi/gal",
                conv: UnitConv::Fuel(FuelScale::MpgUs),
            },
            CatalogUnit {
                id: "mpg_uk",
                symbol: "mpg (UK)",
                expr_token: "mi/gal_uk",
                conv: UnitConv::Fuel(FuelScale::MpgUk),
            },
        ],
    }
}

fn parse_input_rbig(raw: &str) -> Result<RBig, CalcError> {
    let trimmed = raw.trim().replace('−', "-").replace(',', ".");
    if trimmed.is_empty() {
        return Ok(RBig::ZERO);
    }
    let db = DBig::from_str(&trimmed).map_err(|_| CalcError::DomainError)?;
    RBig::try_from(db).map_err(|_| CalcError::DomainError)
}

fn format_exact_rbig(val: &RBig, display_precision: usize) -> String {
    if val.is_int() {
        let s = val.numerator().to_string();
        if s.len() <= 24 {
            return s;
        }
    }
    let db = val
        .to_float::<HalfAway, 10>(display_precision.max(18))
        .value();
    format_dbig(db, display_precision)
}

fn temp_to_kelvin(v: &RBig, scale: TempScale) -> RBig {
    match scale {
        TempScale::Kelvin => v.clone(),
        TempScale::Celsius => v + r_dec("273.15"),
        TempScale::Fahrenheit => (v + r_dec("459.67")) * r_frac(5, 9),
        TempScale::Rankine => v * r_frac(5, 9),
    }
}

fn kelvin_to_temp(k: &RBig, scale: TempScale) -> RBig {
    match scale {
        TempScale::Kelvin => k.clone(),
        TempScale::Celsius => k - r_dec("273.15"),
        TempScale::Fahrenheit => k * r_frac(9, 5) - r_dec("459.67"),
        TempScale::Rankine => k * r_frac(9, 5),
    }
}

fn fuel_to_km_per_l(v: &RBig, scale: FuelScale) -> Result<RBig, CalcError> {
    let mi_km = r_dec("1.609344");
    let gal_us_l = r_dec("3.785411784");
    let gal_uk_l = r_dec("4.54609");
    match scale {
        FuelScale::KmPerLiter => Ok(v.clone()),
        FuelScale::LitersPer100Km => {
            if v.numerator().is_zero() {
                Err(CalcError::DivisionByZero)
            } else {
                Ok(r_int(100) / v)
            }
        }
        FuelScale::MpgUs => Ok(v * (&mi_km / &gal_us_l)),
        FuelScale::MpgUk => Ok(v * (&mi_km / &gal_uk_l)),
    }
}

fn km_per_l_to_fuel(km_l: &RBig, scale: FuelScale) -> Option<RBig> {
    let mi_km = r_dec("1.609344");
    let gal_us_l = r_dec("3.785411784");
    let gal_uk_l = r_dec("4.54609");
    match scale {
        FuelScale::KmPerLiter => Some(km_l.clone()),
        FuelScale::LitersPer100Km => {
            if km_l.numerator().is_zero() {
                None
            } else {
                Some(r_int(100) / km_l)
            }
        }
        FuelScale::MpgUs => Some(km_l * (&gal_us_l / &mi_km)),
        FuelScale::MpgUk => Some(km_l * (&gal_uk_l / &mi_km)),
    }
}

/// Converts `value_input` from `from_unit_id` into every unit in `category` in a single
/// arbitrary-precision batch pass (zero `f64` precision loss).
pub fn convert_unit_batch(
    value_input: &str,
    from_unit_id: &str,
    category: UnitCategory,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<ConversionBatchResult, CalcError> {
    cancel.check()?;
    let units = catalog_for(category);
    let source = units
        .iter()
        .find(|u| u.id == from_unit_id || u.symbol == from_unit_id)
        .ok_or_else(|| CalcError::UndefinedIdentifier {
            name: from_unit_id.to_string(),
        })?;

    let input_val = parse_input_rbig(value_input)?;
    let wp = limits.working_precision.max(48);
    let dp = limits.display_precision.clamp(12, 18);

    let mut items = Vec::with_capacity(units.len());

    match &source.conv {
        UnitConv::Linear(src_factor) => {
            let base_val = &input_val * src_factor;
            for target in &units {
                cancel.check()?;
                let UnitConv::Linear(tgt_factor) = &target.conv else {
                    continue;
                };
                let converted = &base_val / tgt_factor;
                items.push(ConvertedUnitItem {
                    unit_id: target.id.to_string(),
                    symbol: target.symbol.to_string(),
                    expr_token: target.expr_token.to_string(),
                    formatted_value: format_exact_rbig(&converted, dp),
                });
            }
        }
        UnitConv::Temp(src_scale) => {
            let kelvin = temp_to_kelvin(&input_val, *src_scale);
            for target in &units {
                cancel.check()?;
                let UnitConv::Temp(tgt_scale) = target.conv else {
                    continue;
                };
                let converted = kelvin_to_temp(&kelvin, tgt_scale);
                items.push(ConvertedUnitItem {
                    unit_id: target.id.to_string(),
                    symbol: target.symbol.to_string(),
                    expr_token: target.expr_token.to_string(),
                    formatted_value: format_exact_rbig(&converted, dp),
                });
            }
        }
        UnitConv::Fuel(src_scale) => {
            let km_l = fuel_to_km_per_l(&input_val, *src_scale)?;
            for target in &units {
                cancel.check()?;
                let UnitConv::Fuel(tgt_scale) = target.conv else {
                    continue;
                };
                let formatted = match km_per_l_to_fuel(&km_l, tgt_scale) {
                    Some(v) => format_exact_rbig(&v, dp),
                    None => "∞".to_string(),
                };
                items.push(ConvertedUnitItem {
                    unit_id: target.id.to_string(),
                    symbol: target.symbol.to_string(),
                    expr_token: target.expr_token.to_string(),
                    formatted_value: formatted,
                });
            }
        }
        UnitConv::AngleRad | UnitConv::AnglePi(_) => {
            let mut steps = 0usize;
            let pi = pi_dbig(wp, limits, cancel, &mut steps)?;
            let fctx = fp_ctx(wp);

            for target in &units {
                cancel.check()?;
                let formatted = match (&source.conv, &target.conv) {
                    // Exact rational ratio between two pi-based angle units (e.g., 1 turn == 360 deg == 400 grad)!
                    (UnitConv::AnglePi(sr), UnitConv::AnglePi(tr)) => {
                        let exact = &input_val * (sr / tr);
                        format_exact_rbig(&exact, dp)
                    }
                    (UnitConv::AngleRad, UnitConv::AngleRad) => format_exact_rbig(&input_val, dp),
                    (UnitConv::AngleRad, UnitConv::AnglePi(tr)) => {
                        let val_f = input_val.to_float::<HalfAway, 10>(wp).value();
                        let tr_f = tr.to_float::<HalfAway, 10>(wp).value();
                        let denom = fp_mul(&fctx, &tr_f, &pi, limits)?;
                        let res = fp_div(&fctx, &val_f, &denom, limits)?;
                        format_dbig(res, dp)
                    }
                    (UnitConv::AnglePi(sr), UnitConv::AngleRad) => {
                        let val_f = input_val.to_float::<HalfAway, 10>(wp).value();
                        let sr_f = sr.to_float::<HalfAway, 10>(wp).value();
                        let scaled = fp_mul(&fctx, &val_f, &sr_f, limits)?;
                        let res = fp_mul(&fctx, &scaled, &pi, limits)?;
                        format_dbig(res, dp)
                    }
                    _ => continue,
                };
                items.push(ConvertedUnitItem {
                    unit_id: target.id.to_string(),
                    symbol: target.symbol.to_string(),
                    expr_token: target.expr_token.to_string(),
                    formatted_value: formatted,
                });
            }
        }
    }

    Ok(ConversionBatchResult {
        category,
        from_unit_id: source.id.to_string(),
        items,
    })
}
