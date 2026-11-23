use math_kernel::{
    evaluate, evaluate_with_limits, CalcError, CancellationToken, EvalLimits, EvalValue, ParseMode,
};

fn eval_f64(expr: &str) -> f64 {
    match evaluate(expr).unwrap_or_else(|e| panic!("eval({expr}) failed: {e:?}")) {
        EvalValue::Scalar { formatted, .. } => formatted
            .parse::<f64>()
            .unwrap_or_else(|_| panic!("not f64: {formatted}")),
        other => panic!("expected scalar for {expr}, got {other:?}"),
    }
}

#[test]
fn inline_symbolic_and_point_derivatives() {
    // Symbolic derivative: d/dx(x^3) -> 3*x^2
    let sym = evaluate("d/dx(x^3)").expect("d/dx(x^3)");
    assert!(matches!(sym, EvalValue::Symbolic { .. }));

    // Symbolic derivative with arbitrary variable: d/dt(t^2)
    let sym_t = evaluate("d/dt(t^2)").expect("d/dt(t^2)");
    assert!(matches!(sym_t, EvalValue::Symbolic { .. }));

    // Point numerical derivative: d/dx(x^2) | x = 2 -> exact "4" (no finite-difference drift)
    match evaluate("d/dx(x^2) | x = 2").expect("d/dx(x^2) | x = 2") {
        EvalValue::Scalar { formatted, .. } => assert_eq!(formatted, "4"),
        other => panic!("expected exact scalar 4, got {other:?}"),
    }

    // Precision-sensitive derivative must NOT be rounded away: d/dx(x^2 + 0.000000001*x) | x = 2 == 4.000000001
    match evaluate("d/dx(x^2 + 0.000000001*x) | x = 2").expect("precision-sensitive deriv") {
        EvalValue::Scalar { formatted, .. } => assert_eq!(formatted, "4.000000001"),
        other => panic!("expected exact scalar 4.000000001, got {other:?}"),
    }

    // Point numerical derivative: d/dx(x^3) | x = 2 -> 12
    let val = eval_f64("d/dx(x^3) | x = 2");
    assert!((val - 12.0).abs() < 1e-12, "got {val}");

    // d/dx(x^3 * sin(x)) | x = 2 -> 3*4*sin(2) + 8*cos(2)
    let expected = 12.0 * 2.0_f64.sin() + 8.0 * 2.0_f64.cos();
    let val2 = eval_f64("d/dx(x^3 * sin(x)) | x = 2");
    assert!(
        (val2 - expected).abs() < 1e-5,
        "expected {expected}, got {val2}"
    );
}

#[test]
fn inline_definite_integral_and_series() {
    // ∫(0, π) sin(x) dx == 2
    let area = eval_f64("∫(0, π) sin(x) dx");
    assert!((area - 2.0).abs() < 1e-6, "got {area}");

    // Semicolon separator and alternate variable dt: ∫(0; 2) 3*t^2 dt == 8
    let area_t = eval_f64("∫(0; 2) 3*t^2 dt");
    assert!((area_t - 8.0).abs() < 1e-6, "got {area_t}");

    // Summation: ∑(k = 1, 10) k^2 == 385
    let sum = eval_f64("∑(k = 1, 10) k^2");
    assert!((sum - 385.0).abs() < 1e-9, "got {sum}");

    // Product: ∏(k = 1, 5) k == 120
    let prod = eval_f64("∏(k = 1, 5) k");
    assert!((prod - 120.0).abs() < 1e-9, "got {prod}");
}

#[test]
fn inline_equation_solver_with_and_without_guess() {
    // solve(x^2 - 2 = 0, x) -> sqrt(2) ~= 1.41421356
    let root = eval_f64("solve(x^2 - 2 = 0, x)");
    assert!(
        (root.abs() - std::f64::consts::SQRT_2).abs() < 1e-6,
        "got {root}"
    );

    // solve(2*x + 3 = 11, x, 1) -> 4
    let root2 = eval_f64("solve(2*x + 3 = 11, x, 1)");
    assert!((root2 - 4.0).abs() < 1e-6, "got {root2}");
}

#[test]
fn incomplete_templates_return_incomplete_status() {
    let limits = EvalLimits::default();
    let cancel = CancellationToken::new();

    for incomplete in [
        "d/dx()",
        "∫(, )  dx",
        "∫(0, 1)  dx",
        "∑(k = , ) ",
        "∏(k = 1, 5) ",
        "solve( = 0, x)",
        "sin()",
    ] {
        let res = evaluate_with_limits(incomplete, ParseMode::LivePreview, &limits, &cancel);
        assert_eq!(
            res,
            Err(CalcError::Incomplete),
            "expected Incomplete for `{incomplete}`, got {res:?}"
        );
    }
}
