use std::collections::BTreeMap;

use crate::cas::{self, SymExpr};
use crate::error::CalcError;
use crate::eval::{self, EvalContext, NumericValue, UserFunction};
use crate::formulas::{
    analyze_custom_formula_with_units, build_formula_canonical_representations,
    evaluate_custom_formula, evaluate_formula, find_formula, isolate_custom_formula_variable,
    isolate_formula_variable, FormulaVarInput,
};
use crate::lexer;
use crate::limits::{CancellationToken, EvalLimits};
use crate::math_visual::{sym_expr_to_visual, MathVisualTree};
use crate::parser::{self, BinOp, Expr, InlineCalculusExpr, ParseMode, PostfixOp, Stmt, UnaryOp};
use crate::value::{AngleMode, EvalValue, PercentageMode};

const MAX_EXPLAIN_STEPS: usize = 14;

/// Structured rule identifier for a step-by-step solution.
/// Contains zero human-readable strings; Android maps each code via `strings.xml`.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum StepRuleCode {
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

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct SolutionStep {
    pub rule: StepRuleCode,
    pub expression: String,
    pub detail: Option<String>,
    pub visual: Option<MathVisualTree>,
}

fn try_visual_for_sym(sym: &SymExpr) -> Option<MathVisualTree> {
    let empty_map = BTreeMap::new();
    let tree = sym_expr_to_visual(sym, &empty_map);
    if tree.nodes.is_empty() {
        None
    } else {
        Some(tree)
    }
}

