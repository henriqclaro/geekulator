use std::sync::Arc;
use std::thread;

use math_kernel::{
    evaluate, evaluate_with_limits, CalcError, CalcSession, CancellationToken, DomainKind,
    EvalLimits, EvalValue, ExtensionDomain, ParseMode, ResourceLimitKind, Viewport2D,
};

#[test]
fn exponent_bombs_and_overflow_guardrails() {
    assert_eq!(
        evaluate("9^(9^9)"),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::ExponentTooLarge
        })
    );
    assert_eq!(
        evaluate("2^(2^30)"),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::ExponentTooLarge
        })
    );
    assert_eq!(
        evaluate("10^100000"),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::ExponentTooLarge
        })
    );
}

#[test]
fn division_by_zero_and_indeterminate_forms() {
    assert_eq!(evaluate("1 / 0"), Err(CalcError::DivisionByZero));
    assert_eq!(evaluate("1 / (2 - 2)"), Err(CalcError::DivisionByZero));
    assert_eq!(evaluate("0 / 0"), Err(CalcError::DivisionByZero));
    assert_eq!(evaluate("0 ^ 0"), Err(CalcError::IndeterminateOrNonReal));
}

#[test]
fn deeply_nested_parentheses_hit_ast_depth_limit() {
    let deep = format!("{}1{}", "(".repeat(200), ")".repeat(200));
    assert_eq!(
        evaluate(&deep),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::AstDepth
        })
    );
}

#[test]
fn malformed_syntax_recovery_in_preview_vs_strict_errors() {
    let limits = EvalLimits::default();
    let cancel = CancellationToken::new();

    // LivePreview auto-closes unclosed parentheses and strips trailing operators gracefully
    let preview_ok = evaluate_with_limits("2*(3+4", ParseMode::LivePreview, &limits, &cancel)
        .expect("preview recovers unclosed paren");
    assert_eq!(
        preview_ok,
        EvalValue::Scalar {
            formatted: "14".to_string(),
            exact_rational: None,
        }
    );

    let trailing_op = evaluate_with_limits("5 + ", ParseMode::LivePreview, &limits, &cancel);
    assert!(matches!(
        trailing_op,
        Err(CalcError::Syntax {
            kind: math_kernel::SyntaxErrorKind::TrailingOperator,
            ..
        })
    ));

    // Strict mode rejects malformed inputs with structured syntax errors
    assert!(matches!(evaluate("2*(3+4"), Err(CalcError::Syntax { .. })));
    assert!(matches!(evaluate("5 + "), Err(CalcError::Syntax { .. })));
    assert!(matches!(evaluate("))1+2"), Err(CalcError::Syntax { .. })));
}

#[test]
fn singular_and_oversized_matrix_guardrails() {
    assert_eq!(
        evaluate("inv([[1, 2], [2, 4]])"),
        Err(CalcError::SingularMatrix)
    );
    assert_eq!(
        evaluate("linsolve([[1, 2], [2, 4]]; [[3], [6]])"),
        Err(CalcError::SingularMatrix)
    );
    assert_eq!(
        evaluate("[[1, 2], [3, 4]] + [[1, 2, 3]]"),
        Err(CalcError::InvalidMatrixDimensions)
    );

    // Construct a 33x1 matrix literal exceeding default max_matrix_dim = 32
    let big_rows: Vec<String> = (0..33).map(|i| format!("[{i}]")).collect();
    let big_mat = format!("[{}]", big_rows.join(", "));
    assert_eq!(
        evaluate(&big_mat),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::MatrixTooLarge
        })
    );
}

#[test]
fn oscillatory_integral_respects_step_budget_without_hanging() {
    let limits = EvalLimits {
        max_steps: 2_000,
        ..EvalLimits::default()
    };
    let cancel = CancellationToken::new();
    let res = evaluate_with_limits(
        "integrate(sin(10000 * x); x; 0; 10)",
        ParseMode::Strict,
        &limits,
        &cancel,
    );
    // Must terminate quickly (either StepBudget exceeded or converged within budget)
    assert!(
        res.is_ok()
            || matches!(
                res,
                Err(CalcError::ResourceLimitExceeded {
                    kind: ResourceLimitKind::StepBudget
                })
            ),
        "unexpected oscillatory integral result: {res:?}"
    );
}

#[test]
fn rapid_cancellation_stress_test_across_threads() {
    let mut handles = Vec::new();
    for i in 0..8 {
        handles.push(thread::spawn(move || {
            let session = CalcSession::new();
            for iter in 0..25 {
                let token = CancellationToken::new();
                token.cancel();
                let eval_res = session.evaluate_preview("integrate(sin(x^2); x; 0; 5)", &token);
                assert_eq!(eval_res, Err(CalcError::Cancelled));

                let plot_res = session.sample_plots(
                    &[format!("sin({} * x)", (i + iter) % 5 + 1)],
                    Viewport2D::default(),
                    &token,
                );
                assert_eq!(plot_res, Err(CalcError::Cancelled));
            }
        }));
    }
    for h in handles {
        h.join().expect("stress worker thread panicked");
    }
}

struct MockFinancialDomain;

impl ExtensionDomain for MockFinancialDomain {
    fn kind(&self) -> DomainKind {
        DomainKind::Financial
    }

    fn eval_function(
        &self,
        name: &str,
        args: &[f64],
        _limits: &EvalLimits,
        cancel: &CancellationToken,
    ) -> Option<Result<f64, CalcError>> {
        if name != "simple_fv" {
            return None;
        }
        if let Err(e) = cancel.check() {
            return Some(Err(e));
        }
        if args.len() != 3 {
            return Some(Err(CalcError::WrongArgumentCount {
                name: name.to_string(),
                expected: 3,
                found: args.len(),
            }));
        }
        // Future value with simple interest: pv * (1 + r * n)
        Some(Ok(args[0] * (1.0 + args[1] * args[2])))
    }
}

#[test]
fn extension_domain_plugs_in_without_modifying_parser() {
    let mut session = CalcSession::new();
    session.register_extension(Arc::new(MockFinancialDomain));
    assert_eq!(session.extensions().len(), 1);

    let res = session
        .commit_expression("simple_fv(1000; 0.05; 4)")
        .expect("custom extension function should evaluate");
    assert_eq!(
        res,
        EvalValue::Scalar {
            formatted: "1200".to_string(),
            exact_rational: None,
        }
    );
}
