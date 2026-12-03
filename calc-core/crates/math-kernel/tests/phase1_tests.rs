use std::time::Instant;

use math_kernel::{
    evaluate_with_limits, format_engineering_str, format_scientific_str, prime_factorize_str,
    AngleMode, CalcError, CalcSession, CancellationToken, EvalLimits, EvalValue, ParseMode,
    ResourceLimitKind, SyntaxErrorKind,
};

fn eval_strict(input: &str) -> Result<EvalValue, CalcError> {
    evaluate_with_limits(
        input,
        ParseMode::Strict,
        &EvalLimits::default(),
        &CancellationToken::new(),
    )
}

fn eval_preview(input: &str) -> Result<EvalValue, CalcError> {
    evaluate_with_limits(
        input,
        ParseMode::LivePreview,
        &EvalLimits::default(),
        &CancellationToken::new(),
    )
}

fn scalar(formatted: &str) -> EvalValue {
    EvalValue::Scalar {
        formatted: formatted.to_string(),
        exact_rational: None,
    }
}

fn assert_scalar_close(val: Result<EvalValue, CalcError>, expected: f64, eps: f64) {
    match val {
        Ok(EvalValue::Scalar { formatted, .. }) => {
            let parsed: f64 = formatted
                .parse()
                .unwrap_or_else(|e| panic!("failed to parse '{formatted}' as f64: {e}"));
            assert!(
                (parsed - expected).abs() <= eps,
                "expected {expected} ± {eps}, got {parsed} (raw: '{formatted}')"
            );
        }
        other => panic!("expected Scalar close to {expected}, got {other:?}"),
    }
}

// =========================================================================
// Phase 0 Regression Guardrails
// =========================================================================

#[test]
fn p0_exact_arithmetic_and_precedence() {
    assert_eq!(eval_strict("0.1 + 0.2"), Ok(scalar("0.3")));
    assert_eq!(eval_strict("1.5 * 1.5"), Ok(scalar("2.25")));
    assert_eq!(eval_strict("(1 / 3) * 3"), Ok(scalar("1")));
    assert_eq!(eval_strict("2 + 3 * 4"), Ok(scalar("14")));
    assert_eq!(eval_strict("2 ^ 3 ^ 2"), Ok(scalar("512")));
    assert_eq!(eval_strict("-2^2"), Ok(scalar("-4")));
    assert_eq!(eval_strict("(-2)^2"), Ok(scalar("4")));
    assert_eq!(eval_strict("2(3+4)"), Ok(scalar("14")));
    assert_eq!(eval_strict("(2+3)(4+5)"), Ok(scalar("45")));
    assert_eq!(eval_strict("(2+3)4"), Ok(scalar("20")));
    assert_eq!(eval_preview("2*(3+4"), Ok(scalar("14")));
    assert_eq!(eval_strict("0^0"), Err(CalcError::IndeterminateOrNonReal));
    assert_eq!(eval_strict("1/0"), Err(CalcError::DivisionByZero));
    assert!(matches!(
        eval_strict("1_000"),
        Err(CalcError::Syntax {
            kind: SyntaxErrorKind::UnexpectedToken,
            ..
        })
    ));
    assert!(matches!(
        eval_strict("1e"),
        Err(CalcError::Syntax {
            kind: SyntaxErrorKind::InvalidNumber,
            ..
        })
    ));
}

#[test]
fn p0_resource_limits_and_cancellation() {
    let start = Instant::now();
    assert_eq!(
        eval_strict("9^(9^9)"),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::ExponentTooLarge,
        })
    );
    assert!(start.elapsed().as_millis() < 100);

    let cancel = CancellationToken::new();
    cancel.cancel();
    assert_eq!(
        evaluate_with_limits(
            "sin(1) + cos(1)",
            ParseMode::Strict,
            &EvalLimits::default(),
            &cancel
        ),
        Err(CalcError::Cancelled)
    );
}

// =========================================================================
// Phase 1: Transcendental Functions Across RAD / DEG / GRAD
// =========================================================================

