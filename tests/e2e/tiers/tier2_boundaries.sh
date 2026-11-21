#!/usr/bin/env bash
# Tier 2 — Boundary & Corner Cases (72 opaque-box tests across F1..F14).

set -euo pipefail

E2E_TIER_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=../lib/common.sh
source "$E2E_TIER_DIR/../lib/common.sh"
# shellcheck source=../lib/cli_driver.sh
source "$E2E_TIER_DIR/../lib/cli_driver.sh"
# shellcheck source=../lib/rust_api_driver.sh
source "$E2E_TIER_DIR/../lib/rust_api_driver.sh"

STATIC_PY="$E2E_ROOT/lib/static_checks.py"

# --- F1 helpers ---
t2_f1_01_release_build() {
    local manifest="$E2E_REPO_ROOT/calc-core/Cargo.toml"
    local log="$E2E_TMPDIR/t2_f1_01_release.log"
    run_with_timeout 300 10 cargo build --manifest-path "$manifest" --workspace --release >"$log" 2>&1 || {
        e2e_diag "cargo build --workspace --release failed: $(tail -n 10 "$log" | tr '\n' ' ')"
        return 1
    }
}

t2_f1_02_math_kernel_standalone_test() {
    local manifest="$E2E_REPO_ROOT/calc-core/Cargo.toml"
    local log="$E2E_TMPDIR/t2_f1_02_mk.log"
    run_with_timeout 300 10 cargo test --manifest-path "$manifest" -p math-kernel >"$log" 2>&1 || {
        e2e_diag "cargo test -p math-kernel failed"
        return 1
    }
    grep -qE '[1-9][0-9]* passed' "$log" || {
        e2e_diag "cargo test -p math-kernel ran 0 tests"
        return 1
    }
}

t2_f1_03_ffi_bindgen_cli_clippy() {
    local manifest="$E2E_REPO_ROOT/calc-core/Cargo.toml"
    local log="$E2E_TMPDIR/t2_f1_03_bindgen_clippy.log"
    run_with_timeout 300 10 cargo clippy --manifest-path "$manifest" -p calc-ffi --features bindgen-cli --all-targets -- -D warnings >"$log" 2>&1 || {
        e2e_diag "cargo clippy -p calc-ffi --features bindgen-cli failed: $(tail -n 10 "$log" | tr '\n' ' ')"
        return 1
    }
}

t2_f1_04_workspace_clean_git_status() {
    local manifest="$E2E_REPO_ROOT/calc-core/Cargo.toml"
    run_with_timeout 300 10 cargo test --manifest-path "$manifest" --workspace >/dev/null 2>&1 || {
        e2e_diag "cargo test --workspace failed"
        return 1
    }
    python3 "$STATIC_PY" git-hygiene --repo "$E2E_REPO_ROOT"
}

t2_f1_05_feature_isolation() {
    local manifest="$E2E_REPO_ROOT/calc-core/Cargo.toml"
    local tree_file="$E2E_TMPDIR/t2_f1_05_tree.txt"
    run_with_timeout 60 5 cargo tree --manifest-path "$manifest" -p math-kernel -e features >"$tree_file" 2>/dev/null || {
        e2e_diag "cargo tree -p math-kernel -e features failed"
        return 1
    }
    python3 "$STATIC_PY" check-math-kernel-isolation --repo "$E2E_REPO_ROOT" --tree-file "$tree_file"
}

# --- F2..F5, F10 CLI helpers ---
t2_f2_01_zero_and_scale() {
    cli_assert_value "0.000 + (-0.0)" '(^|[^0-9.-])0([^0-9.eE]|$)' '(^|[^0-9])-0' &&
    cli_assert_value "1e-10 * 1e10" '(^|[^0-9.-])1([^0-9.eE]|$)'
}

t2_f2_02_repeating_rational() {
    cli_assert_value "(1/7) * 7" '(^|[^0-9.-])1([^0-9.eE]|$)' '0\.9999+' &&
    cli_assert_value "(2/3) + (1/3)" '(^|[^0-9.-])1([^0-9.eE]|$)' '0\.9999+'
}

t2_f2_03_negative_exp_and_base() {
    cli_assert_value "2^-3" '(^|[^0-9.-])0\.125([^0-9.eE]|$)' &&
    cli_assert_value "(-2)^3" '(^|[^0-9])-8([^0-9.eE]|$)' &&
    cli_assert_value "(-2)^4" '(^|[^0-9.-])16([^0-9.eE]|$)'
}

