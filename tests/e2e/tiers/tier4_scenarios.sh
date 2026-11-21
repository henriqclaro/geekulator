#!/usr/bin/env bash
# Tier 4 — Real-World Application Scenarios (8 end-to-end scenarios).

set -euo pipefail

E2E_TIER_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=../lib/common.sh
source "$E2E_TIER_DIR/../lib/common.sh"
# shellcheck source=../lib/cli_driver.sh
source "$E2E_TIER_DIR/../lib/cli_driver.sh"
# shellcheck source=../lib/rust_api_driver.sh
source "$E2E_TIER_DIR/../lib/rust_api_driver.sh"

STATIC_PY="$E2E_ROOT/lib/static_checks.py"

t4_01_scientific_repl_session() {
    local script=$':limits\n1.2e3 × 2(3.5 + 1.5) ÷ 4\n2^3^2 - 12\n0.1 + 0.2\n(1 / 6) * 6\n:quit\n'
    cli_assert_session "$script" 5000 \
        '128' \
        '(^|[^0-9.-])3000([^0-9.eE]|$)' \
        '(^|[^0-9.-])500([^0-9.eE]|$)' \
        '(^|[^0-9.-])0\.3([^0-9.eE]|$)' \
        '(^|[^0-9.-])1([^0-9.eE]|$)'
}

t4_02_live_typing_progression() {
    ensure_calc_cli_built || return 1
    local keys=("2" "2*" "2*(" "2*(3" "2*(3+" "2*(3+4" "2*(3+4*" "2*(3+4*(5+6" "2*(3+4*(5+6)" "2*(3+4*(5+6))")
    local script=""
    if [[ "$E2E_CLI_PREVIEW_STYLE" == "toggle" ]]; then
        script+=$':preview\n'
        local k
        for k in "${keys[@]}"; do
            script+="$k"$'\n'
        done
        script+=$':preview\n'
    else
        local k
        for k in "${keys[@]}"; do
            script+=":preview $k"$'\n'
        done
    fi
    script+=$'2*(3+4*(5+6))\n:quit\n'

    cli_assert_session "$script" 5000 \
        '(^|[^0-9.-])2([^0-9.eE]|$)' \
        'Syntax|TrailingOperator|UnexpectedEof|syntax|trailing|eof' \
        '(^|[^0-9.-])6([^0-9.eE]|$)' \
        '(^|[^0-9.-])14([^0-9.eE]|$)' \
        '(^|[^0-9.-])94([^0-9.eE]|$)' \
        '(^|[^0-9.-])94([^0-9.eE]|$)' \
        '(^|[^0-9.-])94([^0-9.eE]|$)'
}

t4_03_adversarial_bomb_recovery() {
    local nested_150
    nested_150="$(python3 -c 'print("("*150 + "1" + ")"*150)')"
    local script
    script=$'9^(9^9)\n'"${nested_150}"$'\n(2^9000)*(2^9000)\n5/(0.1+0.2-0.3)\n1..2\n(-2)^0.5\n(2+3\n(0.1+0.2)*10\n:quit\n'

    cli_assert_session "$script" 2000 \
        'ResourceLimitExceeded|ExponentTooLarge|resource_?limit|exponent_?too_?large' \
        'ResourceLimitExceeded|AstDepth|resource_?limit|ast_?depth' \
        'ResourceLimitExceeded|OperandTooLarge|resource_?limit|operand_?too_?large' \
        'DivisionByZero|division_?by_?zero' \
        'Syntax|InvalidNumber|invalid_?number|syntax' \
        'IndeterminateOrNonReal|indeterminate|non_?real' \
        'Syntax|UnclosedParenthesis|unclosed' \
        '(^|[^0-9.-])3([^0-9.eE]|$)'
}

t4_04_financial_precision_workflow() {
    local script=$'1000.00 * (1 + 0.05)^3 - 1000\n(19.99 + 0.01) * 3\n(0.1 + 0.2) * 100\n(100 / 3) * 3\n:quit\n'
    cli_assert_session "$script" 5000 \
        '(^|[^0-9.-])157\.625([^0-9.eE]|$)' \
        '(^|[^0-9.-])60([^0-9.eE]|$)' \
        '(^|[^0-9.-])30([^0-9.eE]|$)' \
        '(^|[^0-9.-])100([^0-9.eE]|$)' || return 1
    run_rust_contract_test t4_04_financial_precision_ffi
}

