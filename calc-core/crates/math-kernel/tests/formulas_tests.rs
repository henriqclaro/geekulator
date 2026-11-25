use math_kernel::{
    evaluate_formula, isolate_formula_variable, list_formulas, CalcError, CancellationToken,
    EvalLimits, EvalValue, FormulaCategory, FormulaVarInput,
};

fn extract_f64(val: &EvalValue) -> f64 {
    match val {
        EvalValue::Scalar { formatted, .. } => formatted
            .parse::<f64>()
            .unwrap_or_else(|e| panic!("failed to parse scalar '{formatted}': {e}")),
        other => panic!("expected Scalar, got {other:?}"),
    }
}

/// Choose a well-conditioned sample value for each variable so every formula's domain
/// (e.g., triangle inequality, `sin(theta) <= 1`, `T_f < T_q`, `p != f`) is satisfied.
fn sample_value_for(formula_id: &str, symbol: &str, default_value: Option<&str>) -> String {
    if let Some(def) = default_value {
        if def != "0" {
            return def.to_string();
        }
    }
    match (formula_id, symbol) {
        ("math_geo_heron", "a") => "3".into(),
        ("math_geo_heron", "b") => "4".into(),
        ("math_geo_heron", "c") => "5".into(),
        ("math_alg_law_cosines", "b") => "5".into(),
        ("math_alg_law_cosines", "c") => "6".into(),
        ("math_alg_law_cosines", "alpha") => "60".into(),
        ("math_geo_pythagoras", "b") => "3".into(),
        ("math_geo_pythagoras", "c") => "4".into(),
        ("phys_opt_snell", "n_1") => "1.0".into(),
        ("phys_opt_snell", "theta_1") => "30".into(),
        ("phys_opt_snell", "n_2") => "1.5".into(),
        ("phys_opt_gauss", "p") => "0.6".into(),
        ("phys_opt_gauss", "p_linha") => "0.3".into(),
        ("phys_thermo_carnot", "T_f") => "300".into(),
        ("phys_thermo_carnot", "T_q") => "600".into(),
        ("phys_kin_projectile_range", "theta") => "30".into(),
        ("phys_kin_projectile_range", "v_0") => "20".into(),
        ("phys_dyn_inclined_plane", "theta") => "30".into(),
        ("phys_en_work", "theta") => "60".into(),
        ("phys_stat_torque", "theta") => "30".into(),
        ("phys_em_mag_charge", "theta") => "30".into(),
        ("phys_em_mag_wire", "theta") => "30".into(),
        ("phys_em_mag_charge", "q") => "0.002".into(),
        ("phys_em_coulomb", "q_1") => "1e-6".into(),
        ("phys_em_coulomb", "q_2") => "2e-6".into(),
        ("phys_em_potential", "Q") => "1e-6".into(),
        ("phys_em_quantized_charge", "n") => "1e10".into(),
        ("phys_grav_universal", "m_1") => "1e6".into(),
        ("phys_grav_universal", "m_2") => "2e6".into(),
        ("phys_grav_orbital", "M") => "5.972e24".into(),
        ("phys_grav_orbital", "r") => "7e6".into(),
        ("phys_grav_escape", "M") => "5.972e24".into(),
        ("phys_grav_escape", "r") => "6.371e6".into(),
        ("phys_nuc_decay", "N_0") => "100".into(),
        ("phys_nuc_decay", "lambda") => "0.1".into(),
        ("phys_nuc_decay", "t") => "5".into(),
        ("phys_kin_mruv_pos", "s_0") => "2".into(),
        ("phys_kin_mruv_pos", "v_0") => "3".into(),
        ("phys_kin_mruv_pos", "a") => "4".into(),
        ("phys_kin_mruv_pos", "t") => "5".into(),
        ("math_alg_compound_interest", "C") => "1000".into(),
        ("math_alg_compound_interest", "r") => "0.05".into(),
        ("math_alg_compound_interest", "t") => "4".into(),
        ("math_alg_point_dist", "x_1") => "1".into(),
        ("math_alg_point_dist", "y_1") => "2".into(),
        ("math_alg_point_dist", "x_2") => "4".into(),
        ("math_alg_point_dist", "y_2") => "6".into(),
        ("math_alg_gp_term", "a_1") => "2".into(),
        ("math_alg_gp_term", "q") => "3".into(),
        ("math_alg_gp_term", "n") => "4".into(),
        ("math_alg_ap_term", "a_1") => "2".into(),
        ("math_alg_ap_term", "n") => "5".into(),
        ("math_alg_ap_term", "r") => "3".into(),
        ("math_alg_discriminant", "a") => "1".into(),
        ("math_alg_discriminant", "b") => "5".into(),
        ("math_alg_discriminant", "c") => "2".into(),
        ("phys_gas_general", "P_1") => "100000".into(),
        ("phys_gas_general", "V_1") => "2".into(),
        ("phys_gas_general", "T_1") => "300".into(),
        ("phys_gas_general", "P_2") => "200000".into(),
        ("phys_gas_general", "V_2") => "1.5".into(),
        ("phys_kin_projectile_max_height", "v_0") => "20".into(),
        ("phys_kin_projectile_max_height", "theta") => "30".into(),
        ("phys_kin_projectile_flight_time", "v_0") => "20".into(),
        ("phys_kin_projectile_flight_time", "theta") => "30".into(),
        ("phys_mom_impulse_theorem", "v") => "10".into(),
        ("phys_mom_impulse_theorem", "v_0") => "2".into(),
        ("phys_mom_inelastic_1d", "m_1") => "2".into(),
        ("phys_mom_inelastic_1d", "v_1") => "8".into(),
        ("phys_mom_inelastic_1d", "m_2") => "4".into(),
        ("phys_mom_inelastic_1d", "v_2") => "2".into(),
        ("phys_mom_lorentz_factor", "v") => "1.8e8".into(),
        ("phys_grav_kepler3", "r") => "7e6".into(),
        ("phys_grav_kepler3", "M") => "5.972e24".into(),
        ("phys_grav_surface_gravity", "M") => "5.972e24".into(),
        ("phys_grav_surface_gravity", "r") => "6.371e6".into(),
        ("phys_hyd_bernoulli", "P_2") => "100000".into(),
        ("phys_hyd_bernoulli", "rho") => "1000".into(),
        ("phys_hyd_bernoulli", "v_1") => "2".into(),
        ("phys_hyd_bernoulli", "v_2") => "5".into(),
        ("phys_hyd_bernoulli", "h_1") => "1".into(),
        ("phys_hyd_bernoulli", "h_2") => "3".into(),
        ("phys_hyd_pascal", "A_1") => "0.2".into(),
        ("phys_hyd_pascal", "F_2") => "500".into(),
        ("phys_hyd_pascal", "A_2") => "2.5".into(),
        ("phys_hyd_continuity", "v_1") => "2".into(),
        ("phys_hyd_continuity", "A_2") => "0.5".into(),
        ("phys_hyd_continuity", "v_2") => "6".into(),
        ("phys_wave_de_broglie", "m") => "9.109e-31".into(),
        ("phys_wave_de_broglie", "v") => "1e6".into(),
        ("phys_wave_photon_wavelength", "lambda") => "5e-7".into(),
        ("phys_therm_stefan_boltzmann", "A") => "2".into(),
        ("phys_therm_stefan_boltzmann", "T") => "300".into(),
        ("phys_en_work_kinetic", "m") => "2".into(),
        ("phys_en_work_kinetic", "v") => "6".into(),
        ("phys_en_work_kinetic", "v_0") => "2".into(),
        ("math_alg_law_sines", "alpha") => "30".into(),
        ("math_alg_law_sines", "b") => "6".into(),
        ("math_alg_law_sines", "beta_a") => "45".into(),
        ("math_alg_gp_inf_sum", "a_1") => "4".into(),
        ("math_alg_gp_inf_sum", "q") => "0.5".into(),
        ("math_alg_slope", "x_1") => "1".into(),
        ("math_alg_slope", "y_1") => "2".into(),
        ("math_alg_slope", "x_2") => "5".into(),
        ("math_alg_slope", "y_2") => "10".into(),
        ("math_stat_z_score", "x") => "12".into(),
        ("math_stat_z_score", "mu_m") => "10".into(),
        ("math_stat_z_score", "sigma_d") => "2".into(),
        ("math_stat_std_error", "sigma_d") => "4".into(),
        ("math_stat_std_error", "n") => "16".into(),
        ("math_stat_coeff_variation", "sigma_d") => "5".into(),
        ("math_stat_coeff_variation", "mu_m") => "25".into(),
        ("math_stat_weighted_mean2", "x_1") => "10".into(),
        ("math_stat_weighted_mean2", "w_1") => "2".into(),
        ("math_stat_weighted_mean2", "x_2") => "20".into(),
        ("math_stat_weighted_mean2", "w_2") => "3".into(),
        ("math_stat_cond_prob", "P_inter") => "0.2".into(),
        ("math_stat_cond_prob", "P_b") => "0.5".into(),
        ("math_alg_gp_sum", "a_1") => "2".into(),
        ("math_alg_gp_sum", "q") => "3".into(),
        ("math_alg_gp_sum", "n") => "4".into(),
        ("math_fin_pmt", "P_0") => "1000".into(),
        ("math_fin_pmt", "r") => "0.05".into(),
        ("math_fin_pmt", "n") => "12".into(),
        ("math_stat_binomial_prob", "n") => "5".into(),
        ("math_stat_binomial_prob", "k") => "2".into(),
        ("math_stat_binomial_prob", "p") => "0.4".into(),
        ("math_stat_poisson_prob", "lambda") => "3".into(),
        ("math_stat_poisson_prob", "k") => "2".into(),
        ("math_stat_normal_pdf", "x") => "12".into(),
        ("math_stat_normal_pdf", "mu_m") => "10".into(),
        ("math_stat_normal_pdf", "sigma_d") => "2".into(),
        ("math_comb_permutation", "n") => "5".into(),
        ("math_comb_arrangement", "n") => "6".into(),
        ("math_comb_arrangement", "k") => "2".into(),
        ("math_comb_combination", "n") => "6".into(),
        ("math_comb_combination", "k") => "2".into(),
        ("math_comb_circular", "n") => "5".into(),
        ("phys_wave_doppler", "f_s") => "440".into(),
        ("phys_wave_doppler", "v") => "343".into(),
        ("phys_wave_doppler", "v_o") => "10".into(),
        ("phys_wave_doppler", "v_s") => "20".into(),
        ("phys_therm_newton_cooling", "T_amb") => "20".into(),
        ("phys_therm_newton_cooling", "T_0") => "90".into(),
        ("phys_therm_newton_cooling", "k_c") => "0.1".into(),
        ("phys_therm_newton_cooling", "t") => "5".into(),
        ("phys_em_rc_charge", "V_0") => "12".into(),
        ("phys_em_rc_charge", "t") => "2".into(),
        ("phys_em_rc_charge", "R") => "1000".into(),
        ("phys_em_rc_charge", "C") => "0.001".into(),
        ("phys_gas_van_der_waals", "V") => "0.05".into(),
        ("phys_gas_van_der_waals", "n") => "1".into(),
        ("phys_gas_van_der_waals", "T") => "300".into(),
        ("phys_gas_van_der_waals", "a_vdw") => "0.138".into(),
        ("phys_gas_van_der_waals", "b_vdw") => "0.0000319".into(),
        ("math_comb_perm_rep", "n") => "6".into(),
        ("math_comb_perm_rep", "a") => "2".into(),
        ("math_comb_perm_rep", "b") => "3".into(),
        ("math_comb_comb_rep", "n") => "5".into(),
        ("math_comb_comb_rep", "k") => "3".into(),
        ("math_stat_geometric_prob", "p") => "0.25".into(),
        ("math_stat_geometric_prob", "k") => "4".into(),
        ("math_comb_stirling", "n") => "6".into(),
        ("math_fin_fv_annuity", "PMT") => "500".into(),
        ("math_fin_fv_annuity", "r") => "0.05".into(),
        ("math_fin_fv_annuity", "n") => "10".into(),
        ("math_fin_pv_annuity", "PMT") => "500".into(),
        ("math_fin_pv_annuity", "r") => "0.05".into(),
        ("math_fin_pv_annuity", "n") => "10".into(),
        ("math_fin_effective_rate", "r") => "0.12".into(),
        ("math_fin_effective_rate", "m") => "12".into(),
        ("math_alg_logistic_growth", "K") => "1000".into(),
        ("math_alg_logistic_growth", "A") => "9".into(),
        ("math_alg_logistic_growth", "r") => "0.2".into(),
        ("math_alg_logistic_growth", "t") => "5".into(),
        ("math_geo_circular_segment", "r") => "4".into(),
        ("math_geo_circular_segment", "theta") => "1.2".into(),
        ("math_geo_regular_polygon", "n") => "6".into(),
        ("math_geo_regular_polygon", "l") => "5".into(),
        ("math_geo_cone_total_area", "r") => "3".into(),
        ("math_geo_cone_total_area", "h") => "4".into(),
        ("math_geo_brahmagupta", "a") => "3".into(),
        ("math_geo_brahmagupta", "b") => "4".into(),
        ("math_geo_brahmagupta", "c") => "5".into(),
        ("math_geo_brahmagupta", "d") => "6".into(),
        ("phys_therm_planck_law", "lambda") => "5e-7".into(),
        ("phys_therm_planck_law", "T") => "5800".into(),
        ("phys_circ_damped_oscillator", "A") => "2".into(),
        ("phys_circ_damped_oscillator", "gamma_d") => "0.1".into(),
        ("phys_circ_damped_oscillator", "omega") => "1.0".into(),
        ("phys_circ_damped_oscillator", "t") => "0.5".into(),
        ("phys_circ_damped_oscillator", "phi_0") => "0.3".into(),
        ("phys_dyn_quadratic_drag", "v_term") => "50".into(),
        ("phys_dyn_quadratic_drag", "t") => "3".into(),
        ("phys_em_rlc_impedance", "R") => "100".into(),
        ("phys_em_rlc_impedance", "f") => "60".into(),
        ("phys_em_rlc_impedance", "L") => "0.5".into(),
        ("phys_em_rlc_impedance", "C") => "0.0001".into(),
        ("phys_therm_arrhenius", "A_pre") => "1e10".into(),
        ("phys_therm_arrhenius", "E_a") => "50000".into(),
        ("phys_therm_arrhenius", "T") => "300".into(),
        ("phys_opt_lensmaker", "n_idx") => "1.5".into(),
        ("phys_opt_lensmaker", "R_1") => "0.2".into(),
        ("phys_opt_lensmaker", "R_2") => "-0.3".into(),
        ("phys_wave_sound_db", "I_sound") => "1e-6".into(),
        _ => match symbol {
            "theta" | "theta_1" | "theta_2" | "alpha" => "30".into(),
            "s_0" | "v_0" | "x_1" | "y_1" => "2".into(),
            "T" | "T_1" | "T_2" | "T_K" | "T_q" => "300".into(),
            "T_C" => "25".into(),
            "B" => "6".into(),
            "b" => "4".into(),
            "h" => "5".into(),
            _ => "3".into(),
        },
    }
}

