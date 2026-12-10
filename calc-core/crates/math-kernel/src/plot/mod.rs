use std::collections::BTreeMap;

use crate::calculus::eval_f64::eval_ast_f64;
use crate::error::CalcError;
use crate::eval::{EvalContext, NumericValue, UserFunction};
use crate::lexer;
use crate::limits::{CancellationToken, EvalLimits};
use crate::parser::{self, Expr, ParseMode, Stmt};
use crate::value::AngleMode;

/// Viewport configuration for 2D adaptive plot sampling.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct Viewport2D {
    pub x_min: f64,
    pub x_max: f64,
    pub y_min: f64,
    pub y_max: f64,
    pub max_points_per_curve: usize,
}

impl Default for Viewport2D {
    fn default() -> Self {
        Self {
            x_min: -10.0,
            x_max: 10.0,
            y_min: -6.0,
            y_max: 6.0,
            max_points_per_curve: 2048,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct PlotPoint {
    pub x: f64,
    pub y: f64,
}

#[derive(Debug, Clone, PartialEq)]
pub struct PlotPolyline {
    pub points: Vec<PlotPoint>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum FeaturePointKind {
    Root,
    LocalMin,
    LocalMax,
    Intersection,
}

#[derive(Debug, Clone, PartialEq)]
pub struct PlotFeaturePoint {
    pub kind: FeaturePointKind,
    pub x: f64,
    pub y: f64,
    pub curve_index: usize,
    pub other_curve_index: Option<usize>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PlotInequalityKind {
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

impl PlotInequalityKind {
    pub fn is_vertical(self) -> bool {
        matches!(
            self,
            Self::XLess | Self::XLessEqual | Self::XGreater | Self::XGreaterEqual
        )
    }
}

#[derive(Debug, Clone, PartialEq)]
pub struct PlottedCurve {
    pub expression: String,
    pub inequality: PlotInequalityKind,
    pub vertical_x: Option<f64>,
    pub segments: Vec<PlotPolyline>,
    pub roots: Vec<PlotPoint>,
    pub extrema: Vec<PlotFeaturePoint>,
    pub total_points: usize,
    pub error: Option<CalcError>,
}

#[derive(Debug, Clone, PartialEq)]
pub struct PlotBatch {
    pub curves: Vec<PlottedCurve>,
    pub intersections: Vec<PlotFeaturePoint>,
}

struct CompiledCurve {
    src: String,
    expr: Expr,
    inequality: PlotInequalityKind,
}

/// Strip optional `y = ...`, `f(x) = ...`, `y < ...`, or `x < ...` / `c < x` inequality prefixes.
fn parse_plot_expression(raw: &str) -> (PlotInequalityKind, &str) {
    let trimmed = raw.trim();
    let ineq_ops: [(
        &str,
        PlotInequalityKind,
        PlotInequalityKind,
        PlotInequalityKind,
    ); 6] = [
        (
            "<=",
            PlotInequalityKind::LessEqual,
            PlotInequalityKind::XLessEqual,
            PlotInequalityKind::XGreaterEqual,
        ),
        (
            "≤",
            PlotInequalityKind::LessEqual,
            PlotInequalityKind::XLessEqual,
            PlotInequalityKind::XGreaterEqual,
        ),
        (
            ">=",
            PlotInequalityKind::GreaterEqual,
            PlotInequalityKind::XGreaterEqual,
            PlotInequalityKind::XLessEqual,
        ),
        (
            "≥",
            PlotInequalityKind::GreaterEqual,
            PlotInequalityKind::XGreaterEqual,
            PlotInequalityKind::XLessEqual,
        ),
        (
            "<",
            PlotInequalityKind::Less,
            PlotInequalityKind::XLess,
            PlotInequalityKind::XGreater,
        ),
        (
            ">",
            PlotInequalityKind::Greater,
            PlotInequalityKind::XGreater,
            PlotInequalityKind::XLess,
        ),
    ];
    for (op_str, y_kind, x_kind, flipped_x_kind) in ineq_ops {
        if let Some((lhs, rhs)) = trimmed.split_once(op_str) {
            let lhs_t = lhs.trim();
            let rhs_t = rhs.trim();
            if lhs_t == "y" || lhs_t.ends_with("(x)") {
                return (y_kind, rhs_t);
            }
            if lhs_t == "x" {
                return (x_kind, rhs_t);
            }
            if rhs_t == "x" {
                return (flipped_x_kind, lhs_t);
            }
        }
    }
    if let Some((lhs, rhs)) = trimmed.split_once('=') {
        let lhs_t = lhs.trim();
        if lhs_t == "y" || lhs_t.ends_with("(x)") {
            return (PlotInequalityKind::None, rhs.trim());
        }
    }
    (PlotInequalityKind::None, trimmed)
}

fn compile_curve(
    raw: &str,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<CompiledCurve, CalcError> {
    let (inequality, normalized) = parse_plot_expression(raw);
    let src = normalized.to_string();
    if src.is_empty() {
        return Err(CalcError::EmptyInput);
    }
    let mut steps = 0usize;
    let tokens = lexer::tokenize(&src, limits, cancel, &mut steps)?;
    let stmt = parser::parse_stmt(&src, &tokens, ParseMode::Strict, limits, cancel, &mut steps)?;
    let expr = match stmt {
        Stmt::Expr(e) => e,
        Stmt::AssignVar { value, .. } => value,
        Stmt::DefineFunc { body, .. } => body,
    };
    Ok(CompiledCurve {
        src,
        expr,
        inequality,
    })
}

#[allow(clippy::too_many_arguments)]
fn eval_curve_at(
    compiled: &CompiledCurve,
    x: f64,
    ctx: &EvalContext<'_>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Option<f64>, CalcError> {
    cancel.check()?;
    let mut steps = 0usize;
    match eval_ast_f64(
        &compiled.expr,
        &compiled.src,
        ctx,
        "x",
        x,
        None,
        limits,
        cancel,
        &mut steps,
    ) {
        Ok(y) if y.is_finite() => Ok(Some(y)),
        Ok(_) => Ok(None),
        Err(CalcError::Cancelled) => Err(CalcError::Cancelled),
        Err(_) => Ok(None),
    }
}

/// Batch-sample multiple 2D functions across `viewport` with adaptive subdivision,
/// discontinuity/asymptote splitting, root & local extrema detection, and pairwise intersections.
#[allow(clippy::too_many_arguments)]
pub(crate) fn sample_plots(
    functions: &[String],
    viewport: Viewport2D,
    angle_mode: AngleMode,
    variables: &BTreeMap<String, NumericValue>,
    user_functions: &BTreeMap<String, UserFunction>,
    last_value: Option<&NumericValue>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<PlotBatch, CalcError> {
    sample_plots_with_options(
        functions,
        viewport,
        true,
        angle_mode,
        variables,
        user_functions,
        last_value,
        limits,
        cancel,
    )
}

/// Batch-sample multiple 2D functions across `viewport`. When `include_features` is `false`,
/// skips root, local extrema, and pairwise intersection searches for low-latency interactive pan/zoom.
#[allow(clippy::too_many_arguments)]
pub(crate) fn sample_plots_with_options(
    functions: &[String],
    viewport: Viewport2D,
    include_features: bool,
    angle_mode: AngleMode,
    variables: &BTreeMap<String, NumericValue>,
    user_functions: &BTreeMap<String, UserFunction>,
    last_value: Option<&NumericValue>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<PlotBatch, CalcError> {
    cancel.check()?;

    if !viewport.x_min.is_finite()
        || !viewport.x_max.is_finite()
        || !viewport.y_min.is_finite()
        || !viewport.y_max.is_finite()
        || viewport.x_max <= viewport.x_min
        || viewport.y_max <= viewport.y_min
    {
        return Err(CalcError::DomainError);
    }

    let budget = viewport.max_points_per_curve.clamp(64, 4096);
    let x_span = viewport.x_max - viewport.x_min;
    let y_span = viewport.y_max - viewport.y_min;

    let eval_ctx = EvalContext {
        angle_mode,
        percentage_mode: crate::value::PercentageMode::Literal,
        variables,
        functions: user_functions,
        extensions: None,
        last_value,
        limits,
        cancel,
    };

    let mut compiled_curves: Vec<Option<CompiledCurve>> = Vec::with_capacity(functions.len());
    let mut plotted_curves: Vec<PlottedCurve> = Vec::with_capacity(functions.len());

    for (curve_idx, raw_expr) in functions.iter().enumerate() {
        cancel.check()?;
        match compile_curve(raw_expr, limits, cancel) {
            Err(CalcError::Cancelled) => return Err(CalcError::Cancelled),
            Err(err) => {
                compiled_curves.push(None);
                plotted_curves.push(PlottedCurve {
                    expression: raw_expr.clone(),
                    inequality: parse_plot_expression(raw_expr).0,
                    vertical_x: None,
                    segments: Vec::new(),
                    roots: Vec::new(),
                    extrema: Vec::new(),
                    total_points: 0,
                    error: Some(err),
                });
            }
            Ok(compiled) => {
                if compiled.inequality.is_vertical() {
                    let x0 = eval_curve_at(&compiled, 0.0, &eval_ctx, limits, cancel)?;
                    compiled_curves.push(None);
                    match x0 {
                        Some(bound) if bound.is_finite() => {
                            plotted_curves.push(PlottedCurve {
                                expression: raw_expr.clone(),
                                inequality: compiled.inequality,
                                vertical_x: Some(bound),
                                segments: Vec::new(),
                                roots: Vec::new(),
                                extrema: Vec::new(),
                                total_points: 1,
                                error: None,
                            });
                        }
                        _ => {
                            plotted_curves.push(PlottedCurve {
                                expression: raw_expr.clone(),
                                inequality: compiled.inequality,
                                vertical_x: None,
                                segments: Vec::new(),
                                roots: Vec::new(),
                                extrema: Vec::new(),
                                total_points: 0,
                                error: Some(CalcError::DomainError),
                            });
                        }
                    }
                    continue;
                }
                let sampled = sample_single_curve(
                    raw_expr,
                    curve_idx,
                    &compiled,
                    viewport,
                    budget,
                    include_features,
                    x_span,
                    y_span,
                    &eval_ctx,
                    limits,
                    cancel,
                )?;
                compiled_curves.push(Some(compiled));
                plotted_curves.push(sampled);
            }
        }
    }

    // Compute pairwise intersections within viewport (only on full-resolution settle pass)
    let mut intersections = Vec::new();
    if include_features {
        for (i, ci_opt) in compiled_curves.iter().enumerate() {
            let Some(ci) = ci_opt else {
                continue;
            };
            for (j, cj_opt) in compiled_curves.iter().enumerate().skip(i + 1) {
                let Some(cj) = cj_opt else {
                    continue;
                };
                cancel.check()?;
                find_pairwise_intersections(
                    i,
                    j,
                    ci,
                    cj,
                    viewport,
                    x_span,
                    y_span,
                    &eval_ctx,
                    limits,
                    cancel,
                    &mut intersections,
                )?;
            }
        }
    }

    Ok(PlotBatch {
        curves: plotted_curves,
        intersections,
    })
}

#[allow(clippy::too_many_arguments)]
fn sample_single_curve(
    raw_expr: &str,
    curve_idx: usize,
    compiled: &CompiledCurve,
    viewport: Viewport2D,
    budget: usize,
    include_features: bool,
    x_span: f64,
    y_span: f64,
    eval_ctx: &EvalContext<'_>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<PlottedCurve, CalcError> {
    // Seed grid: scale up to 320 coarse intervals so 2x horizontal overscan preserves full visible density
    let coarse_intervals = (budget / 8).clamp(48, 320);
    let mut samples: Vec<(f64, Option<f64>)> = Vec::with_capacity(budget.min(1024));

    let mut x_prev = viewport.x_min;
    let mut y_prev = eval_curve_at(compiled, x_prev, eval_ctx, limits, cancel)?;
    samples.push((x_prev, y_prev));

    let mut remaining_budget = budget.saturating_sub(1);
    let max_depth = if include_features { 8usize } else { 6usize };

    for i in 1..=coarse_intervals {
        cancel.check()?;
        let x_curr = viewport.x_min + (i as f64 / coarse_intervals as f64) * x_span;
        let y_curr = eval_curve_at(compiled, x_curr, eval_ctx, limits, cancel)?;

        if remaining_budget > 1 {
            // Reserve at least 1 slot for each remaining coarse endpoint and cap per-interval burst
            // so left overscan intervals can never starve the visible center
            let reserved_tail = coarse_intervals - i;
            let remaining_intervals = reserved_tail + 1;
            let available = remaining_budget.saturating_sub(reserved_tail + 1);
            let local_budget =
                available.min((available / remaining_intervals).saturating_mul(4).max(12));
            if local_budget > 0 {
                let mut used = 0usize;
                subdivide_interval(
                    compiled,
                    x_prev,
                    y_prev,
                    x_curr,
                    y_curr,
                    0,
                    max_depth,
                    local_budget,
                    &mut used,
                    x_span,
                    y_span,
                    eval_ctx,
                    limits,
                    cancel,
                    &mut samples,
                )?;
                remaining_budget = remaining_budget.saturating_sub(used);
            }
        }

        if remaining_budget > 0 {
            samples.push((x_curr, y_curr));
            remaining_budget = remaining_budget.saturating_sub(1);
        }

        x_prev = x_curr;
        y_prev = y_curr;
    }

    // Split into continuous polylines, breaking cleanly at NaN/Inf/vertical asymptotes
    let segments = split_into_segments(
        &samples, compiled, viewport, x_span, y_span, eval_ctx, limits, cancel,
    )?;

    let total_points: usize = segments.iter().map(|s| s.points.len()).sum();

    // Find roots & local extrema along continuous segments (only on full-resolution settle pass)
    let (roots, extrema) = if include_features {
        let r = find_roots_on_segments(
            &segments, compiled, viewport, x_span, y_span, eval_ctx, limits, cancel,
        )?;
        let e = find_extrema_on_segments(
            curve_idx, &segments, compiled, viewport, x_span, y_span, eval_ctx, limits, cancel,
        )?;
        (r, e)
    } else {
        (Vec::new(), Vec::new())
    };

    Ok(PlottedCurve {
        expression: raw_expr.to_string(),
        inequality: compiled.inequality,
        vertical_x: None,
        segments,
        roots,
        extrema,
        total_points,
        error: None,
    })
}

#[allow(clippy::too_many_arguments)]
fn subdivide_interval(
    compiled: &CompiledCurve,
    x0: f64,
    y0: Option<f64>,
    x1: f64,
    y1: Option<f64>,
    depth: usize,
    max_depth: usize,
    local_budget: usize,
    used: &mut usize,
    x_span: f64,
    y_span: f64,
    eval_ctx: &EvalContext<'_>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    out: &mut Vec<(f64, Option<f64>)>,
) -> Result<(), CalcError> {
    if depth >= max_depth || *used >= local_budget || (x1 - x0) <= x_span * 1e-7 {
        return Ok(());
    }
    cancel.check()?;

    let xm = 0.5 * (x0 + x1);
    let ym = eval_curve_at(compiled, xm, eval_ctx, limits, cancel)?;

    let need_subdivide = match (y0, ym, y1) {
        (Some(a), Some(m), Some(b)) => {
            let clip_limit = y_span * 20.0;
            // Skip subdividing deep off-screen tails
            if a.abs() > clip_limit && m.abs() > clip_limit && b.abs() > clip_limit {
                false
            } else {
                let linear_mid = 0.5 * (a + b);
                let err_norm = (m - linear_mid).abs() / y_span;
                let jump_norm = (b - a).abs() / y_span;
                // Subdivide if curvature deviates from linear segment or near a steep jump/pole
                err_norm > 0.0025 || (jump_norm > 0.35 && depth < 5)
            }
        }
        (None, None, None) => false,
        // Domain boundary or pole transition: refine to locate edge cleanly
        _ => depth < 5,
    };

    if !need_subdivide {
        return Ok(());
    }

    if *used >= local_budget {
        return Ok(());
    }

    subdivide_interval(
        compiled,
        x0,
        y0,
        xm,
        ym,
        depth + 1,
        max_depth,
        local_budget,
        used,
        x_span,
        y_span,
        eval_ctx,
        limits,
        cancel,
        out,
    )?;

    if *used < local_budget {
        out.push((xm, ym));
        *used += 1;
    }

    subdivide_interval(
        compiled,
        xm,
        ym,
        x1,
        y1,
        depth + 1,
        max_depth,
        local_budget,
        used,
        x_span,
        y_span,
        eval_ctx,
        limits,
        cancel,
        out,
    )?;

    Ok(())
}

#[allow(clippy::too_many_arguments)]
fn is_discontinuity(
    x0: f64,
    y0: f64,
    x1: f64,
    y1: f64,
    compiled: &CompiledCurve,
    y_span: f64,
    x_span: f64,
    eval_ctx: &EvalContext<'_>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<bool, CalcError> {
    let dy = (y1 - y0).abs();
    let dx = (x1 - x0).abs();
    if dx == 0.0 {
        return Ok(false);
    }

    // Immediate break if values explode way beyond viewport or jump wildly across the viewport
    let extreme_y = y_span * 25.0;
    if y0.abs() > extreme_y && y1.abs() > extreme_y && y0.signum() != y1.signum() {
        return Ok(true);
    }

    // Check for large jump with sign change or huge slope (vertical asymptote like tan(x), 1/x)
    let normalized_slope = (dy / y_span) / (dx / x_span);
    if dy > y_span * 1.2 && normalized_slope > 40.0 {
        // Probe midpoint to distinguish steep smooth curve from an asymptote/jump
        let xm = 0.5 * (x0 + x1);
        let Some(ym) = eval_curve_at(compiled, xm, eval_ctx, limits, cancel)? else {
            return Ok(true);
        };
        let min_y = y0.min(y1);
        let max_y = y0.max(y1);
        // For a pole like 1/x or tan(x), the midpoint shoots outside [min_y, max_y] or has huge secant jump
        if ym < min_y - y_span * 0.5 || ym > max_y + y_span * 0.5 {
            return Ok(true);
        }
        // Probe quarter points for symmetric poles where midpoint might land near 0 or infinity
        let xq1 = x0 + 0.25 * (x1 - x0);
        let xq3 = x0 + 0.75 * (x1 - x0);
        let yq1 = eval_curve_at(compiled, xq1, eval_ctx, limits, cancel)?;
        let yq3 = eval_curve_at(compiled, xq3, eval_ctx, limits, cancel)?;
        match (yq1, yq3) {
            (Some(q1), Some(q3)) => {
                if (q1 - y0).abs() > dy * 0.8 && (q1 - y0).signum() != (y1 - y0).signum() {
                    return Ok(true);
                }
                if (q3 - y1).abs() > dy * 0.8 && (y1 - q3).signum() != (y1 - y0).signum() {
                    return Ok(true);
                }
                if dy > y_span * 2.5 && (y0.signum() != y1.signum()) && normalized_slope > 120.0 {
                    return Ok(true);
                }
            }
            _ => return Ok(true),
        }
    }

    Ok(false)
}

#[allow(clippy::too_many_arguments)]
fn split_into_segments(
    samples: &[(f64, Option<f64>)],
    compiled: &CompiledCurve,
    viewport: Viewport2D,
    x_span: f64,
    y_span: f64,
    eval_ctx: &EvalContext<'_>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Vec<PlotPolyline>, CalcError> {
    let mut segments: Vec<PlotPolyline> = Vec::new();
    let mut current: Vec<PlotPoint> = Vec::new();
    let y_clamp_lo = viewport.y_min - y_span * 20.0;
    let y_clamp_hi = viewport.y_max + y_span * 20.0;

    for &(x, y_opt) in samples {
        cancel.check()?;
        match y_opt {
            Some(y) if y.is_finite() && y >= y_clamp_lo && y <= y_clamp_hi => {
                if let Some(prev) = current.last().copied() {
                    if is_discontinuity(
                        prev.x, prev.y, x, y, compiled, y_span, x_span, eval_ctx, limits, cancel,
                    )? {
                        if current.len() >= 2 {
                            segments.push(PlotPolyline { points: current });
                        }
                        current = vec![PlotPoint { x, y }];
                        continue;
                    }
                }
                current.push(PlotPoint { x, y });
            }
            _ => {
                if current.len() >= 2 {
                    segments.push(PlotPolyline { points: current });
                }
                current = Vec::new();
            }
        }
    }

    if current.len() >= 2 {
        segments.push(PlotPolyline { points: current });
    }

    Ok(segments)
}

#[allow(clippy::too_many_arguments)]
fn refine_root_bisection(
    mut a: f64,
    mut fa: f64,
    mut b: f64,
    mut fb: f64,
    eval_fn: &mut impl FnMut(f64) -> Result<Option<f64>, CalcError>,
    x_tol: f64,
    cancel: &CancellationToken,
) -> Result<Option<f64>, CalcError> {
    if fa == 0.0 {
        return Ok(Some(a));
    }
    if fb == 0.0 {
        return Ok(Some(b));
    }
    if fa.signum() == fb.signum() {
        return Ok(None);
    }

    for _ in 0..48 {
        cancel.check()?;
        let mid = 0.5 * (a + b);
        if (b - a).abs() <= x_tol {
            return Ok(Some(mid));
        }
        let Some(fm) = eval_fn(mid)? else {
            return Ok(None);
        };
        if fm == 0.0 {
            return Ok(Some(mid));
        }
        if fa.signum() != fm.signum() {
            b = mid;
            fb = fm;
        } else {
            a = mid;
            fa = fm;
        }
        let _ = fb;
    }

    Ok(Some(0.5 * (a + b)))
}

#[allow(clippy::too_many_arguments)]
fn find_roots_on_segments(
    segments: &[PlotPolyline],
    compiled: &CompiledCurve,
    viewport: Viewport2D,
    x_span: f64,
    y_span: f64,
    eval_ctx: &EvalContext<'_>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Vec<PlotPoint>, CalcError> {
    if viewport.y_min > 0.0 || viewport.y_max < 0.0 {
        // Still allow roots inside x-range if y=0 is in viewport; skip if y=0 is far outside
        if viewport.y_min > y_span * 0.25 || viewport.y_max < -y_span * 0.25 {
            return Ok(Vec::new());
        }
    }

    let x_tol = x_span * 1e-10;
    let dedup_tol = x_span * 1e-4;
    let y_verify_tol = y_span.max(1.0) * 1e-3;
    let mut roots: Vec<PlotPoint> = Vec::new();

    for seg in segments {
        for win in seg.points.windows(2) {
            cancel.check()?;
            let p0 = win[0];
            let p1 = win[1];
            if (p0.y == 0.0 || p1.y == 0.0 || p0.y.signum() != p1.y.signum())
                && (p1.y - p0.y).abs() < y_span * 4.0
            {
                let mut eval_fn = |x: f64| eval_curve_at(compiled, x, eval_ctx, limits, cancel);
                if let Some(rx) =
                    refine_root_bisection(p0.x, p0.y, p1.x, p1.y, &mut eval_fn, x_tol, cancel)?
                {
                    if let Some(ry) = eval_curve_at(compiled, rx, eval_ctx, limits, cancel)? {
                        if ry.abs() <= y_verify_tol
                            && rx >= viewport.x_min
                            && rx <= viewport.x_max
                            && !roots.iter().any(|r| (r.x - rx).abs() < dedup_tol)
                        {
                            let clean_x = if rx.abs() < x_span * 1e-11 { 0.0 } else { rx };
                            roots.push(PlotPoint { x: clean_x, y: 0.0 });
                        }
                    }
                }
            }
        }
    }

    Ok(roots)
}

#[allow(clippy::too_many_arguments)]
fn find_extrema_on_segments(
    curve_idx: usize,
    segments: &[PlotPolyline],
    compiled: &CompiledCurve,
    viewport: Viewport2D,
    x_span: f64,
    y_span: f64,
    eval_ctx: &EvalContext<'_>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Vec<PlotFeaturePoint>, CalcError> {
    const INV_PHI: f64 = 0.618_033_988_749_894_9;
    let x_tol = x_span * 1e-8;
    let dedup_tol = x_span * 1e-3;
    let mut extrema: Vec<PlotFeaturePoint> = Vec::new();

    for seg in segments {
        if seg.points.len() < 3 {
            continue;
        }
        for win in seg.points.windows(3) {
            cancel.check()?;
            let (p0, p1, p2) = (win[0], win[1], win[2]);
            let is_max = p1.y > p0.y && p1.y >= p2.y && (p1.y - p0.y).max(p1.y - p2.y) > 1e-12;
            let is_min = p1.y < p0.y && p1.y <= p2.y && (p0.y - p1.y).max(p2.y - p1.y) > 1e-12;
            if !is_max && !is_min {
                continue;
            }

            let mut a = p0.x;
            let mut b = p2.x;
            let mut c = b - INV_PHI * (b - a);
            let mut d = a + INV_PHI * (b - a);

            let mut fc = match eval_curve_at(compiled, c, eval_ctx, limits, cancel)? {
                Some(v) => v,
                None => continue,
            };
            let mut fd = match eval_curve_at(compiled, d, eval_ctx, limits, cancel)? {
                Some(v) => v,
                None => continue,
            };

            let mut valid = true;
            for _ in 0..36 {
                cancel.check()?;
                if (b - a).abs() <= x_tol {
                    break;
                }
                let take_left = if is_max { fc > fd } else { fc < fd };
                if take_left {
                    b = d;
                    d = c;
                    fd = fc;
                    c = b - INV_PHI * (b - a);
                    match eval_curve_at(compiled, c, eval_ctx, limits, cancel)? {
                        Some(v) => fc = v,
                        None => {
                            valid = false;
                            break;
                        }
                    }
                } else {
                    a = c;
                    c = d;
                    fc = fd;
                    d = a + INV_PHI * (b - a);
                    match eval_curve_at(compiled, d, eval_ctx, limits, cancel)? {
                        Some(v) => fd = v,
                        None => {
                            valid = false;
                            break;
                        }
                    }
                }
            }

            if !valid {
                continue;
            }

            let ex = 0.5 * (a + b);
            let Some(ey) = eval_curve_at(compiled, ex, eval_ctx, limits, cancel)? else {
                continue;
            };
            if ey < viewport.y_min - y_span * 0.1 || ey > viewport.y_max + y_span * 0.1 {
                continue;
            }
            if extrema.iter().any(|e| (e.x - ex).abs() < dedup_tol) {
                continue;
            }

            let clean_x = if ex.abs() < x_span * 1e-10 { 0.0 } else { ex };
            let clean_y = if ey.abs() < y_span * 1e-10 { 0.0 } else { ey };
            extrema.push(PlotFeaturePoint {
                kind: if is_max {
                    FeaturePointKind::LocalMax
                } else {
                    FeaturePointKind::LocalMin
                },
                x: clean_x,
                y: clean_y,
                curve_index: curve_idx,
                other_curve_index: None,
            });
        }
    }

    Ok(extrema)
}

#[allow(clippy::too_many_arguments)]
fn find_pairwise_intersections(
    i: usize,
    j: usize,
    ci: &CompiledCurve,
    cj: &CompiledCurve,
    viewport: Viewport2D,
    x_span: f64,
    y_span: f64,
    eval_ctx: &EvalContext<'_>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    out: &mut Vec<PlotFeaturePoint>,
) -> Result<(), CalcError> {
    let grid_n = 256usize;
    let x_tol = x_span * 1e-10;
    let dedup_tol = x_span * 1e-4;
    let y_verify_tol = y_span.max(1.0) * 1e-3;

    let mut prev_x = viewport.x_min;
    let mut prev_d = diff_at(ci, cj, prev_x, eval_ctx, limits, cancel)?;

    for k in 1..=grid_n {
        cancel.check()?;
        let curr_x = viewport.x_min + (k as f64 / grid_n as f64) * x_span;
        let curr_d = diff_at(ci, cj, curr_x, eval_ctx, limits, cancel)?;

        if let (Some(d0), Some(d1)) = (prev_d, curr_d) {
            if (d0 == 0.0 || d1 == 0.0 || d0.signum() != d1.signum())
                && (d1 - d0).abs() < y_span * 6.0
            {
                let mut eval_diff = |x: f64| diff_at(ci, cj, x, eval_ctx, limits, cancel);
                if let Some(ix) =
                    refine_root_bisection(prev_x, d0, curr_x, d1, &mut eval_diff, x_tol, cancel)?
                {
                    let yi = eval_curve_at(ci, ix, eval_ctx, limits, cancel)?;
                    let yj = eval_curve_at(cj, ix, eval_ctx, limits, cancel)?;
                    if let (Some(va), Some(vb)) = (yi, yj) {
                        if (va - vb).abs() <= y_verify_tol
                            && va >= viewport.y_min - y_span * 0.25
                            && va <= viewport.y_max + y_span * 0.25
                            && !out.iter().any(|p| {
                                p.curve_index == i
                                    && p.other_curve_index == Some(j)
                                    && (p.x - ix).abs() < dedup_tol
                            })
                        {
                            let clean_x = if ix.abs() < x_span * 1e-11 { 0.0 } else { ix };
                            let y_mid = 0.5 * (va + vb);
                            let clean_y = if y_mid.abs() < y_span * 1e-11 {
                                0.0
                            } else {
                                y_mid
                            };
                            out.push(PlotFeaturePoint {
                                kind: FeaturePointKind::Intersection,
                                x: clean_x,
                                y: clean_y,
                                curve_index: i,
                                other_curve_index: Some(j),
                            });
                        }
                    }
                }
            }
        }

        prev_x = curr_x;
        prev_d = curr_d;
    }

    Ok(())
}

#[allow(clippy::too_many_arguments)]
fn diff_at(
    ci: &CompiledCurve,
    cj: &CompiledCurve,
    x: f64,
    eval_ctx: &EvalContext<'_>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Option<f64>, CalcError> {
    let a = eval_curve_at(ci, x, eval_ctx, limits, cancel)?;
    let b = eval_curve_at(cj, x, eval_ctx, limits, cancel)?;
    Ok(match (a, b) {
        (Some(va), Some(vb)) if (va - vb).is_finite() => Some(va - vb),
        _ => None,
    })
}

/// Detects free symbolic parameter names (e.g. `a`, `b`, `k`) used across 2D plot expressions
/// so the UI can surface Desmos-style interactive parameter sliders.
pub(crate) fn detect_plot_parameters(
    functions: &[String],
    variables: &BTreeMap<String, NumericValue>,
    user_functions: &BTreeMap<String, UserFunction>,
    limits: &EvalLimits,
) -> Vec<String> {
    let cancel = CancellationToken::new();
    let mut found = std::collections::BTreeSet::new();
    for raw in functions {
        if let Ok(compiled) = compile_curve(raw, limits, &cancel) {
            collect_free_idents(
                &compiled.expr,
                &compiled.src,
                variables,
                user_functions,
                &mut found,
            );
        }
    }
    found.into_iter().take(6).collect()
}

fn collect_free_idents(
    expr: &Expr,
    src: &str,
    variables: &BTreeMap<String, NumericValue>,
    user_functions: &BTreeMap<String, UserFunction>,
    out: &mut std::collections::BTreeSet<String>,
) {
    match expr {
        Expr::Ident {
            byte_start,
            byte_len,
        } => {
            let name = &src[*byte_start..(*byte_start + *byte_len)];
            let is_builtin_const = matches!(
                name,
                "x" | "y"
                    | "pi"
                    | "π"
                    | "e"
                    | "tau"
                    | "τ"
                    | "phi"
                    | "φ"
                    | "i"
                    | "inf"
                    | "∞"
                    | "ans"
            );
            if !is_builtin_const
                && !variables.contains_key(name)
                && !user_functions.contains_key(name)
                && !crate::eval::is_reserved_name(name)
            {
                out.insert(name.to_string());
            }
        }
        Expr::Number { .. } => {}
        Expr::Unary { rhs, .. } => collect_free_idents(rhs, src, variables, user_functions, out),
        Expr::Postfix { lhs, .. } => collect_free_idents(lhs, src, variables, user_functions, out),
        Expr::Binary { lhs, rhs, .. } | Expr::Logical { lhs, rhs, .. } => {
            collect_free_idents(lhs, src, variables, user_functions, out);
            collect_free_idents(rhs, src, variables, user_functions, out);
        }
        Expr::ChainedComparison { operands, .. } | Expr::List(operands) => {
            for op in operands {
                collect_free_idents(op, src, variables, user_functions, out);
            }
        }
        Expr::Convert { lhs, .. } => collect_free_idents(lhs, src, variables, user_functions, out),
        Expr::Call { args, .. } => {
            for arg in args {
                collect_free_idents(arg, src, variables, user_functions, out);
            }
        }
        Expr::InlineCalculus(_) => {}
    }
}

/// Computes the definite integral (signed area under curve) of a plotted expression on `[a, b]`
/// using adaptive Gauss-Kronrod quadrature with cooperative cancellation.
#[allow(clippy::too_many_arguments)]
pub(crate) fn integrate_plot_curve(
    raw_expr: &str,
    a: f64,
    b: f64,
    angle_mode: AngleMode,
    variables: &BTreeMap<String, NumericValue>,
    user_functions: &BTreeMap<String, UserFunction>,
    last_value: Option<&NumericValue>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<f64, CalcError> {
    if !a.is_finite() || !b.is_finite() {
        return Err(CalcError::DomainError);
    }
    let compiled = compile_curve(raw_expr, limits, cancel)?;
    let eval_ctx = EvalContext {
        angle_mode,
        percentage_mode: crate::value::PercentageMode::Literal,
        variables,
        functions: user_functions,
        extensions: None,
        last_value,
        limits,
        cancel,
    };
    let mut steps = 0usize;
    crate::calculus::adaptive_gauss_kronrod(
        |x, st| {
            eval_ast_f64(
                &compiled.expr,
                &compiled.src,
                &eval_ctx,
                "x",
                x,
                None,
                limits,
                cancel,
                st,
            )
        },
        a,
        b,
        limits,
        cancel,
        &mut steps,
    )
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct FunctionTableRow {
    pub x: f64,
    pub y: Option<f64>,
}

/// Evaluates `count` evenly spaced `(x, f(x))` table rows starting at `x_start` with step `x_step`,
/// respecting `EvalLimits` and cooperative `CancellationToken`.
#[allow(clippy::too_many_arguments)]
pub(crate) fn evaluate_function_table(
    raw_expr: &str,
    x_start: f64,
    x_step: f64,
    count: usize,
    angle_mode: AngleMode,
    variables: &BTreeMap<String, NumericValue>,
    user_functions: &BTreeMap<String, UserFunction>,
    last_value: Option<&NumericValue>,
    limits: &EvalLimits,
    cancel: &CancellationToken,
) -> Result<Vec<FunctionTableRow>, CalcError> {
    if !x_start.is_finite() || !x_step.is_finite() || x_step.abs() < 1e-12 {
        return Err(CalcError::DomainError);
    }
    let clamped_count = count.clamp(1, 201);
    let compiled = compile_curve(raw_expr, limits, cancel)?;
    let eval_ctx = EvalContext {
        angle_mode,
        percentage_mode: crate::value::PercentageMode::Literal,
        variables,
        functions: user_functions,
        extensions: None,
        last_value,
        limits,
        cancel,
    };
    let mut rows = Vec::with_capacity(clamped_count);
    for i in 0..clamped_count {
        cancel.check()?;
        let x_raw = x_start + (i as f64) * x_step;
        let x = if x_raw.abs() < 1e-12 { 0.0 } else { x_raw };
        let y = eval_curve_at(&compiled, x, &eval_ctx, limits, cancel)?;
        rows.push(FunctionTableRow { x, y });
    }
    Ok(rows)
}

#[cfg(test)]
mod plot_feature_tests {
    use super::*;

    #[test]
    fn inequality_prefixes_are_detected_accurately() {
        let limits = EvalLimits::default();
        let cancel = CancellationToken::new();
        let vars = BTreeMap::new();
        let funcs = BTreeMap::new();
        let exprs = vec![
            "y < sin(x)".to_string(),
            "y <= x^2".to_string(),
            "y > cos(x)".to_string(),
            "y >= 2*x".to_string(),
            "x^3".to_string(),
        ];
        let batch = sample_plots(
            &exprs,
            Viewport2D::default(),
            AngleMode::Radians,
            &vars,
            &funcs,
            None,
            &limits,
            &cancel,
        )
        .expect("plot batch should succeed");
        assert_eq!(batch.curves[0].inequality, PlotInequalityKind::Less);
        assert_eq!(batch.curves[1].inequality, PlotInequalityKind::LessEqual);
        assert_eq!(batch.curves[2].inequality, PlotInequalityKind::Greater);
        assert_eq!(batch.curves[3].inequality, PlotInequalityKind::GreaterEqual);
        assert_eq!(batch.curves[4].inequality, PlotInequalityKind::None);
    }

    #[test]
    fn x_inequalities_resolve_vertical_boundary_accurately() {
        let limits = EvalLimits::default();
        let cancel = CancellationToken::new();
        let vars = BTreeMap::new();
        let funcs = BTreeMap::new();
        let exprs = vec![
            "x < 2".to_string(),
            "x <= -1.5".to_string(),
            "x > 0".to_string(),
            "x >= pi/2".to_string(),
            "3 < x".to_string(),
        ];
        let batch = sample_plots(
            &exprs,
            Viewport2D::default(),
            AngleMode::Radians,
            &vars,
            &funcs,
            None,
            &limits,
            &cancel,
        )
        .expect("x inequality batch should succeed");
        assert_eq!(batch.curves[0].inequality, PlotInequalityKind::XLess);
        assert_eq!(batch.curves[0].vertical_x, Some(2.0));
        assert_eq!(batch.curves[1].inequality, PlotInequalityKind::XLessEqual);
        assert_eq!(batch.curves[1].vertical_x, Some(-1.5));
        assert_eq!(batch.curves[2].inequality, PlotInequalityKind::XGreater);
        assert_eq!(batch.curves[2].vertical_x, Some(0.0));
        assert_eq!(
            batch.curves[3].inequality,
            PlotInequalityKind::XGreaterEqual
        );
        assert!((batch.curves[3].vertical_x.unwrap() - std::f64::consts::FRAC_PI_2).abs() < 1e-9);
        assert_eq!(batch.curves[4].inequality, PlotInequalityKind::XGreater);
        assert_eq!(batch.curves[4].vertical_x, Some(3.0));
    }

    #[test]
    fn detect_plot_parameters_finds_free_sliders_only() {
        let limits = EvalLimits::default();
        let vars = BTreeMap::new();
        let funcs = BTreeMap::new();
        let exprs = vec!["a*sin(b*x) + pi".to_string(), "k*x^2".to_string()];
        let params = detect_plot_parameters(&exprs, &vars, &funcs, &limits);
        assert_eq!(params, vec!["a", "b", "k"]);
    }

    #[test]
    fn integrate_plot_curve_computes_accurate_area() {
        let limits = EvalLimits::default();
        let cancel = CancellationToken::new();
        let vars = BTreeMap::new();
        let funcs = BTreeMap::new();
        // Integral of x^2 from 0 to 3 is 9.0
        let area = integrate_plot_curve(
            "x^2",
            0.0,
            3.0,
            AngleMode::Radians,
            &vars,
            &funcs,
            None,
            &limits,
            &cancel,
        )
        .expect("integration should succeed");
        assert!((area - 9.0).abs() < 1e-6, "expected 9.0, got {area}");
    }

    #[test]
    fn evaluate_function_table_returns_values_and_handles_singularities() {
        let limits = EvalLimits::default();
        let cancel = CancellationToken::new();
        let vars = BTreeMap::new();
        let funcs = BTreeMap::new();
        let rows = evaluate_function_table(
            "1/x",
            -1.0,
            1.0,
            3,
            AngleMode::Radians,
            &vars,
            &funcs,
            None,
            &limits,
            &cancel,
        )
        .expect("table should succeed");
        assert_eq!(rows.len(), 3);
        assert_eq!(rows[0].y, Some(-1.0));
        assert_eq!(rows[1].y, None);
        assert_eq!(rows[2].y, Some(1.0));
    }
}
