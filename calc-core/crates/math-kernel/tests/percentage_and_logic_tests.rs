use math_kernel::{CalcError, CalcSession, CancellationToken, EvalValue, PercentageMode};

fn eval(session: &CalcSession, expr: &str) -> Result<EvalValue, CalcError> {
    let cancel = CancellationToken::new();
    session.evaluate_preview(expr, &cancel)
}

fn eval_scalar(session: &CalcSession, expr: &str) -> String {
    match eval(session, expr) {
        Ok(EvalValue::Scalar { formatted, .. }) => formatted,
        other => panic!("Expected scalar for `{expr}`, got {other:?}"),
    }
}

fn eval_bool(session: &CalcSession, expr: &str) -> bool {
    match eval(session, expr) {
        Ok(EvalValue::Boolean(b)) => b,
        other => panic!("Expected boolean for `{expr}`, got {other:?}"),
    }
}

#[test]
fn percentage_and_permille_arithmetic() {
    let session = CalcSession::new();
    assert_eq!(eval_scalar(&session, "50%"), "0.5");
    assert_eq!(eval_scalar(&session, "(20 + 30)%"), "0.5");
    assert_eq!(eval_scalar(&session, "200 * 10%"), "20");
    assert_eq!(eval_scalar(&session, "50 / 25%"), "200");
    assert_eq!(eval_scalar(&session, "200 + 10%"), "220");
    assert_eq!(eval_scalar(&session, "200 - 15%"), "170");
    assert_eq!(eval_scalar(&session, "250‰"), "0.25");
    assert_eq!(eval_scalar(&session, "1000 + 5‰"), "1005");
    assert_eq!(eval_scalar(&session, "1000 - 5‰"), "995");
    assert_eq!(eval_scalar(&session, "-50%"), "-0.5");
    assert_eq!(eval_scalar(&session, "9 + 5%"), "9.45");

    // Literal percentage mode: `B%` is treated strictly as `B / 100` even after `+` / `-`
    let mut literal_session = CalcSession::new();
    literal_session.set_percentage_mode(PercentageMode::Literal);
    assert_eq!(eval_scalar(&literal_session, "9 + 5%"), "9.05");
    assert_eq!(eval_scalar(&literal_session, "9 - 5%"), "8.95");
    assert_eq!(eval_scalar(&literal_session, "200 + 10%"), "200.1");
    assert_eq!(eval_scalar(&literal_session, "200 - 15%"), "199.85");
    assert_eq!(eval_scalar(&literal_session, "200 * 10%"), "20");
    assert_eq!(eval_scalar(&literal_session, "1000 + 5‰"), "1000.005");
}

#[test]
fn percentage_with_units() {
    let session = CalcSession::new();
    match eval(&session, "100 m + 10%") {
        Ok(EvalValue::Quantity { formatted, .. }) => assert_eq!(formatted, "110 m"),
        other => panic!("Expected quantity 110 m, got {other:?}"),
    }
}

#[test]
fn scalar_and_transcendental_comparisons() {
    let session = CalcSession::new();
    assert!(eval_bool(&session, "0.1 + 0.2 == 0.3"));
    assert!(eval_bool(&session, "50% == 0.5"));
    assert!(eval_bool(&session, "200 + 10% > 215"));
    assert!(eval_bool(&session, "sin(pi/6) == 0.5"));
    assert!(eval_bool(&session, "cos(pi/3) == 0.5"));
    assert!(!eval_bool(&session, "4.000000001 == 4"));
    assert!(eval_bool(&session, "3 != 4"));
    assert!(eval_bool(&session, "3 ≠ 4"));
    assert!(eval_bool(&session, "3 <> 4"));
    assert!(eval_bool(&session, "5 ≥ 5"));
    assert!(eval_bool(&session, "4 ≤ 5"));
}

#[test]
fn chained_inequalities_and_short_circuit() {
    let session = CalcSession::new();
    assert!(eval_bool(&session, "1 < 2 <= 2"));
    assert!(!eval_bool(&session, "5 < 3 < 10"));
    assert!(eval_bool(&session, "0 <= 50 cm < 1 m"));
    assert!(!eval_bool(&session, "0 <= 150 cm < 1 m"));
    // Short-circuit avoids division by zero on later chain link
    assert!(!eval_bool(&session, "5 < 3 < 1/0"));
}

