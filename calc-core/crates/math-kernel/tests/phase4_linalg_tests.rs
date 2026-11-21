use math_kernel::{
    evaluate_with_limits, CalcError, CalcSession, CancellationToken, EvalLimits, EvalValue,
    ParseMode, ResourceLimitKind,
};

fn eval_strict(expr: &str) -> Result<EvalValue, CalcError> {
    let mut session = CalcSession::new();
    session.commit_expression(expr)
}

#[test]
fn matrix_arithmetic_transpose_trace_det_and_inverse() {
    let mut session = CalcSession::new();
    let _ = session.commit_expression("A = [[1, 2], [3, 4]]").unwrap();
    let _ = session.commit_expression("B = [[5, 6], [7, 8]]").unwrap();

    // Addition & subtraction
    assert_eq!(
        session.commit_expression("A + B"),
        Ok(EvalValue::Matrix {
            rows: 2,
            cols: 2,
            cells: vec!["6", "8", "10", "12"]
                .into_iter()
                .map(String::from)
                .collect(),
        })
    );

    // Scalar multiplication
    assert_eq!(
        session.commit_expression("2 * A"),
        Ok(EvalValue::Matrix {
            rows: 2,
            cols: 2,
            cells: vec!["2", "4", "6", "8"]
                .into_iter()
                .map(String::from)
                .collect(),
        })
    );

    // Matrix multiplication
    assert_eq!(
        session.commit_expression("A * B"),
        Ok(EvalValue::Matrix {
            rows: 2,
            cols: 2,
            cells: vec!["19", "22", "43", "50"]
                .into_iter()
                .map(String::from)
                .collect(),
        })
    );

    // Transpose
    assert_eq!(
        session.commit_expression("transpose(A)"),
        Ok(EvalValue::Matrix {
            rows: 2,
            cols: 2,
            cells: vec!["1", "3", "2", "4"]
                .into_iter()
                .map(String::from)
                .collect(),
        })
    );

    // Trace & Determinant
    assert_eq!(
        session.commit_expression("trace(A)"),
        Ok(EvalValue::Scalar {
            formatted: "5".to_string(),
            exact_rational: None,
        })
    );
    assert_eq!(
        session.commit_expression("det(A)"),
        Ok(EvalValue::Scalar {
            formatted: "-2".to_string(),
            exact_rational: None,
        })
    );

    // Inverse identity: A * inv(A) == I
    assert_eq!(
        session.commit_expression("A * inv(A)"),
        Ok(EvalValue::Matrix {
            rows: 2,
            cols: 2,
            cells: vec!["1", "0", "0", "1"]
                .into_iter()
                .map(String::from)
                .collect(),
        })
    );
}

#[test]
fn ill_conditioned_hilbert_matrix_exact_arbitrary_precision() {
    let mut session = CalcSession::new();
    // 4×4 Hilbert matrix H_{ij} = 1 / (i + j - 1): notoriously ill-conditioned in f64,
    // solved with 100% exact arbitrary precision in math-kernel!
    let _ = session
        .commit_expression(
            "H = [[1, 1/2, 1/3, 1/4], [1/2, 1/3, 1/4, 1/5], [1/3, 1/4, 1/5, 1/6], [1/4, 1/5, 1/6, 1/7]]",
        )
        .unwrap();

    // H * inv(H) == I_4 with zero floating-point drift!
    assert_eq!(
        session.commit_expression("H * inv(H)"),
        Ok(EvalValue::Matrix {
            rows: 4,
            cols: 4,
            cells: vec![
                "1", "0", "0", "0", "0", "1", "0", "0", "0", "0", "1", "0", "0", "0", "0", "1",
            ]
            .into_iter()
            .map(String::from)
            .collect(),
        })
    );

    // Solve H * x = H * [1, 2, 3, 4]^T -> exact [1, 2, 3, 4]^T
    let _ = session
        .commit_expression("b = H * [[1], [2], [3], [4]]")
        .unwrap();
    assert_eq!(
        session.commit_expression("linsolve(H; b)"),
        Ok(EvalValue::Matrix {
            rows: 4,
            cols: 1,
            cells: vec!["1", "2", "3", "4"]
                .into_iter()
                .map(String::from)
                .collect(),
        })
    );
}

#[test]
fn rref_rank_and_eigenvalues() {
    // Rank-deficient 3×3 matrix (rank 2)
    assert_eq!(
        eval_strict("rank([[1, 2, 3], [4, 5, 6], [7, 8, 9]])"),
        Ok(EvalValue::Scalar {
            formatted: "2".to_string(),
            exact_rational: None,
        })
    );

    // RREF of full-rank 2×2 is I_2
    assert_eq!(
        eval_strict("rref([[2, 4], [1, 3]])"),
        Ok(EvalValue::Matrix {
            rows: 2,
            cols: 2,
            cells: vec!["1", "0", "0", "1"]
                .into_iter()
                .map(String::from)
                .collect(),
        })
    );

    // 2×2 real eigenvalues: [[2, 1], [1, 2]] -> 3 and 1
    assert_eq!(
        eval_strict("eigenvals([[2, 1], [1, 2]])"),
        Ok(EvalValue::Matrix {
            rows: 1,
            cols: 2,
            cells: vec!["3", "1"].into_iter().map(String::from).collect(),
        })
    );

    // 2×2 complex eigenvalues: rotation [[0, -1], [1, 0]] -> i and -i
    assert_eq!(
        eval_strict("eigenvals([[0, -1], [1, 0]])"),
        Ok(EvalValue::Matrix {
            rows: 1,
            cols: 2,
            cells: vec!["i", "-i"].into_iter().map(String::from).collect(),
        })
    );
}

#[test]
fn singular_matrix_invalid_dimensions_and_limits() {
    assert_eq!(
        eval_strict("inv([[1, 2], [2, 4]])"),
        Err(CalcError::SingularMatrix)
    );
    assert_eq!(
        eval_strict("linsolve([[1, 2], [2, 4]]; [[1], [2]])"),
        Err(CalcError::SingularMatrix)
    );
    assert_eq!(
        eval_strict("[[1, 2], [3, 4]] + [[1, 2, 3]]"),
        Err(CalcError::InvalidMatrixDimensions)
    );
    assert_eq!(
        eval_strict("det([[1, 2, 3], [4, 5, 6]])"),
        Err(CalcError::InvalidMatrixDimensions)
    );

    // Matrix dimension limit enforcement
    let small_limits = EvalLimits {
        max_matrix_dim: 2,
        ..EvalLimits::default()
    };
    assert_eq!(
        evaluate_with_limits(
            "[[1, 2, 3], [4, 5, 6], [7, 8, 9]]",
            ParseMode::Strict,
            &small_limits,
            &CancellationToken::new(),
        ),
        Err(CalcError::ResourceLimitExceeded {
            kind: ResourceLimitKind::MatrixTooLarge,
        })
    );
}
