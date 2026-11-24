use math_kernel::{CalcError, CalcSession, EvalValue};

fn eval_session(expr: &str) -> Result<EvalValue, CalcError> {
    let mut session = CalcSession::new();
    session.commit_expression(expr)
}

fn assert_quantity_close(
    res: Result<EvalValue, CalcError>,
    expected_val: f64,
    expected_unit: &str,
    eps: f64,
) {
    match res {
        Ok(EvalValue::Quantity { value, unit, .. }) => {
            assert_eq!(
                unit, expected_unit,
                "expected unit '{expected_unit}', got '{unit}' (value={value})"
            );
            let parsed: f64 = value
                .parse()
                .unwrap_or_else(|e| panic!("failed to parse '{value}': {e}"));
            assert!(
                (parsed - expected_val).abs() <= eps,
                "expected {expected_val} ± {eps} {expected_unit}, got {parsed} {unit}"
            );
        }
        other => panic!("expected Quantity({expected_val} {expected_unit}), got {other:?}"),
    }
}

#[test]
fn compound_units_and_derived_si_simplification() {
    // 500 N * 20 cm == 100 J
    assert_quantity_close(eval_session("500 N * 20 cm"), 100.0, "J", 1e-12);

    // 100 J / 5 s == 20 W
    assert_quantity_close(eval_session("100 J / 5 s"), 20.0, "W", 1e-12);

    // 10 kg * 9.81 m/s^2 == 98.1 N
    assert_quantity_close(eval_session("10 kg * 9.81 m/s^2"), 98.1, "N", 1e-12);

    // 120 km / 1.5 h == 22.222... m/s
    assert_quantity_close(
        eval_session("120 km / 1.5 h"),
        120_000.0 / 5400.0,
        "m/s",
        1e-12,
    );

    // Explicit conversion syntax: `to` and `in`
    assert_quantity_close(
        eval_session("(120 km / 1.5 h) to m/s"),
        120_000.0 / 5400.0,
        "m/s",
        1e-12,
    );
    assert_quantity_close(
        eval_session("(120 km / 1.5 h) to km/h"),
        80.0,
        "km/h",
        1e-12,
    );
    assert_quantity_close(eval_session("100 km/h in mph"), 62.1371192237, "mph", 1e-6);

    // Dimensionless cancellation: 10 km / 5 m == 2000 (Scalar)
    assert_eq!(
        eval_session("10 km / 5 m"),
        Ok(EvalValue::Scalar {
            formatted: "2000".to_string(),
            exact_rational: None,
        })
    );
}

#[test]
fn si_metric_and_iec_binary_prefixes() {
    assert_quantity_close(eval_session("1000 mm to m"), 1.0, "m", 1e-12);
    assert_quantity_close(eval_session("5 km to cm"), 500_000.0, "cm", 1e-12);
    assert_quantity_close(eval_session("250 ms to s"), 0.25, "s", 1e-12);
    assert_quantity_close(eval_session("2 GHz to MHz"), 2000.0, "MHz", 1e-12);
    assert_quantity_close(eval_session("1024 B to KiB"), 1.0, "KiB", 1e-12);
    assert_quantity_close(eval_session("2 GiB to MiB"), 2048.0, "MiB", 1e-12);
    assert_quantity_close(eval_session("1 kB to B"), 1000.0, "B", 1e-12);
}

#[test]
fn affine_temperature_conversions() {
    assert_quantity_close(eval_session("0 °C to K"), 273.15, "K", 1e-12);
    assert_quantity_close(eval_session("100 °C to °F"), 212.0, "°F", 1e-12);
    assert_quantity_close(eval_session("32 °F to °C"), 0.0, "°C", 1e-12);
    assert_quantity_close(eval_session("-40 °C to °F"), -40.0, "°F", 1e-12);
    assert_quantity_close(eval_session("273.15 K to degC"), 0.0, "°C", 1e-12);
    assert_quantity_close(eval_session("212 degF in K"), 373.15, "K", 1e-12);
}

#[test]
fn physical_constants_equations() {
    let mut session = CalcSession::new();
    // E = m * c^2 for m = 1 kg
    let _ = session.commit_expression("mass = 1 kg").unwrap();
    assert_quantity_close(
        session.commit_expression("mass * c^2"),
        8.987551787368176e16,
        "J",
        1e6,
    );

    // Photon energy: E = h * f for f = 5e14 Hz
    assert_quantity_close(
        session.commit_expression("h * 5e14 Hz"),
        6.62607015e-34 * 5e14,
        "J",
        1e-26,
    );

    // Thermal energy: k_B * 300 K -> J
    assert_quantity_close(
        session.commit_expression("k_B * 300 K"),
        1.380649e-23 * 300.0,
        "J",
        1e-28,
    );

    // sqrt(9 m^2) == 3 m
    assert_quantity_close(session.commit_expression("sqrt(9 m^2)"), 3.0, "m", 1e-12);

    // Formula physical constants: g_0, k_0, R_gas
    // 10 kg * g_0 == 98.0665 N
    assert_quantity_close(session.commit_expression("10 kg * g_0"), 98.0665, "N", 1e-9);
    // 1 mol * R_gas * 300 K == 2494.3387854 J
    assert_quantity_close(
        session.commit_expression("1 mol * R_gas * 300 K"),
        8.314462618 * 300.0,
        "J",
        1e-9,
    );
    // k_0 * (1 uC)^2 / (1 m)^2 == 8.9875517923e-3 N
    assert_quantity_close(
        session.commit_expression("k_0 * (1 uC)^2 / (1 m)^2"),
        8.9875517923e-3,
        "N",
        1e-12,
    );
}

#[test]
fn dimension_mismatch_errors() {
    assert!(matches!(
        eval_session("5 m + 3 s"),
        Err(CalcError::DimensionMismatch { .. })
    ));
    assert!(matches!(
        eval_session("5 m + 2"),
        Err(CalcError::DimensionMismatch { .. })
    ));
    assert!(matches!(
        eval_session("10 kg to m"),
        Err(CalcError::DimensionMismatch { .. })
    ));
    assert!(matches!(
        eval_session("100 °C to m/s"),
        Err(CalcError::DimensionMismatch { .. })
    ));
}

#[test]
fn quantity_provides_compatible_units_metadata() {
    match eval_session("120 km / 1.5 h") {
        Ok(EvalValue::Quantity {
            unit,
            compatible_units,
            ..
        }) => {
            assert_eq!(unit, "m/s");
            assert!(compatible_units.contains(&"km/h".to_string()));
            assert!(compatible_units.contains(&"mph".to_string()));
            assert!(compatible_units.contains(&"knots".to_string()));
        }
        other => panic!("expected Quantity, got {other:?}"),
    }
}
