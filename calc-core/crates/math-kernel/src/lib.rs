pub mod calculus;
pub mod cas;
pub mod complex;
pub mod error;
pub mod eval;
pub mod extensions;
pub mod formulas;
pub mod lexer;
pub mod limits;
pub mod linalg;
pub mod math_visual;
pub mod number_theory;
pub mod parser;
pub mod plot;
pub mod stats;
pub mod steps;
pub mod transcendental;
pub mod units;
pub mod value;

use std::collections::{BTreeMap, BTreeSet};
use std::sync::Arc;

use serde::{Deserialize, Serialize};

pub use error::{CalcError, ResourceLimitKind, SyntaxErrorKind};
pub use eval::{SerializedValue, StoredVariable, UserFunction};
pub use extensions::{ExtensionDomain, ExtensionRegistry, StandardDomain};
pub use formulas::{
    analyze_custom_formula, analyze_custom_formula_with_units,
    build_formula_canonical_representations, evaluate_custom_formula, evaluate_formula,
    find_formula, formula_has_standard_form, is_formula_variable_solvable,
    isolate_custom_formula_variable, isolate_formula_variable, list_formulas,
    CustomFormulaAnalysis, CustomFormulaVarInfo, FormulaCategory, FormulaDefinition,
    FormulaEvalOutput, FormulaVarInput, FormulaVarSpec, IsolatedFormula,
};
pub use limits::{CancellationToken, EvalLimits};
pub use linalg::{
    lu_decompose_grid, qr_decompose_grid, svd_and_norms_grid, MatrixGrid, MatrixLuResult,
    MatrixQrResult, MatrixSvdResult,
};
pub use math_visual::{format_expression_latex, MathVisualNode, MathVisualTree};
pub use number_theory::{format_engineering_str, format_scientific_str, prime_factorize_str};
pub use parser::ParseMode;
pub use plot::{
    FeaturePointKind, FunctionTableResult, FunctionTableRow, PlotBatch, PlotCurveKind,
    PlotDomainOverride, PlotFeaturePoint, PlotInequalityKind, PlotPoint, PlotPolyline,
    PlottedCurve, Viewport2D,
};
pub use stats::{DescriptiveStats, DistributionKind, RegressionKind, RegressionResult};
pub use steps::{explain_custom_formula, explain_formula, SolutionStep, StepRuleCode};
pub use units::{
    convert_unit_batch, ConversionBatchResult, ConvertedUnitItem, Dimension, UnitCategory,
};
pub use value::{AngleMode, DomainKind, EvalValue, PercentageMode};

use eval::{is_reserved_name, EvalContext, NumericValue};
use parser::Stmt;

#[derive(Debug, Clone, Serialize, Deserialize)]
struct SessionSnapshot {
    version: u32,
    angle_mode: AngleMode,
    variables: Vec<StoredVariable>,
    functions: Vec<UserFunction>,
}