t2_f2_04_fractional_exponent() {
    cli_assert_value "4^0.5" '(^|[^0-9.-])2([^0-9.eE]|$)' &&
    cli_assert_value "2^0.5" '(^|[^0-9.-])1\.41421356237[0-9]*([^0-9.eE]|$)'
}

t2_f2_05_zero_boundaries() {
    cli_assert_value "5^0" '(^|[^0-9.-])1([^0-9.eE]|$)' &&
    cli_assert_value "0^5" '(^|[^0-9.-])0([^0-9.eE]|$)' &&
    cli_run_stdin $'0^0\n' 5 && [[ "$E2E_CLI_LAST_RC" != "124" && "$E2E_CLI_LAST_RC" != "101" && "$E2E_CLI_LAST_RC" -lt 128 ]] &&
    e2e_check_panic_markers "$E2E_CLI_LAST_COMBINED" &&
    cli_assert_error "0^-1" 'DivisionByZero|IndeterminateOrNonReal|division_?by_?zero|indeterminate' '\binf\b|Infinity'
}

t2_f3_03_chained_unary() {
    cli_assert_value "--5" '(^|[^0-9.-])5([^0-9.eE]|$)' &&
    cli_assert_value "2 * -3" '(^|[^0-9])-6([^0-9.eE]|$)' &&
    cli_assert_value "2^-2" '(^|[^0-9.-])0\.25([^0-9.eE]|$)'
}

t2_f4_01_unary_vs_power() {
    cli_assert_value "-2^2" '(^|[^0-9])-4([^0-9.eE]|$)' &&
    cli_assert_value "(-2)^2" '(^|[^0-9.-])4([^0-9.eE]|$)' &&
    cli_assert_value "-2^3" '(^|[^0-9])-8([^0-9.eE]|$)'
}

t2_f4_03_extra_closing_paren() {
    cli_assert_error "(2+3))" 'Syntax|UnexpectedClosingParenthesis|unexpected_?closing|parenthes' &&
    cli_assert_preview_error "2+3)" 'Syntax|UnexpectedClosingParenthesis|unexpected_?closing|parenthes'
}

t2_f4_04_trailing_operator() {
    cli_assert_error "2+" 'Syntax|TrailingOperator|UnexpectedEof|trailing|eof' &&
    cli_assert_error "3*" 'Syntax|TrailingOperator|UnexpectedEof|trailing|eof' &&
    cli_assert_preview_error "4^" 'Syntax|TrailingOperator|UnexpectedEof|trailing|eof'
}

t2_f4_05_empty_parens() {
    cli_assert_error "()" 'Syntax|UnexpectedToken|UnexpectedClosingParenthesis|syntax|invalid' &&
    cli_assert_error "2()" 'Syntax|UnexpectedToken|UnexpectedClosingParenthesis|syntax|invalid'
}

t2_f4_06_implicit_mult_power_unary() {
    cli_assert_value "2(3)^2" '(^|[^0-9.-])18([^0-9.eE]|$)' &&
    cli_assert_value "-(2)(3)" '(^|[^0-9])-6([^0-9.eE]|$)' &&
    cli_assert_value "2(3+4)(5+6)" '(^|[^0-9.-])154([^0-9.eE]|$)'
}

t2_f5_06_nonreal_fraction_pow() {
    cli_assert_error "(-2)^0.5" 'IndeterminateOrNonReal|indeterminate|non_?real' '\bNaN\b' &&
    cli_assert_error "(-4)^(1/2)" 'IndeterminateOrNonReal|indeterminate|non_?real' '\bNaN\b'
}

t2_f10_01_blank_lines() {
    cli_assert_session $'\n   \n2+2\n:quit\n' 5000 '(^|[^0-9.-])4([^0-9.eE]|$)'
}

t2_f10_02_preview_edge_lines() {
    cli_assert_session $':preview \n:preview 2+\n2+3\n:quit\n' 5000 '(^|[^0-9.-])5([^0-9.eE]|$)'
}

t2_f10_03_unknown_colon_cmd() {
    cli_assert_session $':doesnotexist\n1+1\n:quit\n' 5000 '(^|[^0-9.-])2([^0-9.eE]|$)'
}