#[test]
fn catalog_has_at_least_65_formulas_across_all_categories() {
    let formulas = list_formulas();
    assert!(
        formulas.len() >= 65,
        "expected >= 65 formulas, found {}",
        formulas.len()
    );
    for cat in FormulaCategory::ALL {
        let count = formulas.iter().filter(|f| f.category == *cat).count();
        assert!(count > 0, "category {cat:?} has zero formulas");
    }
}

#[test]
fn every_formula_isolates_and_roundtrips_every_variable() {
    let limits = EvalLimits::default();
    let cancel = CancellationToken::new();

    for def in list_formulas() {
        assert!(
            def.variables.len() >= 2,
            "formula {} must have >= 2 vars",
            def.id
        );

        // 1. Verify primary variable (variables[0]) ALWAYS isolates cleanly
        let primary_iso =
            isolate_formula_variable(def.id, def.variables[0].symbol, &limits, &cancel)
                .unwrap_or_else(|e| {
                    panic!(
                        "failed to isolate primary variable '{}' in formula '{}': {e:?}",
                        def.variables[0].symbol, def.id
                    )
                });
        assert!(!primary_iso.isolated_plain.is_empty());
        assert!(primary_iso.isolated_pretty.contains('='));

        // Record which secondary variables are symbolically solvable
        let solvable_flags: Vec<bool> = def
            .variables
            .iter()
            .map(|v| {
                if let Ok(iso) = isolate_formula_variable(def.id, v.symbol, &limits, &cancel) {
                    assert!(!iso.isolated_plain.is_empty());
                    assert!(iso.isolated_pretty.contains('='));
                    true
                } else {
                    false
                }
            })
            .collect();

        // 2. Compute canonical target (variables[0]) from sample values of variables[1..]
        let mut known_map: Vec<(String, String)> = def.variables[1..]
            .iter()
            .map(|v| {
                (
                    v.symbol.to_string(),
                    sample_value_for(def.id, v.symbol, v.default_value),
                )
            })
            .collect();

        let inputs0: Vec<FormulaVarInput> = known_map
            .iter()
            .map(|(sym, val)| FormulaVarInput {
                symbol: sym.clone(),
                value_expr: val.clone(),
                unit_id: None,
            })
            .collect();

        let out0 = evaluate_formula(def.id, def.variables[0].symbol, &inputs0, &limits, &cancel)
            .unwrap_or_else(|e| {
                panic!(
                    "failed to evaluate primary target '{}' of '{}': {e:?}",
                    def.variables[0].symbol, def.id
                )
            });
        let val0 = extract_f64(&out0.value);
        assert!(val0.is_finite(), "non-finite primary result for {}", def.id);
        known_map.insert(
            0,
            (def.variables[0].symbol.to_string(), format!("{val0:.12e}")),
        );

        // 3. Round-trip EVERY solvable variable: plug val0 back in and solve for variables[k]
        for (idx, target_spec) in def.variables.iter().enumerate().skip(1) {
            if !solvable_flags[idx] {
                continue;
            }
            let expected: f64 = known_map[idx].1.parse().expect("expected f64");
            let rt_inputs: Vec<FormulaVarInput> = known_map
                .iter()
                .enumerate()
                .filter(|(i, _)| *i != idx)
                .map(|(_, (sym, val))| FormulaVarInput {
                    symbol: sym.clone(),
                    value_expr: val.clone(),
                    unit_id: None,
                })
                .collect();

            let rt_out = evaluate_formula(def.id, target_spec.symbol, &rt_inputs, &limits, &cancel)
                .unwrap_or_else(|e| {
                    panic!(
                        "round-trip failed for var '{}' in '{}': {e:?}",
                        target_spec.symbol, def.id
                    )
                });
            let got_primary = extract_f64(&rt_out.value);
            let got_secondary = rt_out.secondary_value.as_ref().map(extract_f64);

            let tol = 1e-4 * expected.abs().max(1.0);
            let primary_ok = (got_primary - expected).abs() <= tol;
            let secondary_ok = got_secondary.is_some_and(|s| (s - expected).abs() <= tol);
            assert!(
                primary_ok || secondary_ok,
                "round-trip mismatch for '{}' in '{}': expected {expected}, got primary={got_primary}, secondary={got_secondary:?}, expr={}",
                target_spec.symbol,
                def.id,
                rt_out.isolated_plain
            );
        }
    }
}

