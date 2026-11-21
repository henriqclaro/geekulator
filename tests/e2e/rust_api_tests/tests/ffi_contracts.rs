use std::sync::Arc;
use std::thread;
use std::time::Instant;

use calc_ffi::{
    CalcEngine, CancelHandle, EvalResult, FfiCalcError, FfiEvalValue, FfiResourceLimitKind,
    FfiSyntaxErrorKind,
};

#[test]
fn t1_f9_02_ffi_evaluate_preview_success() {
    let engine = CalcEngine::new();
    let handle = CancelHandle::new();
    let res: EvalResult = engine.evaluate_preview("2(3+4".to_string(), handle);
    assert!(res.ok);
    assert!(res.error.is_none());
    match res.value {
        Some(FfiEvalValue::Scalar { formatted, .. }) => assert_eq!(formatted, "14"),
        other => panic!("unexpected FFI value: {other:?}"),
    }
}

#[test]
fn t1_f9_03_ffi_commit_expression_success() {
    let engine = CalcEngine::new();
    let res = engine.commit_expression("0.1+0.2".to_string());
    assert!(res.ok);
    assert!(res.error.is_none());
    match res.value {
        Some(FfiEvalValue::Scalar { formatted, .. }) => assert_eq!(formatted, "0.3"),
        other => panic!("unexpected FFI value: {other:?}"),
    }
}

#[test]
fn t1_f9_04_ffi_cancel_handle_cancels_preview() {
    let engine = CalcEngine::new();
    let handle = CancelHandle::new();
    assert!(!handle.is_cancelled());
    handle.cancel();
    assert!(handle.is_cancelled());
    let res = engine.evaluate_preview("2+2".to_string(), handle);
    assert!(!res.ok);
    assert!(res.value.is_none());
    assert!(matches!(res.error, Some(FfiCalcError::Cancelled)));
}

#[test]
fn t1_f9_05_ffi_error_dtos_never_panic() {
    let engine = CalcEngine::new();
    let div0 = engine.commit_expression("1/0".to_string());
    assert!(!div0.ok);
    assert!(matches!(div0.error, Some(FfiCalcError::DivisionByZero)));

    let bomb = engine.commit_expression("9^(9^9)".to_string());
    assert!(!bomb.ok);
    assert!(matches!(
        bomb.error,
        Some(FfiCalcError::ResourceLimitExceeded {
            kind: FfiResourceLimitKind::ExponentTooLarge
        })
    ));
}

#[test]
fn t2_f8_05_lossless_calc_error_to_ffi_mapping() {
    let engine = CalcEngine::new();
    assert!(matches!(
        engine.commit_expression(String::new()).error,
        Some(FfiCalcError::EmptyInput)
    ));
    assert!(matches!(
        engine.commit_expression("2 @ 3".to_string()).error,
        Some(FfiCalcError::Syntax {
            kind: FfiSyntaxErrorKind::UnexpectedToken,
            position: 2,
            ..
        })
    ));
    assert!(matches!(
        engine.commit_expression("1/0".to_string()).error,
        Some(FfiCalcError::DivisionByZero)
    ));
    assert!(matches!(
        engine.commit_expression("9^(9^9)".to_string()).error,
        Some(FfiCalcError::ResourceLimitExceeded {
            kind: FfiResourceLimitKind::ExponentTooLarge
        })
    ));
    let h = CancelHandle::new();
    h.cancel();
    assert!(matches!(
        engine.evaluate_preview("1+1".to_string(), h).error,
        Some(FfiCalcError::Cancelled)
    ));
    assert!(matches!(
        engine.commit_expression("(-2)^0.5".to_string()).error,
        Some(FfiCalcError::IndeterminateOrNonReal)
    ));
}

#[test]
fn t2_f9_01_ffi_empty_and_whitespace() {
    let engine = CalcEngine::new();
    let h = CancelHandle::new();
    let r1 = engine.evaluate_preview(String::new(), h);
    assert!(!matches!(r1.error, Some(FfiCalcError::InternalError)));
    let r2 = engine.commit_expression("   ".to_string());
    assert!(!r2.ok);
    assert!(matches!(r2.error, Some(FfiCalcError::EmptyInput)));
}

