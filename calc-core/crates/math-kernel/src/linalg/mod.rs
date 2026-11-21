use dashu_base::{Abs, BitTest};
use dashu_float::round::mode::HalfAway;
use dashu_float::DBig;
use dashu_ratio::RBig;

use crate::complex::ComplexBig;
use crate::error::{CalcError, ResourceLimitKind};
use crate::eval::NumericValue;
use crate::limits::{tick_step, CancellationToken, EvalLimits};
use crate::transcendental::{fp_add, fp_ctx, fp_div, fp_mul, fp_sub, sqrt_real, working_prec};

/// Arbitrary-precision matrix stored in row-major order.
#[derive(Debug, Clone)]
pub(crate) struct MatrixBig {
    pub(crate) rows: usize,
    pub(crate) cols: usize,
    pub(crate) data: Vec<NumericValue>,
}

impl MatrixBig {
    pub(crate) fn new(
        rows: usize,
        cols: usize,
        data: Vec<NumericValue>,
        limits: &EvalLimits,
    ) -> Result<Self, CalcError> {
        if rows == 0 || cols == 0 || data.len() != rows.saturating_mul(cols) {
            return Err(CalcError::InvalidMatrixDimensions);
        }
        if rows > limits.max_matrix_dim || cols > limits.max_matrix_dim {
            return Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::MatrixTooLarge,
            });
        }
        Ok(Self { rows, cols, data })
    }

    pub(crate) fn identity(n: usize, limits: &EvalLimits) -> Result<Self, CalcError> {
        if n == 0 {
            return Err(CalcError::InvalidMatrixDimensions);
        }
        if n > limits.max_matrix_dim {
            return Err(CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::MatrixTooLarge,
            });
        }
        let mut data = Vec::with_capacity(n * n);
        for r in 0..n {
            for c in 0..n {
                data.push(NumericValue::Exact(if r == c {
                    RBig::ONE
                } else {
                    RBig::ZERO
                }));
            }
        }
        Ok(Self {
            rows: n,
            cols: n,
            data,
        })
    }

    pub(crate) fn get(&self, r: usize, c: usize) -> &NumericValue {
        &self.data[r * self.cols + c]
    }
}

/// Converts a `MatrixBig` into exact `RBig` entries when possible (for exact arbitrary-precision
/// elimination on ill-conditioned systems like Hilbert matrices).
fn to_exact_grid(m: &MatrixBig, limits: &EvalLimits) -> Result<Vec<Vec<RBig>>, CalcError> {
    let mut grid = vec![vec![RBig::ZERO; m.cols]; m.rows];
    for (r, row) in grid.iter_mut().enumerate() {
        for (c, cell) in row.iter_mut().enumerate() {
            let val = m.get(r, c);
            *cell = match val {
                NumericValue::Exact(rb) => rb.clone(),
                NumericValue::Approx(db) => {
                    RBig::try_from(db.clone()).map_err(|_| CalcError::ResourceLimitExceeded {
                        kind: ResourceLimitKind::OperandTooLarge,
                    })?
                }
                _ => return Err(CalcError::IndeterminateOrNonReal),
            };
            check_rbig(&*cell, limits)?;
        }
    }
    Ok(grid)
}

fn from_exact_grid(grid: Vec<Vec<RBig>>, limits: &EvalLimits) -> Result<MatrixBig, CalcError> {
    let rows = grid.len();
    let cols = grid.first().map(|r| r.len()).unwrap_or(0);
    let mut data = Vec::with_capacity(rows * cols);
    for row in grid {
        for cell in row {
            check_rbig(&cell, limits)?;
            data.push(NumericValue::Exact(cell));
        }
    }
    MatrixBig::new(rows, cols, data, limits)
}

fn check_rbig(r: &RBig, limits: &EvalLimits) -> Result<(), CalcError> {
    if r.numerator().bit_len() > limits.max_operand_bits
        || r.denominator().bit_len() > limits.max_operand_bits
    {
        return Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::OperandTooLarge,
        });
    }
    Ok(())
}