#[test]
fn trig_identities_radians() {
    let mut session = CalcSession::new();
    session.set_angle_mode(AngleMode::Radians);

    assert_eq!(session.commit_expression("sin(0)"), Ok(scalar("0")));
    assert_eq!(session.commit_expression("cos(0)"), Ok(scalar("1")));
    assert_eq!(session.commit_expression("tan(0)"), Ok(scalar("0")));
    assert_eq!(session.commit_expression("sin(pi/2)"), Ok(scalar("1")));
    assert_eq!(session.commit_expression("cos(pi/2)"), Ok(scalar("0")));
    assert_eq!(session.commit_expression("sin(pi)"), Ok(scalar("0")));
    assert_eq!(session.commit_expression("cos(pi)"), Ok(scalar("-1")));
    assert_eq!(session.commit_expression("tan(pi/4)"), Ok(scalar("1")));
    assert_eq!(
        session.commit_expression("sin(0.7)^2 + cos(0.7)^2"),
        Ok(scalar("1"))
    );
    assert_eq!(
        session.commit_expression("tan(pi/2)"),
        Err(CalcError::DomainError)
    );
    assert_scalar_close(
        session.commit_expression("asin(0.5)"),
        std::f64::consts::FRAC_PI_6,
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("acos(0.5)"),
        std::f64::consts::FRAC_PI_3,
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("atan(1)"),
        std::f64::consts::FRAC_PI_4,
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("atan2(1; -1)"),
        3.0 * std::f64::consts::FRAC_PI_4,
        1e-12,
    );
}

#[test]
fn trig_identities_degrees_and_gradians() {
    let mut session = CalcSession::new();
    session.set_angle_mode(AngleMode::Degrees);

    assert_eq!(session.commit_expression("sin(90)"), Ok(scalar("1")));
    assert_eq!(session.commit_expression("cos(90)"), Ok(scalar("0")));
    assert_eq!(session.commit_expression("sin(180)"), Ok(scalar("0")));
    assert_eq!(session.commit_expression("cos(180)"), Ok(scalar("-1")));
    assert_scalar_close(session.commit_expression("sin(30)"), 0.5, 1e-15);
    assert_scalar_close(session.commit_expression("tan(45)"), 1.0, 1e-15);
    assert_scalar_close(session.commit_expression("asin(0.5)"), 30.0, 1e-12);
    assert_scalar_close(session.commit_expression("acos(0)"), 90.0, 1e-12);
    assert_scalar_close(session.commit_expression("atan(1)"), 45.0, 1e-12);
    assert_scalar_close(session.commit_expression("atan2(1; 1)"), 45.0, 1e-12);

    session.set_angle_mode(AngleMode::Gradians);
    assert_eq!(session.commit_expression("sin(100)"), Ok(scalar("1")));
    assert_eq!(session.commit_expression("cos(100)"), Ok(scalar("0")));
    assert_eq!(session.commit_expression("cos(200)"), Ok(scalar("-1")));
    assert_scalar_close(session.commit_expression("atan(1)"), 50.0, 1e-12);
}