fn try_visual_for_expr_str(
    raw: &str,
    variables: &BTreeMap<String, NumericValue>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Option<MathVisualTree> {
    let mut steps = 0usize;
    let tokens = lexer::tokenize(raw, limits, cancel, &mut steps).ok()?;
    let expr = parser::parse_expr_only(raw, &tokens, ParseMode::Strict, limits, cancel, &mut steps)
        .ok()?;
    let sym = SymExpr::from_ast(&expr, raw, variables, limits, cancel, &mut steps).ok()?;
    try_visual_for_sym(&sym)
}

fn format_eval_value(val: &EvalValue) -> String {
    match val {
        EvalValue::Scalar { formatted, .. } => formatted.clone(),
        EvalValue::Complex { formatted_rect, .. } => formatted_rect.clone(),
        EvalValue::Quantity { formatted, .. } => formatted.clone(),
        EvalValue::Symbolic { pretty, .. } => pretty.clone(),
        EvalValue::Matrix { rows, cols, .. } => format!("[{rows}×{cols}]"),
        EvalValue::Boolean(b) => b.to_string(),
    }
}

fn superscript_to_ascii(c: char) -> Option<char> {
    match c {
        '⁰' => Some('0'),
        '¹' => Some('1'),
        '²' => Some('2'),
        '³' => Some('3'),
        '⁴' => Some('4'),
        '⁵' => Some('5'),
        '⁶' => Some('6'),
        '⁷' => Some('7'),
        '⁸' => Some('8'),
        '⁹' => Some('9'),
        '⁻' => Some('-'),
        _ => None,
    }
}

/// Normalizes purely cosmetic formatting differences (`x^2` vs `x²`, `57 * x` vs `57x`,
/// `·`/`×` vs `*`, `−` vs `-`, whitespace) so cosmetic-only rewrites are never shown as steps.
fn normalize_for_equiv(s: &str) -> String {
    let mut raw = String::with_capacity(s.len());
    let mut in_sup = false;
    for ch in s.chars() {
        if ch.is_whitespace() {
            continue;
        }
        if let Some(d) = superscript_to_ascii(ch) {
            if !in_sup {
                raw.push('^');
                in_sup = true;
            }
            raw.push(d);
        } else {
            in_sup = false;
            match ch {
                '·' | '×' => raw.push('*'),
                '−' => raw.push('-'),
                '÷' => raw.push('/'),
                _ => raw.push(ch),
            }
        }
    }
    let chars: Vec<char> = raw.chars().collect();
    let mut out = String::with_capacity(raw.len());
    for i in 0..chars.len() {
        let c = chars[i];
        if c == '*' && i > 0 && i + 1 < chars.len() {
            let prev = chars[i - 1];
            let next = chars[i + 1];
            if (prev.is_ascii_digit() || prev == ')') && (next.is_alphabetic() || next == '(') {
                continue;
            }
        }
        out.push(c);
    }
    out
}

fn is_blackbox_call(name: &str) -> bool {
    matches!(
        name.to_ascii_lowercase().as_str(),
        "solve"
            | "nsolve"
            | "lim"
            | "limit"
            | "taylor"
            | "maclaurin"
            | "integrate"
            | "nderiv"
            | "sum"
            | "prod"
            | "det"
            | "inv"
            | "transpose"
            | "rref"
            | "rank"
            | "trace"
            | "eigenvals"
            | "linsolve"
            | "norm"
            | "cond"
            | "lu"
            | "qr"
            | "cholesky"
            | "svd"
            | "linreg"
            | "polyreg"
            | "expreg"
            | "logreg"
            | "powreg"
    )
}

fn expr_contains_blackbox(expr: &Expr, src: &str) -> bool {
    match expr {
        Expr::Number { .. } | Expr::Ident { .. } => false,
        Expr::Unary { rhs, .. } => expr_contains_blackbox(rhs, src),
        Expr::Postfix { lhs, .. } => expr_contains_blackbox(lhs, src),
        Expr::Binary { lhs, rhs, .. } | Expr::Logical { lhs, rhs, .. } => {
            expr_contains_blackbox(lhs, src) || expr_contains_blackbox(rhs, src)
        }
        Expr::ChainedComparison { operands, .. } | Expr::List(operands) => {
            operands.iter().any(|e| expr_contains_blackbox(e, src))
        }
        Expr::Convert { lhs, rhs, .. } => {
            expr_contains_blackbox(lhs, src) || expr_contains_blackbox(rhs, src)
        }
        Expr::Call {
            name_start,
            name_len,
            args,
        } => {
            let name = &src[*name_start..(*name_start + *name_len)];
            is_blackbox_call(name) || args.iter().any(|a| expr_contains_blackbox(a, src))
        }
        Expr::InlineCalculus(calc) => !matches!(
            calc.as_ref(),
            InlineCalculusExpr::SymDiff { .. } | InlineCalculusExpr::IndefiniteIntegral { .. }
        ),
    }
}

fn deduplicate_steps(steps: Vec<SolutionStep>) -> Vec<SolutionStep> {
    let mut cleaned: Vec<SolutionStep> = Vec::with_capacity(steps.len());
    for step in steps {
        if let Some(last) = cleaned.last_mut() {
            if normalize_for_equiv(&last.expression) == normalize_for_equiv(&step.expression) {
                if step.rule == StepRuleCode::FinalResult {
                    if last.rule == StepRuleCode::AddIntegrationConstant {
                        continue;
                    }
                    last.rule = StepRuleCode::FinalResult;
                    if step.visual.is_some() {
                        last.visual = step.visual;
                    }
                    if step.detail.is_some() {
                        last.detail = step.detail;
                    }
                }
                continue;
            }
        }
        cleaned.push(step);
    }
    cleaned
}

/// Generates a bounded, deterministic step-by-step explanation for an expression
/// (symbolic derivatives, indefinite integrals, or multi-step arithmetic/scientific expressions).
#[allow(clippy::too_many_arguments)]
pub(crate) fn explain_expression(
    input: &str,
    angle_mode: AngleMode,
    percentage_mode: PercentageMode,
    variables: &BTreeMap<String, NumericValue>,
    functions: &BTreeMap<String, UserFunction>,
    last_value: Option<&NumericValue>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Vec<SolutionStep>, CalcError> {
    cancel.check()?;
    let trimmed = input.trim();
    if trimmed.is_empty() {
        return Err(CalcError::EmptyInput);
    }

    let mut step_budget = 0usize;
    let tokens = lexer::tokenize(trimmed, limits, cancel, &mut step_budget)?;
    let stmt = parser::parse_stmt(
        trimmed,
        &tokens,
        ParseMode::Strict,
        limits,
        cancel,
        &mut step_budget,
    )?;

    let expr = match stmt {
        Stmt::Expr(e) => e,
        Stmt::AssignVar { value, .. } => value,
        Stmt::DefineFunc { body, .. } => body,
    };

    // 1. Symbolic Derivative: `d/dx(expr)` or `diff(expr, x)`
    if let Some((inner_expr, var)) = extract_symbolic_diff(&expr, trimmed) {
        return explain_symbolic_diff(trimmed, inner_expr, &var, variables, limits, cancel);
    }

    // 2. Indefinite Integral: `∫ expr dx`
    if let Expr::InlineCalculus(calc) = &expr {
        if let InlineCalculusExpr::IndefiniteIntegral {
            expr: integrand,
            var,
        } = calc.as_ref()
        {
            return explain_indefinite_integral(trimmed, integrand, var, variables, limits, cancel);
        }
    }

    // Reject black-box solvers / numerical calculus / matrix / regression calls
    // that cannot provide meaningful intermediate steps.
    if expr_contains_blackbox(&expr, trimmed) {
        return Ok(Vec::new());
    }

    // 3. Arithmetic / Scientific multi-step reduction
    let eval_ctx = EvalContext {
        angle_mode,
        percentage_mode,
        variables,
        functions,
        extensions: None,
        last_value,
        limits,
        cancel,
    };
    explain_arithmetic(trimmed, &expr, &eval_ctx, limits, cancel)
}

fn extract_symbolic_diff<'a>(expr: &'a Expr, src: &str) -> Option<(&'a Expr, String)> {
    match expr {
        Expr::InlineCalculus(calc) => match calc.as_ref() {
            InlineCalculusExpr::SymDiff { expr: inner, var } => Some((inner, var.clone())),
            _ => None,
        },
        Expr::Call {
            name_start,
            name_len,
            args,
        } => {
            let name = &src[*name_start..(*name_start + *name_len)];
            if name.eq_ignore_ascii_case("diff") && !args.is_empty() && args.len() <= 2 {
                let var = if args.len() == 2 {
                    match &args[1] {
                        Expr::Ident {
                            byte_start,
                            byte_len,
                        } => src[*byte_start..(*byte_start + *byte_len)].to_string(),
                        _ => "x".to_string(),
                    }
                } else {
                    "x".to_string()
                };
                Some((&args[0], var))
            } else {
                None
            }
        }
        _ => None,
    }
}

fn classify_diff_rule(sym: &SymExpr, var: &str) -> StepRuleCode {
    if !sym.contains_var(var) {
        return StepRuleCode::DerivativeConstantRule;
    }
    match sym {
        SymExpr::Add(_) => StepRuleCode::DerivativeSumRule,
        SymExpr::Mul(factors) => {
            let var_factors = factors.iter().filter(|f| f.contains_var(var)).count();
            let has_neg_pow = factors.iter().any(|f| {
                matches!(f, SymExpr::Pow(_, exp) if matches!(exp.as_ref(), SymExpr::Const(c) if c < &dashu_ratio::RBig::ZERO))
            });
            if has_neg_pow && var_factors >= 2 {
                StepRuleCode::DerivativeQuotientRule
            } else if var_factors >= 2 {
                StepRuleCode::DerivativeProductRule
            } else {
                // Constant multiple of a single variable factor — classify that inner factor
                if let Some(inner) = factors.iter().find(|f| f.contains_var(var)) {
                    classify_diff_rule(inner, var)
                } else {
                    StepRuleCode::DerivativePowerRule
                }
            }
        }
        SymExpr::Pow(base, _) => {
            if matches!(base.as_ref(), SymExpr::Var(v) if v == var) {
                StepRuleCode::DerivativePowerRule
            } else {
                StepRuleCode::DerivativeChainRule
            }
        }
        SymExpr::Call(_, args) => {
            if args.len() == 1 && matches!(&args[0], SymExpr::Var(v) if v == var) {
                StepRuleCode::ApplyFunction
            } else {
                StepRuleCode::DerivativeChainRule
            }
        }
        SymExpr::Neg(inner) => classify_diff_rule(inner, var),
        SymExpr::Var(_) => StepRuleCode::DerivativePowerRule,
        SymExpr::Const(_) => StepRuleCode::DerivativeConstantRule,
    }
}

fn explain_symbolic_diff(
    src: &str,
    inner_expr: &Expr,
    var: &str,
    variables: &BTreeMap<String, NumericValue>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Vec<SolutionStep>, CalcError> {
    let mut steps_out = Vec::new();
    let mut budget = 0usize;

    let sym_in = SymExpr::from_ast(inner_expr, src, variables, limits, cancel, &mut budget)?;
    let simplified_in = cas::simplify(sym_in, limits, cancel, &mut budget)?;

    steps_out.push(SolutionStep {
        rule: StepRuleCode::OriginalExpression,
        expression: format!("d/d{var}({})", simplified_in.format_pretty()),
        detail: None,
        visual: None,
    });

    let top_rule = classify_diff_rule(&simplified_in, var);

    // If top-level is a sum of terms, show term-by-term split before applying individual rules
    if let SymExpr::Add(terms) = &simplified_in {
        if terms.len() >= 2 {
            let split_expr = terms
                .iter()
                .map(|t| format!("d/d{var}({})", t.format_pretty()))
                .collect::<Vec<_>>()
                .join(" + ");
            steps_out.push(SolutionStep {
                rule: StepRuleCode::DerivativeSumRule,
                expression: split_expr,
                detail: None,
                visual: None,
            });
            let mut term_derivs = Vec::with_capacity(terms.len());
            for t in terms {
                cancel.check()?;
                let d = cas::differentiate(t, var, limits, cancel, &mut budget)?;
                let ds = cas::simplify(d, limits, cancel, &mut budget)?;
                term_derivs.push(ds.format_pretty());
            }
            steps_out.push(SolutionStep {
                rule: StepRuleCode::DerivativePowerRule,
                expression: term_derivs.join(" + "),
                detail: None,
                visual: None,
            });
        }
    }

    let raw_deriv = cas::differentiate(&simplified_in, var, limits, cancel, &mut budget)?;
    let final_deriv = cas::simplify(raw_deriv.clone(), limits, cancel, &mut budget)?;

    let raw_pretty = raw_deriv.format_pretty();
    let final_pretty = final_deriv.format_pretty();

    if !matches!(simplified_in, SymExpr::Add(ref t) if t.len() >= 2) {
        steps_out.push(SolutionStep {
            rule: top_rule,
            expression: raw_pretty.clone(),
            detail: None,
            visual: try_visual_for_sym(&raw_deriv),
        });
    }

    if raw_pretty != final_pretty
        && steps_out.last().map(|s| s.expression.as_str()) != Some(&final_pretty)
    {
        steps_out.push(SolutionStep {
            rule: StepRuleCode::Simplify,
            expression: final_pretty.clone(),
            detail: None,
            visual: try_visual_for_sym(&final_deriv),
        });
    }

    steps_out.push(SolutionStep {
        rule: StepRuleCode::FinalResult,
        expression: final_pretty,
        detail: None,
        visual: try_visual_for_sym(&final_deriv),
    });

    Ok(deduplicate_steps(steps_out))
}

fn explain_indefinite_integral(
    src: &str,
    integrand: &Expr,
    var: &str,
    variables: &BTreeMap<String, NumericValue>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Vec<SolutionStep>, CalcError> {
    let mut steps_out = Vec::new();
    let mut budget = 0usize;

    let sym_in = SymExpr::from_ast(integrand, src, variables, limits, cancel, &mut budget)?;
    let simplified_in = cas::simplify(sym_in, limits, cancel, &mut budget)?;

    steps_out.push(SolutionStep {
        rule: StepRuleCode::OriginalExpression,
        expression: format!("∫ {} d{var}", simplified_in.format_pretty()),
        detail: None,
        visual: None,
    });

    if let SymExpr::Add(terms) = &simplified_in {
        if terms.len() >= 2 {
            let split_expr = terms
                .iter()
                .map(|t| format!("∫ ({}) d{var}", t.format_pretty()))
                .collect::<Vec<_>>()
                .join(" + ");
            steps_out.push(SolutionStep {
                rule: StepRuleCode::IntegralLinearity,
                expression: split_expr,
                detail: None,
                visual: None,
            });
        }
    }

    let anti = cas::integrate_symbolic(&simplified_in, var, limits, cancel, &mut budget)?;
    let anti_simplified = cas::simplify(anti, limits, cancel, &mut budget)?;
    let anti_pretty = anti_simplified.format_pretty();

    steps_out.push(SolutionStep {
        rule: StepRuleCode::IntegralTableRule,
        expression: anti_pretty.clone(),
        detail: None,
        visual: try_visual_for_sym(&anti_simplified),
    });

    let with_const = format!("{anti_pretty} + C");
    steps_out.push(SolutionStep {
        rule: StepRuleCode::AddIntegrationConstant,
        expression: with_const.clone(),
        detail: None,
        visual: None,
    });

    steps_out.push(SolutionStep {
        rule: StepRuleCode::FinalResult,
        expression: with_const,
        detail: None,
        visual: None,
    });

    Ok(deduplicate_steps(steps_out))
}

/// Owned arithmetic/scientific tree used solely for innermost-first step reduction.
#[derive(Debug, Clone)]
enum StepNode {
    Atom(String),
    Unary {
        op: UnaryOp,
        rhs: Box<StepNode>,
    },
    Postfix {
        op: PostfixOp,
        lhs: Box<StepNode>,
    },
    Binary {
        op: BinOp,
        lhs: Box<StepNode>,
        rhs: Box<StepNode>,
    },
    Call {
        name: String,
        args: Vec<StepNode>,
    },
}

impl StepNode {
    fn from_ast(expr: &Expr, src: &str) -> Option<Self> {
        match expr {
            Expr::Number {
                byte_start,
                byte_len,
            }
            | Expr::Ident {
                byte_start,
                byte_len,
            } => Some(Self::Atom(
                src[*byte_start..(*byte_start + *byte_len)].to_string(),
            )),
            Expr::Unary { op, rhs } => Some(Self::Unary {
                op: *op,
                rhs: Box::new(Self::from_ast(rhs, src)?),
            }),
            Expr::Postfix { op, lhs } => Some(Self::Postfix {
                op: *op,
                lhs: Box::new(Self::from_ast(lhs, src)?),
            }),
            Expr::Binary { op, lhs, rhs, .. } => Some(Self::Binary {
                op: *op,
                lhs: Box::new(Self::from_ast(lhs, src)?),
                rhs: Box::new(Self::from_ast(rhs, src)?),
            }),
            Expr::Call {
                name_start,
                name_len,
                args,
            } => {
                let name = src[*name_start..(*name_start + *name_len)].to_string();
                let mut out_args = Vec::with_capacity(args.len());
                for a in args {
                    out_args.push(Self::from_ast(a, src)?);
                }
                Some(Self::Call {
                    name,
                    args: out_args,
                })
            }
            _ => None,
        }
    }

    fn is_atom(&self) -> bool {
        matches!(self, Self::Atom(_))
    }

    fn precedence(&self) -> u8 {
        match self {
            Self::Atom(_) | Self::Call { .. } => 5,
            Self::Postfix { .. } => 4,
            Self::Binary { op: BinOp::Pow, .. } => 3,
            Self::Unary { .. } => 3,
            Self::Binary {
                op: BinOp::Mul | BinOp::Div,
                ..
            } => 2,
            Self::Binary {
                op: BinOp::Add | BinOp::Sub | BinOp::PolarAngle,
                ..
            } => 1,
        }
    }

    fn format_expr(&self) -> String {
        match self {
            Self::Atom(s) => s.clone(),
            Self::Unary { op, rhs } => {
                let r_str = rhs.format_expr();
                let wrapped = if rhs.precedence() < 3 {
                    format!("({r_str})")
                } else {
                    r_str
                };
                match op {
                    UnaryOp::Plus => format!("+{wrapped}"),
                    UnaryOp::Neg => format!("-{wrapped}"),
                    UnaryOp::Sqrt => format!("sqrt({wrapped})"),
                    UnaryOp::Cbrt => format!("cbrt({wrapped})"),
                    UnaryOp::Not => format!("not {wrapped}"),
                }
            }
            Self::Postfix { op, lhs } => {
                let l_str = lhs.format_expr();
                let wrapped = if lhs.precedence() < 4 {
                    format!("({l_str})")
                } else {
                    l_str
                };
                match op {
                    PostfixOp::Factorial => format!("{wrapped}!"),
                    PostfixOp::Percent => format!("{wrapped}%"),
                    PostfixOp::PerMille => format!("{wrapped}‰"),
                    PostfixOp::PowInt(p) => format!("{wrapped}^{p}"),
                }
            }
            Self::Binary { op, lhs, rhs } => {
                let my_prec = self.precedence();
                let l_str = lhs.format_expr();
                let r_str = rhs.format_expr();
                let l_out = if lhs.precedence() < my_prec {
                    format!("({l_str})")
                } else {
                    l_str
                };
                let r_needs_parens = rhs.precedence() < my_prec
                    || (rhs.precedence() == my_prec && matches!(op, BinOp::Sub | BinOp::Div));
                let r_out = if r_needs_parens {
                    format!("({r_str})")
                } else {
                    r_str
                };
                let sym = match op {
                    BinOp::Add => " + ",
                    BinOp::Sub => " - ",
                    BinOp::Mul => " * ",
                    BinOp::Div => " / ",
                    BinOp::Pow => "^",
                    BinOp::PolarAngle => " ∠ ",
                };
                format!("{l_out}{sym}{r_out}")
            }
            Self::Call { name, args } => {
                let inner = args
                    .iter()
                    .map(Self::format_expr)
                    .collect::<Vec<_>>()
                    .join("; ");
                format!("{name}({inner})")
            }
        }
    }

    fn format_pretty(&self) -> String {
        self.format_expr().replace(" * ", " · ")
    }
}

fn eval_subexpr_str(
    sub_src: &str,
    eval_ctx: &EvalContext<'_>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<String, CalcError> {
    let mut steps = 0usize;
    let tokens = lexer::tokenize(sub_src, limits, cancel, &mut steps)?;
    let parsed = parser::parse_expr_only(
        sub_src,
        &tokens,
        ParseMode::Strict,
        limits,
        cancel,
        &mut steps,
    )?;
    let num = eval::eval_expr(&parsed, sub_src, eval_ctx, None, 0, &mut steps)?;
    let ev = eval::to_eval_value(num, eval_ctx.angle_mode, limits, cancel, &mut steps);
    Ok(format_eval_value(&ev))
}

/// Attempts to reduce a single innermost redex in `node`.
/// Returns `Ok(Some((rule_code, detail)))` if a reduction was performed.
fn reduce_one_innermost(
    node: &mut StepNode,
    eval_ctx: &EvalContext<'_>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Option<(StepRuleCode, String)>, CalcError> {
    cancel.check()?;
    match node {
        StepNode::Atom(_) => Ok(None),
        StepNode::Unary { op, rhs } => {
            let op_val = *op;
            if !rhs.is_atom() {
                if let Some(res) = reduce_one_innermost(rhs, eval_ctx, limits, cancel)? {
                    return Ok(Some(res));
                }
            }
            // Don't treat a plain negative literal `-5` as a standalone reduction step unless nested
            if matches!(op_val, UnaryOp::Neg | UnaryOp::Plus) && rhs.is_atom() {
                return Ok(None);
            }
            let before = node.format_expr();
            let pretty_before = node.format_pretty();
            let evaluated = eval_subexpr_str(&before, eval_ctx, limits, cancel)?;
            if normalize_for_equiv(&before) == normalize_for_equiv(&evaluated) {
                *node = StepNode::Atom(evaluated);
                return Ok(None);
            }
            let rule = match op_val {
                UnaryOp::Sqrt | UnaryOp::Cbrt => StepRuleCode::ApplyFunction,
                _ => StepRuleCode::Simplify,
            };
            let detail = format!("{pretty_before} = {evaluated}");
            *node = StepNode::Atom(evaluated);
            Ok(Some((rule, detail)))
        }
        StepNode::Postfix { op, lhs } => {
            let op_val = *op;
            if !lhs.is_atom() {
                if let Some(res) = reduce_one_innermost(lhs, eval_ctx, limits, cancel)? {
                    return Ok(Some(res));
                }
            }
            let before = node.format_expr();
            let pretty_before = node.format_pretty();
            let evaluated = eval_subexpr_str(&before, eval_ctx, limits, cancel)?;
            if normalize_for_equiv(&before) == normalize_for_equiv(&evaluated) {
                *node = StepNode::Atom(evaluated);
                return Ok(None);
            }
            let rule = match op_val {
                PostfixOp::PowInt(_) => StepRuleCode::ApplyPower,
                _ => StepRuleCode::ApplyFunction,
            };
            let detail = format!("{pretty_before} = {evaluated}");
            *node = StepNode::Atom(evaluated);
            Ok(Some((rule, detail)))
        }
        StepNode::Call { args, .. } => {
            for arg in args.iter_mut() {
                if !arg.is_atom() {
                    if let Some(res) = reduce_one_innermost(arg, eval_ctx, limits, cancel)? {
                        return Ok(Some(res));
                    }
                }
            }
            let before = node.format_expr();
            let pretty_before = node.format_pretty();
            let evaluated = eval_subexpr_str(&before, eval_ctx, limits, cancel)?;
            if normalize_for_equiv(&before) == normalize_for_equiv(&evaluated) {
                *node = StepNode::Atom(evaluated);
                return Ok(None);
            }
            let detail = format!("{pretty_before} = {evaluated}");
            *node = StepNode::Atom(evaluated);
            Ok(Some((StepRuleCode::ApplyFunction, detail)))
        }
        StepNode::Binary { op, lhs, rhs } => {
            let op_val = *op;
            let my_prec = match op_val {
                BinOp::Pow => 3u8,
                BinOp::Mul | BinOp::Div => 2u8,
                BinOp::Add | BinOp::Sub | BinOp::PolarAngle => 1u8,
            };
            if !lhs.is_atom() {
                let lhs_is_parenthesized = lhs.precedence() < my_prec;
                if let Some((r, d)) = reduce_one_innermost(lhs, eval_ctx, limits, cancel)? {
                    let rule = if lhs_is_parenthesized && lhs.is_atom() {
                        StepRuleCode::EvaluateParentheses
                    } else {
                        r
                    };
                    return Ok(Some((rule, d)));
                }
            }
            if !rhs.is_atom() {
                let rhs_is_parenthesized = rhs.precedence() < my_prec;
                if let Some((r, d)) = reduce_one_innermost(rhs, eval_ctx, limits, cancel)? {
                    let rule = if rhs_is_parenthesized && rhs.is_atom() {
                        StepRuleCode::EvaluateParentheses
                    } else {
                        r
                    };
                    return Ok(Some((rule, d)));
                }
            }
            let before = node.format_expr();
            let pretty_before = node.format_pretty();
            let evaluated = eval_subexpr_str(&before, eval_ctx, limits, cancel)?;
            if normalize_for_equiv(&before) == normalize_for_equiv(&evaluated) {
                *node = StepNode::Atom(evaluated);
                return Ok(None);
            }
            let rule = match op_val {
                BinOp::Pow => StepRuleCode::ApplyPower,
                BinOp::Mul | BinOp::Div => StepRuleCode::MultiplyDivide,
                BinOp::Add | BinOp::Sub | BinOp::PolarAngle => StepRuleCode::AddSubtract,
            };
            let detail = format!("{pretty_before} = {evaluated}");
            *node = StepNode::Atom(evaluated);
            Ok(Some((rule, detail)))
        }
    }
}

fn explain_arithmetic(
    src: &str,
    expr: &Expr,
    eval_ctx: &EvalContext<'_>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Vec<SolutionStep>, CalcError> {
    // Evaluate final value first so invalid expressions fail cleanly
    let mut eval_steps = 0usize;
    let final_num = eval::eval_expr(expr, src, eval_ctx, None, 0, &mut eval_steps)?;
    let final_val = eval::to_eval_value(
        final_num,
        eval_ctx.angle_mode,
        limits,
        cancel,
        &mut eval_steps,
    );
    let final_str = format_eval_value(&final_val);

    let mut steps_out = Vec::new();
    steps_out.push(SolutionStep {
        rule: StepRuleCode::OriginalExpression,
        expression: src.to_string(),
        detail: None,
        visual: try_visual_for_expr_str(src, eval_ctx.variables, limits, cancel),
    });

    if let Some(mut tree) = StepNode::from_ast(expr, src) {
        for _ in 0..(MAX_EXPLAIN_STEPS - 2) {
            cancel.check()?;
            match reduce_one_innermost(&mut tree, eval_ctx, limits, cancel) {
                Ok(Some((rule, detail))) => {
                    let expr_str = tree.format_pretty();
                    if tree.is_atom() {
                        // Last reduction reached final value — emit it cleanly as FinalResult
                        if steps_out.len() == 1 {
                            steps_out.push(SolutionStep {
                                rule,
                                expression: expr_str,
                                detail: Some(detail),
                                visual: None,
                            });
                        } else {
                            steps_out.push(SolutionStep {
                                rule: StepRuleCode::FinalResult,
                                expression: final_str.clone(),
                                detail: Some(detail),
                                visual: None,
                            });
                            let cleaned = deduplicate_steps(steps_out);
                            return if cleaned.len() >= 3 {
                                Ok(cleaned)
                            } else {
                                Ok(Vec::new())
                            };
                        }
                        break;
                    }
                    let visual = try_visual_for_expr_str(
                        &tree.format_expr(),
                        eval_ctx.variables,
                        limits,
                        cancel,
                    );
                    steps_out.push(SolutionStep {
                        rule,
                        expression: expr_str,
                        detail: Some(detail),
                        visual,
                    });
                }
                Ok(None) | Err(_) => break,
            }
        }
    }

    if steps_out.last().map(|s| s.rule) != Some(StepRuleCode::FinalResult) {
        steps_out.push(SolutionStep {
            rule: StepRuleCode::FinalResult,
            expression: final_str,
            detail: None,
            visual: None,
        });
    }

    let cleaned = deduplicate_steps(steps_out);
    if cleaned.len() >= 3 {
        Ok(cleaned)
    } else {
        Ok(Vec::new())
    }
}

/// Generates a step-by-step trace for a Math & Physics Formula calculation:
/// canonical equation -> isolated variable -> unit conversions (if any) -> substitution -> final result.
pub fn explain_formula(
    formula_id: &str,
    target_var: &str,
    known_inputs: &[FormulaVarInput],
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Vec<SolutionStep>, CalcError> {
    cancel.check()?;
    let formula = find_formula(formula_id).ok_or(CalcError::DomainError)?;
    let (canonical_visual, _, _) = build_formula_canonical_representations(formula);
    let isolated = isolate_formula_variable(formula_id, target_var, limits, cancel)?;
    let eval_out = evaluate_formula(formula_id, target_var, known_inputs, limits, cancel)?;

    let mut steps_out = Vec::new();

    // Step 1: Canonical Formula
    steps_out.push(SolutionStep {
        rule: StepRuleCode::OriginalExpression,
        expression: formula.canonical_pretty.to_string(),
        detail: None,
        visual: if canonical_visual.nodes.is_empty() {
            None
        } else {
            Some(canonical_visual)
        },
    });

    // Step 2: Isolated Variable (skip if already identical to canonical)
    if isolated.isolated_pretty.trim() != formula.canonical_pretty.trim() {
        steps_out.push(SolutionStep {
            rule: StepRuleCode::IsolateVariable,
            expression: isolated.isolated_pretty.clone(),
            detail: None,
            visual: if isolated.isolated_visual.nodes.is_empty() {
                None
            } else {
                Some(isolated.isolated_visual.clone())
            },
        });
    }

    // Step 3: Unit conversions (if any known input uses a non-default unit)
    let mut unit_notes = Vec::new();
    let mut sub_notes = Vec::new();
    for inp in known_inputs {
        let trimmed_val = inp.value_expr.trim();
        if trimmed_val.is_empty() {
            continue;
        }
        let spec = formula.variables.iter().find(|v| v.symbol == inp.symbol);
        let display_sym = spec
            .map(|s| s.display_symbol)
            .unwrap_or(inp.symbol.as_str());
        let unit_str = inp.unit_id.as_deref().unwrap_or("");
        if let (Some(spec), Some(u_id)) = (spec, inp.unit_id.as_deref()) {
            if let Some(def_u) = spec.default_unit {
                if u_id != def_u {
                    unit_notes.push(format!("{display_sym} = {trimmed_val} {u_id} → {def_u}"));
                }
            }
        }
        if unit_str.is_empty() {
            sub_notes.push(format!("{display_sym} = {trimmed_val}"));
        } else {
            sub_notes.push(format!("{display_sym} = {trimmed_val} {unit_str}"));
        }
    }

    if !unit_notes.is_empty() {
        steps_out.push(SolutionStep {
            rule: StepRuleCode::ConvertUnits,
            expression: unit_notes.join(",  "),
            detail: None,
            visual: None,
        });
    }

    // Step 4: Substitute known values
    if !sub_notes.is_empty() {
        steps_out.push(SolutionStep {
            rule: StepRuleCode::SubstituteValues,
            expression: sub_notes.join(",  "),
            detail: Some(isolated.isolated_pretty.clone()),
            visual: None,
        });
    }

    // Step 5: Final result
    let target_display = formula
        .variables
        .iter()
        .find(|v| v.symbol == target_var)
        .map(|v| v.display_symbol)
        .unwrap_or(target_var);
    let primary_str = format_eval_value(&eval_out.value);
    let unit_suffix = eval_out
        .target_unit
        .as_deref()
        .filter(|u| !u.is_empty())
        .map(|u| format!(" {u}"))
        .unwrap_or_default();
    let final_expr = format!("{target_display} = {primary_str}{unit_suffix}");
    let secondary_detail = eval_out
        .secondary_value
        .as_ref()
        .map(|sv| format!("{target_display}₂ = {}{unit_suffix}", format_eval_value(sv)));

    steps_out.push(SolutionStep {
        rule: StepRuleCode::FinalResult,
        expression: final_expr,
        detail: secondary_detail,
        visual: None,
    });

    Ok(steps_out)
}

/// Generates a step-by-step trace for a user-defined custom formula (`lhs = rhs`).
pub fn explain_custom_formula(
    equation: &str,
    target_var: &str,
    known_inputs: &[FormulaVarInput],
    assigned_units: &[(String, String)],
    angle_mode: AngleMode,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Vec<SolutionStep>, CalcError> {
    cancel.check()?;
    let analysis = analyze_custom_formula_with_units(equation, assigned_units, limits, cancel)?;
    let isolated = isolate_custom_formula_variable(equation, target_var, limits, cancel)?;
    let eval_out = evaluate_custom_formula(
        equation,
        target_var,
        known_inputs,
        assigned_units,
        angle_mode,
        limits,
        cancel,
    )?;

    let mut steps_out = Vec::new();
    steps_out.push(SolutionStep {
        rule: StepRuleCode::OriginalExpression,
        expression: analysis.canonical_pretty.clone(),
        detail: None,
        visual: if analysis.canonical_visual.nodes.is_empty() {
            None
        } else {
            Some(analysis.canonical_visual)
        },
    });

    if normalize_for_equiv(&isolated.isolated_pretty)
        != normalize_for_equiv(&analysis.canonical_pretty)
    {
        steps_out.push(SolutionStep {
            rule: StepRuleCode::IsolateVariable,
            expression: isolated.isolated_pretty.clone(),
            detail: None,
            visual: if isolated.isolated_visual.nodes.is_empty() {
                None
            } else {
                Some(isolated.isolated_visual.clone())
            },
        });
    }

    let sub_notes: Vec<String> = known_inputs
        .iter()
        .filter(|inp| !inp.value_expr.trim().is_empty())
        .map(|inp| format!("{} = {}", inp.symbol, inp.value_expr.trim()))
        .collect();
    if !sub_notes.is_empty() {
        steps_out.push(SolutionStep {
            rule: StepRuleCode::SubstituteValues,
            expression: sub_notes.join(",  "),
            detail: Some(isolated.isolated_pretty.clone()),
            visual: None,
        });
    }

    let primary_str = format_eval_value(&eval_out.value);
    let unit_suffix = eval_out
        .target_unit
        .as_deref()
        .filter(|u| !u.is_empty())
        .map(|u| format!(" {u}"))
        .unwrap_or_default();
    let final_expr = format!("{target_var} = {primary_str}{unit_suffix}");
    let secondary_detail = eval_out
        .secondary_value
        .as_ref()
        .map(|sv| format!("{target_var}₂ = {}{unit_suffix}", format_eval_value(sv)));

    steps_out.push(SolutionStep {
        rule: StepRuleCode::FinalResult,
        expression: final_expr,
        detail: secondary_detail,
        visual: None,
    });

    Ok(steps_out)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::CalcSession;

    #[test]
    fn explain_arithmetic_reduces_parentheses_power_mul_sub() {
        let session = CalcSession::new();
        let cancel = CancellationToken::new();
        let steps = session
            .explain_expression("2*(3+4)^2 - 10", &cancel)
            .expect("arithmetic explain should succeed");
        assert!(steps.len() >= 4, "expected >= 4 steps, got {steps:?}");
        assert_eq!(
            steps.first().unwrap().rule,
            StepRuleCode::OriginalExpression
        );
        assert_eq!(steps.last().unwrap().rule, StepRuleCode::FinalResult);
        assert_eq!(steps.last().unwrap().expression, "88");
    }

    #[test]
    fn explain_symbolic_derivative_shows_rules_and_final_result() {
        let session = CalcSession::new();
        let cancel = CancellationToken::new();
        let steps = session
            .explain_expression("d/dx(x^3 + 2*x)", &cancel)
            .expect("derivative explain should succeed");
        assert!(steps.len() >= 3, "expected >= 3 steps, got {steps:?}");
        assert!(steps
            .iter()
            .any(|s| s.rule == StepRuleCode::DerivativeSumRule));
        assert_eq!(steps.last().unwrap().rule, StepRuleCode::FinalResult);
        assert!(steps.last().unwrap().visual.is_some());
    }

    #[test]
    fn explain_indefinite_integral_shows_linearity_and_constant() {
        let session = CalcSession::new();
        let cancel = CancellationToken::new();
        let steps = session
            .explain_expression("∫ (x^2 + 3) dx", &cancel)
            .expect("integral explain should succeed");
        assert!(steps
            .iter()
            .any(|s| s.rule == StepRuleCode::IntegralLinearity));
        assert!(steps
            .iter()
            .any(|s| s.rule == StepRuleCode::AddIntegrationConstant));
        assert!(steps.last().unwrap().expression.ends_with("+ C"));
    }

    #[test]
    fn explain_formula_shows_isolation_unit_conversion_and_substitution() {
        let limits = EvalLimits::default();
        let cancel = CancellationToken::new();
        let steps = explain_formula(
            "phys_en_kinetic",
            "v",
            &[
                FormulaVarInput {
                    symbol: "E_k".into(),
                    value_expr: "100".into(),
                    unit_id: Some("J".into()),
                },
                FormulaVarInput {
                    symbol: "m".into(),
                    value_expr: "2000".into(),
                    unit_id: Some("g".into()),
                },
            ],
            &limits,
            &cancel,
        )
        .expect("formula explain should succeed");
        assert!(steps
            .iter()
            .any(|s| s.rule == StepRuleCode::IsolateVariable));
        assert!(steps.iter().any(|s| s.rule == StepRuleCode::ConvertUnits));
        assert!(steps
            .iter()
            .any(|s| s.rule == StepRuleCode::SubstituteValues));
        assert_eq!(steps.last().unwrap().rule, StepRuleCode::FinalResult);
        assert!(steps.last().unwrap().expression.contains("10"));
    }

    #[test]
    fn explain_returns_empty_for_blackbox_or_cosmetic_only_expressions() {
        let session = CalcSession::new();
        let cancel = CancellationToken::new();

        // Black-box equation solver: should return empty (no useful intermediate steps)
        let solve_steps = session
            .explain_expression("solve(5*x^2 + 3*x - 5 = 0; x)", &cancel)
            .expect("solve explain should not error");
        assert!(
            solve_steps.is_empty(),
            "expected empty steps for solve(), got {solve_steps:?}"
        );

        // Numerical definite integral: should return empty
        let def_int_steps = session
            .explain_expression("∫(0; pi) e^(x^2) dx", &cancel)
            .expect("definite integral explain should not error");
        assert!(
            def_int_steps.is_empty(),
            "expected empty steps for definite integral, got {def_int_steps:?}"
        );

        // Purely cosmetic symbolic rewrites (57*x -> 57x, x^2 -> x²): should return empty
        let cosmetic_steps = session
            .explain_expression("57*x + x^2", &cancel)
            .expect("cosmetic explain should not error");
        assert!(
            cosmetic_steps.is_empty(),
            "expected empty steps for cosmetic-only symbolic expr, got {cosmetic_steps:?}"
        );

        // Trivial single binary op (no intermediate steps): should return empty
        let trivial_steps = session
            .explain_expression("2 + 2", &cancel)
            .expect("trivial explain should not error");
        assert!(
            trivial_steps.is_empty(),
            "expected empty steps for 2 + 2, got {trivial_steps:?}"
        );
    }
}