t2_f10_04_zero_byte_eof() {
    ensure_calc_cli_built || return 1
    cli_run_stdin "" 5 || return 1
    [[ "$E2E_CLI_LAST_RC" == "0" ]] || { e2e_diag "expected exit 0 on empty EOF, got $E2E_CLI_LAST_RC"; return 1; }
    e2e_check_panic_markers "$E2E_CLI_LAST_COMBINED"
}

t2_f10_05_oversized_line() {
    local big_line
    big_line="$(python3 -c '
def tree(d):
    if d == 0: return "1"
    h = tree(d - 1)
    return f"({h}+{h})"
print(tree(14))
')"
    cli_assert_error "$big_line" 'ResourceLimitExceeded|StepBudget|resource_?limit|step_?budget' '' 2000
}

# --- F11..F14 helpers ---
t2_f11_01_idempotent_build_script() {
    run_native_build_script 0 || return 1
    run_native_build_script 0 || return 1
    python3 "$STATIC_PY" verify-elf --file "$E2E_REPO_ROOT/android/app/src/main/jniLibs/arm64-v8a/libcalc_ffi.so" --arch arm64 &&
    python3 "$STATIC_PY" verify-calc-ffi-kt --repo "$E2E_REPO_ROOT"
}

t2_f11_02_bionic_deps() {
    ensure_native_built || return 1
    python3 "$STATIC_PY" verify-elf --file "$E2E_REPO_ROOT/android/app/src/main/jniLibs/arm64-v8a/libcalc_ffi.so" --arch arm64 --check-bionic
}

t2_f11_04_invalid_ndk_fails() {
    local script="$E2E_REPO_ROOT/scripts/build-rust-android.sh"
    [[ -x "$script" ]] || { e2e_diag "Missing $script"; return 1; }
    local log="$E2E_TMPDIR/t2_f11_04_bad_ndk.log"
    if (cd "$E2E_REPO_ROOT" && ANDROID_NDK_HOME="/nonexistent/ndk" ANDROID_NDK_ROOT="/nonexistent/ndk" run_with_timeout 60 5 bash "$script") >"$log" 2>&1; then
        e2e_diag "build-rust-android.sh unexpectedly succeeded with invalid ANDROID_NDK_HOME"
        return 1
    fi
    return 0
}

t2_f11_05_no_stray_native_artifacts() {
    ensure_native_built || return 1
    local stray
    stray="$(find "$E2E_REPO_ROOT" -maxdepth 4 \( -name '*.udl' -o -name '*.tmp' \) 2>/dev/null || true)"
    if [[ -n "$stray" ]]; then
        e2e_diag "Stray .udl/.tmp files found: $stray"
        return 1
    fi
}

t2_f12_02_excluded_abis() {
    ensure_android_assembled || return 1
    python3 "$STATIC_PY" verify-apk --apk "$E2E_REPO_ROOT/android/app/build/outputs/apk/debug/app-debug.apk" --check-excluded-abis
}

t2_f12_03_jna_and_ffi_packaged() {
    ensure_android_assembled || return 1
    python3 "$STATIC_PY" verify-apk --apk "$E2E_REPO_ROOT/android/app/build/outputs/apk/debug/app-debug.apk" --check-jna
}

t2_f12_04_material3_version() {
    local gradle_dir="$E2E_REPO_ROOT/android"
    [[ -x "$gradle_dir/gradlew" ]] || { e2e_diag "Missing $gradle_dir/gradlew"; return 1; }
    local log="$E2E_TMPDIR/t2_f12_04_deps.log"
    (cd "$gradle_dir" && run_with_timeout 300 10 ./gradlew :app:dependencies --configuration debugRuntimeClasspath --console=plain) >"$log" 2>&1 || {
        e2e_diag "gradlew :app:dependencies failed"
        return 1
    }
    if ! grep -qE 'androidx\.compose\.material3:material3:1\.5\.0' "$log"; then
        e2e_diag "Resolved debugRuntimeClasspath does not include material3:1.5.0*"
        return 1
    fi
}

t2_f12_05_proguard_readiness() {
    local pg="$E2E_REPO_ROOT/android/app/proguard-rules.pro"
    local bg="$E2E_REPO_ROOT/android/app/build.gradle.kts"
    [[ -f "$pg" && -f "$bg" ]] || { e2e_diag "Missing proguard-rules.pro or app/build.gradle.kts"; return 1; }
    if grep -qE 'isMinifyEnabled\s*=\s*true' "$bg"; then
        grep -q 'com\.sun\.jna' "$pg" && grep -q 'com\.geekulator\.app\.ffi' "$pg" || {
            e2e_diag "isMinifyEnabled = true without JNA/FFI keep rules in proguard-rules.pro"
            return 1
        }
    fi
}