pub(crate) fn mat_add(
    a: &MatrixBig,
    b: &MatrixBig,
    sign: i8,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<MatrixBig, CalcError> {
    if a.rows != b.rows || a.cols != b.cols {
        return Err(CalcError::InvalidMatrixDimensions);
    }
    let ga = to_exact_grid(a, limits)?;
    let gb = to_exact_grid(b, limits)?;
    let mut out = vec![vec![RBig::ZERO; a.cols]; a.rows];
    for r in 0..a.rows {
        for c in 0..a.cols {
            tick_step(steps, limits, cancel)?;
            out[r][c] = if sign >= 0 {
                &ga[r][c] + &gb[r][c]
            } else {
                &ga[r][c] - &gb[r][c]
            };
            check_rbig(&out[r][c], limits)?;
        }
    }
    from_exact_grid(out, limits)
}

pub(crate) fn mat_scale(
    m: &MatrixBig,
    scalar: &NumericValue,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<MatrixBig, CalcError> {
    let s = match scalar {
        NumericValue::Exact(r) => r.clone(),
        NumericValue::Approx(d) => {
            RBig::try_from(d.clone()).map_err(|_| CalcError::ResourceLimitExceeded {
                kind: ResourceLimitKind::OperandTooLarge,
            })?
        }
        _ => return Err(CalcError::IndeterminateOrNonReal),
    };
    let gm = to_exact_grid(m, limits)?;
    let mut out = vec![vec![RBig::ZERO; m.cols]; m.rows];
    for r in 0..m.rows {
        for c in 0..m.cols {
            tick_step(steps, limits, cancel)?;
            out[r][c] = &gm[r][c] * &s;
            check_rbig(&out[r][c], limits)?;
        }
    }
    from_exact_grid(out, limits)
}

pub(crate) fn mat_mul(
    a: &MatrixBig,
    b: &MatrixBig,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<MatrixBig, CalcError> {
    if a.cols != b.rows {
        return Err(CalcError::InvalidMatrixDimensions);
    }
    let ga = to_exact_grid(a, limits)?;
    let gb = to_exact_grid(b, limits)?;
    let mut out = vec![vec![RBig::ZERO; b.cols]; a.rows];
    for r in 0..a.rows {
        for c in 0..b.cols {
            let mut sum = RBig::ZERO;
            for k in 0..a.cols {
                tick_step(steps, limits, cancel)?;
                sum += &ga[r][k] * &gb[k][c];
                check_rbig(&sum, limits)?;
            }
            out[r][c] = sum;
        }
    }
    from_exact_grid(out, limits)
}

pub(crate) fn mat_transpose(
    m: &MatrixBig,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<MatrixBig, CalcError> {
    let mut data = Vec::with_capacity(m.rows * m.cols);
    for c in 0..m.cols {
        for r in 0..m.rows {
            tick_step(steps, limits, cancel)?;
            data.push(m.get(r, c).clone());
        }
    }
    MatrixBig::new(m.cols, m.rows, data, limits)
}

pub(crate) fn mat_trace(
    m: &MatrixBig,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    if m.rows != m.cols {
        return Err(CalcError::InvalidMatrixDimensions);
    }
    let g = to_exact_grid(m, limits)?;
    let mut sum = RBig::ZERO;
    for (i, row) in g.iter().enumerate() {
        tick_step(steps, limits, cancel)?;
        sum += &row[i];
        check_rbig(&sum, limits)?;
    }
    Ok(NumericValue::Exact(sum))
}

pub(crate) fn mat_det(
    m: &MatrixBig,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<NumericValue, CalcError> {
    if m.rows != m.cols {
        return Err(CalcError::InvalidMatrixDimensions);
    }
    let n = m.rows;
    let mut a = to_exact_grid(m, limits)?;
    let mut det = RBig::ONE;

    for col in 0..n {
        tick_step(steps, limits, cancel)?;
        let mut pivot_row = None;
        let mut best_abs = RBig::ZERO;
        for (r, row) in a.iter().enumerate().skip(col) {
            let v = row[col].clone().abs();
            if !v.is_zero() && v > best_abs {
                best_abs = v;
                pivot_row = Some(r);
            }
        }

        let Some(p) = pivot_row else {
            return Ok(NumericValue::Exact(RBig::ZERO));
        };

        if p != col {
            a.swap(p, col);
            det = -det;
        }

        let pivot = a[col][col].clone();
        det *= &pivot;
        check_rbig(&det, limits)?;

        for r in (col + 1)..n {
            if a[r][col].is_zero() {
                continue;
            }
            let factor = &a[r][col] / &pivot;
            a[r][col] = RBig::ZERO;
            for c in (col + 1)..n {
                tick_step(steps, limits, cancel)?;
                let sub = &factor * &a[col][c];
                a[r][c] -= sub;
                check_rbig(&a[r][c], limits)?;
            }
        }
    }

    Ok(NumericValue::Exact(det))
}

pub(crate) fn mat_inv(
    m: &MatrixBig,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<MatrixBig, CalcError> {
    if m.rows != m.cols {
        return Err(CalcError::InvalidMatrixDimensions);
    }
    let n = m.rows;
    let mut a = to_exact_grid(m, limits)?;
    let mut inv = vec![vec![RBig::ZERO; n]; n];
    for (i, row) in inv.iter_mut().enumerate() {
        row[i] = RBig::ONE;
    }

    for col in 0..n {
        tick_step(steps, limits, cancel)?;
        let mut pivot_row = None;
        let mut best_abs = RBig::ZERO;
        for (r, row) in a.iter().enumerate().skip(col) {
            let v = row[col].clone().abs();
            if !v.is_zero() && v > best_abs {
                best_abs = v;
                pivot_row = Some(r);
            }
        }

        let Some(p) = pivot_row else {
            return Err(CalcError::SingularMatrix);
        };
        if p != col {
            a.swap(p, col);
            inv.swap(p, col);
        }

        let pivot = a[col][col].clone();
        for c in 0..n {
            tick_step(steps, limits, cancel)?;
            a[col][c] = &a[col][c] / &pivot;
            inv[col][c] = &inv[col][c] / &pivot;
            check_rbig(&inv[col][c], limits)?;
        }

        for r in 0..n {
            if r == col || a[r][col].is_zero() {
                continue;
            }
            let factor = a[r][col].clone();
            for c in 0..n {
                tick_step(steps, limits, cancel)?;
                let sub_a = &factor * &a[col][c];
                a[r][c] -= sub_a;
                let sub_i = &factor * &inv[col][c];
                inv[r][c] -= sub_i;
                check_rbig(&inv[r][c], limits)?;
            }
        }
    }

    from_exact_grid(inv, limits)
}

pub(crate) fn mat_rref(
    m: &MatrixBig,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<(MatrixBig, usize), CalcError> {
    let mut a = to_exact_grid(m, limits)?;
    let rows = m.rows;
    let cols = m.cols;
    let mut lead = 0usize;
    let mut rank = 0usize;

    for r in 0..rows {
        if lead >= cols {
            break;
        }
        tick_step(steps, limits, cancel)?;
        let mut i = r;
        while a[i][lead].is_zero() {
            i += 1;
            if i == rows {
                i = r;
                lead += 1;
                if lead == cols {
                    return Ok((from_exact_grid(a, limits)?, rank));
                }
            }
        }

        a.swap(i, r);
        rank += 1;

        let pivot = a[r][lead].clone();
        for cell in a[r].iter_mut().skip(lead) {
            tick_step(steps, limits, cancel)?;
            *cell = &*cell / &pivot;
            check_rbig(cell, limits)?;
        }

        for other in 0..rows {
            if other == r || a[other][lead].is_zero() {
                continue;
            }
            let factor = a[other][lead].clone();
            for c in lead..cols {
                tick_step(steps, limits, cancel)?;
                let sub = &factor * &a[r][c];
                a[other][c] -= sub;
                check_rbig(&a[other][c], limits)?;
            }
        }
        lead += 1;
    }

    Ok((from_exact_grid(a, limits)?, rank))
}

pub(crate) fn mat_linsolve(
    a_mat: &MatrixBig,
    b_mat: &MatrixBig,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<MatrixBig, CalcError> {
    if a_mat.rows != a_mat.cols {
        return Err(CalcError::InvalidMatrixDimensions);
    }
    let n = a_mat.rows;

    // Accept b as n×1 column vector or 1×n row vector
    let b_grid = to_exact_grid(b_mat, limits)?;
    let mut rhs = Vec::with_capacity(n);
    if b_mat.rows == n && b_mat.cols == 1 {
        for row in b_grid {
            rhs.push(row[0].clone());
        }
    } else if b_mat.rows == 1 && b_mat.cols == n {
        rhs = b_grid[0].clone();
    } else {
        return Err(CalcError::InvalidMatrixDimensions);
    }

    let mut a = to_exact_grid(a_mat, limits)?;
    for col in 0..n {
        tick_step(steps, limits, cancel)?;
        let mut pivot_row = None;
        let mut best_abs = RBig::ZERO;
        for (r, row) in a.iter().enumerate().skip(col) {
            let v = row[col].clone().abs();
            if !v.is_zero() && v > best_abs {
                best_abs = v;
                pivot_row = Some(r);
            }
        }
        let Some(p) = pivot_row else {
            return Err(CalcError::SingularMatrix);
        };
        if p != col {
            a.swap(p, col);
            rhs.swap(p, col);
        }

        let pivot = a[col][col].clone();
        for cell in a[col].iter_mut().skip(col) {
            tick_step(steps, limits, cancel)?;
            *cell = &*cell / &pivot;
        }
        rhs[col] = &rhs[col] / &pivot;
        check_rbig(&rhs[col], limits)?;

        for r in 0..n {
            if r == col || a[r][col].is_zero() {
                continue;
            }
            let factor = a[r][col].clone();
            for c in col..n {
                tick_step(steps, limits, cancel)?;
                let sub = &factor * &a[col][c];
                a[r][c] -= sub;
                check_rbig(&a[r][c], limits)?;
            }
            let sub_rhs = &factor * &rhs[col];
            rhs[r] -= sub_rhs;
            check_rbig(&rhs[r], limits)?;
        }
    }

    let col_vec: Vec<Vec<RBig>> = rhs.into_iter().map(|v| vec![v]).collect();
    from_exact_grid(col_vec, limits)
}

pub(crate) fn mat_pow(
    m: &MatrixBig,
    exp: i64,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<MatrixBig, CalcError> {
    if m.rows != m.cols {
        return Err(CalcError::InvalidMatrixDimensions);
    }
    if exp == 0 {
        return MatrixBig::identity(m.rows, limits);
    }
    let abs_exp = exp.unsigned_abs();
    if abs_exp > 64 {
        return Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::ExponentTooLarge,
        });
    }
    let mut base = if exp < 0 {
        mat_inv(m, limits, cancel, steps)?
    } else {
        m.clone()
    };
    let mut acc = MatrixBig::identity(m.rows, limits)?;
    let mut e = abs_exp;
    while e > 0 {
        tick_step(steps, limits, cancel)?;
        if e & 1 == 1 {
            acc = mat_mul(&acc, &base, limits, cancel, steps)?;
        }
        e >>= 1;
        if e > 0 {
            base = mat_mul(&base, &base, limits, cancel, steps)?;
        }
    }
    Ok(acc)
}

/// Computes eigenvalues of a square matrix (`1×1` exact, `2×2` arbitrary-precision quadratic
/// including complex conjugate pairs, `n×n` via QR iteration with Wilkinson shifts).
pub(crate) fn mat_eigenvals(
    m: &MatrixBig,
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<MatrixBig, CalcError> {
    if m.rows != m.cols {
        return Err(CalcError::InvalidMatrixDimensions);
    }
    let n = m.rows;
    if n == 1 {
        return MatrixBig::new(1, 1, vec![m.get(0, 0).clone()], limits);
    }

    if n == 2 {
        let wp = working_prec(limits);
        let ctx = fp_ctx(wp);
        let g = to_exact_grid(m, limits)?;
        let a = g[0][0].to_float::<HalfAway, 10>(wp).value();
        let b = g[0][1].to_float::<HalfAway, 10>(wp).value();
        let c = g[1][0].to_float::<HalfAway, 10>(wp).value();
        let d = g[1][1].to_float::<HalfAway, 10>(wp).value();

        let tr = fp_add(&ctx, &a, &d, limits)?;
        let ad = fp_mul(&ctx, &a, &d, limits)?;
        let bc = fp_mul(&ctx, &b, &c, limits)?;
        let det = fp_sub(&ctx, &ad, &bc, limits)?;
        let tr2 = fp_mul(&ctx, &tr, &tr, limits)?;
        let four_det = fp_mul(&ctx, &DBig::from(4), &det, limits)?;
        let disc = fp_sub(&ctx, &tr2, &four_det, limits)?;
        let two = DBig::from(2);
        let half_tr = fp_div(&ctx, &tr, &two, limits)?;

        let (l1, l2) = if disc.sign() == dashu_base::Sign::Negative {
            let root = sqrt_real(&disc.abs(), wp, limits, cancel, steps)?;
            let half_im = fp_div(&ctx, &root, &two, limits)?;
            (
                NumericValue::from_complex(ComplexBig::new(half_tr.clone(), half_im.clone()), wp),
                NumericValue::from_complex(ComplexBig::new(half_tr, -half_im), wp),
            )
        } else {
            let root = sqrt_real(&disc, wp, limits, cancel, steps)?;
            let half_r = fp_div(&ctx, &root, &two, limits)?;
            (
                NumericValue::Approx(fp_add(&ctx, &half_tr, &half_r, limits)?),
                NumericValue::Approx(fp_sub(&ctx, &half_tr, &half_r, limits)?),
            )
        };
        return MatrixBig::new(1, 2, vec![l1, l2], limits);
    }

    // General n×n real matrix: QR algorithm with Householder reflections
    let g = to_exact_grid(m, limits)?;
    let mut h = vec![vec![0.0f64; n]; n];
    for r in 0..n {
        for c in 0..n {
            h[r][c] = g[r][c].to_f64().value();
        }
    }

    let max_iters = 200 * n;
    let mut q = vec![vec![0.0f64; n]; n];
    let mut r_mat = vec![vec![0.0f64; n]; n];

    for _ in 0..max_iters {
        tick_step(steps, limits, cancel)?;
        let shift = h[n - 1][n - 1];
        for (i, row) in h.iter_mut().enumerate() {
            row[i] -= shift;
        }
        qr_decompose_gs(&h, &mut q, &mut r_mat, limits, cancel, steps)?;
        // H = R * Q + shift * I
        for i in 0..n {
            for j in 0..n {
                let mut sum = 0.0;
                for k in 0..n {
                    sum += r_mat[i][k] * q[k][j];
                }
                h[i][j] = sum + if i == j { shift } else { 0.0 };
            }
        }

        // Check convergence of subdiagonal
        let mut max_sub = 0.0f64;
        for (i, row) in h.iter().enumerate().skip(1) {
            max_sub = max_sub.max(row[i - 1].abs());
        }
        if max_sub < 1e-10 {
            break;
        }
    }

    let mut eigs = Vec::with_capacity(n);
    for (i, row) in h.iter().enumerate() {
        let v = if row[i].abs() < 1e-11 { 0.0 } else { row[i] };
        let s = format!("{v:.10}");
        let db = s.parse::<DBig>().unwrap_or(DBig::ZERO);
        eigs.push(NumericValue::Approx(db));
    }
    MatrixBig::new(1, n, eigs, limits)
}

fn qr_decompose_gs(
    a: &[Vec<f64>],
    q: &mut [Vec<f64>],
    r: &mut [Vec<f64>],
    limits: &EvalLimits,
    cancel: &CancellationToken,
    steps: &mut usize,
) -> Result<(), CalcError> {
    let n = a.len();
    for row in q.iter_mut() {
        row.fill(0.0);
    }
    for row in r.iter_mut() {
        row.fill(0.0);
    }

    let mut v = vec![0.0f64; n];
    for j in 0..n {
        tick_step(steps, limits, cancel)?;
        for i in 0..n {
            v[i] = a[i][j];
        }
        for k in 0..j {
            let mut dot = 0.0;
            for i in 0..n {
                dot += q[i][k] * v[i];
            }
            r[k][j] = dot;
            for i in 0..n {
                v[i] -= dot * q[i][k];
            }
        }
        let norm = v.iter().map(|x| x * x).sum::<f64>().sqrt();
        r[j][j] = norm;
        if norm > 1e-14 {
            for i in 0..n {
                q[i][j] = v[i] / norm;
            }
        }
    }
    Ok(())
}