#[test]
fn hyperbolic_log_exp_roots_and_factorial_gamma() {
    let mut session = CalcSession::new();

    assert_eq!(session.commit_expression("sinh(0)"), Ok(scalar("0")));
    assert_eq!(session.commit_expression("cosh(0)"), Ok(scalar("1")));
    assert_eq!(session.commit_expression("tanh(0)"), Ok(scalar("0")));
    assert_scalar_close(
        session.commit_expression("cosh(1.2)^2 - sinh(1.2)^2"),
        1.0,
        1e-15,
    );
    assert_scalar_close(session.commit_expression("tanh(1)"), 1.0_f64.tanh(), 1e-15);

    assert_eq!(session.commit_expression("ln(1)"), Ok(scalar("0")));
    assert_scalar_close(session.commit_expression("ln(e)"), 1.0, 1e-15);
    assert_scalar_close(session.commit_expression("exp(ln(7.5))"), 7.5, 1e-14);
    assert_scalar_close(session.commit_expression("log10(1000)"), 3.0, 1e-15);
    assert_scalar_close(session.commit_expression("log(1024; 2)"), 10.0, 1e-14);
    assert_eq!(
        session.commit_expression("ln(0)"),
        Err(CalcError::DomainError)
    );

    assert_eq!(session.commit_expression("sqrt(144)"), Ok(scalar("12")));
    assert_eq!(session.commit_expression("√81"), Ok(scalar("9")));
    assert_eq!(session.commit_expression("cbrt(27)"), Ok(scalar("3")));
    assert_eq!(session.commit_expression("cbrt(-8)"), Ok(scalar("-2")));
    assert_eq!(session.commit_expression("abs(-42.5)"), Ok(scalar("42.5")));

    assert_eq!(session.commit_expression("0!"), Ok(scalar("1")));
    assert_eq!(session.commit_expression("5!"), Ok(scalar("120")));
    assert_eq!(
        session.commit_expression("factorial(10)"),
        Ok(scalar("3628800"))
    );
    // Gamma(0.5) == sqrt(pi), 0.5! == Gamma(1.5) == sqrt(pi)/2
    assert_scalar_close(
        session.commit_expression("gamma(0.5)"),
        std::f64::consts::PI.sqrt(),
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("0.5!"),
        std::f64::consts::PI.sqrt() / 2.0,
        1e-12,
    );
    assert_eq!(
        session.commit_expression("factorial(-1)"),
        Err(CalcError::DomainError)
    );
}

// =========================================================================
// Phase 1: Complex Numbers & Euler's Identity
// =========================================================================

#[test]
fn complex_arithmetic_roots_polar_and_euler_identity() {
    let mut session = CalcSession::new();
    session.set_angle_mode(AngleMode::Degrees);

    // Euler's identity: e^(i*pi) + 1 == 0
    assert_eq!(session.commit_expression("e^(i*pi) + 1"), Ok(scalar("0")));
    assert_eq!(session.commit_expression("e^(i*π) + 1"), Ok(scalar("0")));
    assert_eq!(session.commit_expression("i^2"), Ok(scalar("-1")));
    assert_eq!(
        session.commit_expression("(1 + i) * (1 - i)"),
        Ok(scalar("2"))
    );
    assert_eq!(session.commit_expression("abs(3 + 4i)"), Ok(scalar("5")));

    // Roots of negative numbers
    match session.commit_expression("sqrt(-4)") {
        Ok(EvalValue::Complex {
            formatted_rect,
            magnitude,
            angle,
            formatted_polar,
            ..
        }) => {
            assert_eq!(formatted_rect, "2i");
            assert_eq!(magnitude, "2");
            assert_eq!(angle, "90");
            assert_eq!(formatted_polar, "2 ∠ 90°");
        }
        other => panic!("expected Complex 2i, got {other:?}"),
    }

    match session.commit_expression("(-2)^0.5") {
        Ok(EvalValue::Complex { re, im, .. }) => {
            assert_eq!(re, "0");
            let im_val: f64 = im.parse().expect("im float");
            assert!((im_val - 2.0_f64.sqrt()).abs() < 1e-12);
        }
        other => panic!("expected Complex sqrt(-2), got {other:?}"),
    }

    // Complex arithmetic (3 + 4i) / (1 + 2i) = (11 - 2i) / 5 = 2.2 - 0.4i
    match session.commit_expression("(3 + 4i) / (1 + 2i)") {
        Ok(EvalValue::Complex { formatted_rect, .. }) => {
            assert_eq!(formatted_rect, "2.2 - 0.4i");
        }
        other => panic!("expected 2.2 - 0.4i, got {other:?}"),
    }

    // Complex power: i^i = e^(-pi/2)
    assert_scalar_close(
        session.commit_expression("i^i"),
        (-std::f64::consts::FRAC_PI_2).exp(),
        1e-12,
    );
}

// =========================================================================
// Phase 1: Persistent Session Scope, User Functions & JSON Serialization
// =========================================================================