t2_f13_check_mapper_and_junit() {
    local required_token="$1"
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode error-mapper --check-subkinds || return 1
    local mapper
    mapper="$(find "$E2E_REPO_ROOT/android/app/src/main/java" -name 'CalcErrorMapper.kt' | head -n 1 || true)"
    [[ -n "$mapper" ]] || { e2e_diag "CalcErrorMapper.kt not found"; return 1; }
    grep -qE "$required_token" "$mapper" || { e2e_diag "CalcErrorMapper.kt missing token /$required_token/"; return 1; }
    ensure_android_tests_ran || return 1
    python3 "$STATIC_PY" junit-xml --dir "$E2E_REPO_ROOT/android/app/build/test-results/testDebugUnitTest" --pattern "*CalcErrorMapperTest*" --min-tests 1
}

t2_f14_check_vm_and_junit() {
    local required_pattern="$1"
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode viewmodel-contract || return 1
    local vm_file vm_test_file
    vm_file="$(find "$E2E_REPO_ROOT/android/app/src/main/java" -name 'CalculatorViewModel.kt' | head -n 1 || true)"
    vm_test_file="$(find "$E2E_REPO_ROOT/android/app/src/test/java" -name 'CalculatorViewModelTest.kt' 2>/dev/null | head -n 1 || true)"
    [[ -n "$vm_file" && -n "$vm_test_file" ]] || { e2e_diag "Missing CalculatorViewModel.kt or CalculatorViewModelTest.kt"; return 1; }
    local combined
    combined="$(cat "$vm_file" "$vm_test_file")"
    if ! printf '%s' "$combined" | grep -qiE "$required_pattern"; then
        e2e_diag "ViewModel / ViewModelTest missing expected contract /$required_pattern/"
        return 1
    fi
    ensure_android_tests_ran || return 1
    python3 "$STATIC_PY" junit-xml --dir "$E2E_REPO_ROOT/android/app/build/test-results/testDebugUnitTest" --pattern "*CalculatorViewModelTest*" --min-tests 1
}

