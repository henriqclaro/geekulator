use std::error::Error;
use std::fmt::Debug;
use std::thread;
use std::time::Instant;

use math_kernel::{
    CalcError, CalcSession, CancellationToken, EvalLimits, EvalValue, ExtensionDomain,
    ResourceLimitKind, SyntaxErrorKind,
};

fn build_balanced_sum(depth: usize) -> String {
    if depth == 0 {
        return "1".to_string();
    }
    let half = build_balanced_sum(depth - 1);
    format!("({half}+{half})")
}

fn assert_error_traits<T: Error + Clone + PartialEq + Eq + Debug>() {}
#[allow(dead_code)]
fn assert_extension_domain_bound<T: ExtensionDomain>(_: &T) {}

#[test]
fn t1_f3_05_invalid_token_source_span() {
    let mut session = CalcSession::new();
    let err = session
        .commit_expression("2 @ 3")
        .expect_err("expected syntax error for '@'");
    match err {
        CalcError::Syntax {
            kind: SyntaxErrorKind::UnexpectedToken,
            position,
            length,
        } => {
            assert_eq!(position, 2);
            assert!(length >= 1);
        }
        other => panic!("unexpected error variant: {other:?}"),
    }
}

#[test]
fn t1_f6_01_fresh_token_uncancelled() {
    let tok = CancellationToken::new();
    assert!(!tok.is_cancelled());
    assert!(tok.check().is_ok());
}

#[test]
fn t1_f6_02_cancel_flips_flag() {
    let tok = CancellationToken::new();
    tok.cancel();
    assert!(tok.is_cancelled());
    assert_eq!(tok.check(), Err(CalcError::Cancelled));
}

#[test]
fn t1_f6_03_cloned_token_shares_state() {
    let tok = CancellationToken::new();
    let clone = tok.clone();
    clone.cancel();
    assert!(tok.is_cancelled());
    assert_eq!(tok.check(), Err(CalcError::Cancelled));
}

#[test]
fn t1_f6_04_precancelled_eval_aborts() {
    let tok = CancellationToken::new();
    tok.cancel();
    let session = CalcSession::new();
    let res = session.evaluate_preview("2+3*4", &tok);
    assert_eq!(res, Err(CalcError::Cancelled));
}

#[test]
fn t1_f6_05_concurrent_thread_cancellation() {
    let tok = CancellationToken::new();
    let cancel_handle = tok.clone();
    let expr = build_balanced_sum(12);
    let handle = thread::spawn(move || {
        cancel_handle.cancel();
    });
    let session = CalcSession::new();
    let res = session.evaluate_preview(&expr, &tok);
    handle.join().expect("canceller thread panicked");
    assert!(matches!(res, Ok(_) | Err(CalcError::Cancelled)));
    assert_eq!(
        session.evaluate_preview("1+1", &tok),
        Err(CalcError::Cancelled)
    );
}

#[test]
fn t1_f7_01_eval_value_scalar_exact_decimal() {
    let mut session = CalcSession::new();
    let val = session
        .commit_expression("0.1 + 0.2")
        .expect("0.1 + 0.2 must evaluate");
    match val {
        EvalValue::Scalar { formatted, .. } => assert_eq!(formatted, "0.3"),
        _ => panic!("expected Scalar"),
    }
}

#[test]
fn t1_f7_02_eval_value_scalar_rational_metadata() {
    let mut session = CalcSession::new();
    let val = session
        .commit_expression("1 / 3")
        .expect("1 / 3 must evaluate");
    match val {
        EvalValue::Scalar {
            formatted,
            exact_rational,
        } => {
            assert!(
                formatted.starts_with("0.333"),
                "unexpected formatted value: {formatted}"
            );
            assert_eq!(
                exact_rational,
                Some(("1".to_string(), "3".to_string()))
            );
        }
        _ => panic!("expected Scalar"),
    }
}

#[test]
fn t1_f7_03_eval_value_non_exhaustive_match() {
    let mut session = CalcSession::new();
    let val = session.commit_expression("2 + 2").expect("2 + 2 must pass");
    let rendered = match val {
        EvalValue::Scalar { formatted, .. } => formatted,
        _ => String::from("future_variant"),
    };
    assert_eq!(rendered, "4");
}

#[test]
fn t1_f7_04_extension_domain_public_trait() {
    // Compile-time contract check that math_kernel::ExtensionDomain is publicly exported
    // and usable as a generic trait bound without assuming uncontracted methods or dyn safety.
    fn _accepts_domain<T: ExtensionDomain>(_d: Option<&T>) {}
    let _ = std::mem::size_of::<Option<&CalcSession>>();
}