#[test]
fn session_variables_functions_and_json_roundtrip() {
    let mut session = CalcSession::new();
    session.set_angle_mode(AngleMode::Degrees);

    assert_eq!(session.commit_expression("x = 5.2"), Ok(scalar("5.2")));
    assert_eq!(session.commit_expression("2*x"), Ok(scalar("10.4")));
    assert_eq!(session.commit_expression("ans + 0.6"), Ok(scalar("11")));

    // Multi-parameter user function
    assert!(session.commit_expression("f(a; b) = a^2 + 2*b").is_ok());
    assert_eq!(session.commit_expression("f(3; 4)"), Ok(scalar("17")));
    assert_eq!(session.commit_expression("f(x; 1)"), Ok(scalar("29.04")));

    // Nested user function calling another user function
    assert!(session.commit_expression("g(t) = f(t; t + 1)").is_ok());
    assert_eq!(session.commit_expression("g(3)"), Ok(scalar("17")));

    // Reserved names rejected
    assert_eq!(
        session.commit_expression("pi = 3"),
        Err(CalcError::InvalidDefinition)
    );
    assert_eq!(
        session.commit_expression("f(a; a) = a"),
        Err(CalcError::InvalidDefinition)
    );

    // Wrong argument count
    assert_eq!(
        session.commit_expression("f(3)"),
        Err(CalcError::WrongArgumentCount {
            name: "f".to_string(),
            expected: 2,
            found: 1,
        })
    );

    // JSON export & restore into fresh session
    let json = session.export_json().expect("export json");
    let mut restored = CalcSession::new();
    restored.import_json(&json).expect("import json");
    assert_eq!(restored.angle_mode(), AngleMode::Degrees);
    assert_eq!(restored.commit_expression("g(3)"), Ok(scalar("17")));
    assert_eq!(restored.commit_expression("x * 10"), Ok(scalar("52")));
    assert_eq!(restored.commit_expression("sin(90)"), Ok(scalar("1")));
}

#[test]
fn recursive_function_hits_call_depth_or_step_guardrail() {
    let mut session = CalcSession::new();
    assert!(session.commit_expression("loop(n) = loop(n + 1)").is_ok());
    let start = Instant::now();
    let res = session.commit_expression("loop(0)");
    assert!(
        matches!(
            res,
            Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::CallDepth | ResourceLimitKind::StepBudget,
            })
        ),
        "expected CallDepth or StepBudget, got {res:?}"
    );
    assert!(start.elapsed().as_millis() < 200);
}

#[test]
fn prime_factorization_and_scientific_formatting() {
    let limits = EvalLimits::default();
    let cancel = CancellationToken::new();
    assert_eq!(
        prime_factorize_str("360", &limits, &cancel).unwrap(),
        Some("2^3 × 3^2 × 5".to_string())
    );
    assert_eq!(
        prime_factorize_str("97", &limits, &cancel).unwrap(),
        Some("97".to_string())
    );
    assert_eq!(prime_factorize_str("1", &limits, &cancel).unwrap(), None);
    assert_eq!(
        format_scientific_str("123456000", 24),
        Some("1.23456e8".to_string())
    );
}

