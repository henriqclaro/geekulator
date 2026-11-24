use math_kernel::{
    evaluate, CalcError, CalcSession, CancellationToken, DistributionKind, EvalValue,
    FeaturePointKind, RegressionKind, Viewport2D,
};

fn eval_f64(expr: &str) -> f64 {
    match evaluate(expr).unwrap_or_else(|e| panic!("eval({expr}) failed: {e:?}")) {
        EvalValue::Scalar { formatted, .. } => formatted
            .parse::<f64>()
            .unwrap_or_else(|_| panic!("not f64: {formatted}")),
        other => panic!("expected scalar for {expr}, got {other:?}"),
    }
}

#[test]
fn plot_detects_vertical_asymptotes_in_reciprocal_and_tan() {
    let session = CalcSession::new();
    let cancel = CancellationToken::new();

    // 1/x has a vertical asymptote at x = 0 -> must split into >= 2 segments and have 0 roots
    let vp = Viewport2D {
        x_min: -5.0,
        x_max: 5.0,
        y_min: -5.0,
        y_max: 5.0,
        max_points_per_curve: 1024,
    };
    let batch = session
        .sample_plots(&["1/x".to_string()], vp, &cancel)
        .expect("sample 1/x");
    let curve = &batch.curves[0];
    assert!(curve.error.is_none());
    assert!(
        curve.segments.len() >= 2,
        "expected >= 2 segments for 1/x pole, got {}",
        curve.segments.len()
    );
    assert!(
        curve.roots.is_empty(),
        "1/x must have no roots, got {:?}",
        curve.roots
    );
    assert!(curve.total_points <= 1024);

    // tan(x) across [-4, 4] crosses poles at -pi/2 and +pi/2 -> must split into >= 3 segments
    let vp_tan = Viewport2D {
        x_min: -4.0,
        x_max: 4.0,
        y_min: -6.0,
        y_max: 6.0,
        max_points_per_curve: 1500,
    };
    let batch_tan = session
        .sample_plots(&["tan(x)".to_string()], vp_tan, &cancel)
        .expect("sample tan(x)");
    let tan_curve = &batch_tan.curves[0];
    assert!(
        tan_curve.segments.len() >= 3,
        "expected >= 3 segments for tan(x), got {}",
        tan_curve.segments.len()
    );
    // Should detect roots near -pi, 0, +pi
    assert!(
        tan_curve.roots.iter().any(|r| r.x.abs() < 1e-4),
        "expected root at 0, got {:?}",
        tan_curve.roots
    );
    assert!(
        tan_curve
            .roots
            .iter()
            .any(|r| (r.x - std::f64::consts::PI).abs() < 1e-3),
        "expected root at pi, got {:?}",
        tan_curve.roots
    );
}

#[test]
fn plot_roots_extrema_and_intersections_accuracy() {
    let session = CalcSession::new();
    let cancel = CancellationToken::new();
    let vp = Viewport2D {
        x_min: -4.0,
        x_max: 4.0,
        y_min: -5.0,
        y_max: 5.0,
        max_points_per_curve: 1024,
    };

    // f0(x) = x^2 - 1 (roots at -1, 1; local min at (0, -1))
    // f1(x) = x + 1   (intersects x^2 - 1 at x = -1 (y=0) and x = 2 (y=3))
    let batch = session
        .sample_plots(&["x^2 - 1".to_string(), "x + 1".to_string()], vp, &cancel)
        .expect("sample parabola and line");

    let c0 = &batch.curves[0];
    assert!(c0.roots.iter().any(|r| (r.x + 1.0).abs() < 1e-5));
    assert!(c0.roots.iter().any(|r| (r.x - 1.0).abs() < 1e-5));
    assert!(
        c0.extrema.iter().any(|e| {
            e.kind == FeaturePointKind::LocalMin && e.x.abs() < 1e-4 && (e.y + 1.0).abs() < 1e-4
        }),
        "expected local min at (0, -1), got {:?}",
        c0.extrema
    );

    assert!(
        batch
            .intersections
            .iter()
            .any(|p| (p.x + 1.0).abs() < 1e-4 && p.y.abs() < 1e-4),
        "expected intersection at (-1, 0), got {:?}",
        batch.intersections
    );
    assert!(
        batch
            .intersections
            .iter()
            .any(|p| (p.x - 2.0).abs() < 1e-4 && (p.y - 3.0).abs() < 1e-4),
        "expected intersection at (2, 3), got {:?}",
        batch.intersections
    );
}