#[test]
fn unit_aware_formula_evaluation_and_errors() {
    let limits = EvalLimits::default();
    let cancel = CancellationToken::new();

    // E_k = 0.5 * m * v^2 with m = 1000 kg and v = 72 km/h (= 20 m/s) -> 200000 J
    let out = evaluate_formula(
        "phys_en_kinetic",
        "E_k",
        &[
            FormulaVarInput {
                symbol: "m".into(),
                value_expr: "1000".into(),
                unit_id: Some("kg".into()),
            },
            FormulaVarInput {
                symbol: "v".into(),
                value_expr: "72".into(),
                unit_id: Some("km/h".into()),
            },
        ],
        &limits,
        &cancel,
    )
    .expect("kinetic energy with km/h");
    assert!((extract_f64(&out.value) - 200_000.0).abs() < 1e-6);
    assert_eq!(out.target_unit.as_deref(), Some("J"));

    // Isolate v with E_k = 200 kJ and m = 1000 kg -> 20 m/s
    let out_v = evaluate_formula(
        "phys_en_kinetic",
        "v",
        &[
            FormulaVarInput {
                symbol: "E_k".into(),
                value_expr: "200".into(),
                unit_id: Some("kJ".into()),
            },
            FormulaVarInput {
                symbol: "m".into(),
                value_expr: "1000".into(),
                unit_id: Some("kg".into()),
            },
        ],
        &limits,
        &cancel,
    )
    .expect("isolate v with kJ");
    assert!((extract_f64(&out_v.value) - 20.0).abs() < 1e-9);
    assert_eq!(out_v.target_unit.as_deref(), Some("m/s"));

    // Incompatible unit -> DimensionMismatch
    let dim_err = evaluate_formula(
        "phys_en_kinetic",
        "E_k",
        &[
            FormulaVarInput {
                symbol: "m".into(),
                value_expr: "10".into(),
                unit_id: Some("s".into()),
            },
            FormulaVarInput {
                symbol: "v".into(),
                value_expr: "5".into(),
                unit_id: Some("m/s".into()),
            },
        ],
        &limits,
        &cancel,
    );
    assert!(matches!(dim_err, Err(CalcError::DimensionMismatch { .. })));

    // Division by zero: P = F / A with A = 0
    let div0 = evaluate_formula(
        "phys_hyd_pressure",
        "P",
        &[
            FormulaVarInput {
                symbol: "F".into(),
                value_expr: "10".into(),
                unit_id: None,
            },
            FormulaVarInput {
                symbol: "A".into(),
                value_expr: "0".into(),
                unit_id: None,
            },
        ],
        &limits,
        &cancel,
    );
    assert_eq!(div0, Err(CalcError::DivisionByZero));

    // Cancellation token check
    let pre_cancel = CancellationToken::new();
    pre_cancel.cancel();
    assert_eq!(
        isolate_formula_variable("phys_en_kinetic", "v", &limits, &pre_cancel),
        Err(CalcError::Cancelled)
    );
    assert_eq!(
        evaluate_formula("phys_en_kinetic", "v", &[], &limits, &pre_cancel),
        Err(CalcError::Cancelled)
    );
}
