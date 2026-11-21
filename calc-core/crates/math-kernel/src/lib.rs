pub mod error;
pub mod eval;
pub mod lexer;
pub mod limits;
pub mod parser;
pub mod value;

pub use error::{CalcError, ResourceLimitKind, SyntaxErrorKind};
pub use limits::{CancellationToken, EvalLimits};
pub use parser::ParseMode;
pub use value::{DomainKind, EvalValue, ExtensionDomain, StandardDomain};

#[derive(Debug, Clone)]
pub struct CalcSession {
    limits: EvalLimits,
    last_result: Option<EvalValue>,
}

impl Default for CalcSession {
    fn default() -> Self {
        Self::new()
    }
}

impl CalcSession {
    pub fn new() -> Self {
        Self {
            limits: EvalLimits::default(),
            last_result: None,
        }
    }

    pub fn with_limits(limits: EvalLimits) -> Self {
        Self {
            limits,
            last_result: None,
        }
    }

    pub fn limits(&self) -> &EvalLimits {
        &self.limits
    }

    pub fn last_result(&self) -> Option<&EvalValue> {
        self.last_result.as_ref()
    }

    pub fn evaluate_preview(
        &self,
        input: &str,
        cancel: &CancellationToken,
    ) -> Result<EvalValue, CalcError> {
        evaluate_with_limits(input, ParseMode::LivePreview, &self.limits, cancel)
    }

    pub fn commit_expression(&mut self, input: &str) -> Result<EvalValue, CalcError> {
        let cancel = CancellationToken::new();
        let value = evaluate_with_limits(input, ParseMode::Strict, &self.limits, &cancel)?;
        self.last_result = Some(value.clone());
        Ok(value)
    }
}

pub fn evaluate(input: &str) -> Result<EvalValue, CalcError> {
    let limits = EvalLimits::default();
    let cancel = CancellationToken::new();
    evaluate_with_limits(input, ParseMode::Strict, &limits, &cancel)
}

