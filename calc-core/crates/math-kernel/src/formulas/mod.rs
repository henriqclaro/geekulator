pub mod catalog;

use std::collections::BTreeMap;

use crate::cas::{isolate_variable, SymExpr};
use crate::error::CalcError;
use crate::lexer;
use crate::limits::{CancellationToken, EvalLimits};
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