#[derive(Debug, Clone)]
pub struct CalcSession {
    limits: EvalLimits,
    angle_mode: AngleMode,
    percentage_mode: PercentageMode,
    variables: BTreeMap<String, NumericValue>,
    variable_exprs: BTreeMap<String, String>,
    functions: BTreeMap<String, UserFunction>,
    extensions: ExtensionRegistry,
    last_value: Option<NumericValue>,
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
            angle_mode: AngleMode::Radians,
            percentage_mode: PercentageMode::Relative,
            variables: BTreeMap::new(),
            variable_exprs: BTreeMap::new(),
            functions: BTreeMap::new(),
            extensions: ExtensionRegistry::new(),
            last_value: None,
            last_result: None,
        }
    }

    pub fn with_limits(limits: EvalLimits) -> Self {
        Self {
            limits,
            angle_mode: AngleMode::Radians,
            percentage_mode: PercentageMode::Relative,
            variables: BTreeMap::new(),
            variable_exprs: BTreeMap::new(),
            functions: BTreeMap::new(),
            extensions: ExtensionRegistry::new(),
            last_value: None,
            last_result: None,
        }
    }

    pub fn register_extension(&mut self, domain: Arc<dyn ExtensionDomain>) {
        self.extensions.register(domain);
    }

    pub fn extensions(&self) -> &ExtensionRegistry {
        &self.extensions
    }

    pub fn limits(&self) -> &EvalLimits {
        &self.limits
    }

    pub fn angle_mode(&self) -> AngleMode {
        self.angle_mode
    }

    pub fn set_angle_mode(&mut self, mode: AngleMode) {
        self.angle_mode = mode;
    }

    pub fn percentage_mode(&self) -> PercentageMode {
        self.percentage_mode
    }

    pub fn set_percentage_mode(&mut self, mode: PercentageMode) {
        self.percentage_mode = mode;
    }

    pub fn display_precision(&self) -> usize {
        self.limits.display_precision
    }

    pub fn set_display_precision(&mut self, precision: usize) {
        self.limits.display_precision = precision.clamp(1, self.limits.working_precision);
    }

    pub fn last_result(&self) -> Option<&EvalValue> {
        self.last_result.as_ref()
    }

    pub fn sample_plots(
        &self,
        functions: &[String],
        viewport: Viewport2D,
        cancel: &CancellationToken,
    ) -> Result<PlotBatch, CalcError> {
        plot::sample_plots(
            functions,
            viewport,
            self.angle_mode,
            &self.variables,
            &self.functions,
            self.last_value.as_ref(),
            &self.limits,
            cancel,
        )
    }

    pub fn sample_plots_fast(
        &self,
        functions: &[String],
        viewport: Viewport2D,
        cancel: &CancellationToken,
    ) -> Result<PlotBatch, CalcError> {
        plot::sample_plots_with_options(
            functions,
            viewport,
            false,
            self.angle_mode,
            &self.variables,
            &self.functions,
            self.last_value.as_ref(),
            &self.limits,
            cancel,
        )
    }

    pub fn sample_plots_with_params(
        &self,
        functions: &[String],
        viewport: Viewport2D,
        include_features: bool,
        params: &BTreeMap<String, f64>,
        cancel: &CancellationToken,
    ) -> Result<PlotBatch, CalcError> {
        self.sample_plots_with_params_and_domains(
            functions,
            viewport,
            include_features,
            params,
            &[],
            cancel,
        )
    }

    pub fn sample_plots_with_params_and_domains(
        &self,
        functions: &[String],
        viewport: Viewport2D,
        include_features: bool,
        params: &BTreeMap<String, f64>,
        domains: &[PlotDomainOverride],
        cancel: &CancellationToken,
    ) -> Result<PlotBatch, CalcError> {
        if params.is_empty() {
            return plot::sample_plots_with_domains(
                functions,
                viewport,
                include_features,
                domains,
                self.angle_mode,
                &self.variables,
                &self.functions,
                self.last_value.as_ref(),
                &self.limits,
                cancel,
            );
        }
        let mut merged = self.variables.clone();
        for (name, &val) in params {
            if val.is_finite() {
                if let Ok(db) = format!("{val:.12}").parse::<dashu_float::DBig>() {
                    merged.insert(name.clone(), NumericValue::Approx(db));
                }
            }
        }
        plot::sample_plots_with_domains(
            functions,
            viewport,
            include_features,
            domains,
            self.angle_mode,
            &merged,
            &self.functions,
            self.last_value.as_ref(),
            &self.limits,
            cancel,
        )
    }

    pub fn detect_plot_parameters(&self, functions: &[String]) -> Vec<String> {
        plot::detect_plot_parameters(functions, &self.variables, &self.functions, &self.limits)
    }

    pub fn integrate_plot_curve(
        &self,
        expression: &str,
        a: f64,
        b: f64,
        params: &BTreeMap<String, f64>,
        cancel: &CancellationToken,
    ) -> Result<f64, CalcError> {
        let mut merged = self.variables.clone();
        for (name, &val) in params {
            if val.is_finite() {
                if let Ok(db) = format!("{val:.12}").parse::<dashu_float::DBig>() {
                    merged.insert(name.clone(), NumericValue::Approx(db));
                }
            }
        }
        plot::integrate_plot_curve(
            expression,
            a,
            b,
            self.angle_mode,
            &merged,
            &self.functions,
            self.last_value.as_ref(),
            &self.limits,
            cancel,
        )
    }

    pub fn evaluate_function_table(
        &self,
        expression: &str,
        x_start: f64,
        x_step: f64,
        count: usize,
        params: &BTreeMap<String, f64>,
        cancel: &CancellationToken,
    ) -> Result<FunctionTableResult, CalcError> {
        let mut merged = self.variables.clone();
        for (name, &val) in params {
            if val.is_finite() {
                if let Ok(db) = format!("{val:.12}").parse::<dashu_float::DBig>() {
                    merged.insert(name.clone(), NumericValue::Approx(db));
                }
            }
        }
        plot::evaluate_function_table(
            expression,
            x_start,
            x_step,
            count,
            self.angle_mode,
            &merged,
            &self.functions,
            self.last_value.as_ref(),
            &self.limits,
            cancel,
        )
    }

    pub fn compute_descriptive_stats(
        &self,
        data: &[f64],
        cancel: &CancellationToken,
    ) -> Result<DescriptiveStats, CalcError> {
        stats::compute_descriptive_stats(data, &self.limits, cancel)
    }

    pub fn compute_regression(
        &self,
        xs: &[f64],
        ys: &[f64],
        kind: RegressionKind,
        degree: usize,
        cancel: &CancellationToken,
    ) -> Result<RegressionResult, CalcError> {
        let mut steps = 0usize;
        match kind {
            RegressionKind::Linear => stats::linreg(xs, ys, &self.limits, cancel, &mut steps),
            RegressionKind::Polynomial => {
                stats::polyreg(xs, ys, degree, &self.limits, cancel, &mut steps)
            }
            RegressionKind::Exponential => stats::expreg(xs, ys, &self.limits, cancel, &mut steps),
            RegressionKind::Logarithmic => stats::logreg(xs, ys, &self.limits, cancel, &mut steps),
            RegressionKind::Power => stats::powreg(xs, ys, &self.limits, cancel, &mut steps),
        }
    }

    pub fn compute_distribution(
        &self,
        kind: DistributionKind,
        x: f64,
        param1: f64,
        param2: f64,
    ) -> Result<f64, CalcError> {
        stats::compute_distribution(kind, x, param1, param2)
    }

    pub fn explain_expression(
        &self,
        input: &str,
        cancel: &CancellationToken,
    ) -> Result<Vec<SolutionStep>, CalcError> {
        steps::explain_expression(
            input,
            self.angle_mode,
            self.percentage_mode,
            &self.variables,
            &self.functions,
            self.last_value.as_ref(),
            &self.limits,
            cancel,
        )
    }

    pub fn list_variables(&self) -> Vec<(String, String)> {
        let cancel = CancellationToken::new();
        self.variables
            .iter()
            .map(|(name, val)| {
                let mut steps = 0usize;
                let ev = eval::to_eval_value(
                    val.clone(),
                    self.angle_mode,
                    &self.limits,
                    &cancel,
                    &mut steps,
                );
                let display = match ev {
                    EvalValue::Scalar { formatted, .. } => formatted,
                    EvalValue::Complex { formatted_rect, .. } => formatted_rect,
                    EvalValue::Quantity { formatted, .. } => formatted,
                    EvalValue::Symbolic { pretty, .. } => pretty,
                    EvalValue::Matrix { rows, cols, .. } => format!("[{rows}×{cols}]"),
                    EvalValue::Boolean(b) => b.to_string(),
                };
                (name.clone(), display)
            })
            .collect()
    }

    pub fn list_functions(&self) -> Vec<UserFunction> {
        self.functions.values().cloned().collect()
    }

    pub fn set_variable(&mut self, name: &str, expr: &str) -> Result<EvalValue, CalcError> {
        if name.is_empty() || is_reserved_name(name) {
            return Err(CalcError::InvalidDefinition);
        }
        let stmt_src = format!("{name} = {expr}");
        self.commit_expression(&stmt_src)
    }

    pub fn delete_variable(&mut self, name: &str) -> bool {
        self.variable_exprs.remove(name);
        self.variables.remove(name).is_some()
    }

    pub fn define_function(
        &mut self,
        name: &str,
        params: Vec<String>,
        body: &str,
    ) -> Result<(), CalcError> {
        validate_function_def(name, &params)?;
        let cancel = CancellationToken::new();
        let mut steps = 0usize;
        let tokens = lexer::tokenize(body, &self.limits, &cancel, &mut steps)?;
        let _ = parser::parse_expr_only(
            body,
            &tokens,
            ParseMode::Strict,
            &self.limits,
            &cancel,
            &mut steps,
        )?;
        self.functions.insert(
            name.to_string(),
            UserFunction {
                name: name.to_string(),
                params,
                body: body.trim().to_string(),
            },
        );
        Ok(())
    }

    pub fn delete_function(&mut self, name: &str) -> bool {
        self.functions.remove(name).is_some()
    }

    pub fn export_json(&self) -> Result<String, CalcError> {
        let variables = self
            .variables
            .iter()
            .map(|(name, val)| StoredVariable {
                name: name.clone(),
                expression: self
                    .variable_exprs
                    .get(name)
                    .cloned()
                    .unwrap_or_else(|| name.clone()),
                value: val.to_serialized(),
            })
            .collect();
        let functions = self.functions.values().cloned().collect();
        let snapshot = SessionSnapshot {
            version: 1,
            angle_mode: self.angle_mode,
            variables,
            functions,
        };
        serde_json::to_string(&snapshot).map_err(|_| CalcError::SerializationError)
    }

    pub fn import_json(&mut self, json: &str) -> Result<(), CalcError> {
        let snapshot: SessionSnapshot =
            serde_json::from_str(json).map_err(|_| CalcError::SerializationError)?;
        if snapshot.version != 1 {
            return Err(CalcError::SerializationError);
        }

        let mut new_vars = BTreeMap::new();
        let mut new_var_exprs = BTreeMap::new();
        for sv in snapshot.variables {
            if sv.name.is_empty() || is_reserved_name(&sv.name) {
                return Err(CalcError::SerializationError);
            }
            let num = NumericValue::from_serialized(&sv.value)?;
            new_var_exprs.insert(sv.name.clone(), sv.expression);
            new_vars.insert(sv.name, num);
        }

        let mut new_funcs = BTreeMap::new();
        let cancel = CancellationToken::new();
        for func in snapshot.functions {
            validate_function_def(&func.name, &func.params)
                .map_err(|_| CalcError::SerializationError)?;
            let mut steps = 0usize;
            let tokens = lexer::tokenize(&func.body, &self.limits, &cancel, &mut steps)
                .map_err(|_| CalcError::SerializationError)?;
            let _ = parser::parse_expr_only(
                &func.body,
                &tokens,
                ParseMode::Strict,
                &self.limits,
                &cancel,
                &mut steps,
            )
            .map_err(|_| CalcError::SerializationError)?;
            new_funcs.insert(func.name.clone(), func);
        }

        self.angle_mode = snapshot.angle_mode;
        self.variables = new_vars;
        self.variable_exprs = new_var_exprs;
        self.functions = new_funcs;
        Ok(())
    }

    pub fn evaluate_preview(
        &self,
        input: &str,
        cancel: &CancellationToken,
    ) -> Result<EvalValue, CalcError> {
        let mut steps = 0usize;
        let tokens = lexer::tokenize(input, &self.limits, cancel, &mut steps)?;
        let stmt = parser::parse_stmt(
            input,
            &tokens,
            ParseMode::LivePreview,
            &self.limits,
            cancel,
            &mut steps,
        )?;
        let eval_ctx = EvalContext {
            angle_mode: self.angle_mode,
            percentage_mode: self.percentage_mode,
            variables: &self.variables,
            functions: &self.functions,
            extensions: Some(&self.extensions),
            last_value: self.last_value.as_ref(),
            limits: &self.limits,
            cancel,
        };

        match stmt {
            Stmt::Expr(expr) => {
                let num = eval::eval_expr(&expr, input, &eval_ctx, None, 0, &mut steps)?;
                Ok(eval::to_eval_value(
                    num,
                    self.angle_mode,
                    &self.limits,
                    cancel,
                    &mut steps,
                ))
            }
            Stmt::AssignVar { name, value } => {
                if is_reserved_name(&name) {
                    return Err(CalcError::InvalidDefinition);
                }
                let num = eval::eval_expr(&value, input, &eval_ctx, None, 0, &mut steps)?;
                Ok(eval::to_eval_value(
                    num,
                    self.angle_mode,
                    &self.limits,
                    cancel,
                    &mut steps,
                ))
            }
            Stmt::DefineFunc {
                name,
                params,
                body_src,
                ..
            } => {
                validate_function_def(&name, &params)?;
                let sig = format!("{name}({}) = {body_src}", params.join("; "));
                Ok(EvalValue::Scalar {
                    formatted: sig,
                    exact_rational: None,
                })
            }
        }
    }

    pub fn commit_expression(&mut self, input: &str) -> Result<EvalValue, CalcError> {
        let cancel = CancellationToken::new();
        let mut steps = 0usize;
        let tokens = lexer::tokenize(input, &self.limits, &cancel, &mut steps)?;
        let stmt = parser::parse_stmt(
            input,
            &tokens,
            ParseMode::Strict,
            &self.limits,
            &cancel,
            &mut steps,
        )?;

        match stmt {
            Stmt::Expr(expr) => {
                let eval_ctx = EvalContext {
                    angle_mode: self.angle_mode,
                    percentage_mode: self.percentage_mode,
                    variables: &self.variables,
                    functions: &self.functions,
                    extensions: Some(&self.extensions),
                    last_value: self.last_value.as_ref(),
                    limits: &self.limits,
                    cancel: &cancel,
                };
                let num = eval::eval_expr(&expr, input, &eval_ctx, None, 0, &mut steps)?;
                let value = eval::to_eval_value(
                    num.clone(),
                    self.angle_mode,
                    &self.limits,
                    &cancel,
                    &mut steps,
                );
                self.last_value = Some(num);
                self.last_result = Some(value.clone());
                Ok(value)
            }
            Stmt::AssignVar { name, value } => {
                if is_reserved_name(&name) {
                    return Err(CalcError::InvalidDefinition);
                }
                let eval_ctx = EvalContext {
                    angle_mode: self.angle_mode,
                    percentage_mode: self.percentage_mode,
                    variables: &self.variables,
                    functions: &self.functions,
                    extensions: Some(&self.extensions),
                    last_value: self.last_value.as_ref(),
                    limits: &self.limits,
                    cancel: &cancel,
                };
                let num = eval::eval_expr(&value, input, &eval_ctx, None, 0, &mut steps)?;
                let ev = eval::to_eval_value(
                    num.clone(),
                    self.angle_mode,
                    &self.limits,
                    &cancel,
                    &mut steps,
                );
                let rhs_expr = input
                    .split_once('=')
                    .map(|(_, r)| r.trim().to_string())
                    .unwrap_or_else(|| input.trim().to_string());
                self.variables.insert(name.clone(), num.clone());
                self.variable_exprs.insert(name, rhs_expr);
                self.last_value = Some(num);
                self.last_result = Some(ev.clone());
                Ok(ev)
            }
            Stmt::DefineFunc {
                name,
                params,
                body_src,
                ..
            } => {
                validate_function_def(&name, &params)?;
                let sig = format!("{name}({}) = {body_src}", params.join("; "));
                self.functions.insert(
                    name.clone(),
                    UserFunction {
                        name,
                        params,
                        body: body_src,
                    },
                );
                let ev = EvalValue::Scalar {
                    formatted: sig,
                    exact_rational: None,
                };
                self.last_result = Some(ev.clone());
                Ok(ev)
            }
        }
    }
}