pub fn evaluate_with_limits(
    input: &str,
    mode: ParseMode,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<EvalValue, CalcError> {
    let mut steps = 0usize;
    let tokens = lexer::tokenize(input, limits, cancel, &mut steps)?;
    let ast = parser::parse(&tokens, mode, limits, cancel, &mut steps)?;
    let num = eval::eval_expr(&ast, input, limits, cancel, &mut steps)?;
    Ok(eval::to_eval_value(num, limits))
}

#[cfg(test)]
mod tests {
    use std::time::Instant;

    use super::*;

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

    #[test]
    fn t01_exact_decimal_addition() {
        assert_eq!(eval_strict("0.1 + 0.2"), Ok(scalar("0.3")));
    }

    #[test]
    fn t02_exact_decimal_multiplication() {
        assert_eq!(eval_strict("1.5 * 1.5"), Ok(scalar("2.25")));
    }

    #[test]
    fn t03_non_terminating_rational() {
        assert_eq!(
            eval_strict("1 / 3"),
            Ok(EvalValue::Scalar {
                formatted: "0.333333333333333333333333".to_string(),
                exact_rational: Some(("1".to_string(), "3".to_string())),
            })
        );
    }

    #[test]
    fn t04_rational_cancellation() {
        assert_eq!(eval_strict("(1 / 3) * 3"), Ok(scalar("1")));
    }

    #[test]
    fn t05_literal_forms() {
        assert_eq!(
            eval_strict(".5 + 2. + 1e-5 + 2.5E+3"),
            Ok(scalar("2502.50001"))
        );
    }

    #[test]
    fn t06_unicode_operators() {
        assert_eq!(eval_strict("6 × 7 ÷ 2 − 1"), Ok(scalar("20")));
    }

    #[test]
    fn t07_operator_precedence() {
        assert_eq!(eval_strict("2 + 3 * 4"), Ok(scalar("14")));
    }

    #[test]
    fn t08_power_right_associativity() {
        assert_eq!(eval_strict("2 ^ 3 ^ 2"), Ok(scalar("512")));
    }

    #[test]
    fn t09_unary_vs_power() {
        assert_eq!(eval_strict("-2^2"), Ok(scalar("-4")));
        assert_eq!(eval_strict("(-2)^2"), Ok(scalar("4")));
    }

    #[test]
    fn t10_unary_plus_and_double_negation() {
        assert_eq!(eval_strict("+5 + --3 + 2^-2"), Ok(scalar("8.25")));
    }

    #[test]
    fn t11_implicit_multiplication() {
        assert_eq!(eval_strict("2(3+4)"), Ok(scalar("14")));
        assert_eq!(eval_strict("(2+3)(4+5)"), Ok(scalar("45")));
        assert_eq!(eval_strict("(2+3)4"), Ok(scalar("20")));
        assert_eq!(eval_strict("-(2)(3)"), Ok(scalar("-6")));
        assert_eq!(eval_strict("2^3(4)"), Ok(scalar("32")));
    }

    #[test]
    fn t12_negative_integer_power() {
        assert_eq!(eval_strict("2^-3"), Ok(scalar("0.125")));
        assert_eq!(eval_strict("(2/3)^-2"), Ok(scalar("2.25")));
    }

    #[test]
    fn t13_non_integer_power() {
        assert_eq!(eval_strict("4^0.5"), Ok(scalar("2")));
        assert_eq!(
            eval_strict("2^0.5"),
            Ok(scalar("1.41421356237309504880169"))
        );
    }

    #[test]
    fn t14_live_preview_unclosed_parentheses() {
        assert_eq!(eval_preview("2*(3+4"), Ok(scalar("14")));
        assert_eq!(eval_preview("((1+2)*(3+4"), Ok(scalar("21")));
        assert_eq!(
            eval_preview("("),
            Err(CalcError::Syntax {
                kind: SyntaxErrorKind::UnexpectedEof,
                position: 1,
                length: 0,
            })
        );
        assert_eq!(
            eval_preview("2*("),
            Err(CalcError::Syntax {
                kind: SyntaxErrorKind::UnexpectedEof,
                position: 3,
                length: 0,
            })
        );
    }

    #[test]
    fn t15_strict_unclosed_parenthesis() {
        assert_eq!(
            eval_strict("2*(3+4"),
            Err(CalcError::Syntax {
                kind: SyntaxErrorKind::UnclosedParenthesis,
                position: 2,
                length: 1,
            })
        );
    }

    #[test]
    fn t16_trailing_operator() {
        for input in ["2+", "2*(3+", "-"] {
            assert!(matches!(
                eval_strict(input),
                Err(CalcError::Syntax {
                    kind: SyntaxErrorKind::TrailingOperator,
                    ..
                })
            ));
            assert!(matches!(
                eval_preview(input),
                Err(CalcError::Syntax {
                    kind: SyntaxErrorKind::TrailingOperator,
                    ..
                })
            ));
        }
    }

    #[test]
    fn t17_empty_parentheses() {
        for input in ["()", "2+()"] {
            assert!(matches!(
                eval_strict(input),
                Err(CalcError::Syntax {
                    kind: SyntaxErrorKind::UnexpectedToken,
                    ..
                })
            ));
            assert!(matches!(
                eval_preview(input),
                Err(CalcError::Syntax {
                    kind: SyntaxErrorKind::UnexpectedToken,
                    ..
                })
            ));
        }
    }

    #[test]
    fn t18_empty_and_whitespace_inputs() {
        for input in ["", "  \t\n"] {
            assert_eq!(eval_strict(input), Err(CalcError::EmptyInput));
            assert_eq!(eval_preview(input), Err(CalcError::EmptyInput));
        }
    }

    #[test]
    fn t19_extra_closing_parenthesis() {
        for input in ["2+3)", ")"] {
            assert!(matches!(
                eval_strict(input),
                Err(CalcError::Syntax {
                    kind: SyntaxErrorKind::UnexpectedClosingParenthesis,
                    ..
                })
            ));
            assert!(matches!(
                eval_preview(input),
                Err(CalcError::Syntax {
                    kind: SyntaxErrorKind::UnexpectedClosingParenthesis,
                    ..
                })
            ));
        }
    }

    #[test]
    fn t20_adjacent_numbers() {
        assert_eq!(
            eval_strict("2 3"),
            Err(CalcError::Syntax {
                kind: SyntaxErrorKind::UnexpectedToken,
                position: 2,
                length: 1,
            })
        );
    }

    #[test]
    fn t21_malformed_numbers() {
        for input in [".", "1..2", "1e", "1e+"] {
            assert!(matches!(
                eval_strict(input),
                Err(CalcError::Syntax {
                    kind: SyntaxErrorKind::InvalidNumber,
                    ..
                })
            ));
        }
        for input in ["1@2", "1_000"] {
            assert!(matches!(
                eval_strict(input),
                Err(CalcError::Syntax {
                    kind: SyntaxErrorKind::UnexpectedToken,
                    ..
                })
            ));
        }
    }

    #[test]
    fn t22_unicode_char_vs_byte_span() {
        assert_eq!(
            eval_strict("2×3@"),
            Err(CalcError::Syntax {
                kind: SyntaxErrorKind::UnexpectedToken,
                position: 3,
                length: 1,
            })
        );
    }

    #[test]
    fn t23_division_by_zero() {
        for input in ["1/0", "1/(2-2)", "0^-1", "0^-0.5"] {
            assert_eq!(eval_strict(input), Err(CalcError::DivisionByZero));
        }
    }

    #[test]
    fn t24_indeterminate_or_non_real() {
        assert_eq!(eval_strict("0^0"), Err(CalcError::IndeterminateOrNonReal));
        assert_eq!(
            eval_strict("(-2)^0.5"),
            Err(CalcError::IndeterminateOrNonReal)
        );
    }

    #[test]
    fn t25_resource_limit_nine_tower() {
        let start = Instant::now();
        assert_eq!(
            eval_strict("9^(9^9)"),
            Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::ExponentTooLarge,
            })
        );
        assert_eq!(
            eval_preview("9^(9^9)"),
            Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::ExponentTooLarge,
            })
        );
        assert!(start.elapsed().as_millis() < 50);
    }

    #[test]
    fn t26_resource_limit_huge_scientific_literal() {
        let start = Instant::now();
        for input in ["1e100000", "1e999999999999999999999", "1.5e-5000"] {
            assert_eq!(
                eval_strict(input),
                Err(CalcError::ResourceLimitExceeded {
                    kind: ResourceLimitKind::OperandTooLarge,
                })
            );
        }
        assert!(start.elapsed().as_millis() < 50);
    }

    #[test]
    fn t27_resource_limit_operand_bits() {
        assert_eq!(
            eval_strict("10^9999"),
            Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::OperandTooLarge,
            })
        );
    }

    #[test]
    fn t28_resource_limit_ast_depth() {
        let deep = format!("{}1{}", "(".repeat(129), ")".repeat(129));
        assert_eq!(
            eval_strict(&deep),
            Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::AstDepth,
            })
        );
        let ok_deep = format!("{}1{}", "(".repeat(128), ")".repeat(128));
        assert_eq!(eval_strict(&ok_deep), Ok(scalar("1")));
    }

    #[test]
    fn t29_resource_limit_step_budget() {
        let limits = EvalLimits {
            max_steps: 4,
            ..EvalLimits::default()
        };
        assert_eq!(
            evaluate_with_limits(
                "1+1+1+1+1+1",
                ParseMode::Strict,
                &limits,
                &CancellationToken::new(),
            ),
            Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::StepBudget,
            })
        );
    }

    #[test]
    fn t30_cooperative_cancellation() {
        let token = CancellationToken::new();
        assert!(!token.is_cancelled());
        token.cancel();
        assert!(token.is_cancelled());

        assert_eq!(
            evaluate_with_limits("1+2", ParseMode::Strict, &EvalLimits::default(), &token),
            Err(CalcError::Cancelled)
        );
        assert_eq!(
            evaluate_with_limits(
                "1+2",
                ParseMode::LivePreview,
                &EvalLimits::default(),
                &token
            ),
            Err(CalcError::Cancelled)
        );

        let mid_token = CancellationToken::new();
        let limits = EvalLimits::default();
        let mut steps = 0usize;
        assert_eq!(
            crate::limits::tick_step(&mut steps, &limits, &mid_token),
            Ok(())
        );
        mid_token.cancel();
        assert_eq!(
            crate::limits::tick_step(&mut steps, &limits, &mid_token),
            Err(CalcError::Cancelled)
        );
    }

    #[test]
    fn t31_calc_session_lifecycle() {
        let mut session = CalcSession::new();
        assert_eq!(session.last_result(), None);
        assert_eq!(session.limits(), &EvalLimits::default());

        let cancel = CancellationToken::new();
        assert_eq!(
            session.evaluate_preview("2*(3+4", &cancel),
            Ok(scalar("14"))
        );
        assert_eq!(session.last_result(), None);

        assert_eq!(session.commit_expression("0.1 + 0.2"), Ok(scalar("0.3")));
        assert_eq!(session.last_result(), Some(&scalar("0.3")));

        assert_eq!(
            session.commit_expression("1 / 0"),
            Err(CalcError::DivisionByZero)
        );
        assert_eq!(session.last_result(), Some(&scalar("0.3")));
    }

    #[test]
    fn t32_calc_error_display_hygiene() {
        let variants = [
            CalcError::EmptyInput,
            CalcError::Syntax {
                kind: SyntaxErrorKind::UnexpectedToken,
                position: 2,
                length: 1,
            },
            CalcError::DivisionByZero,
            CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::ExponentTooLarge,
            },
            CalcError::Cancelled,
            CalcError::IndeterminateOrNonReal,
        ];
        for err in variants {
            let s = err.to_string();
            assert!(s.starts_with("E_"), "unexpected Display: {s}");
            assert!(!s.contains(' '), "prose space in Display: {s}");
        }
    }

    #[test]
    fn scientific_formatting_avoids_massive_zero_padding() {
        assert_eq!(eval_strict("1e3000"), Ok(scalar("1e3000")));
        assert_eq!(eval_strict("1e-3000"), Ok(scalar("1e-3000")));
        assert_eq!(eval_strict("-0"), Ok(scalar("0")));
        assert_eq!(eval_strict("0e100000"), Ok(scalar("0")));
    }

    #[test]
    fn extension_domain_contract_is_usable() {
        let domain = StandardDomain;
        assert_eq!(domain.kind(), DomainKind::Standard);
        assert_eq!(domain.format_override(&scalar("42")), None);
    }
}
