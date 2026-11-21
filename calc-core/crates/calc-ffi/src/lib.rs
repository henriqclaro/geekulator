use std::sync::{Arc, RwLock};

use math_kernel::{
    CalcError, CalcSession, CancellationToken, EvalValue, ResourceLimitKind, SyntaxErrorKind,
};

uniffi::setup_scaffolding!();

#[derive(uniffi::Object)]
pub struct CancelHandle {
    token: CancellationToken,
}

impl Default for CancelHandle {
    fn default() -> Self {
        Self {
            token: CancellationToken::new(),
        }
    }
}

#[uniffi::export]
impl CancelHandle {
    #[uniffi::constructor]
    pub fn new() -> Arc<Self> {
        Arc::new(Self::default())
    }

    pub fn cancel(&self) {
        self.token.cancel();
    }

    pub fn is_cancelled(&self) -> bool {
        self.token.is_cancelled()
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum FfiSyntaxErrorKind {
    UnexpectedToken,
    UnexpectedEof,
    UnclosedParenthesis,
    UnexpectedClosingParenthesis,
    InvalidNumber,
    TrailingOperator,
}

impl From<SyntaxErrorKind> for FfiSyntaxErrorKind {
    fn from(kind: SyntaxErrorKind) -> Self {
        match kind {
            SyntaxErrorKind::UnexpectedToken => Self::UnexpectedToken,
            SyntaxErrorKind::UnexpectedEof => Self::UnexpectedEof,
            SyntaxErrorKind::UnclosedParenthesis => Self::UnclosedParenthesis,
            SyntaxErrorKind::UnexpectedClosingParenthesis => Self::UnexpectedClosingParenthesis,
            SyntaxErrorKind::InvalidNumber => Self::InvalidNumber,
            SyntaxErrorKind::TrailingOperator => Self::TrailingOperator,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum FfiResourceLimitKind {
    AstDepth,
    ExponentTooLarge,
    OperandTooLarge,
    StepBudget,
}

impl From<ResourceLimitKind> for FfiResourceLimitKind {
    fn from(kind: ResourceLimitKind) -> Self {
        match kind {
            ResourceLimitKind::AstDepth => Self::AstDepth,
            ResourceLimitKind::ExponentTooLarge => Self::ExponentTooLarge,
            ResourceLimitKind::OperandTooLarge => Self::OperandTooLarge,
            ResourceLimitKind::StepBudget => Self::StepBudget,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Enum)]
pub enum FfiCalcError {
    EmptyInput,
    Syntax {
        kind: FfiSyntaxErrorKind,
        position: u32,
        length: u32,
    },
    DivisionByZero,
    ResourceLimitExceeded {
        kind: FfiResourceLimitKind,
    },
    Cancelled,
    IndeterminateOrNonReal,
    InternalError,
}

impl From<CalcError> for FfiCalcError {
    fn from(err: CalcError) -> Self {
        match err {
            CalcError::EmptyInput => Self::EmptyInput,
            CalcError::Syntax {
                kind,
                position,
                length,
            } => Self::Syntax {
                kind: kind.into(),
                position: u32::try_from(position).unwrap_or(u32::MAX),
                length: u32::try_from(length).unwrap_or(u32::MAX),
            },
            CalcError::DivisionByZero => Self::DivisionByZero,
            CalcError::ResourceLimitExceeded { kind } => {
                Self::ResourceLimitExceeded { kind: kind.into() }
            }
            CalcError::Cancelled => Self::Cancelled,
            CalcError::IndeterminateOrNonReal => Self::IndeterminateOrNonReal,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Enum)]
pub enum FfiEvalValue {
    Scalar {
        formatted: String,
        exact_rational: Option<String>,
    },
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct EvalResult {
    pub ok: bool,
    pub value: Option<FfiEvalValue>,
    pub error: Option<FfiCalcError>,
}

impl EvalResult {
    fn success(value: FfiEvalValue) -> Self {
        Self {
            ok: true,
            value: Some(value),
            error: None,
        }
    }

    fn failure(error: FfiCalcError) -> Self {
        Self {
            ok: false,
            value: None,
            error: Some(error),
        }
    }
}

fn map_kernel_result(result: Result<EvalValue, CalcError>) -> EvalResult {
    match result {
        Ok(EvalValue::Scalar {
            formatted,
            exact_rational,
        }) => EvalResult::success(FfiEvalValue::Scalar {
            formatted,
            exact_rational: exact_rational.map(|(numer, denom)| format!("{numer}/{denom}")),
        }),
        Ok(_) => EvalResult::failure(FfiCalcError::InternalError),
        Err(err) => EvalResult::failure(err.into()),
    }
}

#[derive(uniffi::Object)]
pub struct CalcEngine {
    session: Arc<RwLock<CalcSession>>,
}

impl Default for CalcEngine {
    fn default() -> Self {
        Self {
            session: Arc::new(RwLock::new(CalcSession::new())),
        }
    }
}

#[uniffi::export]
impl CalcEngine {
    #[uniffi::constructor]
    pub fn new() -> Arc<Self> {
        Arc::new(Self::default())
    }

    pub fn evaluate_preview(&self, input: String, cancel: Arc<CancelHandle>) -> EvalResult {
        let Ok(session) = self.session.read() else {
            return EvalResult::failure(FfiCalcError::InternalError);
        };
        map_kernel_result(session.evaluate_preview(&input, &cancel.token))
    }

    pub fn commit_expression(&self, input: String) -> EvalResult {
        let Ok(mut session) = self.session.write() else {
            return EvalResult::failure(FfiCalcError::InternalError);
        };
        map_kernel_result(session.commit_expression(&input))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn cancel_handle_lifecycle() {
        let handle = CancelHandle::new();
        assert!(!handle.is_cancelled());
        handle.cancel();
        assert!(handle.is_cancelled());
        handle.cancel();
        assert!(handle.is_cancelled());
    }

    #[test]
    fn evaluate_preview_success_and_errors() {
        let engine = CalcEngine::new();
        let cancel = CancelHandle::new();

        let exact = engine.evaluate_preview("0.1 + 0.2".to_string(), Arc::clone(&cancel));
        assert_eq!(
            exact,
            EvalResult::success(FfiEvalValue::Scalar {
                formatted: "0.3".to_string(),
                exact_rational: None,
            })
        );

        let rational = engine.evaluate_preview("1 / 3".to_string(), Arc::clone(&cancel));
        assert_eq!(
            rational,
            EvalResult::success(FfiEvalValue::Scalar {
                formatted: "0.333333333333333333333333".to_string(),
                exact_rational: Some("1/3".to_string()),
            })
        );

        let unclosed = engine.evaluate_preview("2*(3+4".to_string(), Arc::clone(&cancel));
        assert_eq!(
            unclosed,
            EvalResult::success(FfiEvalValue::Scalar {
                formatted: "14".to_string(),
                exact_rational: None,
            })
        );

        let empty = engine.evaluate_preview("   ".to_string(), Arc::clone(&cancel));
        assert_eq!(empty, EvalResult::failure(FfiCalcError::EmptyInput));

        cancel.cancel();
        let cancelled = engine.evaluate_preview("1+2".to_string(), cancel);
        assert_eq!(cancelled, EvalResult::failure(FfiCalcError::Cancelled));
    }

    #[test]
    fn commit_expression_maps_errors_and_limits() {
        let engine = CalcEngine::new();

        let unclosed = engine.commit_expression("2*(3+4".to_string());
        assert_eq!(
            unclosed,
            EvalResult::failure(FfiCalcError::Syntax {
                kind: FfiSyntaxErrorKind::UnclosedParenthesis,
                position: 2,
                length: 1,
            })
        );

        let div_zero = engine.commit_expression("1/0".to_string());
        assert_eq!(div_zero, EvalResult::failure(FfiCalcError::DivisionByZero));

        let tower = engine.commit_expression("9^(9^9)".to_string());
        assert_eq!(
            tower,
            EvalResult::failure(FfiCalcError::ResourceLimitExceeded {
                kind: FfiResourceLimitKind::ExponentTooLarge,
            })
        );

        let non_real = engine.commit_expression("(-2)^0.5".to_string());
        assert_eq!(
            non_real,
            EvalResult::failure(FfiCalcError::IndeterminateOrNonReal)
        );
    }

    #[test]
    fn poisoned_rwlock_maps_to_internal_error_without_panic() {
        let engine = CalcEngine::new();
        let session_ref = Arc::clone(&engine.session);

        let handle = std::thread::spawn(move || {
            let _guard = session_ref.write().expect("acquire write lock");
            panic!("intentional poison");
        });
        assert!(handle.join().is_err());

        let cancel = CancelHandle::new();
        assert_eq!(
            engine.evaluate_preview("1+1".to_string(), cancel),
            EvalResult::failure(FfiCalcError::InternalError)
        );
        assert_eq!(
            engine.commit_expression("1+1".to_string()),
            EvalResult::failure(FfiCalcError::InternalError)
        );
    }
}