#[test]
fn t1_f7_05_session_preview_commit_isolation() {
    let mut session = CalcSession::new();
    let committed = session.commit_expression("42").expect("42 must commit");
    assert!(matches!(
        committed,
        EvalValue::Scalar { ref formatted, .. } if formatted == "42"
    ));

    let tok = CancellationToken::new();
    let preview = session
        .evaluate_preview("99", &tok)
        .expect("preview must succeed via &self");
    assert!(matches!(
        preview,
        EvalValue::Scalar { ref formatted, .. } if formatted == "99"
    ));
}

#[test]
fn t1_f8_01_calc_error_traits() {
    assert_error_traits::<CalcError>();
}

#[test]
fn t1_f8_02_calc_error_core_variants_distinct() {
    let mut session = CalcSession::new();
    let tok_cancelled = CancellationToken::new();
    tok_cancelled.cancel();

    let e_empty = session.commit_expression("").unwrap_err();
    let e_syntax = session.commit_expression("1+").unwrap_err();
    let e_div0 = session.commit_expression("1/0").unwrap_err();
    let e_limit = session.commit_expression("9^(9^9)").unwrap_err();
    let e_cancel = session.evaluate_preview("2+2", &tok_cancelled).unwrap_err();
    let e_nonreal = session.commit_expression("(-2)^0.5").unwrap_err();

    let all = [e_empty, e_syntax, e_div0, e_limit, e_cancel, e_nonreal];
    for i in 0..all.len() {
        for j in (i + 1)..all.len() {
            assert_ne!(all[i], all[j], "variants {i} and {j} must be distinct");
        }
    }
}

#[test]
fn t1_f8_04_syntax_error_kinds_covered() {
    let mut session = CalcSession::new();
    assert!(matches!(
        session.commit_expression("@"),
        Err(CalcError::Syntax {
            kind: SyntaxErrorKind::UnexpectedToken,
            ..
        })
    ));
    assert!(matches!(
        session.commit_expression("(1+2"),
        Err(CalcError::Syntax {
            kind: SyntaxErrorKind::UnclosedParenthesis,
            ..
        })
    ));
    assert!(matches!(
        session.commit_expression("1+2)"),
        Err(CalcError::Syntax {
            kind: SyntaxErrorKind::UnexpectedClosingParenthesis,
            ..
        })
    ));
    assert!(matches!(
        session.commit_expression("1..2"),
        Err(CalcError::Syntax {
            kind: SyntaxErrorKind::InvalidNumber,
            ..
        })
    ));
    assert!(matches!(
        session.commit_expression("1+"),
        Err(CalcError::Syntax {
            kind: SyntaxErrorKind::TrailingOperator | SyntaxErrorKind::UnexpectedEof,
            ..
        })
    ));
}

#[test]
fn t1_f8_05_resource_limit_kinds_covered() {
    let limits = EvalLimits::default();
    assert_eq!(limits.max_ast_depth, 128);
    assert_eq!(limits.max_steps, 10_000);
    assert_eq!(limits.max_operand_bits, 16_384);
    assert_eq!(limits.max_exponent_abs, 10_000);
    assert_eq!(limits.working_precision, 64);
    assert_eq!(limits.display_precision, 24);

    let mut session = CalcSession::new();
    let ast_bomb = format!("{}1", "-".repeat(130));
    assert_eq!(
        session.commit_expression(&ast_bomb),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::AstDepth
        })
    );
    assert_eq!(
        session.commit_expression("9^(9^9)"),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::ExponentTooLarge
        })
    );
    assert_eq!(
        session.commit_expression("(2^9000)*(2^9000)"),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::OperandTooLarge
        })
    );
    let step_bomb = build_balanced_sum(14);
    assert_eq!(
        session.commit_expression(&step_bomb),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::StepBudget
        })
    );
}

#[test]
fn t2_f3_01_empty_and_whitespace_inputs() {
    let mut session = CalcSession::new();
    assert_eq!(session.commit_expression(""), Err(CalcError::EmptyInput));
    assert_eq!(
        session.commit_expression("   \t "),
        Err(CalcError::EmptyInput)
    );
}

#[test]
fn t2_f3_02_malformed_numeric_literals() {
    let mut session = CalcSession::new();
    for bad in ["1..2", "1.2.3", ".", "1e", "1e+", "1e--2"] {
        let err = session
            .commit_expression(bad)
            .expect_err(&format!("expected error for {bad}"));
        match err {
            CalcError::Syntax {
                kind: SyntaxErrorKind::InvalidNumber,
                position,
                length,
            } => {
                assert!(
                    position + length <= bad.len(),
                    "span out of bounds for {bad}: {position}+{length}"
                );
            }
            other => panic!("unexpected error for {bad}: {other:?}"),
        }
    }
}

