#!/usr/bin/env bash
# Tier 3 — Cross-Feature Combinations (16 pairwise/multi-feature opaque-box tests).

set -euo pipefail

E2E_TIER_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=../lib/common.sh
source "$E2E_TIER_DIR/../lib/common.sh"
# shellcheck source=../lib/cli_driver.sh
source "$E2E_TIER_DIR/../lib/cli_driver.sh"
# shellcheck source=../lib/rust_api_driver.sh
source "$E2E_TIER_DIR/../lib/rust_api_driver.sh"

STATIC_PY="$E2E_ROOT/lib/static_checks.py"

t3_10_preview_parity_ffi_and_cli() {
    run_rust_contract_test t3_10_ffi_preview_parity || return 1
    cli_assert_preview "2(3+4" '(^|[^0-9.-])14([^0-9.eE]|$)' || return 1
    cli_assert_error "2(3+4" 'Syntax|UnclosedParenthesis|unclosed'
}

t3_11_full_error_taxonomy_alignment() {
    python3 "$STATIC_PY" rust-error-prose --repo "$E2E_REPO_ROOT" || return 1
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode error-mapper --check-subkinds || return 1
    python3 "$STATIC_PY" strings-parity --repo "$E2E_REPO_ROOT" --mode keys || return 1
    python3 "$STATIC_PY" strings-parity --repo "$E2E_REPO_ROOT" --mode formats || return 1
    ensure_android_tests_ran || return 1
    python3 "$STATIC_PY" junit-xml --dir "$E2E_REPO_ROOT/android/app/build/test-results/testDebugUnitTest" --pattern "*CalcErrorMapperTest*" --min-tests 1
}

t3_12_native_script_to_apk_pipeline() {
    ensure_native_built || return 1
    ensure_android_assembled || return 1
    python3 "$STATIC_PY" verify-calc-ffi-kt --repo "$E2E_REPO_ROOT" --strict-integrity || return 1
    python3 "$STATIC_PY" verify-apk --apk "$E2E_REPO_ROOT/android/app/build/outputs/apk/debug/app-debug.apk" --check-excluded-abis --check-jna
}

t3_13_lint_i18n_enforcement() {
    python3 "$STATIC_PY" strings-parity --repo "$E2E_REPO_ROOT" --mode keys || return 1
    python3 "$STATIC_PY" strings-parity --repo "$E2E_REPO_ROOT" --mode formats || return 1
    ensure_android_lint_ran || return 1
    python3 "$STATIC_PY" lint-xml --file "$E2E_REPO_ROOT/android/app/build/reports/lint-results-debug.xml"
}

t3_14_viewmodel_error_recovery_flow() {
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode viewmodel-contract || return 1
    ensure_android_tests_ran || return 1
    python3 "$STATIC_PY" junit-xml --dir "$E2E_REPO_ROOT/android/app/build/test-results/testDebugUnitTest" --pattern "*CalculatorViewModelTest*" --min-tests 1
}

t3_15_two_way_architectural_firewall() {
    python3 "$STATIC_PY" check-math-kernel-isolation --repo "$E2E_REPO_ROOT" || return 1
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode math-free || return 1
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode ffi-isolation || return 1
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode composable-purity
}

run_tier3() {
    e2e_log "=== Tier 3: Cross-Feature Combinations (16 tests) ==="

    run_case "T3-01" "F2+F4 Exact decimal + implicit mult + right-assoc power + unary (-1.4)" \
        cli_assert_value "0.5 * -2^2 + 2(0.1+0.2)" '(^|[^0-9])-1\.4([^0-9.eE]|$)'
    run_case "T3-02" "F2+F4 Rational exactness + chained parens + implicit mult (1.5)" \
        cli_assert_value "(1/3)(6(0.5+0.25))" '(^|[^0-9.-])1\.5([^0-9.eE]|$)' '1\.4999+'
    run_case "T3-03" "F3+F4 Scientific notation + Unicode operators + implicit mult (100)" \
        cli_assert_value "1.5e2 × 2(3 − 1) ÷ 6" '(^|[^0-9.-])100([^0-9.eE]|$)'
    run_case "T3-04" "F2+F3+F5+F8 Exact-zero detection on decimal subtraction (5/(0.1+0.2-0.3))" \
        cli_assert_error "5 / (0.1 + 0.2 - 0.3)" 'DivisionByZero|division_?by_?zero' '\binf\b|Infinity'
    run_case "T3-05" "F3+F4+F8 LivePreview vs Strict + span diagnostics" \
        run_rust_contract_test t3_05_preview_vs_strict_and_spans
    run_case "T3-06" "F5+F10 Error recovery inside single calc-cli session (<2s)" \
        cli_assert_session $'9^(9^9)\n1/0\n0.1+0.2\n:quit\n' 2000 'ResourceLimitExceeded|ExponentTooLarge|resource_?limit' 'DivisionByZero|division_?by_?zero' '(^|[^0-9.-])0\.3([^0-9.eE]|$)'
    run_case "T3-07" "F5+F9 Resource limits across calc-ffi" \
        run_rust_contract_test t3_07_resource_limits_across_ffi
    run_case "T3-08" "F6+F5+F9 CancelHandle + CalcEngine recovery across FFI" \
        run_rust_contract_test t3_08_cancel_handle_and_engine_recovery
    run_case "T3-09" "F7+F9 EvalValue::Scalar rational metadata across FFI" \
        run_rust_contract_test t3_09_scalar_rational_metadata_across_ffi
    run_case "T3-10" "F4+F9+F10 Preview parity between FFI and CLI" \
        t3_10_preview_parity_ffi_and_cli
    run_case "T3-11" "F8+F9+F13 Full error taxonomy alignment end-to-end" \
        t3_11_full_error_taxonomy_alignment
    run_case "T3-12" "F11+F9+F12 Native build script -> APK packaging pipeline" \
        t3_12_native_script_to_apk_pipeline
    run_case "T3-13" "F12+F13 Gradle lint i18n enforcement" \
        t3_13_lint_i18n_enforcement
    run_case "T3-14" "F13+F14 CalculatorViewModel error-then-recovery flow" \
        t3_14_viewmodel_error_recovery_flow
    run_case "T3-15" "F1+F14 Two-way architectural firewall (Rust <-> Kotlin)" \
        t3_15_two_way_architectural_firewall
    run_case "T3-16" "F1+F11+F12 Full Rust + script + Android clean-tree check" \
        python3 "$STATIC_PY" git-hygiene --repo "$E2E_REPO_ROOT"
}

if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
    run_tier3
    e2e_print_summary
    [[ "$E2E_FAIL" -eq 0 ]]
fi
