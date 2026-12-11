use std::collections::BTreeMap;
use std::sync::{Arc, RwLock};

use math_kernel::{
    analyze_custom_formula_with_units, build_formula_canonical_representations, convert_unit_batch,
    evaluate_custom_formula, evaluate_formula, explain_custom_formula, explain_formula,
    format_engineering_str, format_expression_latex, format_scientific_str,
    formula_has_standard_form, isolate_custom_formula_variable, isolate_formula_variable,
    list_formulas, lu_decompose_grid, prime_factorize_str, qr_decompose_grid, svd_and_norms_grid,
    AngleMode, CalcError, CalcSession, CancellationToken, ConversionBatchResult, ConvertedUnitItem,
    CustomFormulaAnalysis, CustomFormulaVarInfo, DescriptiveStats, DistributionKind, EvalValue,
    FeaturePointKind, FormulaCategory, FormulaDefinition, FormulaEvalOutput, FormulaVarInput,
    FormulaVarSpec, IsolatedFormula, MathVisualNode, MathVisualTree, MatrixGrid, PercentageMode,
    PlotBatch, PlotCurveKind, PlotDomainOverride, PlotFeaturePoint, PlotInequalityKind, PlotPoint,
    PlotPolyline, PlottedCurve, RegressionKind, RegressionResult, ResourceLimitKind, SolutionStep,
    StepRuleCode, SyntaxErrorKind, UnitCategory, Viewport2D,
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
pub enum FfiPercentageMode {
    Relative,
    Literal,
}

impl From<PercentageMode> for FfiPercentageMode {
    fn from(mode: PercentageMode) -> Self {
        match mode {
            PercentageMode::Relative => Self::Relative,
            PercentageMode::Literal => Self::Literal,
        }
    }
}

impl From<FfiPercentageMode> for PercentageMode {
    fn from(mode: FfiPercentageMode) -> Self {
        match mode {
            FfiPercentageMode::Relative => Self::Relative,
            FfiPercentageMode::Literal => Self::Literal,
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
    Incomplete,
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
    NoClosedFormAntiderivative,
    OrderingUndefinedForType,
    UnboundVariableInInequality,
    InternalError,
}

impl From<CalcError> for FfiCalcError {
    fn from(err: CalcError) -> Self {
        match err {
            CalcError::EmptyInput => Self::EmptyInput,
            CalcError::Incomplete => Self::Incomplete,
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
            CalcError::NoClosedFormAntiderivative => Self::NoClosedFormAntiderivative,
            CalcError::OrderingUndefinedForType => Self::OrderingUndefinedForType,
            CalcError::UnboundVariableInInequality => Self::UnboundVariableInInequality,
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
        plottable_expression: String,
        variables: Vec<String>,
    },
    Matrix {
        rows: u32,
        cols: u32,
        cells: Vec<String>,
    },
    Boolean {
        value: bool,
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

#[derive(Debug, Clone, Copy, PartialEq, uniffi::Record)]
pub struct FfiViewport2D {
    pub x_min: f64,
    pub x_max: f64,
    pub y_min: f64,
    pub y_max: f64,
    pub max_points_per_curve: u32,
}

impl From<FfiViewport2D> for Viewport2D {
    fn from(v: FfiViewport2D) -> Self {
        Self {
            x_min: v.x_min,
            x_max: v.x_max,
            y_min: v.y_min,
            y_max: v.y_max,
            max_points_per_curve: v.max_points_per_curve as usize,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, uniffi::Record)]
pub struct FfiPlotPoint {
    pub x: f64,
    pub y: f64,
}

impl From<PlotPoint> for FfiPlotPoint {
    fn from(p: PlotPoint) -> Self {
        Self { x: p.x, y: p.y }
    }
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiPlotPolyline {
    pub points: Vec<FfiPlotPoint>,
}

impl From<PlotPolyline> for FfiPlotPolyline {
    fn from(p: PlotPolyline) -> Self {
        Self {
            points: p.points.into_iter().map(Into::into).collect(),
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum FfiFeaturePointKind {
    Root,
    LocalMin,
    LocalMax,
    Intersection,
}

impl From<FeaturePointKind> for FfiFeaturePointKind {
    fn from(k: FeaturePointKind) -> Self {
        match k {
            FeaturePointKind::Root => Self::Root,
            FeaturePointKind::LocalMin => Self::LocalMin,
            FeaturePointKind::LocalMax => Self::LocalMax,
            FeaturePointKind::Intersection => Self::Intersection,
        }
    }
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiPlotFeaturePoint {
    pub kind: FfiFeaturePointKind,
    pub x: f64,
    pub y: f64,
    pub curve_index: u32,
    pub other_curve_index: Option<u32>,
}

impl From<PlotFeaturePoint> for FfiPlotFeaturePoint {
    fn from(p: PlotFeaturePoint) -> Self {
        Self {
            kind: p.kind.into(),
            x: p.x,
            y: p.y,
            curve_index: u32::try_from(p.curve_index).unwrap_or(u32::MAX),
            other_curve_index: p
                .other_curve_index
                .map(|i| u32::try_from(i).unwrap_or(u32::MAX)),
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum FfiPlotInequalityKind {
    None,
    Less,
    LessEqual,
    Greater,
    GreaterEqual,
    XLess,
    XLessEqual,
    XGreater,
    XGreaterEqual,
}

impl From<PlotInequalityKind> for FfiPlotInequalityKind {
    fn from(k: PlotInequalityKind) -> Self {
        match k {
            PlotInequalityKind::None => Self::None,
            PlotInequalityKind::Less => Self::Less,
            PlotInequalityKind::LessEqual => Self::LessEqual,
            PlotInequalityKind::Greater => Self::Greater,
            PlotInequalityKind::GreaterEqual => Self::GreaterEqual,
            PlotInequalityKind::XLess => Self::XLess,
            PlotInequalityKind::XLessEqual => Self::XLessEqual,
            PlotInequalityKind::XGreater => Self::XGreater,
            PlotInequalityKind::XGreaterEqual => Self::XGreaterEqual,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum FfiPlotCurveKind {
    Cartesian,
    Polar,
    Parametric,
}

impl From<PlotCurveKind> for FfiPlotCurveKind {
    fn from(k: PlotCurveKind) -> Self {
        match k {
            PlotCurveKind::Cartesian => Self::Cartesian,
            PlotCurveKind::Polar => Self::Polar,
            PlotCurveKind::Parametric => Self::Parametric,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, uniffi::Record)]
pub struct FfiPlotDomainOverride {
    pub curve_index: u32,
    pub t_min: f64,
    pub t_max: f64,
}

impl From<FfiPlotDomainOverride> for PlotDomainOverride {
    fn from(d: FfiPlotDomainOverride) -> Self {
        Self {
            curve_index: d.curve_index as usize,
            t_min: d.t_min,
            t_max: d.t_max,
        }
    }
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiPlotParam {
    pub name: String,
    pub value: f64,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiPlotIntegralResult {
    pub ok: bool,
    pub area: f64,
    pub error: Option<FfiCalcError>,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiFunctionTableRow {
    pub param: Option<f64>,
    pub x: f64,
    pub y: Option<f64>,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiFunctionTableResult {
    pub ok: bool,
    pub kind: FfiPlotCurveKind,
    pub rows: Vec<FfiFunctionTableRow>,
    pub error: Option<FfiCalcError>,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiMatrixGrid {
    pub rows: u32,
    pub cols: u32,
    pub values: Vec<f64>,
}

impl From<MatrixGrid> for FfiMatrixGrid {
    fn from(g: MatrixGrid) -> Self {
        Self {
            rows: u32::try_from(g.rows).unwrap_or(0),
            cols: u32::try_from(g.cols).unwrap_or(0),
            values: g.values,
        }
    }
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiMatrixLuResult {
    pub ok: bool,
    pub p: Option<FfiMatrixGrid>,
    pub l: Option<FfiMatrixGrid>,
    pub u: Option<FfiMatrixGrid>,
    pub error: Option<FfiCalcError>,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiMatrixQrResult {
    pub ok: bool,
    pub q: Option<FfiMatrixGrid>,
    pub r: Option<FfiMatrixGrid>,
    pub error: Option<FfiCalcError>,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiMatrixSvdResult {
    pub ok: bool,
    pub singular_values: Vec<f64>,
    pub frobenius_norm: f64,
    pub spectral_norm: f64,
    pub condition_number: Option<f64>,
    pub error: Option<FfiCalcError>,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiPlottedCurve {
    pub expression: String,
    pub kind: FfiPlotCurveKind,
    pub inequality: FfiPlotInequalityKind,
    pub vertical_x: Option<f64>,
    pub segments: Vec<FfiPlotPolyline>,
    pub roots: Vec<FfiPlotPoint>,
    pub extrema: Vec<FfiPlotFeaturePoint>,
    pub total_points: u32,
    pub error: Option<FfiCalcError>,
}

impl From<PlottedCurve> for FfiPlottedCurve {
    fn from(c: PlottedCurve) -> Self {
        Self {
            expression: c.expression,
            kind: c.kind.into(),
            inequality: c.inequality.into(),
            vertical_x: c.vertical_x,
            segments: c.segments.into_iter().map(Into::into).collect(),
            roots: c.roots.into_iter().map(Into::into).collect(),
            extrema: c.extrema.into_iter().map(Into::into).collect(),
            total_points: u32::try_from(c.total_points).unwrap_or(u32::MAX),
            error: c.error.map(Into::into),
        }
    }
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiPlotBatch {
    pub ok: bool,
    pub curves: Vec<FfiPlottedCurve>,
    pub intersections: Vec<FfiPlotFeaturePoint>,
    pub error: Option<FfiCalcError>,
}

impl From<Result<PlotBatch, CalcError>> for FfiPlotBatch {
    fn from(res: Result<PlotBatch, CalcError>) -> Self {
        match res {
            Ok(batch) => Self {
                ok: true,
                curves: batch.curves.into_iter().map(Into::into).collect(),
                intersections: batch.intersections.into_iter().map(Into::into).collect(),
                error: None,
            },
            Err(err) => Self {
                ok: false,
                curves: Vec::new(),
                intersections: Vec::new(),
                error: Some(err.into()),
            },
        }
    }
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiDescriptiveStats {
    pub count: u32,
    pub sum: f64,
    pub mean: f64,
    pub median: f64,
    pub mode: Option<f64>,
    pub min: f64,
    pub max: f64,
    pub variance: Option<f64>,
    pub stdev: Option<f64>,
    pub pop_stdev: f64,
    pub q1: f64,
    pub q2: f64,
    pub q3: f64,
    pub iqr: f64,
}

impl From<DescriptiveStats> for FfiDescriptiveStats {
    fn from(s: DescriptiveStats) -> Self {
        Self {
            count: u32::try_from(s.count).unwrap_or(u32::MAX),
            sum: s.sum,
            mean: s.mean,
            median: s.median,
            mode: s.mode,
            min: s.min,
            max: s.max,
            variance: s.variance,
            stdev: s.stdev,
            pop_stdev: s.pop_stdev,
            q1: s.q1,
            q2: s.q2,
            q3: s.q3,
            iqr: s.iqr,
        }
    }
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiDescriptiveStatsResult {
    pub ok: bool,
    pub stats: Option<FfiDescriptiveStats>,
    pub error: Option<FfiCalcError>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum FfiRegressionKind {
    Linear,
    Polynomial,
    Exponential,
    Logarithmic,
    Power,
}

impl From<FfiRegressionKind> for RegressionKind {
    fn from(k: FfiRegressionKind) -> Self {
        match k {
            FfiRegressionKind::Linear => Self::Linear,
            FfiRegressionKind::Polynomial => Self::Polynomial,
            FfiRegressionKind::Exponential => Self::Exponential,
            FfiRegressionKind::Logarithmic => Self::Logarithmic,
            FfiRegressionKind::Power => Self::Power,
        }
    }
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiRegressionResult {
    pub ok: bool,
    pub coefficients: Vec<f64>,
    pub r_squared: f64,
    pub equation: String,
    pub error: Option<FfiCalcError>,
}

impl From<Result<RegressionResult, CalcError>> for FfiRegressionResult {
    fn from(res: Result<RegressionResult, CalcError>) -> Self {
        match res {
            Ok(r) => Self {
                ok: true,
                coefficients: r.coefficients,
                r_squared: r.r_squared,
                equation: r.equation,
                error: None,
            },
            Err(err) => Self {
                ok: false,
                coefficients: Vec::new(),
                r_squared: 0.0,
                equation: String::new(),
                error: Some(err.into()),
            },
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum FfiDistributionKind {
    NormalPdf,
    NormalCdf,
    BinomialPmf,
    PoissonPmf,
}

impl From<FfiDistributionKind> for DistributionKind {
    fn from(k: FfiDistributionKind) -> Self {
        match k {
            FfiDistributionKind::NormalPdf => Self::NormalPdf,
            FfiDistributionKind::NormalCdf => Self::NormalCdf,
            FfiDistributionKind::BinomialPmf => Self::BinomialPmf,
            FfiDistributionKind::PoissonPmf => Self::PoissonPmf,
        }
    }
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FfiDistributionResult {
    pub ok: bool,
    pub value: f64,
    pub error: Option<FfiCalcError>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum FfiUnitCategory {
    DigitalStorage,
    DataTransferRate,
    Length,
    Mass,
    Time,
    Frequency,
    Area,
    Volume,
    Speed,
    Temperature,
    Pressure,
    Energy,
    Power,
    Force,
    Angle,
    FuelEconomy,
}

impl From<FfiUnitCategory> for UnitCategory {
    fn from(c: FfiUnitCategory) -> Self {
        match c {
            FfiUnitCategory::DigitalStorage => Self::DigitalStorage,
            FfiUnitCategory::DataTransferRate => Self::DataTransferRate,
            FfiUnitCategory::Length => Self::Length,
            FfiUnitCategory::Mass => Self::Mass,
            FfiUnitCategory::Time => Self::Time,
            FfiUnitCategory::Frequency => Self::Frequency,
            FfiUnitCategory::Area => Self::Area,
            FfiUnitCategory::Volume => Self::Volume,
            FfiUnitCategory::Speed => Self::Speed,
            FfiUnitCategory::Temperature => Self::Temperature,
            FfiUnitCategory::Pressure => Self::Pressure,
            FfiUnitCategory::Energy => Self::Energy,
            FfiUnitCategory::Power => Self::Power,
            FfiUnitCategory::Force => Self::Force,
            FfiUnitCategory::Angle => Self::Angle,
            FfiUnitCategory::FuelEconomy => Self::FuelEconomy,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiConvertedUnitItem {
    pub unit_id: String,
    pub symbol: String,
    pub expr_token: String,
    pub formatted_value: String,
}

impl From<ConvertedUnitItem> for FfiConvertedUnitItem {
    fn from(item: ConvertedUnitItem) -> Self {
        Self {
            unit_id: item.unit_id,
            symbol: item.symbol,
            expr_token: item.expr_token,
            formatted_value: item.formatted_value,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiConversionBatchResult {
    pub ok: bool,
    pub items: Vec<FfiConvertedUnitItem>,
    pub error: Option<FfiCalcError>,
}

impl From<Result<ConversionBatchResult, CalcError>> for FfiConversionBatchResult {
    fn from(res: Result<ConversionBatchResult, CalcError>) -> Self {
        match res {
            Ok(batch) => Self {
                ok: true,
                items: batch.items.into_iter().map(Into::into).collect(),
                error: None,
            },
            Err(err) => Self {
                ok: false,
                items: Vec::new(),
                error: Some(err.into()),
            },
        }
    }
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
            plottable_expression,
            variables,
        }) => EvalResult::success(FfiEvalValue::Symbolic {
            expression,
            pretty,
            plottable_expression,
            variables,
        }),
        Ok(EvalValue::Matrix { rows, cols, cells }) => EvalResult::success(FfiEvalValue::Matrix {
            rows: u32::try_from(rows).unwrap_or(u32::MAX),
            cols: u32::try_from(cols).unwrap_or(u32::MAX),
            cells,
        }),
        Ok(EvalValue::Boolean(value)) => EvalResult::success(FfiEvalValue::Boolean { value }),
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

    pub fn set_percentage_mode(&self, mode: FfiPercentageMode) {
        if let Ok(mut session) = self.session.write() {
            session.set_percentage_mode(mode.into());
        }
    }

    pub fn get_percentage_mode(&self) -> FfiPercentageMode {
        let Ok(session) = self.session.read() else {
            return FfiPercentageMode::Relative;
        };
        session.percentage_mode().into()
    }

    pub fn set_display_precision(&self, precision: u32) {
        if let Ok(mut session) = self.session.write() {
            session.set_display_precision(precision as usize);
        }
    }

    pub fn get_display_precision(&self) -> u32 {
        let Ok(session) = self.session.read() else {
            return 24;
        };
        session.display_precision() as u32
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

    pub fn format_engineering(&self, input: String) -> Option<String> {
        let Ok(session) = self.session.read() else {
            return None;
        };
        format_engineering_str(&input, session.limits().display_precision)
    }

    pub fn format_latex(&self, input: String) -> String {
        format_expression_latex(&input)
    }

    pub fn sample_plots_with_params(
        &self,
        functions: Vec<String>,
        viewport: FfiViewport2D,
        include_features: bool,
        params: Vec<FfiPlotParam>,
        cancel: Arc<CancelHandle>,
    ) -> FfiPlotBatch {
        self.sample_plots_with_domains(
            functions,
            viewport,
            include_features,
            params,
            Vec::new(),
            cancel,
        )
    }

    pub fn sample_plots_with_domains(
        &self,
        functions: Vec<String>,
        viewport: FfiViewport2D,
        include_features: bool,
        params: Vec<FfiPlotParam>,
        domains: Vec<FfiPlotDomainOverride>,
        cancel: Arc<CancelHandle>,
    ) -> FfiPlotBatch {
        let Ok(session) = self.session.read() else {
            return FfiPlotBatch {
                ok: false,
                curves: Vec::new(),
                intersections: Vec::new(),
                error: Some(FfiCalcError::InternalError),
            };
        };
        let param_map: BTreeMap<String, f64> =
            params.into_iter().map(|p| (p.name, p.value)).collect();
        let domain_overrides: Vec<PlotDomainOverride> =
            domains.into_iter().map(Into::into).collect();
        session
            .sample_plots_with_params_and_domains(
                &functions,
                viewport.into(),
                include_features,
                &param_map,
                &domain_overrides,
                &cancel.token,
            )
            .into()
    }

    pub fn detect_plot_parameters(&self, functions: Vec<String>) -> Vec<String> {
        let Ok(session) = self.session.read() else {
            return Vec::new();
        };
        session.detect_plot_parameters(&functions)
    }

    pub fn integrate_plot_curve(
        &self,
        expression: String,
        a: f64,
        b: f64,
        params: Vec<FfiPlotParam>,
        cancel: Arc<CancelHandle>,
    ) -> FfiPlotIntegralResult {
        let Ok(session) = self.session.read() else {
            return FfiPlotIntegralResult {
                ok: false,
                area: 0.0,
                error: Some(FfiCalcError::InternalError),
            };
        };
        let param_map: BTreeMap<String, f64> =
            params.into_iter().map(|p| (p.name, p.value)).collect();
        match session.integrate_plot_curve(&expression, a, b, &param_map, &cancel.token) {
            Ok(area) => FfiPlotIntegralResult {
                ok: true,
                area,
                error: None,
            },
            Err(err) => FfiPlotIntegralResult {
                ok: false,
                area: 0.0,
                error: Some(err.into()),
            },
        }
    }

    pub fn evaluate_function_table(
        &self,
        expression: String,
        x_start: f64,
        x_step: f64,
        count: u32,
        params: Vec<FfiPlotParam>,
        cancel: Arc<CancelHandle>,
    ) -> FfiFunctionTableResult {
        let Ok(session) = self.session.read() else {
            return FfiFunctionTableResult {
                ok: false,
                kind: FfiPlotCurveKind::Cartesian,
                rows: Vec::new(),
                error: Some(FfiCalcError::InternalError),
            };
        };
        let param_map: BTreeMap<String, f64> =
            params.into_iter().map(|p| (p.name, p.value)).collect();
        match session.evaluate_function_table(
            &expression,
            x_start,
            x_step,
            count as usize,
            &param_map,
            &cancel.token,
        ) {
            Ok(table) => FfiFunctionTableResult {
                ok: true,
                kind: table.kind.into(),
                rows: table
                    .rows
                    .into_iter()
                    .map(|r| FfiFunctionTableRow {
                        param: r.param,
                        x: r.x,
                        y: r.y,
                    })
                    .collect(),
                error: None,
            },
            Err(err) => FfiFunctionTableResult {
                ok: false,
                kind: FfiPlotCurveKind::Cartesian,
                rows: Vec::new(),
                error: Some(err.into()),
            },
        }
    }

    pub fn decompose_matrix_lu(
        &self,
        rows: u32,
        cols: u32,
        data: Vec<f64>,
        cancel: Arc<CancelHandle>,
    ) -> FfiMatrixLuResult {
        let Ok(session) = self.session.read() else {
            return FfiMatrixLuResult {
                ok: false,
                p: None,
                l: None,
                u: None,
                error: Some(FfiCalcError::InternalError),
            };
        };
        match lu_decompose_grid(
            rows as usize,
            cols as usize,
            &data,
            session.limits(),
            &cancel.token,
        ) {
            Ok(res) => FfiMatrixLuResult {
                ok: true,
                p: Some(res.p.into()),
                l: Some(res.l.into()),
                u: Some(res.u.into()),
                error: None,
            },
            Err(err) => FfiMatrixLuResult {
                ok: false,
                p: None,
                l: None,
                u: None,
                error: Some(err.into()),
            },
        }
    }

    pub fn decompose_matrix_qr(
        &self,
        rows: u32,
        cols: u32,
        data: Vec<f64>,
        cancel: Arc<CancelHandle>,
    ) -> FfiMatrixQrResult {
        let Ok(session) = self.session.read() else {
            return FfiMatrixQrResult {
                ok: false,
                q: None,
                r: None,
                error: Some(FfiCalcError::InternalError),
            };
        };
        match qr_decompose_grid(
            rows as usize,
            cols as usize,
            &data,
            session.limits(),
            &cancel.token,
        ) {
            Ok(res) => FfiMatrixQrResult {
                ok: true,
                q: Some(res.q.into()),
                r: Some(res.r.into()),
                error: None,
            },
            Err(err) => FfiMatrixQrResult {
                ok: false,
                q: None,
                r: None,
                error: Some(err.into()),
            },
        }
    }

    pub fn decompose_matrix_svd(
        &self,
        rows: u32,
        cols: u32,
        data: Vec<f64>,
        cancel: Arc<CancelHandle>,
    ) -> FfiMatrixSvdResult {
        let Ok(session) = self.session.read() else {
            return FfiMatrixSvdResult {
                ok: false,
                singular_values: Vec::new(),
                frobenius_norm: 0.0,
                spectral_norm: 0.0,
                condition_number: None,
                error: Some(FfiCalcError::InternalError),
            };
        };
        match svd_and_norms_grid(
            rows as usize,
            cols as usize,
            &data,
            session.limits(),
            &cancel.token,
        ) {
            Ok(res) => FfiMatrixSvdResult {
                ok: true,
                singular_values: res.singular_values,
                frobenius_norm: res.frobenius_norm,
                spectral_norm: res.spectral_norm,
                condition_number: res.condition_number,
                error: None,
            },
            Err(err) => FfiMatrixSvdResult {
                ok: false,
                singular_values: Vec::new(),
                frobenius_norm: 0.0,
                spectral_norm: 0.0,
                condition_number: None,
                error: Some(err.into()),
            },
        }
    }

    pub fn sample_plots(
        &self,
        functions: Vec<String>,
        viewport: FfiViewport2D,
        cancel: Arc<CancelHandle>,
    ) -> FfiPlotBatch {
        let Ok(session) = self.session.read() else {
            return FfiPlotBatch {
                ok: false,
                curves: Vec::new(),
                intersections: Vec::new(),
                error: Some(FfiCalcError::InternalError),
            };
        };
        session
            .sample_plots(&functions, viewport.into(), &cancel.token)
            .into()
    }

    pub fn sample_plots_fast(
        &self,
        functions: Vec<String>,
        viewport: FfiViewport2D,
        cancel: Arc<CancelHandle>,
    ) -> FfiPlotBatch {
        let Ok(session) = self.session.read() else {
            return FfiPlotBatch {
                ok: false,
                curves: Vec::new(),
                intersections: Vec::new(),
                error: Some(FfiCalcError::InternalError),
            };
        };
        session
            .sample_plots_fast(&functions, viewport.into(), &cancel.token)
            .into()
    }

    pub fn compute_descriptive_stats(
        &self,
        data: Vec<f64>,
        cancel: Arc<CancelHandle>,
    ) -> FfiDescriptiveStatsResult {
        let Ok(session) = self.session.read() else {
            return FfiDescriptiveStatsResult {
                ok: false,
                stats: None,
                error: Some(FfiCalcError::InternalError),
            };
        };
        match session.compute_descriptive_stats(&data, &cancel.token) {
            Ok(stats) => FfiDescriptiveStatsResult {
                ok: true,
                stats: Some(stats.into()),
                error: None,
            },
            Err(err) => FfiDescriptiveStatsResult {
                ok: false,
                stats: None,
                error: Some(err.into()),
            },
        }
    }

    pub fn compute_regression(
        &self,
        xs: Vec<f64>,
        ys: Vec<f64>,
        kind: FfiRegressionKind,
        degree: u32,
        cancel: Arc<CancelHandle>,
    ) -> FfiRegressionResult {
        let Ok(session) = self.session.read() else {
            return FfiRegressionResult {
                ok: false,
                coefficients: Vec::new(),
                r_squared: 0.0,
                equation: String::new(),
                error: Some(FfiCalcError::InternalError),
            };
        };
        session
            .compute_regression(&xs, &ys, kind.into(), degree as usize, &cancel.token)
            .into()
    }

    pub fn compute_distribution(
        &self,
        kind: FfiDistributionKind,
        x: f64,
        param1: f64,
        param2: f64,
    ) -> FfiDistributionResult {
        let Ok(session) = self.session.read() else {
            return FfiDistributionResult {
                ok: false,
                value: 0.0,
                error: Some(FfiCalcError::InternalError),
            };
        };
        match session.compute_distribution(kind.into(), x, param1, param2) {
            Ok(value) => FfiDistributionResult {
                ok: true,
                value,
                error: None,
            },
            Err(err) => FfiDistributionResult {
                ok: false,
                value: 0.0,
                error: Some(err.into()),
            },
        }
    }

    pub fn convert_unit_batch(
        &self,
        value_input: String,
        from_unit_id: String,
        category: FfiUnitCategory,
    ) -> FfiConversionBatchResult {
        let Ok(session) = self.session.read() else {
            return FfiConversionBatchResult {
                ok: false,
                items: Vec::new(),
                error: Some(FfiCalcError::InternalError),
            };
        };
        let cancel = CancellationToken::new();
        convert_unit_batch(
            &value_input,
            &from_unit_id,
            category.into(),
            session.limits(),
            &cancel,
        )
        .into()
    }

    pub fn list_formulas(&self) -> Vec<FfiFormulaSummary> {
        list_formulas().iter().map(Into::into).collect()
    }

    pub fn isolate_formula_variable(
        &self,
        formula_id: String,
        target_var: String,
    ) -> FfiIsolatedFormula {
        let Ok(session) = self.session.read() else {
            return FfiIsolatedFormula::err(FfiCalcError::InternalError);
        };
        let cancel = CancellationToken::new();
        isolate_formula_variable(&formula_id, &target_var, session.limits(), &cancel).into()
    }

    pub fn evaluate_formula(
        &self,
        formula_id: String,
        target_var: String,
        known_inputs: Vec<FfiFormulaVarInput>,
        cancel: Arc<CancelHandle>,
    ) -> FfiFormulaEvalResult {
        let Ok(session) = self.session.read() else {
            return FfiFormulaEvalResult::err(FfiCalcError::InternalError);
        };
        let mapped: Vec<FormulaVarInput> = known_inputs.into_iter().map(Into::into).collect();
        evaluate_formula(
            &formula_id,
            &target_var,
            &mapped,
            session.limits(),
            &cancel.token,
        )
        .into()
    }

    pub fn explain_expression(
        &self,
        input: String,
        cancel: Arc<CancelHandle>,
    ) -> FfiStepTraceResult {
        let Ok(session) = self.session.read() else {
            return FfiStepTraceResult::err(FfiCalcError::InternalError);
        };
        session.explain_expression(&input, &cancel.token).into()
    }

    pub fn explain_formula(
        &self,
        formula_id: String,
        target_var: String,
        known_inputs: Vec<FfiFormulaVarInput>,
        cancel: Arc<CancelHandle>,
    ) -> FfiStepTraceResult {
        let Ok(session) = self.session.read() else {
            return FfiStepTraceResult::err(FfiCalcError::InternalError);
        };
        let mapped: Vec<FormulaVarInput> = known_inputs.into_iter().map(Into::into).collect();
        explain_formula(
            &formula_id,
            &target_var,
            &mapped,
            session.limits(),
            &cancel.token,
        )
        .into()
    }

    pub fn analyze_custom_formula(
        &self,
        equation: String,
        assigned_units: Vec<FfiCustomFormulaUnitAssignment>,
        cancel: Arc<CancelHandle>,
    ) -> FfiCustomFormulaAnalysis {
        let Ok(session) = self.session.read() else {
            return FfiCustomFormulaAnalysis::err(FfiCalcError::InternalError);
        };
        let unit_pairs: Vec<(String, String)> = assigned_units
            .into_iter()
            .map(|u| (u.symbol, u.unit))
            .collect();
        analyze_custom_formula_with_units(&equation, &unit_pairs, session.limits(), &cancel.token)
            .into()
    }

    pub fn isolate_custom_formula_variable(
        &self,
        equation: String,
        target_var: String,
    ) -> FfiIsolatedFormula {
        let Ok(session) = self.session.read() else {
            return FfiIsolatedFormula::err(FfiCalcError::InternalError);
        };
        let cancel = CancellationToken::new();
        isolate_custom_formula_variable(&equation, &target_var, session.limits(), &cancel).into()
    }

    pub fn evaluate_custom_formula(
        &self,
        equation: String,
        target_var: String,
        known_inputs: Vec<FfiFormulaVarInput>,
        assigned_units: Vec<FfiCustomFormulaUnitAssignment>,
        cancel: Arc<CancelHandle>,
    ) -> FfiFormulaEvalResult {
        let Ok(session) = self.session.read() else {
            return FfiFormulaEvalResult::err(FfiCalcError::InternalError);
        };
        let mapped: Vec<FormulaVarInput> = known_inputs.into_iter().map(Into::into).collect();
        let unit_pairs: Vec<(String, String)> = assigned_units
            .into_iter()
            .map(|u| (u.symbol, u.unit))
            .collect();
        evaluate_custom_formula(
            &equation,
            &target_var,
            &mapped,
            &unit_pairs,
            session.angle_mode(),
            session.limits(),
            &cancel.token,
        )
        .into()
    }

    pub fn explain_custom_formula(
        &self,
        equation: String,
        target_var: String,
        known_inputs: Vec<FfiFormulaVarInput>,
        assigned_units: Vec<FfiCustomFormulaUnitAssignment>,
        cancel: Arc<CancelHandle>,
    ) -> FfiStepTraceResult {
        let Ok(session) = self.session.read() else {
            return FfiStepTraceResult::err(FfiCalcError::InternalError);
        };
        let mapped: Vec<FormulaVarInput> = known_inputs.into_iter().map(Into::into).collect();
        let unit_pairs: Vec<(String, String)> = assigned_units
            .into_iter()
            .map(|u| (u.symbol, u.unit))
            .collect();
        explain_custom_formula(
            &equation,
            &target_var,
            &mapped,
            &unit_pairs,
            session.angle_mode(),
            session.limits(),
            &cancel.token,
        )
        .into()
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiCustomFormulaUnitAssignment {
    pub symbol: String,
    pub unit: String,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiCustomFormulaVarInfo {
    pub symbol: String,
    pub solvable: bool,
    pub resolved_unit: Option<String>,
    pub unit_inferred: bool,
    pub unit_choices: Vec<String>,
}

impl From<CustomFormulaVarInfo> for FfiCustomFormulaVarInfo {
    fn from(v: CustomFormulaVarInfo) -> Self {
        Self {
            symbol: v.symbol,
            solvable: v.solvable,
            resolved_unit: v.resolved_unit,
            unit_inferred: v.unit_inferred,
            unit_choices: v.unit_choices,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiCustomFormulaAnalysis {
    pub ok: bool,
    pub lhs: String,
    pub rhs: String,
    pub canonical_pretty: String,
    pub canonical_ascii: String,
    pub canonical_latex: String,
    pub canonical_visual: FfiMathVisualTree,
    pub has_standard_form: bool,
    pub variables: Vec<FfiCustomFormulaVarInfo>,
    pub error: Option<FfiCalcError>,
}

impl FfiCustomFormulaAnalysis {
    fn err(error: FfiCalcError) -> Self {
        Self {
            ok: false,
            lhs: String::new(),
            rhs: String::new(),
            canonical_pretty: String::new(),
            canonical_ascii: String::new(),
            canonical_latex: String::new(),
            canonical_visual: FfiMathVisualTree {
                nodes: Vec::new(),
                root: 0,
            },
            has_standard_form: false,
            variables: Vec::new(),
            error: Some(error),
        }
    }
}

impl From<Result<CustomFormulaAnalysis, CalcError>> for FfiCustomFormulaAnalysis {
    fn from(result: Result<CustomFormulaAnalysis, CalcError>) -> Self {
        match result {
            Ok(a) => Self {
                ok: true,
                lhs: a.lhs,
                rhs: a.rhs,
                canonical_pretty: a.canonical_pretty,
                canonical_ascii: a.canonical_ascii,
                canonical_latex: a.canonical_latex,
                canonical_visual: a.canonical_visual.into(),
                has_standard_form: a.has_standard_form,
                variables: a.variables.into_iter().map(Into::into).collect(),
                error: None,
            },
            Err(err) => Self::err(err.into()),
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum FfiStepRuleCode {
    OriginalExpression,
    EvaluateParentheses,
    ApplyFunction,
    ApplyPower,
    MultiplyDivide,
    AddSubtract,
    DerivativeConstantRule,
    DerivativeSumRule,
    DerivativePowerRule,
    DerivativeProductRule,
    DerivativeQuotientRule,
    DerivativeChainRule,
    IntegralLinearity,
    IntegralTableRule,
    AddIntegrationConstant,
    Simplify,
    IsolateVariable,
    ConvertUnits,
    SubstituteValues,
    FinalResult,
}

impl From<StepRuleCode> for FfiStepRuleCode {
    fn from(r: StepRuleCode) -> Self {
        match r {
            StepRuleCode::OriginalExpression => Self::OriginalExpression,
            StepRuleCode::EvaluateParentheses => Self::EvaluateParentheses,
            StepRuleCode::ApplyFunction => Self::ApplyFunction,
            StepRuleCode::ApplyPower => Self::ApplyPower,
            StepRuleCode::MultiplyDivide => Self::MultiplyDivide,
            StepRuleCode::AddSubtract => Self::AddSubtract,
            StepRuleCode::DerivativeConstantRule => Self::DerivativeConstantRule,
            StepRuleCode::DerivativeSumRule => Self::DerivativeSumRule,
            StepRuleCode::DerivativePowerRule => Self::DerivativePowerRule,
            StepRuleCode::DerivativeProductRule => Self::DerivativeProductRule,
            StepRuleCode::DerivativeQuotientRule => Self::DerivativeQuotientRule,
            StepRuleCode::DerivativeChainRule => Self::DerivativeChainRule,
            StepRuleCode::IntegralLinearity => Self::IntegralLinearity,
            StepRuleCode::IntegralTableRule => Self::IntegralTableRule,
            StepRuleCode::AddIntegrationConstant => Self::AddIntegrationConstant,
            StepRuleCode::Simplify => Self::Simplify,
            StepRuleCode::IsolateVariable => Self::IsolateVariable,
            StepRuleCode::ConvertUnits => Self::ConvertUnits,
            StepRuleCode::SubstituteValues => Self::SubstituteValues,
            StepRuleCode::FinalResult => Self::FinalResult,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiSolutionStep {
    pub rule: FfiStepRuleCode,
    pub expression: String,
    pub detail: Option<String>,
    pub visual: Option<FfiMathVisualTree>,
}

impl From<SolutionStep> for FfiSolutionStep {
    fn from(s: SolutionStep) -> Self {
        Self {
            rule: s.rule.into(),
            expression: s.expression,
            detail: s.detail,
            visual: s.visual.map(Into::into),
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiStepTraceResult {
    pub ok: bool,
    pub steps: Vec<FfiSolutionStep>,
    pub error: Option<FfiCalcError>,
}

impl FfiStepTraceResult {
    fn err(e: FfiCalcError) -> Self {
        Self {
            ok: false,
            steps: Vec::new(),
            error: Some(e),
        }
    }
}

impl From<Result<Vec<SolutionStep>, CalcError>> for FfiStepTraceResult {
    fn from(res: Result<Vec<SolutionStep>, CalcError>) -> Self {
        match res {
            Ok(steps) => Self {
                ok: true,
                steps: steps.into_iter().map(Into::into).collect(),
                error: None,
            },
            Err(err) => Self::err(err.into()),
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum FfiFormulaCategory {
    Kinematics,
    Dynamics,
    WorkEnergyPower,
    MomentumImpulse,
    CircularGravitation,
    StaticsHydrostatics,
    ThermalCalorimetry,
    ThermodynamicsGases,
    WavesOptics,
    Electromagnetism,
    Geometry,
    Algebra,
    Trigonometry,
    StatisticsProbability,
    Combinatorics,
}

impl From<FormulaCategory> for FfiFormulaCategory {
    fn from(c: FormulaCategory) -> Self {
        match c {
            FormulaCategory::Kinematics => Self::Kinematics,
            FormulaCategory::Dynamics => Self::Dynamics,
            FormulaCategory::WorkEnergyPower => Self::WorkEnergyPower,
            FormulaCategory::MomentumImpulse => Self::MomentumImpulse,
            FormulaCategory::CircularGravitation => Self::CircularGravitation,
            FormulaCategory::StaticsHydrostatics => Self::StaticsHydrostatics,
            FormulaCategory::ThermalCalorimetry => Self::ThermalCalorimetry,
            FormulaCategory::ThermodynamicsGases => Self::ThermodynamicsGases,
            FormulaCategory::WavesOptics => Self::WavesOptics,
            FormulaCategory::Electromagnetism => Self::Electromagnetism,
            FormulaCategory::Geometry => Self::Geometry,
            FormulaCategory::Algebra => Self::Algebra,
            FormulaCategory::Trigonometry => Self::Trigonometry,
            FormulaCategory::StatisticsProbability => Self::StatisticsProbability,
            FormulaCategory::Combinatorics => Self::Combinatorics,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiFormulaVarSpec {
    pub symbol: String,
    pub display_symbol: String,
    pub label_key: String,
    pub default_unit: Option<String>,
    pub unit_choices: Vec<String>,
    pub default_value: Option<String>,
    pub solvable: bool,
}

impl FfiFormulaVarSpec {
    fn from_spec(
        formula_id: &str,
        v: &FormulaVarSpec,
        limits: &math_kernel::EvalLimits,
        cancel: &CancellationToken,
    ) -> Self {
        Self {
            symbol: v.symbol.to_string(),
            display_symbol: v.display_symbol.to_string(),
            label_key: v.label_key.to_string(),
            default_unit: v.default_unit.map(str::to_string),
            unit_choices: v.unit_choices.iter().map(|u| (*u).to_string()).collect(),
            default_value: v.default_value.map(str::to_string),
            solvable: math_kernel::is_formula_variable_solvable(
                formula_id, v.symbol, limits, cancel,
            ),
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Enum)]
pub enum FfiMathVisualNode {
    Text {
        value: String,
    },
    Identifier {
        base: String,
        subscript: Option<String>,
    },
    Row {
        children: Vec<u32>,
    },
    Fraction {
        numerator: u32,
        denominator: u32,
    },
    Power {
        base: u32,
        exponent: u32,
    },
    Sqrt {
        radicand: u32,
        index: Option<u32>,
    },
    Paren {
        inner: u32,
        left: String,
        right: String,
    },
    FunctionCall {
        name: String,
        arg: u32,
    },
}

impl From<MathVisualNode> for FfiMathVisualNode {
    fn from(node: MathVisualNode) -> Self {
        match node {
            MathVisualNode::Text { value } => Self::Text { value },
            MathVisualNode::Identifier { base, subscript } => Self::Identifier { base, subscript },
            MathVisualNode::Row { children } => Self::Row { children },
            MathVisualNode::Fraction {
                numerator,
                denominator,
            } => Self::Fraction {
                numerator,
                denominator,
            },
            MathVisualNode::Power { base, exponent } => Self::Power { base, exponent },
            MathVisualNode::Sqrt { radicand, index } => Self::Sqrt { radicand, index },
            MathVisualNode::Paren { inner, left, right } => Self::Paren { inner, left, right },
            MathVisualNode::FunctionCall { name, arg } => Self::FunctionCall { name, arg },
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiMathVisualTree {
    pub nodes: Vec<FfiMathVisualNode>,
    pub root: u32,
}

impl FfiMathVisualTree {
    fn empty() -> Self {
        Self {
            nodes: Vec::new(),
            root: 0,
        }
    }
}

impl From<MathVisualTree> for FfiMathVisualTree {
    fn from(tree: MathVisualTree) -> Self {
        Self {
            nodes: tree.nodes.into_iter().map(Into::into).collect(),
            root: tree.root,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiFormulaSummary {
    pub id: String,
    pub category: FfiFormulaCategory,
    pub canonical_pretty: String,
    pub canonical_ascii: String,
    pub canonical_latex: String,
    pub canonical_visual: FfiMathVisualTree,
    pub has_standard_form: bool,
    pub variables: Vec<FfiFormulaVarSpec>,
}

impl From<&FormulaDefinition> for FfiFormulaSummary {
    fn from(f: &FormulaDefinition) -> Self {
        let limits = math_kernel::EvalLimits::default();
        let cancel = CancellationToken::new();
        let (canonical_visual, canonical_latex, canonical_ascii) =
            build_formula_canonical_representations(f);
        Self {
            id: f.id.to_string(),
            category: f.category.into(),
            canonical_pretty: f.canonical_pretty.to_string(),
            canonical_ascii,
            canonical_latex,
            canonical_visual: canonical_visual.into(),
            has_standard_form: formula_has_standard_form(f),
            variables: f
                .variables
                .iter()
                .map(|v| FfiFormulaVarSpec::from_spec(f.id, v, &limits, &cancel))
                .collect(),
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiIsolatedFormula {
    pub ok: bool,
    pub formula_id: String,
    pub target_var: String,
    pub target_display_symbol: String,
    pub target_unit: Option<String>,
    pub isolated_plain: String,
    pub isolated_pretty: String,
    pub isolated_ascii: String,
    pub isolated_latex: String,
    pub isolated_visual: FfiMathVisualTree,
    pub secondary_plain: Option<String>,
    pub secondary_pretty: Option<String>,
    pub error: Option<FfiCalcError>,
}

impl FfiIsolatedFormula {
    fn err(error: FfiCalcError) -> Self {
        Self {
            ok: false,
            formula_id: String::new(),
            target_var: String::new(),
            target_display_symbol: String::new(),
            target_unit: None,
            isolated_plain: String::new(),
            isolated_pretty: String::new(),
            isolated_ascii: String::new(),
            isolated_latex: String::new(),
            isolated_visual: FfiMathVisualTree::empty(),
            secondary_plain: None,
            secondary_pretty: None,
            error: Some(error),
        }
    }
}

impl From<Result<IsolatedFormula, CalcError>> for FfiIsolatedFormula {
    fn from(res: Result<IsolatedFormula, CalcError>) -> Self {
        match res {
            Ok(iso) => Self {
                ok: true,
                formula_id: iso.formula_id,
                target_var: iso.target_var,
                target_display_symbol: iso.target_display_symbol,
                target_unit: iso.target_unit,
                isolated_plain: iso.isolated_plain,
                isolated_pretty: iso.isolated_pretty,
                isolated_ascii: iso.isolated_ascii,
                isolated_latex: iso.isolated_latex,
                isolated_visual: iso.isolated_visual.into(),
                secondary_plain: iso.secondary_plain,
                secondary_pretty: iso.secondary_pretty,
                error: None,
            },
            Err(err) => Self::err(err.into()),
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiFormulaVarInput {
    pub symbol: String,
    pub value_expr: String,
    pub unit_id: Option<String>,
}

impl From<FfiFormulaVarInput> for FormulaVarInput {
    fn from(inp: FfiFormulaVarInput) -> Self {
        Self {
            symbol: inp.symbol,
            value_expr: inp.value_expr,
            unit_id: inp.unit_id,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FfiFormulaEvalResult {
    pub ok: bool,
    pub value: Option<FfiEvalValue>,
    pub target_unit: Option<String>,
    pub isolated_pretty: String,
    pub isolated_plain: String,
    pub secondary_value: Option<FfiEvalValue>,
    pub error: Option<FfiCalcError>,
}

impl FfiFormulaEvalResult {
    fn err(error: FfiCalcError) -> Self {
        Self {
            ok: false,
            value: None,
            target_unit: None,
            isolated_pretty: String::new(),
            isolated_plain: String::new(),
            secondary_value: None,
            error: Some(error),
        }
    }
}

impl From<Result<FormulaEvalOutput, CalcError>> for FfiFormulaEvalResult {
    fn from(res: Result<FormulaEvalOutput, CalcError>) -> Self {
        match res {
            Ok(out) => Self {
                ok: true,
                value: map_kernel_result(Ok(out.value)).value,
                target_unit: out.target_unit,
                isolated_pretty: out.isolated_pretty,
                isolated_plain: out.isolated_plain,
                secondary_value: out
                    .secondary_value
                    .and_then(|v| map_kernel_result(Ok(v)).value),
                error: None,
            },
            Err(err) => Self::err(err.into()),
        }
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