#[test]
fn t2_f9_02_ffi_preview_vs_commit_divergence() {
    let engine = CalcEngine::new();
    let h = CancelHandle::new();
    let prev = engine.evaluate_preview("(2+3".to_string(), h);
    assert!(prev.ok);
    assert!(matches!(
        prev.value,
        Some(FfiEvalValue::Scalar { ref formatted, .. }) if formatted == "5"
    ));

    let comm = engine.commit_expression("(2+3".to_string());
    assert!(!comm.ok);
    assert!(matches!(
        comm.error,
        Some(FfiCalcError::Syntax {
            kind: FfiSyntaxErrorKind::UnclosedParenthesis,
            ..
        })
    ));
}

#[test]
fn t2_f9_03_ffi_nine_tower_latency_bound() {
    let engine = CalcEngine::new();
    let t0 = Instant::now();
    let res = engine.commit_expression("9^(9^9)".to_string());
    let elapsed_ms = t0.elapsed().as_millis();
    assert!(
        elapsed_ms < 500,
        "9^(9^9) across FFI took {elapsed_ms}ms (>= 500ms)"
    );
    assert!(!res.ok);
    assert!(matches!(
        res.error,
        Some(FfiCalcError::ResourceLimitExceeded {
            kind: FfiResourceLimitKind::ExponentTooLarge
        })
    ));
}

#[test]
fn t2_f9_04_ffi_multithreaded_safety() {
    let engine = CalcEngine::new();
    let mut handles = Vec::new();
    for i in 0..8 {
        let eng = Arc::clone(&engine);
        handles.push(thread::spawn(move || {
            for j in 0..10 {
                let h = CancelHandle::new();
                let p = eng.evaluate_preview(format!("{i}+{j}"), h);
                assert!(p.ok);
                assert!(!matches!(p.error, Some(FfiCalcError::InternalError)));
                let c = eng.commit_expression(format!("{i}*{j}+1"));
                assert!(c.ok);
                assert!(!matches!(c.error, Some(FfiCalcError::InternalError)));
            }
        }));
    }
    for h in handles {
        h.join().expect("FFI worker thread panicked");
    }
}

#[test]
fn t2_f9_05_ffi_large_valid_output() {
    let engine = CalcEngine::new();
    let res_exact = engine.commit_expression("2^70".to_string());
    assert!(res_exact.ok);
    match res_exact.value {
        Some(FfiEvalValue::Scalar { formatted, .. }) => {
            assert_eq!(formatted, "1180591620717411303424");
        }
        other => panic!("unexpected FFI value for 2^70: {other:?}"),
    }

    let res = engine.commit_expression("2^10000".to_string());
    assert!(res.ok);
    match res.value {
        Some(FfiEvalValue::Scalar { formatted, .. }) => {
            let is_sci = formatted.starts_with("1.995063116") && formatted.ends_with("e3010");
            let is_full_decimal = formatted.len() == 3011 && formatted.starts_with("1995063116");
            assert!(
                is_sci || is_full_decimal,
                "unexpected 2^10000 formatting across FFI: {formatted:?}"
            );
        }
        other => panic!("unexpected FFI value: {other:?}"),
    }
}

#[test]
fn t3_07_resource_limits_across_ffi() {
    let engine = CalcEngine::new();
    let r1 = engine.commit_expression("9^(9^9)".to_string());
    assert!(matches!(
        r1.error,
        Some(FfiCalcError::ResourceLimitExceeded {
            kind: FfiResourceLimitKind::ExponentTooLarge
        })
    ));

    let deep = format!("{}1", "-".repeat(130));
    let r2 = engine.commit_expression(deep);
    assert!(matches!(
        r2.error,
        Some(FfiCalcError::ResourceLimitExceeded {
            kind: FfiResourceLimitKind::AstDepth
        })
    ));
}