fn validate_function_def(name: &str, params: &[String]) -> Result<(), CalcError> {
    if name.is_empty() || is_reserved_name(name) {
        return Err(CalcError::InvalidDefinition);
    }
    let mut seen = BTreeSet::new();
    for p in params {
        if p.is_empty() || is_reserved_name(p) || !seen.insert(p) {
            return Err(CalcError::InvalidDefinition);
        }
    }
    Ok(())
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
    let session = CalcSession::with_limits(*limits);
    match mode {
        ParseMode::LivePreview => session.evaluate_preview(input, cancel),
        ParseMode::Strict => {
            let mut steps = 0usize;
            let tokens = lexer::tokenize(input, limits, cancel, &mut steps)?;
            let stmt = parser::parse_stmt(input, &tokens, mode, limits, cancel, &mut steps)?;
            let eval_ctx = EvalContext {
                angle_mode: AngleMode::Radians,
                percentage_mode: PercentageMode::Relative,
                variables: &session.variables,
                functions: &session.functions,
                extensions: Some(&session.extensions),
                last_value: None,
                limits,
                cancel,
            };
            match stmt {
                Stmt::Expr(expr) => {
                    let num = eval::eval_expr(&expr, input, &eval_ctx, None, 0, &mut steps)?;
                    Ok(eval::to_eval_value(
                        num,
                        AngleMode::Radians,
                        limits,
                        cancel,
                        &mut steps,
                    ))
                }
                Stmt::AssignVar { name, value } => {
                    if is_reserved_name(&name) {
                        return Err(CalcError::InvalidDefinition);
                    }
                    let num = eval::eval_expr(&value, input, &eval_ctx, None, 0, &mut steps)?;
                    Ok(eval::to_eval_value(
                        num,
                        AngleMode::Radians,
                        limits,
                        cancel,
                        &mut steps,
                    ))
                }
                Stmt::DefineFunc {
                    name,
                    params,
                    body_src,
                    ..
                } => {
                    validate_function_def(&name, &params)?;
                    Ok(EvalValue::Scalar {
                        formatted: format!("{name}({}) = {body_src}", params.join("; ")),
                        exact_rational: None,
                    })
                }
            }
        }
    }
}

#[cfg(test)]
mod display_precision_tests {
    use super::*;

    #[test]
    fn display_precision_limits_rational_and_transcendental_output() {
        let mut session = CalcSession::new();
        assert_eq!(session.display_precision(), 24);

        session.set_display_precision(4);
        assert_eq!(session.display_precision(), 4);

        let third = session
            .commit_expression("1/3")
            .expect("1/3 should succeed");
        match third {
            EvalValue::Scalar { formatted, .. } => assert_eq!(formatted, "0.3333"),
            other => panic!("expected scalar, got {other:?}"),
        }

        let pi_val = session.commit_expression("pi").expect("pi should succeed");
        match pi_val {
            EvalValue::Scalar { formatted, .. } => assert_eq!(formatted, "3.142"),
            other => panic!("expected scalar, got {other:?}"),
        }

        session.set_display_precision(0);
        assert_eq!(session.display_precision(), 1);

        session.set_display_precision(999);
        assert_eq!(
            session.display_precision(),
            session.limits().working_precision
        );
    }
}