#[test]
fn complete_trig_hyperbolic_and_expanded_factorial_gamma() {
    let mut session = CalcSession::new();
    session.set_angle_mode(AngleMode::Radians);

    // Reciprocal circular trig
    assert_scalar_close(session.commit_expression("csc(pi/6)"), 2.0, 1e-12);
    assert_scalar_close(session.commit_expression("sec(pi/3)"), 2.0, 1e-12);
    assert_scalar_close(session.commit_expression("cot(pi/4)"), 1.0, 1e-12);
    assert_eq!(
        session.commit_expression("csc(0)"),
        Err(CalcError::DomainError)
    );
    assert_eq!(
        session.commit_expression("cot(0)"),
        Err(CalcError::DomainError)
    );

    // Inverse reciprocal circular trig
    assert_scalar_close(
        session.commit_expression("acsc(2)"),
        std::f64::consts::FRAC_PI_6,
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("asec(2)"),
        std::f64::consts::FRAC_PI_3,
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("acot(1)"),
        std::f64::consts::FRAC_PI_4,
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("acot(0)"),
        std::f64::consts::FRAC_PI_2,
        1e-12,
    );
    assert_eq!(
        session.commit_expression("acsc(0)"),
        Err(CalcError::DomainError)
    );
    assert_eq!(
        session.commit_expression("asec(0)"),
        Err(CalcError::DomainError)
    );

    // Degrees mode for reciprocal & inverse trig
    session.set_angle_mode(AngleMode::Degrees);
    assert_scalar_close(session.commit_expression("csc(30)"), 2.0, 1e-12);
    assert_scalar_close(session.commit_expression("sec(60)"), 2.0, 1e-12);
    assert_scalar_close(session.commit_expression("cot(45)"), 1.0, 1e-12);
    assert_scalar_close(session.commit_expression("acsc(2)"), 30.0, 1e-12);
    assert_scalar_close(session.commit_expression("asec(2)"), 60.0, 1e-12);
    assert_scalar_close(session.commit_expression("acot(1)"), 45.0, 1e-12);
    session.set_angle_mode(AngleMode::Radians);

    // Reciprocal & inverse hyperbolic trig
    assert_scalar_close(session.commit_expression("sech(0)"), 1.0, 1e-12);
    assert_scalar_close(
        session.commit_expression("csch(1)"),
        1.0 / 1.0_f64.sinh(),
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("coth(1)"),
        1.0_f64.cosh() / 1.0_f64.sinh(),
        1e-12,
    );
    assert_eq!(
        session.commit_expression("csch(0)"),
        Err(CalcError::DomainError)
    );
    assert_eq!(
        session.commit_expression("coth(0)"),
        Err(CalcError::DomainError)
    );

    assert_scalar_close(
        session.commit_expression("asinh(1)"),
        1.0_f64.asinh(),
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("asinh(-2)"),
        (-2.0_f64).asinh(),
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("acosh(2)"),
        2.0_f64.acosh(),
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("atanh(0.5)"),
        0.5_f64.atanh(),
        1e-12,
    );
    assert_eq!(
        session.commit_expression("atanh(1)"),
        Err(CalcError::DomainError)
    );

    assert_scalar_close(
        session.commit_expression("acsch(1)"),
        1.0_f64.asinh(),
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("asech(0.5)"),
        2.0_f64.acosh(),
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("acoth(2)"),
        0.5_f64.atanh(),
        1e-12,
    );
    assert_eq!(
        session.commit_expression("acoth(1)"),
        Err(CalcError::DomainError)
    );

    // Expanded-domain factorial via Gamma: x! = Gamma(x + 1)
    let sqrt_pi = std::f64::consts::PI.sqrt();
    assert_eq!(session.commit_expression("0!"), Ok(scalar("1")));
    assert_eq!(session.commit_expression("5!"), Ok(scalar("120")));
    assert_scalar_close(session.commit_expression("0.5!"), 0.5 * sqrt_pi, 1e-12);
    assert_scalar_close(session.commit_expression("2.5!"), 1.875 * sqrt_pi, 1e-12);
    assert_scalar_close(session.commit_expression("(-0.5)!"), sqrt_pi, 1e-12);
    assert_scalar_close(session.commit_expression("(-1.5)!"), -2.0 * sqrt_pi, 1e-12);
    assert_eq!(
        session.commit_expression("(-1)!"),
        Err(CalcError::DomainError)
    );
    assert_eq!(
        session.commit_expression("(-2)!"),
        Err(CalcError::DomainError)
    );

    // Plotting x!, gamma(x), csc(x), asinh(x) via eval_ast_f64
    let cancel = CancellationToken::new();
    let vp = math_kernel::Viewport2D {
        x_min: -3.5,
        x_max: 4.0,
        y_min: -5.0,
        y_max: 10.0,
        max_points_per_curve: 512,
    };
    let batch = session
        .sample_plots(
            &[
                "x!".to_string(),
                "csc(x)".to_string(),
                "asinh(x)".to_string(),
            ],
            vp,
            &cancel,
        )
        .expect("plot expanded factorial and trig");
    assert_eq!(batch.curves.len(), 3);
    assert!(
        batch.curves[0].segments.len() >= 2,
        "x! should split cleanly at negative integer poles"
    );
    assert!(!batch.curves[1].segments.is_empty());
    assert!(!batch.curves[2].segments.is_empty());
}