#[test]
fn t2_f3_05_multibyte_utf8_and_unsupported() {
    let mut session = CalcSession::new();
    for bad in ["2 $ 3", "2 😀 3", "sin(0)"] {
        let err = session
            .commit_expression(bad)
            .expect_err(&format!("expected syntax error for {bad}"));
        match err {
            CalcError::Syntax {
                kind: SyntaxErrorKind::UnexpectedToken,
                position,
                length,
            } => {
                assert!(position <= bad.len());
                assert!(position + length <= bad.len());
            }
            other => panic!("unexpected error for {bad}: {other:?}"),
        }
    }
}

#[test]
fn t2_f5_01_ast_depth_boundary() {
    let mut session = CalcSession::new();
    let ok_expr = format!("{}1", "-".repeat(120));
    assert!(session.commit_expression(&ok_expr).is_ok());

    let bad_unary = format!("{}1", "-".repeat(129));
    assert_eq!(
        session.commit_expression(&bad_unary),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::AstDepth
        })
    );

    let bad_parens = format!("{}1{}", "(".repeat(129), ")".repeat(129));
    assert_eq!(
        session.commit_expression(&bad_parens),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::AstDepth
        })
    );
}

#[test]
fn t2_f5_02_exponent_upper_boundary() {
    let mut session = CalcSession::new();
    assert!(session.commit_expression("2^10000").is_ok());
    let t0 = Instant::now();
    let err = session.commit_expression("2^10001").unwrap_err();
    assert!(t0.elapsed().as_secs_f64() < 2.0);
    assert_eq!(
        err,
        CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::ExponentTooLarge
        }
    );
}

#[test]
fn t2_f5_04_operand_bits_boundary() {
    let mut session = CalcSession::new();
    assert!(session.commit_expression("(2^8000)*(2^8000)").is_ok());
    let t0 = Instant::now();
    let err = session.commit_expression("(2^9000)*(2^9000)").unwrap_err();
    assert!(t0.elapsed().as_secs_f64() < 2.0);
    assert_eq!(
        err,
        CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::OperandTooLarge
        }
    );
}

#[test]
fn t2_f5_05_step_budget_boundary() {
    let mut session = CalcSession::new();
    let step_bomb = build_balanced_sum(14);
    let t0 = Instant::now();
    let err = session.commit_expression(&step_bomb).unwrap_err();
    assert!(t0.elapsed().as_secs_f64() < 2.0);
    assert_eq!(
        err,
        CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::StepBudget
        }
    );
}

#[test]
fn t2_f6_01_idempotent_cancel_calls() {
    let tok = CancellationToken::new();
    for _ in 0..10 {
        tok.cancel();
    }
    assert!(tok.is_cancelled());
}

#[test]
fn t2_f6_02_cancellation_large_input() {
    let tok = CancellationToken::new();
    tok.cancel();
    let session = CalcSession::new();
    let big = build_balanced_sum(12);
    assert_eq!(session.evaluate_preview(&big, &tok), Err(CalcError::Cancelled));
}

#[test]
fn t2_f6_03_post_completion_cancel_no_corrupt() {
    let mut session = CalcSession::new();
    let tok = CancellationToken::new();
    let p = session.evaluate_preview("2+2", &tok).expect("preview ok");
    assert!(matches!(p, EvalValue::Scalar { ref formatted, .. } if formatted == "4"));
    tok.cancel();
    let c = session.commit_expression("3+3").expect("commit after cancel");
    assert!(matches!(c, EvalValue::Scalar { ref formatted, .. } if formatted == "6"));
}

#[test]
fn t2_f6_04_token_isolation() {
    let t1 = CancellationToken::new();
    let t2 = CancellationToken::new();
    t1.cancel();
    assert!(!t2.is_cancelled());
    let session = CalcSession::new();
    let res = session.evaluate_preview("2+2", &t2).expect("t2 must succeed");
    assert!(matches!(res, EvalValue::Scalar { ref formatted, .. } if formatted == "4"));
}

#[test]
fn t2_f6_05_precancelled_erroneous_expression() {
    let tok = CancellationToken::new();
    tok.cancel();
    let session = CalcSession::new();
    let res = session.evaluate_preview("1/0", &tok);
    assert!(matches!(
        res,
        Err(CalcError::Cancelled | CalcError::DivisionByZero)
    ));
}

#[test]
fn t2_f7_01_trailing_zeros_trimmed() {
    let mut session = CalcSession::new();
    assert!(matches!(
        session.commit_expression("1.5000 + 0.5000"),
        Ok(EvalValue::Scalar { ref formatted, .. }) if formatted == "2"
    ));
    assert!(matches!(
        session.commit_expression("0.10 + 0.20"),
        Ok(EvalValue::Scalar { ref formatted, .. }) if formatted == "0.3"
    ));
}