t4_06_full_tracer_bullet_pipeline() {
    local manifest="$E2E_REPO_ROOT/calc-core/Cargo.toml"
    local log="$E2E_TMPDIR/t4_06_pipeline.log"
    [[ -f "$manifest" ]] || { e2e_diag "Missing $manifest"; return 1; }

    run_with_timeout 300 10 cargo test --manifest-path "$manifest" --workspace >"$log" 2>&1 || {
        e2e_diag "cargo test --workspace failed"
        return 1
    }
    run_with_timeout 300 10 cargo clippy --manifest-path "$manifest" --workspace --all-targets -- -D warnings >>"$log" 2>&1 || {
        e2e_diag "cargo clippy failed"
        return 1
    }
    run_with_timeout 60 5 cargo fmt --manifest-path "$manifest" --all -- --check >>"$log" 2>&1 || {
        e2e_diag "cargo fmt --check failed"
        return 1
    }

    ensure_native_built || return 1
    python3 "$STATIC_PY" verify-elf --file "$E2E_REPO_ROOT/android/app/src/main/jniLibs/arm64-v8a/libcalc_ffi.so" --arch arm64 --check-symbols || return 1
    python3 "$STATIC_PY" verify-elf --file "$E2E_REPO_ROOT/android/app/src/main/jniLibs/x86_64/libcalc_ffi.so" --arch x86_64 --check-symbols || return 1
    python3 "$STATIC_PY" verify-calc-ffi-kt --repo "$E2E_REPO_ROOT" --strict-integrity || return 1

    ensure_android_assembled || return 1
    python3 "$STATIC_PY" verify-apk --apk "$E2E_REPO_ROOT/android/app/build/outputs/apk/debug/app-debug.apk" --check-excluded-abis --check-jna || return 1

    ensure_android_tests_ran || return 1
    python3 "$STATIC_PY" junit-xml --dir "$E2E_REPO_ROOT/android/app/build/test-results/testDebugUnitTest" --min-tests 1 || return 1

    ensure_android_lint_ran || return 1
    python3 "$STATIC_PY" lint-xml --file "$E2E_REPO_ROOT/android/app/build/reports/lint-results-debug.xml"
}

t4_07_android_mvvm_localized_flow() {
    ensure_android_tests_ran || return 1
    python3 "$STATIC_PY" junit-xml --dir "$E2E_REPO_ROOT/android/app/build/test-results/testDebugUnitTest" --pattern "*CalculatorViewModelTest*" --min-tests 1 || return 1
    python3 "$STATIC_PY" junit-xml --dir "$E2E_REPO_ROOT/android/app/build/test-results/testDebugUnitTest" --pattern "*CalcErrorMapperTest*" --min-tests 1 || return 1
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode viewmodel-contract || return 1
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode error-mapper --check-subkinds || return 1
    python3 "$STATIC_PY" strings-parity --repo "$E2E_REPO_ROOT" --mode keys || return 1
    python3 "$STATIC_PY" strings-parity --repo "$E2E_REPO_ROOT" --mode formats
}

# Architectural & temp-artifact hygiene audit (safe to run pre-commit during M3 Phase 1).
# Post-commit full DoD clean working tree enforcement is available via:
#   static_checks.py git-hygiene --repo "$E2E_REPO_ROOT" --check-commits --require-clean-tree
t4_08_dod_architectural_hygiene_audit() {
    python3 "$STATIC_PY" check-gitignore --repo "$E2E_REPO_ROOT" || return 1
    python3 "$STATIC_PY" check-math-kernel-isolation --repo "$E2E_REPO_ROOT" || return 1
    python3 "$STATIC_PY" rust-error-prose --repo "$E2E_REPO_ROOT" || return 1
    python3 "$STATIC_PY" rust-ffi-boundary --repo "$E2E_REPO_ROOT" || return 1
    python3 "$STATIC_PY" rust-no-debug-logs --repo "$E2E_REPO_ROOT" || return 1
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode math-free || return 1
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode ffi-isolation || return 1
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode composable-purity || return 1
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode strings-and-colors || return 1
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode no-debug-logs || return 1
    python3 "$STATIC_PY" git-hygiene --repo "$E2E_REPO_ROOT" --check-commits
}

run_tier4() {
    e2e_log "=== Tier 4: Real-World Application Scenarios (8 scenarios) ==="

    run_case "T4-01" "Interactive Scientific Engineering REPL Session (calc-cli)" t4_01_scientific_repl_session
    run_case "T4-02" "Live-Typing Keystroke Progression & Commit (calc-cli :preview)" t4_02_live_typing_progression
    run_case "T4-03" "Adversarial Bomb & Recovery REPL Stress Session (<2s)" t4_03_adversarial_bomb_recovery
    run_case "T4-04" "Financial Precision & Decimal Exactness Workflow (CLI + FFI)" t4_04_financial_precision_workflow
    run_case "T4-05" "Concurrent FFI Preview Burst & Commit Lifecycle (calc-ffi)" run_rust_contract_test t4_05_concurrent_ffi_preview_burst_and_commit
    run_case "T4-06" "Full Tracer-Bullet Build & Verification Pipeline" t4_06_full_tracer_bullet_pipeline
    run_case "T4-07" "Android MVVM Typing, Cancellation & Localized Error Flow" t4_07_android_mvvm_localized_flow
    run_case "T4-08" "Phase 0 DoD Architectural & Repository Hygiene Audit" t4_08_dod_architectural_hygiene_audit
}

if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
    run_tier4
    e2e_print_summary
    [[ "$E2E_FAIL" -eq 0 ]]
fi