#[test]
fn alternative_notations_power_delimiters_superscripts_roots_and_aliases() {
    let mut session = CalcSession::new();
    session.set_angle_mode(AngleMode::Degrees);

    // `**` for right-associative exponentiation
    assert_eq!(session.commit_expression("2 ** 3"), Ok(scalar("8")));
    assert_eq!(session.commit_expression("2**3**2"), Ok(scalar("512")));
    assert_eq!(session.commit_expression("(-2) ** 3"), Ok(scalar("-8")));

    // Middle dots `·` / `⋅` for multiplication & `:` for division
    assert_eq!(session.commit_expression("6 · 7"), Ok(scalar("42")));
    assert_eq!(session.commit_expression("6 ⋅ 7"), Ok(scalar("42")));
    assert_eq!(session.commit_expression("42 : 6"), Ok(scalar("7")));

    // Curly braces `{}` as grouping delimiters
    assert_eq!(
        session.commit_expression("2 * {3 + (4 - 1)}"),
        Ok(scalar("12"))
    );

    // Logical tilde `~` for negation
    assert_eq!(
        session.commit_expression("~(2 > 3)"),
        Ok(EvalValue::Boolean(true))
    );

    // Unicode superscript powers (positive & negative)
    assert_eq!(session.commit_expression("2³ + 3²"), Ok(scalar("17")));
    assert_eq!(session.commit_expression("10⁻³"), Ok(scalar("0.001")));

    // Unicode cube root `∛` (with implicit multiplication)
    assert_eq!(session.commit_expression("∛27"), Ok(scalar("3")));
    assert_eq!(session.commit_expression("2∛8"), Ok(scalar("4")));

    // Trig & inverse trig spelling aliases
    assert_scalar_close(session.commit_expression("sen(30)"), 0.5, 1e-12);
    assert_scalar_close(session.commit_expression("tg(45)"), 1.0, 1e-12);
    assert_scalar_close(session.commit_expression("arcsin(0.5)"), 30.0, 1e-12);
    assert_scalar_close(session.commit_expression("arccos(0.5)"), 60.0, 1e-12);
    assert_scalar_close(session.commit_expression("arctan(1)"), 45.0, 1e-12);
}

