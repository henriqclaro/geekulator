use std::sync::{Arc, RwLock};

use math_kernel::{
    format_scientific_str, prime_factorize_str, AngleMode, CalcError, CalcSession,
    CancellationToken, EvalValue, ResourceLimitKind, SyntaxErrorKind,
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
pub enum FfiAngleMode {
    Radians,
    Degrees,
    Gradians,
}

impl From<AngleMode> for FfiAngleMode {
    fn from(mode: AngleMode) -> Self {
        match mode {
            AngleMode::Radians => Self::Radians,
            AngleMode::Degrees => Self::Degrees,
            AngleMode::Gradians => Self::Gradians,
        }
    }
}

impl From<FfiAngleMode> for AngleMode {
    fn from(mode: FfiAngleMode) -> Self {
        match mode {
            FfiAngleMode::Radians => Self::Radians,
            FfiAngleMode::Degrees => Self::Degrees,
            FfiAngleMode::Gradians => Self::Gradians,
        }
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
    CallDepth,
    MatrixTooLarge,
}

impl From<ResourceLimitKind> for FfiResourceLimitKind {
    fn from(kind: ResourceLimitKind) -> Self {
        match kind {
            ResourceLimitKind::AstDepth => Self::AstDepth,
            ResourceLimitKind::ExponentTooLarge => Self::ExponentTooLarge,
            ResourceLimitKind::OperandTooLarge => Self::OperandTooLarge,
            ResourceLimitKind::StepBudget => Self::StepBudget,
            ResourceLimitKind::CallDepth => Self::CallDepth,
            ResourceLimitKind::MatrixTooLarge => Self::MatrixTooLarge,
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
    UndefinedIdentifier {
        name: String,
    },
    WrongArgumentCount {
        name: String,
        expected: u32,
        found: u32,
    },
    DomainError,
    InvalidDefinition,
    DimensionMismatch {
        expected: String,
        found: String,
    },
    SingularMatrix,
    InvalidMatrixDimensions,
    SerializationError,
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
            CalcError::UndefinedIdentifier { name } => Self::UndefinedIdentifier { name },
            CalcError::WrongArgumentCount {
                name,
                expected,
                found,
            } => Self::WrongArgumentCount {
                name,
                expected: u32::try_from(expected).unwrap_or(u32::MAX),
                found: u32::try_from(found).unwrap_or(u32::MAX),
            },
            CalcError::DomainError => Self::DomainError,
            CalcError::InvalidDefinition => Self::InvalidDefinition,
            CalcError::DimensionMismatch { expected, found } => {
                Self::DimensionMismatch { expected, found }
            }
            CalcError::SingularMatrix => Self::SingularMatrix,
            CalcError::InvalidMatrixDimensions => Self::InvalidMatrixDimensions,
            CalcError::SerializationError => Self::SerializationError,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Enum)]
pub enum FfiEvalValue {
    Scalar {
        formatted: String,
        exact_rational: Option<String>,
    },
    Complex {
        re: String,
        im: String,
        formatted_rect: String,
        formatted_polar: String,
        magnitude: String,
        angle: String,
    },
    Quantity {
        value: String,
        unit: String,
        formatted: String,
        dimension: String,
        compatible_units: Vec<String>,
    },
    Symbolic {
        expression: String,
        pretty: String,
        variables: Vec<String>,
    },
    Matrix {
        rows: u32,
        cols: u32,
        cells: Vec<String>,
    },
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiSessionVariable {
    pub name: String,
    pub display_value: String,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiSessionFunction {
    pub name: String,
    pub params: Vec<String>,
    pub body: String,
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
        Ok(EvalValue::Complex {
            re,
            im,
            formatted_rect,
            formatted_polar,
            magnitude,
            angle,
        }) => EvalResult::success(FfiEvalValue::Complex {
            re,
            im,
            formatted_rect,
            formatted_polar,
            magnitude,
            angle,
        }),
        Ok(EvalValue::Quantity {
            value,
            unit,
            formatted,
            dimension,
            compatible_units,
        }) => EvalResult::success(FfiEvalValue::Quantity {
            value,
            unit,
            formatted,
            dimension,
            compatible_units,
        }),
        Ok(EvalValue::Symbolic {
            expression,
            pretty,
            variables,
        }) => EvalResult::success(FfiEvalValue::Symbolic {
            expression,
            pretty,
            variables,
        }),
        Ok(EvalValue::Matrix { rows, cols, cells }) => EvalResult::success(FfiEvalValue::Matrix {
            rows: u32::try_from(rows).unwrap_or(u32::MAX),
            cols: u32::try_from(cols).unwrap_or(u32::MAX),
            cells,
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

    pub fn set_angle_mode(&self, mode: FfiAngleMode) {
        if let Ok(mut session) = self.session.write() {
            session.set_angle_mode(mode.into());
        }
    }

    pub fn get_angle_mode(&self) -> FfiAngleMode {
        let Ok(session) = self.session.read() else {
            return FfiAngleMode::Radians;
        };
        session.angle_mode().into()
    }

    pub fn list_variables(&self) -> Vec<FfiSessionVariable> {
        let Ok(session) = self.session.read() else {
            return Vec::new();
        };
        session
            .list_variables()
            .into_iter()
            .map(|(name, display_value)| FfiSessionVariable {
                name,
                display_value,
            })
            .collect()
    }

    pub fn set_variable(&self, name: String, expr: String) -> EvalResult {
        let Ok(mut session) = self.session.write() else {
            return EvalResult::failure(FfiCalcError::InternalError);
        };
        map_kernel_result(session.set_variable(&name, &expr))
    }

    pub fn delete_variable(&self, name: String) -> bool {
        let Ok(mut session) = self.session.write() else {
            return false;
        };
        session.delete_variable(&name)
    }

    pub fn list_functions(&self) -> Vec<FfiSessionFunction> {
        let Ok(session) = self.session.read() else {
            return Vec::new();
        };
        session
            .list_functions()
            .into_iter()
            .map(|f| FfiSessionFunction {
                name: f.name,
                params: f.params,
                body: f.body,
            })
            .collect()
    }

    pub fn define_function(&self, name: String, params: Vec<String>, body: String) -> bool {
        let Ok(mut session) = self.session.write() else {
            return false;
        };
        session.define_function(&name, params, &body).is_ok()
    }

    pub fn delete_function(&self, name: String) -> bool {
        let Ok(mut session) = self.session.write() else {
            return false;
        };
        session.delete_function(&name)
    }

    pub fn export_session_json(&self) -> Option<String> {
        let Ok(session) = self.session.read() else {
            return None;
        };
        session.export_json().ok()
    }

    pub fn import_session_json(&self, json: String) -> bool {
        let Ok(mut session) = self.session.write() else {
            return false;
        };
        session.import_json(&json).is_ok()
    }

    pub fn prime_factorize(&self, input: String, cancel: Arc<CancelHandle>) -> Option<String> {
        let Ok(session) = self.session.read() else {
            return None;
        };
        prime_factorize_str(&input, session.limits(), &cancel.token)
            .ok()
            .flatten()
    }

    pub fn format_scientific(&self, input: String) -> Option<String> {
        let Ok(session) = self.session.read() else {
            return None;
        };
        format_scientific_str(&input, session.limits().display_precision)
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

        let indeterminate = engine.commit_expression("0^0".to_string());
        assert_eq!(
            indeterminate,
            EvalResult::failure(FfiCalcError::IndeterminateOrNonReal)
        );
    }

    #[test]
    fn phase1_ffi_angle_mode_complex_scope_and_json() {
        let engine = CalcEngine::new();
        engine.set_angle_mode(FfiAngleMode::Degrees);
        assert_eq!(engine.get_angle_mode(), FfiAngleMode::Degrees);

        let s90 = engine.commit_expression("sin(90)".to_string());
        assert_eq!(
            s90,
            EvalResult::success(FfiEvalValue::Scalar {
                formatted: "1".to_string(),
                exact_rational: None,
            })
        );

        let euler = engine.commit_expression("e^(i*pi) + 1".to_string());
        assert_eq!(
            euler,
            EvalResult::success(FfiEvalValue::Scalar {
                formatted: "0".to_string(),
                exact_rational: None,
            })
        );

        let root = engine.commit_expression("sqrt(-4)".to_string());
        assert!(matches!(
            root.value,
            Some(FfiEvalValue::Complex {
                ref formatted_rect,
                ..
            }) if formatted_rect == "2i"
        ));

        let _ = engine.commit_expression("x = 5.2".to_string());
        let _ = engine.commit_expression("f(a; b) = a^2 + 2*b".to_string());
        assert_eq!(engine.list_variables().len(), 1);
        assert_eq!(engine.list_functions().len(), 1);

        let json = engine.export_session_json().expect("export json");
        let restored = CalcEngine::new();
        assert!(restored.import_session_json(json));
        assert_eq!(restored.get_angle_mode(), FfiAngleMode::Degrees);

        let eval_f = restored.commit_expression("f(x; 3)".to_string());
        assert_eq!(
            eval_f,
            EvalResult::success(FfiEvalValue::Scalar {
                formatted: "33.04".to_string(),
                exact_rational: None,
            })
        );

        let cancel = CancelHandle::new();
        assert_eq!(
            restored.prime_factorize("360".to_string(), cancel),
            Some("2^3 × 3^2 × 5".to_string())
        );
        assert_eq!(
            restored.format_scientific("12345000".to_string()),
            Some("1.2345e7".to_string())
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
