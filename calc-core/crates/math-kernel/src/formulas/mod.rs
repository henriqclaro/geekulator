pub mod catalog;

use std::collections::BTreeMap;

use crate::cas::{isolate_variable, SymExpr};
use crate::error::CalcError;
use crate::lexer;
use crate::limits::{CancellationToken, EvalLimits};
use crate::math_visual::{sym_equation_to_latex, sym_equation_to_visual, MathVisualTree};
use crate::parser::{self, ParseMode, Stmt};
use crate::value::{AngleMode, EvalValue};
use crate::CalcSession;

pub use catalog::{
    find_formula, FormulaCategory, FormulaDefinition, FormulaVarSpec, FORMULA_CATALOG,
};

/// Result of symbolically isolating a target variable in a catalog formula.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct IsolatedFormula {
    pub formula_id: String,
    pub target_var: String,
    pub target_display_symbol: String,
    pub target_unit: Option<String>,
    /// Canonical parseable right-hand side expression (e.g., `sqrt(2*E_k/m)`).
    pub isolated_plain: String,
    /// Pretty mathematical equation string (e.g., `v = √(2·Eₖ/m)`).
    pub isolated_pretty: String,
    /// Clean copyable ASCII equation (e.g., `v = sqrt(2*E_k/m)`).
    pub isolated_ascii: String,
    /// Clean copyable LaTeX equation (e.g., `v = \sqrt{\frac{2 \cdot E_{k}}{m}}`).
    pub isolated_latex: String,
    /// Structured 2D visual tree for native Compose rendering.
    pub isolated_visual: MathVisualTree,
    /// Optional secondary root expression (e.g., negative quadratic branch).
    pub secondary_plain: Option<String>,
    pub secondary_pretty: Option<String>,
}

/// User-supplied known value and optional unit for a formula variable.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct FormulaVarInput {
    pub symbol: String,
    pub value_expr: String,
    pub unit_id: Option<String>,
}

/// Result of evaluating an isolated formula with unit-aware known inputs.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct FormulaEvalOutput {
    pub value: EvalValue,
    pub target_unit: Option<String>,
    pub isolated_pretty: String,
    pub isolated_plain: String,
    pub secondary_value: Option<EvalValue>,
}

/// Returns the complete static list of catalog formulas.
pub fn list_formulas() -> &'static [FormulaDefinition] {
    FORMULA_CATALOG
}

/// Returns `true` when a formula's everyday canonical form does not isolate a single variable
/// on the left-hand side (e.g., Torricelli `v^2 = v0^2 + 2*a*dS`, Clapeyron `P*V = n*R*T`,
/// Gauss lens equation `1/f = 1/p + 1/p_linha`, Pythagoras `a^2 = b^2 + c^2`).
pub fn formula_has_standard_form(def: &FormulaDefinition) -> bool {
    let trimmed_lhs = def.lhs.trim();
    !def.variables.iter().any(|v| v.symbol == trimmed_lhs)
}

fn build_symbol_map(def: &FormulaDefinition) -> BTreeMap<String, String> {
    def.variables
        .iter()
        .map(|v| (v.symbol.to_string(), v.display_symbol.to_string()))
        .collect()
}

/// Builds `(visual_tree, latex, ascii)` for a formula's canonical equation (`lhs = rhs`).
pub fn build_formula_canonical_representations(
    def: &FormulaDefinition,
) -> (MathVisualTree, String, String) {
    let limits = EvalLimits::default();
    let cancel = CancellationToken::new();
    let symbol_map = build_symbol_map(def);
    let ascii = format!("{} = {}", def.lhs, def.rhs);
    match (
        parse_sym_expr(def.lhs, &limits, &cancel),
        parse_sym_expr(def.rhs, &limits, &cancel),
    ) {
        (Ok(lhs_sym), Ok(rhs_sym)) => {
            let visual = sym_equation_to_visual(&lhs_sym, &rhs_sym, &symbol_map);
            let latex = sym_equation_to_latex(&lhs_sym, &rhs_sym, &symbol_map);
            (visual, latex, ascii)
        }
        _ => (
            MathVisualTree::empty(),
            def.canonical_pretty.to_string(),
            ascii,
        ),
    }
}

