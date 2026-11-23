use thiserror::Error;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum SyntaxErrorKind {
    UnexpectedToken,
    UnexpectedEof,
    UnclosedParenthesis,
    UnexpectedClosingParenthesis,
    InvalidNumber,
    TrailingOperator,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ResourceLimitKind {
    AstDepth,
    ExponentTooLarge,
    OperandTooLarge,
    StepBudget,
    CallDepth,
    MatrixTooLarge,
}

#[derive(Debug, Clone, PartialEq, Eq, Error)]
pub enum CalcError {
    #[error("E_EMPTY_INPUT")]
    EmptyInput,

    #[error("E_INCOMPLETE")]
    Incomplete,

    #[error("E_SYNTAX:{kind:?}:{position}:{length}")]
    Syntax {
        kind: SyntaxErrorKind,
        position: usize,
        length: usize,
    },

    #[error("E_DIVISION_BY_ZERO")]
    DivisionByZero,

    #[error("E_RESOURCE_LIMIT:{kind:?}")]
    ResourceLimitExceeded { kind: ResourceLimitKind },

    #[error("E_CANCELLED")]
    Cancelled,

    #[error("E_INDETERMINATE_OR_NON_REAL")]
    IndeterminateOrNonReal,

    #[error("E_UNDEFINED_IDENTIFIER:{name}")]
    UndefinedIdentifier { name: String },

    #[error("E_WRONG_ARG_COUNT:{name}:{expected}:{found}")]
    WrongArgumentCount {
        name: String,
        expected: usize,
        found: usize,
    },

    #[error("E_DOMAIN_ERROR")]
    DomainError,

    #[error("E_INVALID_DEFINITION")]
    InvalidDefinition,

    #[error("E_DIMENSION_MISMATCH:{expected}:{found}")]
    DimensionMismatch { expected: String, found: String },

    #[error("E_SINGULAR_MATRIX")]
    SingularMatrix,

    #[error("E_INVALID_MATRIX_DIMENSIONS")]
    InvalidMatrixDimensions,

    #[error("E_SERIALIZATION_ERROR")]
    SerializationError,

    #[error("E_NO_CLOSED_FORM_ANTIDERIVATIVE")]
    NoClosedFormAntiderivative,

    #[error("E_ORDERING_UNDEFINED_FOR_TYPE")]
    OrderingUndefinedForType,

    #[error("E_UNBOUND_VARIABLE_IN_INEQUALITY")]
    UnboundVariableInInequality,
}
