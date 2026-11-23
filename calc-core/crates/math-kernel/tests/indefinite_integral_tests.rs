use math_kernel::{
    evaluate, evaluate_with_limits, CalcError, CancellationToken, EvalLimits, EvalValue, ParseMode,
};

#[test]
fn indefinite_integrals_cover_polynomials_power_and_reciprocal() {
    // Polynomial via inline `∫ ... dx`
    let res = evaluate("∫ x^2 dx").expect("x^2 integral");
    match res {
        EvalValue::Symbolic {
            expression,
            pretty,
            plottable_expression,
            variables,
        } => {
            assert!(
                expression.ends_with(" + C"),
                "expected + C in '{expression}'"
            );
            assert!(pretty.ends_with(" + C"), "expected + C in '{pretty}'");
            assert!(
                !plottable_expression.contains('C'),
                "plottable_expression must omit + C, got '{plottable_expression}'"
            );
            assert_eq!(variables, vec!["x".to_string()]);
        }
        other => panic!("expected Symbolic, got {other:?}"),
    }

    // Reciprocal: ∫ 1/x dx -> ln(abs(x)) + C
    let inv = evaluate("∫ 1/x dx").expect("1/x integral");
    match inv {
        EvalValue::Symbolic {
            expression,
            plottable_expression,
            ..
        } => {
            assert!(
                plottable_expression.contains("ln(abs(x))"),
                "got '{plottable_expression}'"
            );
            assert!(expression.ends_with(" + C"));
        }
        other => panic!("expected Symbolic, got {other:?}"),
    }

    // Parenthesized polynomial integrand: ∫ (x + 1)^2 dx
    let poly = evaluate("∫ (x + 1)^2 dx").expect("(x+1)^2 integral");
    assert!(matches!(poly, EvalValue::Symbolic { .. }));

    // 2-argument alias: integrate(3*x^2; x)
    let alias = evaluate("integrate(3*x^2; x)").expect("integrate alias");
    match alias {
        EvalValue::Symbolic {
            expression,
            plottable_expression,
            ..
        } => {
            assert_eq!(plottable_expression, "x^3");
            assert_eq!(expression, "x^3 + C");
        }
        other => panic!("expected Symbolic, got {other:?}"),
    }
}

#[test]
fn indefinite_integrals_cover_trig_hyperbolic_exp_log_linear_sub_and_ibp() {
    // Linear trig: ∫ sin(2*x) dx
    let sin2 = evaluate("∫ sin(2*x) dx").expect("sin(2x)");
    match sin2 {
        EvalValue::Symbolic {
            plottable_expression,
            ..
        } => assert!(
            plottable_expression.contains("cos(2*x)")
                || plottable_expression.contains("cos(2 * x)"),
            "got '{plottable_expression}'"
        ),
        other => panic!("expected Symbolic, got {other:?}"),
    }

    // sec(x)^2 -> tan(x)
    let sec2 = evaluate("∫ sec(x)^2 dx").expect("sec(x)^2");
    match sec2 {
        EvalValue::Symbolic {
            plottable_expression,
            ..
        } => assert_eq!(plottable_expression, "tan(x)"),
        other => panic!("expected Symbolic, got {other:?}"),
    }

    // 1/(1 + x^2) -> atan(x)
    let atan_res = evaluate("∫ 1/(1 + x^2) dx").expect("1/(1+x^2)");
    match atan_res {
        EvalValue::Symbolic {
            plottable_expression,
            ..
        } => assert_eq!(plottable_expression, "atan(x)"),
        other => panic!("expected Symbolic, got {other:?}"),
    }

    // 1/sqrt(1 - x^2) -> asin(x)
    let asin_res = evaluate("∫ 1/sqrt(1 - x^2) dx").expect("1/sqrt(1-x^2)");
    match asin_res {
        EvalValue::Symbolic {
            plottable_expression,
            ..
        } => assert_eq!(plottable_expression, "asin(x)"),
        other => panic!("expected Symbolic, got {other:?}"),
    }

    // Exponential & log: ∫ e^(3*t) dt and ∫ ln(x) dx
    let exp_t = evaluate("∫ e^(3*t) dt").expect("e^(3t)");
    match exp_t {
        EvalValue::Symbolic {
            plottable_expression,
            variables,
            ..
        } => {
            assert!(
                plottable_expression.contains("e^"),
                "got '{plottable_expression}'"
            );
            assert_eq!(variables, vec!["t".to_string()]);
        }
        other => panic!("expected Symbolic, got {other:?}"),
    }

    let ln_x = evaluate("∫ ln(x) dx").expect("ln(x)");
    match ln_x {
        EvalValue::Symbolic {
            plottable_expression,
            ..
        } => assert!(
            plottable_expression.contains("ln(x)"),
            "got '{plottable_expression}'"
        ),
        other => panic!("expected Symbolic, got {other:?}"),
    }

    // Canonical IBP: ∫ x*sin(x) dx and ∫ x*e^(2*x) dx
    let x_sin = evaluate("∫ x*sin(x) dx").expect("x*sin(x)");
    match x_sin {
        EvalValue::Symbolic {
            plottable_expression,
            ..
        } => {
            assert!(
                plottable_expression.contains("sin(x)") && plottable_expression.contains("cos(x)"),
                "got '{plottable_expression}'"
            );
        }
        other => panic!("expected Symbolic, got {other:?}"),
    }

    let x_exp = evaluate("∫ x*e^(2*x) dx").expect("x*e^(2x)");
    match x_exp {
        EvalValue::Symbolic {
            plottable_expression,
            ..
        } => assert!(
            plottable_expression.contains("e^"),
            "got '{plottable_expression}'"
        ),
        other => panic!("expected Symbolic, got {other:?}"),
    }
}

#[test]
fn non_elementary_integrand_returns_no_closed_form_and_respects_cancel_and_limits() {
    let err = evaluate("∫ e^(x^2) dx").expect_err("e^(x^2) has no elementary antiderivative");
    assert_eq!(err, CalcError::NoClosedFormAntiderivative);

    // Pre-cancelled token aborts immediately
    let pre_cancelled = CancellationToken::new();
    pre_cancelled.cancel();
    let cancelled_err = evaluate_with_limits(
        "∫ x^2 + sin(x) dx",
        ParseMode::Strict,
        &EvalLimits::default(),
        &pre_cancelled,
    )
    .expect_err("must cancel");
    assert_eq!(cancelled_err, CalcError::Cancelled);

    // Tight step budget aborts cleanly
    let cancel = CancellationToken::new();
    let tiny_limits = EvalLimits {
        max_steps: 2,
        ..EvalLimits::default()
    };
    let limit_err = evaluate_with_limits(
        "∫ x^2 + sin(x) + cos(x) dx",
        ParseMode::Strict,
        &tiny_limits,
        &cancel,
    )
    .expect_err("must hit step budget");
    assert!(matches!(limit_err, CalcError::ResourceLimitExceeded { .. }));
}
