use math_kernel::{
    convert_unit_batch, evaluate, CancellationToken, EvalLimits, EvalValue, UnitCategory,
};

fn find_item<'a>(batch: &'a math_kernel::ConversionBatchResult, unit_id: &str) -> &'a str {
    batch
        .items
        .iter()
        .find(|i| i.unit_id == unit_id)
        .unwrap_or_else(|| panic!("missing unit_id {unit_id}"))
        .formatted_value
        .as_str()
}

#[test]
fn digital_storage_si_vs_iec_exact_arbitrary_precision() {
    let limits = EvalLimits::default();
    let cancel = CancellationToken::new();

    // 1 GiB == 1073741824 B (exact)
    let gib = convert_unit_batch("1", "GiB", UnitCategory::DigitalStorage, &limits, &cancel)
        .expect("GiB batch");
    assert_eq!(find_item(&gib, "B"), "1073741824");
    assert_eq!(find_item(&gib, "KiB"), "1048576");
    assert_eq!(find_item(&gib, "MiB"), "1024");
    assert_eq!(find_item(&gib, "b"), "8589934592");

    // 1 GB == 1000000000 B (exact)
    let gb = convert_unit_batch("1", "GB", UnitCategory::DigitalStorage, &limits, &cancel)
        .expect("GB batch");
    assert_eq!(find_item(&gb, "B"), "1000000000");
    assert_eq!(find_item(&gb, "KB"), "1000000");
    assert_eq!(find_item(&gb, "MB"), "1000");
    assert_eq!(find_item(&gb, "Gb"), "8");
}

#[test]
fn affine_temperature_conversions_exact() {
    let limits = EvalLimits::default();
    let cancel = CancellationToken::new();

    // -40 °C == -40 °F
    let neg40 =
        convert_unit_batch("-40", "C", UnitCategory::Temperature, &limits, &cancel).expect("-40 C");
    assert_eq!(find_item(&neg40, "F"), "-40");
    assert_eq!(find_item(&neg40, "K"), "233.15");

    // 100 °C == 212 °F == 373.15 K
    let boil =
        convert_unit_batch("100", "C", UnitCategory::Temperature, &limits, &cancel).expect("100 C");
    assert_eq!(find_item(&boil, "F"), "212");
    assert_eq!(find_item(&boil, "K"), "373.15");
    assert_eq!(find_item(&boil, "R"), "671.67");
}

#[test]
fn fuel_economy_reciprocal_conversions() {
    let limits = EvalLimits::default();
    let cancel = CancellationToken::new();

    // 20 km/L == 5 L/100km
    let fe = convert_unit_batch("20", "km_L", UnitCategory::FuelEconomy, &limits, &cancel)
        .expect("20 km/L");
    assert_eq!(find_item(&fe, "L_100km"), "5");

    // 5 L/100km == 20 km/L
    let inv = convert_unit_batch("5", "L_100km", UnitCategory::FuelEconomy, &limits, &cancel)
        .expect("5 L/100km");
    assert_eq!(find_item(&inv, "km_L"), "20");
}

#[test]
fn inline_expression_compatibility_for_expanded_units() {
    // 512 GiB to TB -> 512 * 1073741824 / 1e12 = 0.549755813888 TB
    let res1 = evaluate("512 GiB to TB").expect("512 GiB to TB");
    match res1 {
        EvalValue::Quantity { value, unit, .. } => {
            assert_eq!(unit, "TB");
            assert_eq!(value, "0.549755813888");
        }
        other => panic!("expected quantity, got {other:?}"),
    }

    // 100 Mbps * 2 h to GB -> 100e6 bit/s * 7200 s = 720e9 bits = 90e9 bytes = 90 GB
    let res2 = evaluate("100 Mbps * 2 h to GB").expect("100 Mbps * 2 h to GB");
    match res2 {
        EvalValue::Quantity { value, unit, .. } => {
            assert_eq!(unit, "GB");
            assert_eq!(value, "90");
        }
        other => panic!("expected quantity, got {other:?}"),
    }
}

#[test]
fn all_16_categories_convert_unit_one_cleanly() {
    let limits = EvalLimits::default();
    let cancel = CancellationToken::new();
    let samples = [
        (UnitCategory::DigitalStorage, "GB"),
        (UnitCategory::DataTransferRate, "Mbps"),
        (UnitCategory::Length, "m"),
        (UnitCategory::Mass, "kg"),
        (UnitCategory::Time, "h"),
        (UnitCategory::Frequency, "MHz"),
        (UnitCategory::Area, "m2"),
        (UnitCategory::Volume, "L"),
        (UnitCategory::Speed, "km_h"),
        (UnitCategory::Temperature, "C"),
        (UnitCategory::Pressure, "atm"),
        (UnitCategory::Energy, "kWh"),
        (UnitCategory::Power, "kW"),
        (UnitCategory::Force, "N"),
        (UnitCategory::Angle, "turn"),
        (UnitCategory::FuelEconomy, "km_L"),
    ];
    for (cat, uid) in samples {
        let batch = convert_unit_batch("1", uid, cat, &limits, &cancel)
            .unwrap_or_else(|e| panic!("failed {cat:?} ({uid}): {e:?}"));
        assert!(batch.items.len() >= 4, "{cat:?} should have >= 4 units");
    }
}