#[test]
fn unit_comparisons_and_dimension_mismatch() {
    let session = CalcSession::new();
    assert!(eval_bool(&session, "500 cm == 5 m"));
    assert!(eval_bool(&session, "1 GiB > 1 GB"));
    assert!(eval_bool(&session, "100 °C > 200 °F"));
    assert!(eval_bool(&session, "0 °C == 273.15 K"));

    assert!(matches!(
        eval(&session, "5 m == 5 s"),
        Err(CalcError::DimensionMismatch { .. })
    ));
    assert!(matches!(
        eval(&session, "5 m > 5"),
        Err(CalcError::DimensionMismatch { .. })
    ));
}

#[test]
fn complex_and_matrix_equality_vs_ordering_error() {
    let session = CalcSession::new();
    assert!(eval_bool(&session, "(1 + i)^2 == 2i"));
    assert!(eval_bool(&session, "(1 + i)^2 != 3i"));
    assert!(eval_bool(&session, "[[1, 2], [3, 4]] == [[1, 2], [3, 4]]"));
    assert!(eval_bool(&session, "[[1, 2], [3, 4]] != [[1, 2], [3, 5]]"));

    assert_eq!(
        eval(&session, "1 + i < 2 + i"),
        Err(CalcError::OrderingUndefinedForType)
    );
    assert_eq!(
        eval(&session, "[[1, 2]] < [[3, 4]]"),
        Err(CalcError::OrderingUndefinedForType)
    );
}

#[test]
fn symbolic_cas_identity_checks_and_unbound_inequality_error() {
    let session = CalcSession::new();
    assert!(eval_bool(&session, "sin(x)^2 + cos(x)^2 == 1"));
    assert!(eval_bool(&session, "(x + 1)^2 == x^2 + 2x + 1"));
    assert!(!eval_bool(&session, "(x + 1)^2 == x^2 + 1"));
    assert!(eval_bool(&session, "x + 1 != x + 2"));
    assert!(!eval_bool(&session, "x == 2*x"));

    assert_eq!(
        eval(&session, "x < 5"),
        Err(CalcError::UnboundVariableInInequality)
    );
    assert_eq!(
        eval(&session, "0 <= x <= 10"),
        Err(CalcError::UnboundVariableInInequality)
    );
}

#[test]
fn logical_connectives_precedence_and_if_conditional() {
    let session = CalcSession::new();
    assert!(eval_bool(&session, "not (1 == 2)"));
    assert!(eval_bool(&session, "!(1 == 2)"));
    assert!(eval_bool(&session, "¬(1 == 2)"));
    assert!(eval_bool(&session, "not 1 == 2 and 3 < 4"));
    assert!(!eval_bool(&session, "1 == 2 or 3 < 4 and 5 > 6"));
    assert!(eval_bool(&session, "true xor false"));
    assert!(!eval_bool(&session, "true xor true"));
    assert!(eval_bool(&session, "1 < 2 && 3 < 4"));
    assert!(eval_bool(&session, "1 > 2 || 3 < 4"));
    assert!(eval_bool(&session, "1 < 2 ∧ 3 < 4"));
    assert!(eval_bool(&session, "1 > 2 ∨ 3 < 4"));
    assert!(eval_bool(&session, "true ⊕ false"));

    // Lazy `if(cond; then; else)` evaluates only the selected branch
    assert_eq!(eval_scalar(&session, "if(2 < 3; 10; 1/0)"), "10");
    assert_eq!(eval_scalar(&session, "if(2 > 3; 1/0; 20)"), "20");
    // Single `=` allowed unambiguously inside `if(...)` condition
    assert_eq!(eval_scalar(&session, "if(2 + 2 = 4; 42; 0)"), "42");
    assert_eq!(eval_scalar(&session, "if(2 + 2 = 5; 42; 99)"), "99");

    // Single `=` at root remains variable assignment
    let mut mut_session = CalcSession::new();
    assert_eq!(
        mut_session.commit_expression("x = 5"),
        Ok(EvalValue::Scalar {
            formatted: "5".to_string(),
            exact_rational: None,
        })
    );
    assert!(eval_bool(&mut_session, "x == 5"));
}

#[test]
fn comparison_respects_cancellation_token() {
    let session = CalcSession::new();
    let cancel = CancellationToken::new();
    cancel.cancel();
    let res = session.evaluate_preview("1 < 2 < 3 and 4 < 5", &cancel);
    assert_eq!(res, Err(CalcError::Cancelled));
}
