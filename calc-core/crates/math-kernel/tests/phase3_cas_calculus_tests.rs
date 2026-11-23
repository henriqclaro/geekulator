use math_kernel::{
    evaluate_with_limits, CalcError, CalcSession, CancellationToken, EvalLimits, EvalValue,
    ParseMode, ResourceLimitKind,
};

fn eval_strict(expr: &str) -> Result<EvalValue, CalcError> {
    let mut session = CalcSession::new();
    session.commit_expression(expr)
}

fn assert_scalar_close(res: Result<EvalValue, CalcError>, expected: f64, eps: f64) {
    match res {
        Ok(EvalValue::Scalar { formatted, .. }) => {
            let parsed: f64 = formatted
                .parse()
                .unwrap_or_else(|e| panic!("failed to parse '{formatted}': {e}"));
            assert!(
                (parsed - expected).abs() <= eps,
                "expected {expected} ± {eps}, got {parsed} (raw: '{formatted}')"
            );
        }
        other => panic!("expected Scalar close to {expected}, got {other:?}"),
    }
}

#[test]
fn symbolic_simplification_and_unbound_variables() {
    // Pythagorean identity simplifies directly to exact 1
    assert_eq!(
        eval_strict("sin(x)^2 + cos(x)^2"),
        Ok(EvalValue::Scalar {
            formatted: "1".to_string(),
            exact_rational: None,
        })
    );

    // Like-term collection with unbound variable
    match eval_strict("2*x + 3*x + 0") {
        Ok(EvalValue::Symbolic {
            expression,
            variables,
            ..
        }) => {
            assert_eq!(expression, "5*x");
            assert_eq!(variables, vec!["x".to_string()]);
        }
        other => panic!("expected Symbolic 5*x, got {other:?}"),
    }

    // Cancellation to zero
    assert_eq!(
        eval_strict("x - x"),
        Ok(EvalValue::Scalar {
            formatted: "0".to_string(),
            exact_rational: None,
        })
    );
}

#[test]
fn symbolic_polynomial_expansion() {
    match eval_strict("expand((x + 1)^2)") {
        Ok(EvalValue::Symbolic {
            expression,
            pretty,
            variables,
            ..
        }) => {
            assert!(expression.contains("x^2"));
            assert!(expression.contains("2*x"));
            assert!(expression.contains("1"));
            assert!(pretty.contains("x²"));
            assert_eq!(variables, vec!["x".to_string()]);
        }
        other => panic!("expected expanded polynomial, got {other:?}"),
    }

    match eval_strict("expand((x + 2)*(x - 3))") {
        Ok(EvalValue::Symbolic { expression, .. }) => {
            // x^2 - x - 6
            assert!(expression.contains("x^2"));
            assert!(expression.contains("6"));
        }
        other => panic!("expected expanded product, got {other:?}"),
    }
}

#[test]
fn symbolic_differentiation_rules() {
    // Product + power + trig rule: d/dx (x^3 * sin(x)) = 3*x^2*sin(x) + x^3*cos(x)
    match eval_strict("diff(x^3 * sin(x); x)") {
        Ok(EvalValue::Symbolic {
            expression,
            pretty,
            variables,
            ..
        }) => {
            assert!(
                expression.contains("3*x^2*sin(x)") || expression.contains("sin(x)*3*x^2"),
                "got: {expression}"
            );
            assert!(
                expression.contains("x^3*cos(x)") || expression.contains("cos(x)*x^3"),
                "got: {expression}"
            );
            assert!(pretty.contains("x²") && pretty.contains("x³"));
            assert_eq!(variables, vec!["x".to_string()]);

            // Cross-check symbolic derivative numerically at x = 1.3
            let mut session = CalcSession::new();
            let _ = session.commit_expression("x = 1.3").unwrap();
            let expected = 3.0 * 1.3_f64.powi(2) * 1.3_f64.sin() + 1.3_f64.powi(3) * 1.3_f64.cos();
            assert_scalar_close(session.commit_expression(&expression), expected, 1e-10);
        }
        other => panic!("expected Symbolic derivative, got {other:?}"),
    }

    // Chain rule: d/dx exp(2*x) = 2*exp(2*x)
    match eval_strict("diff(exp(2*x); x)") {
        Ok(EvalValue::Symbolic { expression, .. }) => {
            let mut session = CalcSession::new();
            let _ = session.commit_expression("x = 0.5").unwrap();
            assert_scalar_close(
                session.commit_expression(&expression),
                2.0 * (1.0_f64).exp(),
                1e-10,
            );
        }
        other => panic!("expected Symbolic chain rule derivative, got {other:?}"),
    }
}

#[test]
fn numerical_calculus_nderiv_integrate_sum_prod_solve() {
    // Ridders' numerical derivative: d/dx (x^3) at x = 2 -> 12
    assert_scalar_close(eval_strict("nderiv(x^3; x; 2)"), 12.0, 1e-8);
    assert_scalar_close(
        eval_strict("nderiv(sin(x); x; pi/3)"),
        (std::f64::consts::FRAC_PI_3).cos(),
        1e-8,
    );

    // Adaptive Gauss-Kronrod quadrature: Gaussian integral ~ sqrt(pi)
    assert_scalar_close(
        eval_strict("integrate(exp(-x^2); x; -5; 5)"),
        std::f64::consts::PI.sqrt(),
        1e-9,
    );
    assert_scalar_close(eval_strict("integrate(x^2; x; 0; 3)"), 9.0, 1e-9);
    assert_scalar_close(eval_strict("integrate(sin(x); x; 0; pi)"), 2.0, 1e-9);

    // Exact finite summation & product
    assert_eq!(
        eval_strict("sum(k^2; k; 1; 100)"),
        Ok(EvalValue::Scalar {
            formatted: "338350".to_string(),
            exact_rational: None,
        })
    );
    assert_eq!(
        eval_strict("prod(k; k; 1; 6)"),
        Ok(EvalValue::Scalar {
            formatted: "720".to_string(),
            exact_rational: None,
        })
    );

    // Root finding (Newton-Raphson / Brent)
    assert_scalar_close(eval_strict("solve(x^2 - 2; x; 1)"), 2.0_f64.sqrt(), 1e-9);
    assert_scalar_close(
        eval_strict("solve(cos(x) - x; x; 0.5)"),
        0.739085133215,
        1e-9,
    );
}

#[test]
fn numerical_calculus_guardrails_and_cancellation() {
    // Non-convergent root search (x^2 + 1 = 0 has no real root) aborts cleanly with ResourceLimitExceeded
    assert_eq!(
        eval_strict("solve(x^2 + 1; x; 0)"),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::StepBudget,
        })
    );

    // Highly oscillatory integral under tight step budget aborts cleanly
    let tight_limits = EvalLimits {
        max_steps: 200,
        ..EvalLimits::default()
    };
    assert_eq!(
        evaluate_with_limits(
            "integrate(sin(500*x); x; 0; 10)",
            ParseMode::Strict,
            &tight_limits,
            &CancellationToken::new(),
        ),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::StepBudget,
        })
    );

    // Cooperative cancellation aborts immediately
    let cancel = CancellationToken::new();
    cancel.cancel();
    assert_eq!(
        evaluate_with_limits(
            "integrate(exp(-x^2); x; -5; 5)",
            ParseMode::Strict,
            &EvalLimits::default(),
            &cancel,
        ),
        Err(CalcError::Cancelled)
    );
}