#[test]
fn comma_decimals_polar_complex_and_implicit_imaginary_multiplication() {
    let mut session = CalcSession::new();
    session.set_angle_mode(AngleMode::Degrees);

    // 1. Comma decimal inputs (including leading comma, scientific notation, live trailing comma, units, CAS)
    assert_eq!(session.commit_expression("1,5 + 2,25"), Ok(scalar("3.75")));
    assert_eq!(session.commit_expression(",5 * 4"), Ok(scalar("2")));
    assert_eq!(session.commit_expression("1,5e3"), Ok(scalar("1500")));
    assert_scalar_close(session.commit_expression("sin(30,0)"), 0.5, 1e-12);
    assert_eq!(
        session.evaluate_preview("1,", &CancellationToken::new()),
        Ok(scalar("1"))
    );
    match session.commit_expression("1,5 km to m").unwrap() {
        EvalValue::Quantity {
            formatted, unit, ..
        } => {
            assert_eq!(formatted, "1500 m");
            assert_eq!(unit, "m");
        }
        other => panic!("expected Quantity 1500 m, got {other:?}"),
    }
    assert_scalar_close(
        session.commit_expression("solve(x^2 - 2,25 = 0, x)"),
        1.5,
        1e-9,
    );
    // Comma-separated lists/matrices/integrals with spaces still work cleanly
    assert_eq!(
        session.commit_expression("mean([2, 4, 6])"),
        Ok(scalar("4"))
    );
    assert_eq!(
        session.commit_expression("det([[1, 2], [3, 4]])"),
        Ok(scalar("-2"))
    );

    // 2. Polar complex phasor operator `∠`
    match session.commit_expression("1∠90").unwrap() {
        EvalValue::Complex { formatted_rect, .. } => assert_eq!(formatted_rect, "i"),
        other => panic!("expected Complex i, got {other:?}"),
    }
    assert_eq!(session.commit_expression("2∠180"), Ok(scalar("-2")));
    assert_eq!(session.commit_expression("5∠0"), Ok(scalar("5")));
    match session.commit_expression("2∠-90").unwrap() {
        EvalValue::Complex { formatted_rect, .. } => assert_eq!(formatted_rect, "-2i"),
        other => panic!("expected Complex -2i, got {other:?}"),
    }
    match session.commit_expression("5∠30° * 2∠60°").unwrap() {
        EvalValue::Complex { formatted_rect, .. } => assert_eq!(formatted_rect, "10i"),
        other => panic!("expected Complex 10i, got {other:?}"),
    }
    match session.commit_expression("2,5∠0 + 1,5∠90").unwrap() {
        EvalValue::Complex { formatted_rect, .. } => assert_eq!(formatted_rect, "2.5 + 1.5i"),
        other => panic!("expected Complex 2.5 + 1.5i, got {other:?}"),
    }
    // Radians mode with both radians and explicit `°` override
    session.set_angle_mode(AngleMode::Radians);
    match session.commit_expression("1∠(π/2)").unwrap() {
        EvalValue::Complex { formatted_rect, .. } => assert_eq!(formatted_rect, "i"),
        other => panic!("expected Complex i in rad, got {other:?}"),
    }
    match session.commit_expression("1∠90°").unwrap() {
        EvalValue::Complex { formatted_rect, .. } => assert_eq!(formatted_rect, "i"),
        other => panic!("expected Complex i with explicit degree unit, got {other:?}"),
    }

    // 3. Implicit multiplication with `i` and constants (`i(pi)` == `(pi)i`, `iπ` == `πi`, etc.)
    let lhs = session.commit_expression("i(pi)").unwrap();
    let rhs = session.commit_expression("(pi)i").unwrap();
    assert_eq!(lhs, rhs);
    let ipi = session.commit_expression("iπ").unwrap();
    let pii = session.commit_expression("πi").unwrap();
    assert_eq!(ipi, pii);
    assert_eq!(ipi, lhs);
    assert_scalar_close(
        session.commit_expression("pi(2)"),
        2.0 * std::f64::consts::PI,
        1e-12,
    );
    assert_scalar_close(
        session.commit_expression("e(3)"),
        3.0 * std::f64::consts::E,
        1e-12,
    );
    match session.commit_expression("i(3 + 4i)").unwrap() {
        EvalValue::Complex { formatted_rect, .. } => assert_eq!(formatted_rect, "-4 + 3i"),
        other => panic!("expected Complex -4 + 3i, got {other:?}"),
    }

    // 4. Consecutive imaginary units (`ii`, `iii`, `iiii`, `2iii`, `iii(2)`)
    assert_eq!(session.commit_expression("ii"), Ok(scalar("-1")));
    match session.commit_expression("iii").unwrap() {
        EvalValue::Complex { formatted_rect, .. } => assert_eq!(formatted_rect, "-i"),
        other => panic!("expected Complex -i, got {other:?}"),
    }
    assert_eq!(session.commit_expression("iiii"), Ok(scalar("1")));
    match session.commit_expression("iiiii").unwrap() {
        EvalValue::Complex { formatted_rect, .. } => assert_eq!(formatted_rect, "i"),
        other => panic!("expected Complex i, got {other:?}"),
    }
    match session.commit_expression("2iii").unwrap() {
        EvalValue::Complex { formatted_rect, .. } => assert_eq!(formatted_rect, "-2i"),
        other => panic!("expected Complex -2i, got {other:?}"),
    }
    match session.commit_expression("iii(2)").unwrap() {
        EvalValue::Complex { formatted_rect, .. } => assert_eq!(formatted_rect, "-2i"),
        other => panic!("expected Complex -2i, got {other:?}"),
    }
    assert_eq!(session.commit_expression("iii^2"), Ok(scalar("-1")));
    assert_eq!(session.commit_expression("5 – 2"), Ok(scalar("3")));
}