#[test]
fn plot_respects_vertex_budget_and_cancellation() {
    let session = CalcSession::new();
    let cancel = CancellationToken::new();
    let vp = Viewport2D {
        x_min: -20.0,
        x_max: 20.0,
        y_min: -2.0,
        y_max: 2.0,
        max_points_per_curve: 256,
    };

    let batch = session
        .sample_plots(&["sin(5*x)".to_string()], vp, &cancel)
        .expect("sample oscillating curve");
    assert!(
        batch.curves[0].total_points <= 256,
        "exceeded budget: {}",
        batch.curves[0].total_points
    );

    // Pre-cancelled token must abort immediately with Cancelled
    let pre_cancel = CancellationToken::new();
    pre_cancel.cancel();
    let err = session
        .sample_plots(&["sin(x)".to_string()], vp, &pre_cancel)
        .unwrap_err();
    assert_eq!(err, CalcError::Cancelled);
}

#[test]
fn plot_fast_mode_skips_features_and_preserves_segments() {
    let session = CalcSession::new();
    let cancel = CancellationToken::new();
    let vp = Viewport2D {
        x_min: -10.0,
        x_max: 10.0,
        y_min: -6.0,
        y_max: 6.0,
        max_points_per_curve: 512,
    };

    let batch = session
        .sample_plots_fast(&["x^2 - 1".to_string(), "x + 1".to_string()], vp, &cancel)
        .expect("fast interactive plot sampling");
    assert_eq!(batch.curves.len(), 2);
    assert!(!batch.curves[0].segments.is_empty());
    assert!(!batch.curves[1].segments.is_empty());
    assert!(batch.curves[0].total_points <= 512);
    assert!(batch.curves[0].roots.is_empty());
    assert!(batch.curves[0].extrema.is_empty());
    assert!(batch.intersections.is_empty());

    let pre_cancel = CancellationToken::new();
    pre_cancel.cancel();
    let err = session
        .sample_plots_fast(&["sin(x)".to_string()], vp, &pre_cancel)
        .unwrap_err();
    assert_eq!(err, CalcError::Cancelled);
}

#[test]
fn descriptive_stats_and_expression_builtins() {
    let session = CalcSession::new();
    let cancel = CancellationToken::new();
    let data = vec![2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0];
    let st = session
        .compute_descriptive_stats(&data, &cancel)
        .expect("descriptive stats");

    assert_eq!(st.count, 8);
    assert!((st.mean - 5.0).abs() < 1e-9);
    assert!((st.median - 4.5).abs() < 1e-9);
    assert_eq!(st.mode, Some(4.0));
    assert!((st.pop_stdev - 2.0).abs() < 1e-9);
    assert!((st.variance.unwrap() - (32.0 / 7.0)).abs() < 1e-9);
    assert!((st.q1 - 4.0).abs() < 1e-9);
    assert!((st.q2 - 4.5).abs() < 1e-9);
    assert!((st.q3 - 6.0).abs() < 1e-9);
    assert!((st.iqr - 2.0).abs() < 1e-9);

    // Verify expression-level calls
    assert!((eval_f64("mean([2, 4, 4, 4, 5, 5, 7, 9])") - 5.0).abs() < 1e-9);
    assert!((eval_f64("median([2, 4, 4, 4, 5, 5, 7, 9])") - 4.5).abs() < 1e-9);
    assert!((eval_f64("mode([2, 4, 4, 4, 5, 5, 7, 9])") - 4.0).abs() < 1e-9);
    assert!((eval_f64("pop_stdev([2, 4, 4, 4, 5, 5, 7, 9])") - 2.0).abs() < 1e-9);
    assert!((eval_f64("iqr([2, 4, 4, 4, 5, 5, 7, 9])") - 2.0).abs() < 1e-9);
}