#[test]
fn t3_08_cancel_handle_and_engine_recovery() {
    let engine = CalcEngine::new();
    let h = CancelHandle::new();
    h.cancel();
    let cancelled = engine.evaluate_preview("2(3+4)".to_string(), h);
    assert!(!cancelled.ok);
    assert!(matches!(cancelled.error, Some(FfiCalcError::Cancelled)));

    let recovered = engine.commit_expression("2+2".to_string());
    assert!(recovered.ok);
    assert!(matches!(
        recovered.value,
        Some(FfiEvalValue::Scalar { ref formatted, .. }) if formatted == "4"
    ));
}

#[test]
fn t3_09_scalar_rational_metadata_across_ffi() {
    let engine = CalcEngine::new();
    let r1 = engine.commit_expression("1/3".to_string());
    assert!(r1.ok);
    match r1.value {
        Some(FfiEvalValue::Scalar {
            formatted,
            exact_rational,
        }) => {
            assert!(formatted.starts_with("0.333"));
            assert!(exact_rational.is_some());
        }
        other => panic!("unexpected FFI value: {other:?}"),
    }

    let r2 = engine.commit_expression("(1/3)*3".to_string());
    assert!(r2.ok);
    assert!(matches!(
        r2.value,
        Some(FfiEvalValue::Scalar { ref formatted, .. }) if formatted == "1"
    ));
}

#[test]
fn t3_10_ffi_preview_parity() {
    let engine = CalcEngine::new();
    let h = CancelHandle::new();
    let prev = engine.evaluate_preview("2(3+4".to_string(), h);
    assert!(prev.ok);
    assert!(matches!(
        prev.value,
        Some(FfiEvalValue::Scalar { ref formatted, .. }) if formatted == "14"
    ));

    let strict = engine.commit_expression("2(3+4".to_string());
    assert!(!strict.ok);
    assert!(matches!(
        strict.error,
        Some(FfiCalcError::Syntax {
            kind: FfiSyntaxErrorKind::UnclosedParenthesis,
            ..
        })
    ));
}

#[test]
fn t4_04_financial_precision_ffi() {
    let engine = CalcEngine::new();
    let cases = [
        ("1000.00 * (1 + 0.05)^3 - 1000", "157.625"),
        ("(19.99 + 0.01) * 3", "60"),
        ("(0.1 + 0.2) * 100", "30"),
        ("(100 / 3) * 3", "100"),
    ];
    for (expr, expected) in cases {
        let res = engine.commit_expression(expr.to_string());
        assert!(res.ok, "expr failed: {expr}");
        match res.value {
            Some(FfiEvalValue::Scalar { formatted, .. }) => assert_eq!(formatted, expected),
            other => panic!("unexpected FFI value for {expr}: {other:?}"),
        }
    }
}

#[test]
fn t4_05_concurrent_ffi_preview_burst_and_commit() {
    let engine = CalcEngine::new();
    let mut prev_handles: Vec<Arc<CancelHandle>> = Vec::new();
    for i in 0..20 {
        if let Some(prev) = prev_handles.last() {
            prev.cancel();
        }
        let h = CancelHandle::new();
        prev_handles.push(Arc::clone(&h));
        let r = engine.evaluate_preview(format!("2({i}+1"), h);
        assert!(r.ok);
    }

    for prev in &prev_handles[..19] {
        assert!(prev.is_cancelled());
        let aborted = engine.evaluate_preview("2+2".to_string(), Arc::clone(prev));
        assert!(matches!(aborted.error, Some(FfiCalcError::Cancelled)));
    }

    let t0 = Instant::now();
    let bomb = engine.commit_expression("9^(9^9)".to_string());
    assert!(t0.elapsed().as_millis() < 500);
    assert!(matches!(
        bomb.error,
        Some(FfiCalcError::ResourceLimitExceeded {
            kind: FfiResourceLimitKind::ExponentTooLarge
        })
    ));

    let div0 = engine.commit_expression("1/0".to_string());
    assert!(matches!(div0.error, Some(FfiCalcError::DivisionByZero)));

    let final_res = engine.commit_expression("2(0.1+0.2)^2".to_string());
    assert!(final_res.ok);
    assert!(matches!(
        final_res.value,
        Some(FfiEvalValue::Scalar { ref formatted, .. }) if formatted == "0.18"
    ));
}