#[test]
fn t2_f7_02_negative_zero_normalized() {
    let mut session = CalcSession::new();
    for expr in ["-0", "-0.0", "0 * -5"] {
        assert!(
            matches!(
                session.commit_expression(expr),
                Ok(EvalValue::Scalar { ref formatted, .. }) if formatted == "0"
            ),
            "expected '0' for {expr}"
        );
    }
}

#[test]
fn t2_f7_03_small_exact_decimal_precision() {
    let mut session = CalcSession::new();
    let val = session
        .commit_expression("0.0000000001 * 0.0000000001")
        .expect("small exact decimal must evaluate");
    match val {
        EvalValue::Scalar { formatted, .. } => {
            assert_eq!(formatted, "0.00000000000000000001");
        }
        _ => panic!("expected Scalar"),
    }
}

#[test]
fn t2_f7_04_failed_commit_preserves_session() {
    let mut session = CalcSession::new();
    assert!(session.commit_expression("42").is_ok());
    assert_eq!(session.commit_expression("1/0"), Err(CalcError::DivisionByZero));
    assert!(matches!(
        session.commit_expression("40+2"),
        Ok(EvalValue::Scalar { ref formatted, .. }) if formatted == "42"
    ));
}

#[test]
fn t2_f7_05_extension_domain_modularity() {
    // Verify CalcSession operates cleanly alongside ExtensionDomain public trait bound.
    fn _domain_hook<D: ExtensionDomain>(_d: &D) {}
    let mut session = CalcSession::new();
    assert!(matches!(
        session.commit_expression("6*7"),
        Ok(EvalValue::Scalar { ref formatted, .. }) if formatted == "42"
    ));
}

#[test]
fn t2_f8_01_accurate_span_bounds() {
    let mut session = CalcSession::new();
    let input = "12 + 3..4";
    match session.commit_expression(input).unwrap_err() {
        CalcError::Syntax {
            kind: SyntaxErrorKind::InvalidNumber,
            position,
            length,
        } => {
            assert!(position >= 5, "unexpected position {position}");
            assert!(position + length <= input.len());
        }
        other => panic!("unexpected error: {other:?}"),
    }
}

#[test]
fn t2_f8_02_span_bounds_eof_trailing_op() {
    let mut session = CalcSession::new();
    let input = "2 + ";
    match session.commit_expression(input).unwrap_err() {
        CalcError::Syntax {
            position, length, ..
        } => {
            assert!(position <= input.len());
            assert!(position + length <= input.len());
        }
        other => panic!("unexpected error: {other:?}"),
    }
}

#[test]
fn t2_f8_03_display_free_of_english_prose() {
    let errors = [
        CalcError::EmptyInput,
        CalcError::Syntax {
            kind: SyntaxErrorKind::UnexpectedToken,
            position: 0,
            length: 1,
        },
        CalcError::DivisionByZero,
        CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::ExponentTooLarge,
        },
        CalcError::Cancelled,
        CalcError::IndeterminateOrNonReal,
    ];
    for err in errors {
        let msg = err.to_string();
        let space_words: Vec<&str> = msg.split_whitespace().collect();
        assert!(
            space_words.len() <= 2,
            "CalcError Display must not contain English prose sentences: {msg:?}"
        );
    }
}

#[test]
fn t2_f8_04_structural_partial_eq_discrimination() {
    let s1 = CalcError::Syntax {
        kind: SyntaxErrorKind::UnexpectedToken,
        position: 0,
        length: 1,
    };
    let s2 = CalcError::Syntax {
        kind: SyntaxErrorKind::UnexpectedToken,
        position: 2,
        length: 1,
    };
    assert_ne!(s1, s2);

    let r1 = CalcError::ResourceLimitExceeded {
        kind: ResourceLimitKind::AstDepth,
    };
    let r2 = CalcError::ResourceLimitExceeded {
        kind: ResourceLimitKind::ExponentTooLarge,
    };
    assert_ne!(r1, r2);
}

#[test]
fn t3_05_preview_vs_strict_and_spans() {
    let mut session = CalcSession::new();
    let tok = CancellationToken::new();

    let prev = session.evaluate_preview("2(3+4", &tok).expect("preview ok");
    assert!(matches!(prev, EvalValue::Scalar { ref formatted, .. } if formatted == "14"));

    assert!(matches!(
        session.commit_expression("2(3+4"),
        Err(CalcError::Syntax {
            kind: SyntaxErrorKind::UnclosedParenthesis,
            ..
        })
    ));

    assert!(matches!(
        session.commit_expression("2(3+@"),
        Err(CalcError::Syntax {
            kind: SyntaxErrorKind::UnexpectedToken,
            position: 4,
            ..
        })
    ));
}