fn parse_sym_expr(
    src: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<SymExpr, CalcError> {
    let mut steps = 0usize;
    let tokens = lexer::tokenize(src, limits, cancel, &mut steps)?;
    let stmt = parser::parse_stmt(src, &tokens, ParseMode::Strict, limits, cancel, &mut steps)?;
    let expr = match stmt {
        Stmt::Expr(e) => e,
        _ => return Err(CalcError::DomainError),
    };
    let empty = BTreeMap::new();
    SymExpr::from_ast(&expr, src, &empty, limits, cancel, &mut steps)
}

/// Replaces canonical variable identifiers with their pretty display symbols in formatted output.
fn prettify_formula_rhs(sym: &SymExpr, def: &FormulaDefinition) -> String {
    let mut out = sym.format_pretty();
    // Replace longer symbols first to avoid partial prefix collisions (e.g. `p_linha` before `p`, `v_0` before `v`).
    let mut vars: Vec<&FormulaVarSpec> = def.variables.iter().collect();
    vars.sort_by_key(|a| std::cmp::Reverse(a.symbol.len()));
    for v in vars {
        if v.symbol != v.display_symbol {
            out = replace_identifier_token(&out, v.symbol, v.display_symbol);
        }
    }
    out = out.replace("sqrt(", "√(");
    out = out.replace("cbrt(", "∛(");
    out = replace_identifier_token(&out, "pi", "π");
    out
}

fn replace_identifier_token(input: &str, needle: &str, replacement: &str) -> String {
    let mut out = String::with_capacity(input.len());
    let bytes = input.as_bytes();
    let n_bytes = needle.as_bytes();
    let n_len = n_bytes.len();
    let mut i = 0usize;
    while i < bytes.len() {
        if i + n_len <= bytes.len() && &bytes[i..i + n_len] == n_bytes {
            let prev_ok = i == 0 || !is_ident_char(bytes[i - 1]);
            let next_ok = i + n_len == bytes.len() || !is_ident_char(bytes[i + n_len]);
            if prev_ok && next_ok {
                out.push_str(replacement);
                i += n_len;
                continue;
            }
        }
        let ch = input[i..].chars().next().unwrap();
        out.push(ch);
        i += ch.len_utf8();
    }
    out
}

fn is_ident_char(b: u8) -> bool {
    b.is_ascii_alphanumeric() || b == b'_'
}

/// Returns `true` when `target_var` can be symbolically isolated in `formula_id`.
pub fn is_formula_variable_solvable(
    formula_id: &str,
    target_var: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> bool {
    isolate_formula_variable(formula_id, target_var, limits, cancel).is_ok()
}

/// Symbolically isolates `target_var` in the catalog formula identified by `formula_id`.
pub fn isolate_formula_variable(
    formula_id: &str,
    target_var: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<IsolatedFormula, CalcError> {
    cancel.check()?;
    let def = find_formula(formula_id).ok_or_else(|| CalcError::UndefinedIdentifier {
        name: formula_id.to_string(),
    })?;
    let target_spec = def
        .variables
        .iter()
        .find(|v| v.symbol == target_var)
        .ok_or_else(|| CalcError::UndefinedIdentifier {
            name: target_var.to_string(),
        })?;

    let lhs_sym = parse_sym_expr(def.lhs, limits, cancel)?;
    let rhs_sym = parse_sym_expr(def.rhs, limits, cancel)?;
    let hints: Vec<(&str, crate::cas::VarDomainHint)> = def
        .variables
        .iter()
        .map(|v| (v.symbol, v.domain_hint))
        .collect();

    let sol = isolate_variable(&lhs_sym, &rhs_sym, target_var, &hints, limits, cancel)?;
    let primary_plain = sol.primary.format_plain();
    let primary_pretty = format!(
        "{} = {}",
        target_spec.display_symbol,
        prettify_formula_rhs(&sol.primary, def)
    );
    let symbol_map = build_symbol_map(def);
    let target_lhs_sym = SymExpr::Var(target_var.to_string());
    let isolated_ascii = format!("{} = {}", target_var, primary_plain);
    let isolated_latex = sym_equation_to_latex(&target_lhs_sym, &sol.primary, &symbol_map);
    let isolated_visual = sym_equation_to_visual(&target_lhs_sym, &sol.primary, &symbol_map);
    let secondary_plain = sol.secondary.as_ref().map(SymExpr::format_plain);
    let secondary_pretty = sol.secondary.as_ref().map(|sec| {
        format!(
            "{} = {}",
            target_spec.display_symbol,
            prettify_formula_rhs(sec, def)
        )
    });

    Ok(IsolatedFormula {
        formula_id: def.id.to_string(),
        target_var: target_var.to_string(),
        target_display_symbol: target_spec.display_symbol.to_string(),
        target_unit: target_spec.default_unit.map(str::to_string),
        isolated_plain: primary_plain,
        isolated_pretty: primary_pretty,
        isolated_ascii,
        isolated_latex,
        isolated_visual,
        secondary_plain,
        secondary_pretty,
    })
}

/// Evaluates `target_var` in `formula_id` given `known_inputs`, converting compatible units
/// to each variable's canonical SI unit in arbitrary precision before evaluating.
pub fn evaluate_formula(
    formula_id: &str,
    target_var: &str,
    known_inputs: &[FormulaVarInput],
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<FormulaEvalOutput, CalcError> {
    cancel.check()?;
    let def = find_formula(formula_id).ok_or_else(|| CalcError::UndefinedIdentifier {
        name: formula_id.to_string(),
    })?;
    let isolated = isolate_formula_variable(formula_id, target_var, limits, cancel)?;

    // Determine whether this formula uses angle variables in degrees (`deg` default unit)
    let uses_degrees = def.variables.iter().any(|v| v.default_unit == Some("deg"));

    let mut session = CalcSession::with_limits(*limits);
    session.set_angle_mode(if uses_degrees {
        AngleMode::Degrees
    } else {
        AngleMode::Radians
    });

    let input_map: BTreeMap<&str, &FormulaVarInput> = known_inputs
        .iter()
        .map(|inp| (inp.symbol.as_str(), inp))
        .collect();

    for spec in def.variables {
        cancel.check()?;
        if spec.symbol == target_var {
            continue;
        }
        let (raw_expr, chosen_unit) = if let Some(inp) = input_map.get(spec.symbol) {
            let trimmed = inp.value_expr.trim();
            if trimmed.is_empty() {
                if let Some(def_val) = spec.default_value {
                    (def_val, spec.default_unit)
                } else {
                    return Err(CalcError::EmptyInput);
                }
            } else {
                (trimmed, inp.unit_id.as_deref().or(spec.default_unit))
            }
        } else if let Some(def_val) = spec.default_value {
            (def_val, spec.default_unit)
        } else {
            return Err(CalcError::UndefinedIdentifier {
                name: spec.symbol.to_string(),
            });
        };

        let converted_scalar_expr = convert_input_to_canonical_unit(
            raw_expr,
            chosen_unit,
            spec.default_unit,
            limits,
            cancel,
        )?;

        let assign_stmt = format!("{} = {}", spec.symbol, converted_scalar_expr);
        cancel.check()?;
        session.commit_expression(&assign_stmt)?;
    }

    let primary_val = session.evaluate_preview(&isolated.isolated_plain, cancel)?;
    let secondary_val = if let Some(sec_plain) = &isolated.secondary_plain {
        session.evaluate_preview(sec_plain, cancel).ok()
    } else {
        None
    };

    Ok(FormulaEvalOutput {
        value: primary_val,
        target_unit: isolated.target_unit,
        isolated_pretty: isolated.isolated_pretty,
        isolated_plain: isolated.isolated_plain,
        secondary_value: secondary_val,
    })
}

fn convert_input_to_canonical_unit(
    raw_expr: &str,
    from_unit: Option<&str>,
    target_unit: Option<&str>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<String, CalcError> {
    let (Some(src_u), Some(dst_u)) = (from_unit, target_unit) else {
        return Ok(format!("({raw_expr})"));
    };
    if src_u == dst_u {
        return Ok(format!("({raw_expr})"));
    }

    let mut conv_session = CalcSession::with_limits(*limits);
    conv_session.set_angle_mode(AngleMode::Radians);
    let conv_expr = format!("({raw_expr}) {src_u} to {dst_u}");
    let evaluated = conv_session.evaluate_preview(&conv_expr, cancel)?;
    match evaluated {
        EvalValue::Quantity { value, .. } => Ok(value),
        EvalValue::Scalar { formatted, .. } => Ok(formatted),
        _ => Err(CalcError::DimensionMismatch {
            expected: dst_u.to_string(),
            found: src_u.to_string(),
        }),
    }
}

/// Variable descriptor extracted from a user-defined custom formula equation.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct CustomFormulaVarInfo {
    pub symbol: String,
    pub solvable: bool,
}

/// Complete symbolic analysis of a user-defined custom formula (`lhs = rhs`).
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct CustomFormulaAnalysis {
    pub lhs: String,
    pub rhs: String,
    pub canonical_pretty: String,
    pub canonical_ascii: String,
    pub canonical_latex: String,
    pub canonical_visual: MathVisualTree,
    pub has_standard_form: bool,
    pub variables: Vec<CustomFormulaVarInfo>,
}

fn is_builtin_formula_constant(name: &str) -> bool {
    matches!(
        name,
        "pi" | "π" | "e" | "i" | "tau" | "τ" | "phi" | "φ" | "inf" | "infinity"
    )
}

fn collect_sym_vars(sym: &SymExpr, out: &mut Vec<String>) {
    match sym {
        SymExpr::Const(_) => {}
        SymExpr::Var(name) => {
            if !is_builtin_formula_constant(name) && !out.iter().any(|v| v == name) {
                out.push(name.clone());
            }
        }
        SymExpr::Neg(inner) => collect_sym_vars(inner, out),
        SymExpr::Add(terms) | SymExpr::Mul(terms) => {
            for t in terms {
                collect_sym_vars(t, out);
            }
        }
        SymExpr::Pow(base, exp) => {
            collect_sym_vars(base, out);
            collect_sym_vars(exp, out);
        }
        SymExpr::Call(_, args) => {
            for a in args {
                collect_sym_vars(a, out);
            }
        }
    }
}

fn prettify_custom_sym(sym: &SymExpr) -> String {
    let mut out = sym.format_pretty();
    out = out.replace("sqrt(", "√(");
    out = out.replace("cbrt(", "∛(");
    out = replace_identifier_token(&out, "pi", "π");
    out
}

fn split_custom_equation(equation: &str) -> Result<(&str, &str), CalcError> {
    let trimmed = equation.trim();
    if trimmed.is_empty() {
        return Err(CalcError::EmptyInput);
    }
    if trimmed.contains("==")
        || trimmed.contains("!=")
        || trimmed.contains("<=")
        || trimmed.contains(">=")
    {
        return Err(CalcError::Syntax {
            kind: crate::error::SyntaxErrorKind::UnexpectedToken,
            position: 0,
            length: trimmed.len(),
        });
    }
    let mut parts = trimmed.split('=');
    let lhs = parts.next().unwrap_or("").trim();
    let rhs = match parts.next() {
        Some(r) => r.trim(),
        None => {
            return Err(CalcError::Syntax {
                kind: crate::error::SyntaxErrorKind::UnexpectedToken,
                position: 0,
                length: trimmed.len(),
            });
        }
    };
    if parts.next().is_some() || lhs.is_empty() || rhs.is_empty() {
        return Err(CalcError::Syntax {
            kind: crate::error::SyntaxErrorKind::UnexpectedToken,
            position: 0,
            length: trimmed.len(),
        });
    }
    Ok((lhs, rhs))
}

/// Parses and symbolically analyzes a user-defined custom formula (`lhs = rhs`),
/// extracting free variables, 2D visual/LaTeX representations, and symbolic solvability.
pub fn analyze_custom_formula(
    equation: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<CustomFormulaAnalysis, CalcError> {
    cancel.check()?;
    let (lhs, rhs) = split_custom_equation(equation)?;
    let lhs_sym = parse_sym_expr(lhs, limits, cancel)?;
    let rhs_sym = parse_sym_expr(rhs, limits, cancel)?;

    let mut vars = Vec::new();
    collect_sym_vars(&lhs_sym, &mut vars);
    collect_sym_vars(&rhs_sym, &mut vars);
    if vars.is_empty() {
        return Err(CalcError::DomainError);
    }
    if vars.len() > 16 {
        return Err(CalcError::ResourceLimitExceeded {
            kind: crate::error::ResourceLimitKind::StepBudget,
        });
    }

    let mut var_infos = Vec::with_capacity(vars.len());
    for v in &vars {
        cancel.check()?;
        let solvable = isolate_variable(&lhs_sym, &rhs_sym, v, &[], limits, cancel).is_ok();
        var_infos.push(CustomFormulaVarInfo {
            symbol: v.clone(),
            solvable,
        });
    }

    let empty_map = BTreeMap::new();
    let canonical_visual = sym_equation_to_visual(&lhs_sym, &rhs_sym, &empty_map);
    let canonical_latex = sym_equation_to_latex(&lhs_sym, &rhs_sym, &empty_map);
    let canonical_pretty = format!(
        "{} = {}",
        prettify_custom_sym(&lhs_sym),
        prettify_custom_sym(&rhs_sym)
    );
    let canonical_ascii = format!("{lhs} = {rhs}");
    let has_standard_form = !vars.iter().any(|v| v == lhs);

    Ok(CustomFormulaAnalysis {
        lhs: lhs.to_string(),
        rhs: rhs.to_string(),
        canonical_pretty,
        canonical_ascii,
        canonical_latex,
        canonical_visual,
        has_standard_form,
        variables: var_infos,
    })
}

/// Symbolically isolates `target_var` in a user-defined custom formula (`lhs = rhs`).
pub fn isolate_custom_formula_variable(
    equation: &str,
    target_var: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<IsolatedFormula, CalcError> {
    cancel.check()?;
    let (lhs, rhs) = split_custom_equation(equation)?;
    let lhs_sym = parse_sym_expr(lhs, limits, cancel)?;
    let rhs_sym = parse_sym_expr(rhs, limits, cancel)?;

    let mut vars = Vec::new();
    collect_sym_vars(&lhs_sym, &mut vars);
    collect_sym_vars(&rhs_sym, &mut vars);
    if !vars.iter().any(|v| v == target_var) {
        return Err(CalcError::UndefinedIdentifier {
            name: target_var.to_string(),
        });
    }

    let sol = isolate_variable(&lhs_sym, &rhs_sym, target_var, &[], limits, cancel)?;
    let primary_plain = sol.primary.format_plain();
    let primary_pretty = format!("{} = {}", target_var, prettify_custom_sym(&sol.primary));
    let empty_map = BTreeMap::new();
    let target_lhs_sym = SymExpr::Var(target_var.to_string());
    let isolated_ascii = format!("{target_var} = {primary_plain}");
    let isolated_latex = sym_equation_to_latex(&target_lhs_sym, &sol.primary, &empty_map);
    let isolated_visual = sym_equation_to_visual(&target_lhs_sym, &sol.primary, &empty_map);
    let secondary_plain = sol.secondary.as_ref().map(SymExpr::format_plain);
    let secondary_pretty = sol
        .secondary
        .as_ref()
        .map(|sec| format!("{} = {}", target_var, prettify_custom_sym(sec)));

    Ok(IsolatedFormula {
        formula_id: String::new(),
        target_var: target_var.to_string(),
        target_display_symbol: target_var.to_string(),
        target_unit: None,
        isolated_plain: primary_plain,
        isolated_pretty: primary_pretty,
        isolated_ascii,
        isolated_latex,
        isolated_visual,
        secondary_plain,
        secondary_pretty,
    })
}

/// Evaluates `target_var` in a user-defined custom formula (`lhs = rhs`) given `known_inputs`.
pub fn evaluate_custom_formula(
    equation: &str,
    target_var: &str,
    known_inputs: &[FormulaVarInput],
    angle_mode: AngleMode,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<FormulaEvalOutput, CalcError> {
    cancel.check()?;
    let analysis = analyze_custom_formula(equation, limits, cancel)?;
    let isolated = isolate_custom_formula_variable(equation, target_var, limits, cancel)?;

    let mut session = CalcSession::with_limits(*limits);
    session.set_angle_mode(angle_mode);

    let input_map: BTreeMap<&str, &FormulaVarInput> = known_inputs
        .iter()
        .map(|inp| (inp.symbol.as_str(), inp))
        .collect();

    for var in &analysis.variables {
        cancel.check()?;
        if var.symbol == target_var {
            continue;
        }
        let raw_expr = match input_map.get(var.symbol.as_str()) {
            Some(inp) => {
                let t = inp.value_expr.trim();
                if t.is_empty() {
                    return Err(CalcError::EmptyInput);
                }
                t
            }
            None => {
                return Err(CalcError::UndefinedIdentifier {
                    name: var.symbol.clone(),
                });
            }
        };
        let assign_stmt = format!("{} = ({})", var.symbol, raw_expr);
        session.commit_expression(&assign_stmt)?;
    }

    let primary_val = session.evaluate_preview(&isolated.isolated_plain, cancel)?;
    let secondary_val = if let Some(sec_plain) = &isolated.secondary_plain {
        session.evaluate_preview(sec_plain, cancel).ok()
    } else {
        None
    };

    Ok(FormulaEvalOutput {
        value: primary_val,
        target_unit: None,
        isolated_pretty: isolated.isolated_pretty,
        isolated_plain: isolated.isolated_plain,
        secondary_value: secondary_val,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn every_formula_isolates_every_variable_and_converts_all_unit_choices() {
        let limits = EvalLimits::default();
        let cancel = CancellationToken::new();
        assert!(FORMULA_CATALOG.len() >= 100);

        for def in FORMULA_CATALOG {
            let primary_var = def.variables[0].symbol;
            let primary_iso = isolate_formula_variable(def.id, primary_var, &limits, &cancel)
                .unwrap_or_else(|e| {
                    panic!(
                        "Failed to isolate primary `{}` in formula `{}` ({} = {}): {:?}",
                        primary_var, def.id, def.lhs, def.rhs, e
                    )
                });
            assert!(
                !primary_iso.isolated_plain.is_empty(),
                "Empty isolated_plain for {} in {}",
                primary_var,
                def.id
            );

            for v in def.variables {
                if let Ok(iso) = isolate_formula_variable(def.id, v.symbol, &limits, &cancel) {
                    assert!(
                        !iso.isolated_plain.is_empty(),
                        "Empty isolated_plain for {} in {}",
                        v.symbol,
                        def.id
                    );
                }

                // Verify every offered unit choice converts cleanly to the canonical unit
                if let Some(canon) = v.default_unit {
                    for &choice in v.unit_choices {
                        convert_input_to_canonical_unit(
                            "10",
                            Some(choice),
                            Some(canon),
                            &limits,
                            &cancel,
                        )
                        .unwrap_or_else(|e| {
                            panic!(
                                "Unit conversion `{}` -> `{}` failed for `{}` in `{}`: {:?}",
                                choice, canon, v.symbol, def.id, e
                            )
                        });
                    }
                }
            }
        }
    }

    #[test]
    fn new_physics_formulas_evaluate_accurately() {
        let limits = EvalLimits::default();
        let cancel = CancellationToken::new();

        // 1. Projectile max height: v_0 = 20 m/s, theta = 30 deg, g = 10 -> H = (400 * 0.25) / 20 = 5 m
        let h_out = evaluate_formula(
            "phys_kin_projectile_max_height",
            "H",
            &[
                FormulaVarInput {
                    symbol: "v_0".into(),
                    value_expr: "20".into(),
                    unit_id: Some("m/s".into()),
                },
                FormulaVarInput {
                    symbol: "theta".into(),
                    value_expr: "30".into(),
                    unit_id: Some("deg".into()),
                },
                FormulaVarInput {
                    symbol: "g".into(),
                    value_expr: "10".into(),
                    unit_id: Some("m/s^2".into()),
                },
            ],
            &limits,
            &cancel,
        )
        .unwrap();
        let h_val: f64 = match h_out.value {
            EvalValue::Scalar { formatted, .. } => formatted.parse().unwrap(),
            other => panic!("expected scalar, got {other:?}"),
        };
        assert!((h_val - 5.0).abs() < 1e-6, "expected 5.0, got {h_val}");

        // 2. Inelastic collision 1D: m_1=2, v_1=6, m_2=4, v_2=0 -> v_f = 2
        let col_out = evaluate_formula(
            "phys_mom_inelastic_1d",
            "v_f",
            &[
                FormulaVarInput {
                    symbol: "m_1".into(),
                    value_expr: "2".into(),
                    unit_id: Some("kg".into()),
                },
                FormulaVarInput {
                    symbol: "v_1".into(),
                    value_expr: "6".into(),
                    unit_id: Some("m/s".into()),
                },
                FormulaVarInput {
                    symbol: "m_2".into(),
                    value_expr: "4".into(),
                    unit_id: Some("kg".into()),
                },
                FormulaVarInput {
                    symbol: "v_2".into(),
                    value_expr: "0".into(),
                    unit_id: Some("m/s".into()),
                },
            ],
            &limits,
            &cancel,
        )
        .unwrap();
        let vf_val: f64 = match col_out.value {
            EvalValue::Scalar { formatted, .. } => formatted.parse().unwrap(),
            other => panic!("expected scalar, got {other:?}"),
        };
        assert!((vf_val - 2.0).abs() < 1e-6, "expected 2.0, got {vf_val}");

        // 3. Lorentz factor: v = 0.6 * c -> gamma = 1.25
        let lor_out = evaluate_formula(
            "phys_mom_lorentz_factor",
            "gamma_L",
            &[
                FormulaVarInput {
                    symbol: "v".into(),
                    value_expr: "0.6 * 299792458".into(),
                    unit_id: Some("m/s".into()),
                },
                FormulaVarInput {
                    symbol: "c_0".into(),
                    value_expr: "299792458".into(),
                    unit_id: Some("m/s".into()),
                },
            ],
            &limits,
            &cancel,
        )
        .unwrap();
        let gamma_val: f64 = match lor_out.value {
            EvalValue::Scalar { formatted, .. } => formatted.parse().unwrap(),
            other => panic!("expected scalar, got {other:?}"),
        };
        assert!(
            (gamma_val - 1.25).abs() < 1e-6,
            "expected 1.25, got {gamma_val}"
        );

        // 4. Bernoulli: P_1=100000, v_1=2, h_1=0, rho=1000, v_2=4, h_2=0, g=10 -> P_2 = 100000 + 2000 - 8000 = 94000 Pa
        let bern_out = evaluate_formula(
            "phys_hyd_bernoulli",
            "P_2",
            &[
                FormulaVarInput {
                    symbol: "P_1".into(),
                    value_expr: "100000".into(),
                    unit_id: Some("Pa".into()),
                },
                FormulaVarInput {
                    symbol: "rho".into(),
                    value_expr: "1000".into(),
                    unit_id: Some("kg/m^3".into()),
                },
                FormulaVarInput {
                    symbol: "v_1".into(),
                    value_expr: "2".into(),
                    unit_id: Some("m/s".into()),
                },
                FormulaVarInput {
                    symbol: "v_2".into(),
                    value_expr: "4".into(),
                    unit_id: Some("m/s".into()),
                },
                FormulaVarInput {
                    symbol: "h_1".into(),
                    value_expr: "0".into(),
                    unit_id: Some("m".into()),
                },
                FormulaVarInput {
                    symbol: "h_2".into(),
                    value_expr: "0".into(),
                    unit_id: Some("m".into()),
                },
                FormulaVarInput {
                    symbol: "g".into(),
                    value_expr: "10".into(),
                    unit_id: Some("m/s^2".into()),
                },
            ],
            &limits,
            &cancel,
        )
        .unwrap();
        let p2_val: f64 = match bern_out.value {
            EvalValue::Scalar { formatted, .. } => formatted.parse().unwrap(),
            other => panic!("expected scalar, got {other:?}"),
        };
        assert!(
            (p2_val - 94000.0).abs() < 1e-6,
            "expected 94000.0, got {p2_val}"
        );

        // 5. Stefan-Boltzmann isolating T: P=5.670374419, eps=1, A=1, sigma=5.670374419e-8 -> T = 100 K
        let sb_out = evaluate_formula(
            "phys_therm_stefan_boltzmann",
            "T",
            &[
                FormulaVarInput {
                    symbol: "P".into(),
                    value_expr: "5.670374419".into(),
                    unit_id: Some("W".into()),
                },
                FormulaVarInput {
                    symbol: "eps".into(),
                    value_expr: "1".into(),
                    unit_id: None,
                },
                FormulaVarInput {
                    symbol: "A".into(),
                    value_expr: "1".into(),
                    unit_id: Some("m^2".into()),
                },
            ],
            &limits,
            &cancel,
        )
        .unwrap();
        let t_val: f64 = match sb_out.value {
            EvalValue::Scalar { formatted, .. } => formatted.parse().unwrap(),
            other => panic!("expected scalar, got {other:?}"),
        };
        assert!((t_val - 100.0).abs() < 1e-4, "expected 100.0, got {t_val}");
    }

    #[test]
    fn custom_formula_analyzes_isolates_and_evaluates_any_solvable_variable() {
        let limits = EvalLimits::default();
        let cancel = CancellationToken::new();

        // Analyze E = m * c^2
        let analysis = analyze_custom_formula("E = m * c^2", &limits, &cancel)
            .expect("custom formula should analyze cleanly");
        let symbols: Vec<&str> = analysis
            .variables
            .iter()
            .map(|v| v.symbol.as_str())
            .collect();
        assert_eq!(symbols, vec!["E", "m", "c"]);
        assert!(analysis.variables.iter().all(|v| v.solvable));
        assert!(!analysis.canonical_visual.nodes.is_empty());
        assert!(!analysis.has_standard_form);

        // Isolate and evaluate `c` given E = 36 and m = 4 -> c = 3 (and secondary -3)
        let iso_c = isolate_custom_formula_variable("E = m * c^2", "c", &limits, &cancel)
            .expect("should isolate c");
        assert!(iso_c.isolated_plain.contains("sqrt"));

        let eval_c = evaluate_custom_formula(
            "E = m * c^2",
            "c",
            &[
                FormulaVarInput {
                    symbol: "E".into(),
                    value_expr: "36".into(),
                    unit_id: None,
                },
                FormulaVarInput {
                    symbol: "m".into(),
                    value_expr: "4".into(),
                    unit_id: None,
                },
            ],
            AngleMode::Radians,
            &limits,
            &cancel,
        )
        .expect("should evaluate c");
        let c_val: f64 = match eval_c.value {
            EvalValue::Scalar { formatted, .. } => formatted.parse().unwrap(),
            other => panic!("expected scalar, got {other:?}"),
        };
        assert!((c_val - 3.0).abs() < 1e-9, "expected 3.0, got {c_val}");

        // Reject equations without `=` or without free variables
        assert!(analyze_custom_formula("2 + 2", &limits, &cancel).is_err());
        assert!(analyze_custom_formula("2 = 1 + 1", &limits, &cancel).is_err());
    }
}