#[test]
fn combinatorics_number_theory_rounding_logs_and_engineering_notation() {
    let mut session = CalcSession::new();

    // Combinatorics (exact arbitrary-precision)
    assert_eq!(
        session.commit_expression("nCr(52; 5)"),
        Ok(scalar("2598960"))
    );
    assert_eq!(session.commit_expression("comb(10; 3)"), Ok(scalar("120")));
    assert_eq!(
        session.commit_expression("nCr(100; 50) == 100891344545564193334812497256"),
        Ok(EvalValue::Boolean(true))
    );
    assert_eq!(session.commit_expression("nPr(10; 3)"), Ok(scalar("720")));
    assert_eq!(session.commit_expression("perm(5; 5)"), Ok(scalar("120")));
    assert_eq!(session.commit_expression("nCr(5; 8)"), Ok(scalar("0")));
    assert_eq!(session.commit_expression("nPr(5; 8)"), Ok(scalar("0")));

    // Number theory: gcd / mdc, lcm / mmc, mod
    assert_eq!(session.commit_expression("gcd(48; 18)"), Ok(scalar("6")));
    assert_eq!(session.commit_expression("mdc(-48; 18)"), Ok(scalar("6")));
    assert_eq!(session.commit_expression("lcm(12; 18)"), Ok(scalar("36")));
    assert_eq!(session.commit_expression("mmc(21; 6)"), Ok(scalar("42")));
    assert_eq!(session.commit_expression("mod(17; 5)"), Ok(scalar("2")));
    assert_eq!(session.commit_expression("mod(-1; 5)"), Ok(scalar("4")));
    assert_eq!(session.commit_expression("mod(5.5; 2)"), Ok(scalar("1.5")));
    assert_eq!(
        session.commit_expression("mod(10; 0)"),
        Err(CalcError::DivisionByZero)
    );

    // Rounding, sign, log2, and log(x; base)
    assert_eq!(session.commit_expression("floor(3.7)"), Ok(scalar("3")));
    assert_eq!(session.commit_expression("floor(-3.2)"), Ok(scalar("-4")));
    assert_eq!(session.commit_expression("ceil(3.2)"), Ok(scalar("4")));
    assert_eq!(session.commit_expression("ceil(-3.7)"), Ok(scalar("-3")));
    assert_eq!(session.commit_expression("round(2.5)"), Ok(scalar("3")));
    assert_eq!(session.commit_expression("round(-2.5)"), Ok(scalar("-3")));
    assert_eq!(
        session.commit_expression("round(3.14159; 2)"),
        Ok(scalar("3.14"))
    );
    assert_eq!(
        session.commit_expression("round(1234.5; -2)"),
        Ok(scalar("1200"))
    );
    assert_eq!(session.commit_expression("sign(-42)"), Ok(scalar("-1")));
    assert_eq!(session.commit_expression("sgn(0)"), Ok(scalar("0")));
    assert_eq!(session.commit_expression("sign(7.5)"), Ok(scalar("1")));
    assert_scalar_close(session.commit_expression("log2(1024)"), 10.0, 1e-14);
    assert_scalar_close(session.commit_expression("log(81; 3)"), 4.0, 1e-14);
    assert_scalar_close(session.commit_expression("log(1000)"), 3.0, 1e-14);

    // Engineering notation (exponents multiples of 3)
    assert_eq!(
        format_engineering_str("12500", 12),
        Some("12.5e3".to_string())
    );
    assert_eq!(
        format_engineering_str("0.00045", 12),
        Some("450e-6".to_string())
    );
    assert_eq!(
        format_engineering_str("1000000", 12),
        Some("1e6".to_string())
    );
    assert_eq!(
        format_engineering_str("-0.00000075", 12),
        Some("-750e-9".to_string())
    );
    assert_eq!(format_engineering_str("0", 12), Some("0".to_string()));
}