run_tier2() {
    e2e_log "=== Tier 2: Boundary & Corner Cases (72 tests across F1..F14) ==="

    # F1 (5)
    run_case "T2-F1-01" "Release profile workspace build" t2_f1_01_release_build
    run_case "T2-F1-02" "math-kernel standalone test build" t2_f1_02_math_kernel_standalone_test
    run_case "T2-F1-03" "calc-ffi bindgen-cli feature clippy clean" t2_f1_03_ffi_bindgen_cli_clippy
    run_case "T2-F1-04" "Workspace test leaves clean git status" t2_f1_04_workspace_clean_git_status
    run_case "T2-F1-05" "math-kernel feature tree isolation" t2_f1_05_feature_isolation

    # F2 (5)
    run_case "T2-F2-01" "Zero normalization & scientific scale cancellation" t2_f2_01_zero_and_scale
    run_case "T2-F2-02" "Repeating rational exactness ((1/7)*7, (2/3)+(1/3))" t2_f2_02_repeating_rational
    run_case "T2-F2-03" "Negative exponents & negative bases" t2_f2_03_negative_exp_and_base
    run_case "T2-F2-04" "Fractional exponent DBig fallback (4^0.5, 2^0.5)" t2_f2_04_fractional_exponent
    run_case "T2-F2-05" "Zero base / zero exponent boundaries" t2_f2_05_zero_boundaries

    # F3 (5)
    run_case "T2-F3-01" "Empty & whitespace-only inputs" run_rust_contract_test t2_f3_01_empty_and_whitespace_inputs
    run_case "T2-F3-02" "Malformed numeric literals" run_rust_contract_test t2_f3_02_malformed_numeric_literals
    run_case "T2-F3-03" "Chained unary signs & signed RHS" t2_f3_03_chained_unary
    run_case "T2-F3-04" "Dense packed scientific + operators" cli_assert_value "1e-5+2.5E+2*(3-1)" '(^|[^0-9.-])500\.00001([^0-9.eE]|$)'
    run_case "T2-F3-05" "Multi-byte UTF-8 / unsupported chars" run_rust_contract_test t2_f3_05_multibyte_utf8_and_unsupported

    # F4 (6)
    run_case "T2-F4-01" "Unary negation vs power binding (-2^2 == -4)" t2_f4_01_unary_vs_power
    run_case "T2-F4-02" "Strict mode rejects unclosed parens" cli_assert_error "(2+3" 'Syntax|UnclosedParenthesis|unclosed'
    run_case "T2-F4-03" "Extra closing paren rejected in both modes" t2_f4_03_extra_closing_paren
    run_case "T2-F4-04" "Trailing binary operator rejected in both modes" t2_f4_04_trailing_operator
    run_case "T2-F4-05" "Empty parentheses rejected cleanly" t2_f4_05_empty_parens
    run_case "T2-F4-06" "Implicit mult + exponent + unary combinations" t2_f4_06_implicit_mult_power_unary

    # F5 (6)
    run_case "T2-F5-01" "Exact max_ast_depth = 128 boundary" run_rust_contract_test t2_f5_01_ast_depth_boundary
    run_case "T2-F5-02" "Exact max_exponent_abs = 10_000 boundary" run_rust_contract_test t2_f5_02_exponent_upper_boundary
    run_case "T2-F5-03" "Negative exponent magnitude bound (2^-10001)" cli_assert_error "2^-10001" 'ResourceLimitExceeded|ExponentTooLarge|resource_?limit|exponent_?too_?large' '' 2000
    run_case "T2-F5-04" "Exact max_operand_bits = 16_384 boundary" run_rust_contract_test t2_f5_04_operand_bits_boundary
    run_case "T2-F5-05" "Step budget boundary (max_steps = 10_000)" run_rust_contract_test t2_f5_05_step_budget_boundary
    run_case "T2-F5-06" "Non-real negative base fractional power" t2_f5_06_nonreal_fraction_pow

    # F6 (5)
    run_case "T2-F6-01" "Idempotent cancel() calls" run_rust_contract_test t2_f6_01_idempotent_cancel_calls
    run_case "T2-F6-02" "Cancellation checked on large input" run_rust_contract_test t2_f6_02_cancellation_large_input
    run_case "T2-F6-03" "Post-completion cancel does not corrupt session" run_rust_contract_test t2_f6_03_post_completion_cancel_no_corrupt
    run_case "T2-F6-04" "Token isolation between independent tokens" run_rust_contract_test t2_f6_04_token_isolation
    run_case "T2-F6-05" "Pre-cancelled token on erroneous expression" run_rust_contract_test t2_f6_05_precancelled_erroneous_expression

    # F7 (5)
    run_case "T2-F7-01" "Trailing fractional zeros trimmed" run_rust_contract_test t2_f7_01_trailing_zeros_trimmed
    run_case "T2-F7-02" "Negative zero normalized to 0" run_rust_contract_test t2_f7_02_negative_zero_normalized
    run_case "T2-F7-03" "Small exact decimal precision preserved" run_rust_contract_test t2_f7_03_small_exact_decimal_precision
    run_case "T2-F7-04" "Failed commit preserves healthy session" run_rust_contract_test t2_f7_04_failed_commit_preserves_session
    run_case "T2-F7-05" "ExtensionDomain modularity" run_rust_contract_test t2_f7_05_extension_domain_modularity

    # F8 (5)
    run_case "T2-F8-01" "Accurate span bounds on multi-char error" run_rust_contract_test t2_f8_01_accurate_span_bounds
    run_case "T2-F8-02" "Span bounds on EOF / trailing operator" run_rust_contract_test t2_f8_02_span_bounds_eof_trailing_op
    run_case "T2-F8-03" "CalcError Display free of English prose" run_rust_contract_test t2_f8_03_display_free_of_english_prose
    run_case "T2-F8-04" "Structural PartialEq discrimination" run_rust_contract_test t2_f8_04_structural_partial_eq_discrimination
    run_case "T2-F8-05" "Lossless CalcError -> FfiCalcError mapping" run_rust_contract_test t2_f8_05_lossless_calc_error_to_ffi_mapping

    # F9 (5)
    run_case "T2-F9-01" "Empty & whitespace preview/commit via FFI" run_rust_contract_test t2_f9_01_ffi_empty_and_whitespace
    run_case "T2-F9-02" "Preview vs commit divergence across FFI" run_rust_contract_test t2_f9_02_ffi_preview_vs_commit_divergence
    run_case "T2-F9-03" "9^(9^9) across FFI latency bound (<500ms)" run_rust_contract_test t2_f9_03_ffi_nine_tower_latency_bound
    run_case "T2-F9-04" "Multi-threaded CalcEngine safety (8 threads)" run_rust_contract_test t2_f9_04_ffi_multithreaded_safety
    run_case "T2-F9-05" "Large valid output across FFI (2^10000)" run_rust_contract_test t2_f9_05_ffi_large_valid_output

    # F10 (5)
    run_case "T2-F10-01" "REPL blank lines do not exit" t2_f10_01_blank_lines
    run_case "T2-F10-02" "REPL :preview with empty/trailing op" t2_f10_02_preview_edge_lines
    run_case "T2-F10-03" "REPL unknown colon command stays alive" t2_f10_03_unknown_colon_cmd
    run_case "T2-F10-04" "REPL zero-byte EOF exits cleanly" t2_f10_04_zero_byte_eof
    run_case "T2-F10-05" "REPL oversized single-line input bounded (<2s)" t2_f10_05_oversized_line

    # F11 (5)
    run_case "T2-F11-01" "build-rust-android.sh idempotent repeated run" t2_f11_01_idempotent_build_script
    run_case "T2-F11-02" "Android Bionic dynamic deps (zero glibc)" t2_f11_02_bionic_deps
    run_case "T2-F11-03" "Generated calc_ffi.kt integrity" python3 "$STATIC_PY" verify-calc-ffi-kt --repo "$E2E_REPO_ROOT" --strict-integrity
    run_case "T2-F11-04" "build-rust-android.sh fails loudly on invalid NDK" t2_f11_04_invalid_ndk_fails
    run_case "T2-F11-05" "No stray .udl/.tmp native build artifacts" t2_f11_05_no_stray_native_artifacts

    # F12 (5)
    run_case "T2-F12-01" "minSdk matches cargo-ndk -p 26" python3 "$STATIC_PY" gradle-config --repo "$E2E_REPO_ROOT" --check-minsdk-match
    run_case "T2-F12-02" "Excluded ABIs absent from app-debug.apk" t2_f12_02_excluded_abis
    run_case "T2-F12-03" "JNA & UniFFI classes packaged in app-debug.apk" t2_f12_03_jna_and_ffi_packaged
    run_case "T2-F12-04" "Material 3 version >= 1.5.0-alpha* resolved" t2_f12_04_material3_version
    run_case "T2-F12-05" "Release ProGuard keep rules readiness" t2_f12_05_proguard_readiness

    # F13 (5)
    run_case "T2-F13-01" "Every SyntaxErrorKind mapped in CalcErrorMapper" t2_f13_check_mapper_and_junit "UnexpectedClosingParenthesis|UNEXPECTED_CLOSING_PARENTHESIS"
    run_case "T2-F13-02" "Every ResourceLimitKind mapped in CalcErrorMapper" t2_f13_check_mapper_and_junit "StepBudget|STEP_BUDGET"
    run_case "T2-F13-03" "Boundary syntax positions handled cleanly" t2_f13_check_mapper_and_junit "position"
    run_case "T2-F13-04" "Valid XML apostrophe escaping & positional args" python3 "$STATIC_PY" strings-parity --repo "$E2E_REPO_ROOT" --mode apostrophes
    run_case "T2-F13-05" "Preview vs Commit EmptyInput handling" t2_f13_check_mapper_and_junit "EmptyInput"

    # F14 (5)
    run_case "T2-F14-01" "Rapid input burst cancels prior tokens" t2_f14_check_vm_and_junit "cancel"
    run_case "T2-F14-02" "Stale Cancelled never overwrites valid preview" t2_f14_check_vm_and_junit "Cancelled"
    run_case "T2-F14-03" "Clearing input resets preview & error" t2_f14_check_vm_and_junit "isBlank|isEmpty|\"\""
    run_case "T2-F14-04" "Commit cancels in-flight preview" t2_f14_check_vm_and_junit "commit"
    run_case "T2-F14-05" "onCleared() cancels lingering evaluation" t2_f14_check_vm_and_junit "onCleared"
}

if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
    run_tier2
    e2e_print_summary
    [[ "$E2E_FAIL" -eq 0 ]]
fi