#[test]
fn linear_polynomial_and_exponential_regression() {
    let session = CalcSession::new();
    let cancel = CancellationToken::new();

    // Exact line y = 2x + 3
    let xs = vec![1.0, 2.0, 3.0, 4.0, 5.0];
    let ys = vec![5.0, 7.0, 9.0, 11.0, 13.0];
    let lin = session
        .compute_regression(&xs, &ys, RegressionKind::Linear, 1, &cancel)
        .expect("linreg");
    assert!((lin.coefficients[0] - 3.0).abs() < 1e-9);
    assert!((lin.coefficients[1] - 2.0).abs() < 1e-9);
    assert!((lin.r_squared - 1.0).abs() < 1e-9);

    // Exact quadratic y = 1 - 2x + 3x^2
    let ys_quad: Vec<f64> = xs.iter().map(|&x| 1.0 - 2.0 * x + 3.0 * x * x).collect();
    let poly = session
        .compute_regression(&xs, &ys_quad, RegressionKind::Polynomial, 2, &cancel)
        .expect("polyreg");
    assert!((poly.coefficients[0] - 1.0).abs() < 1e-7);
    assert!((poly.coefficients[1] + 2.0).abs() < 1e-7);
    assert!((poly.coefficients[2] - 3.0).abs() < 1e-7);
    assert!((poly.r_squared - 1.0).abs() < 1e-9);

    // Exact exponential y = 2 * exp(0.5 * x)
    let ys_exp: Vec<f64> = xs.iter().map(|&x| 2.0 * (0.5 * x).exp()).collect();
    let exp_r = session
        .compute_regression(&xs, &ys_exp, RegressionKind::Exponential, 1, &cancel)
        .expect("expreg");
    assert!((exp_r.coefficients[0] - 2.0).abs() < 1e-7);
    assert!((exp_r.coefficients[1] - 0.5).abs() < 1e-7);
    assert!((exp_r.r_squared - 1.0).abs() < 1e-9);
}

#[test]
fn probability_distributions_accuracy() {
    let session = CalcSession::new();

    // Standard normal PDF at 0: 1/sqrt(2*pi) ~= 0.3989422804
    let pdf0 = session
        .compute_distribution(DistributionKind::NormalPdf, 0.0, 0.0, 1.0)
        .expect("normal_pdf");
    assert!((pdf0 - 0.3989422804).abs() < 1e-7);

    // Standard normal CDF at 0 = 0.5, at 1.96 ~= 0.9750021
    let cdf0 = session
        .compute_distribution(DistributionKind::NormalCdf, 0.0, 0.0, 1.0)
        .expect("normal_cdf(0)");
    assert!((cdf0 - 0.5).abs() < 1e-7);
    let cdf196 = session
        .compute_distribution(DistributionKind::NormalCdf, 1.96, 0.0, 1.0)
        .expect("normal_cdf(1.96)");
    assert!((cdf196 - 0.9750021).abs() < 1e-5);

    // Binomial PMF: P(X=3 | n=5, p=0.5) = 10 / 32 = 0.3125
    let binom = session
        .compute_distribution(DistributionKind::BinomialPmf, 3.0, 5.0, 0.5)
        .expect("binomial_pmf");
    assert!((binom - 0.3125).abs() < 1e-9);

    // Poisson PMF: P(X=2 | lambda=3) = 9 * e^-3 / 2 ~= 0.2240418077
    let pois = session
        .compute_distribution(DistributionKind::PoissonPmf, 2.0, 3.0, 0.0)
        .expect("poisson_pmf");
    assert!((pois - 0.2240418077).abs() < 1e-7);

    // Expression-level calls
    assert!((eval_f64("normal_cdf(0; 0; 1)") - 0.5).abs() < 1e-6);
    assert!((eval_f64("binomial_pmf(3; 5; 0.5)") - 0.3125).abs() < 1e-6);
    assert!((eval_f64("poisson_pmf(2; 3)") - 0.2240418077).abs() < 1e-6);
}
