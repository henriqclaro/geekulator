#!/usr/bin/env bash
# Tier 1 — Feature Coverage (73 isolated opaque-box tests across F1..F14).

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
t1_f1_01_workspace_manifest() {
    python3 "$STATIC_PY" check-workspace-toml --repo "$E2E_REPO_ROOT" || { e2e_diag "check-workspace-toml failed"; return 1; }
    local meta="$E2E_TMPDIR/t1_f1_01_meta.json"
    run_with_timeout 60 5 cargo metadata --manifest-path "$E2E_REPO_ROOT/calc-core/Cargo.toml" --no-deps --format-version 1 >"$meta" 2>/dev/null || {
        e2e_diag "cargo metadata failed"
        return 1
    }
    python3 - "$meta" <<'PY' || { e2e_diag "missing expected workspace member in cargo metadata"; return 1; }
import json, sys
pkgs = {p["name"] for p in json.load(open(sys.argv[1]))["packages"]}
for req in ("math-kernel", "calc-ffi", "calc-cli"):
    if req not in pkgs:
        sys.exit(1)
PY
}

t1_f1_02_math_kernel_isolation() {
    local manifest="$E2E_REPO_ROOT/calc-core/Cargo.toml"
    [[ -f "$manifest" ]] || { e2e_diag "Missing $manifest"; return 1; }
    local tree_file="$E2E_TMPDIR/math_kernel_tree.txt"
    run_with_timeout 60 5 cargo tree --manifest-path "$manifest" -p math-kernel >"$tree_file" 2>/dev/null || {
        e2e_diag "cargo tree -p math-kernel failed"
        return 1
    }
    python3 "$STATIC_PY" check-math-kernel-isolation --repo "$E2E_REPO_ROOT" --tree-file "$tree_file" || {
        e2e_diag "math-kernel isolation check failed"
        return 1
    }
}

t1_f1_03_gitignore_and_check() {
    python3 "$STATIC_PY" check-gitignore --repo "$E2E_REPO_ROOT" || { e2e_diag "check-gitignore failed"; return 1; }
    local log="$E2E_TMPDIR/t1_f1_03_check.log"
    run_with_timeout 300 10 cargo check --manifest-path "$E2E_REPO_ROOT/calc-core/Cargo.toml" --workspace >"$log" 2>&1 || {
        e2e_diag "cargo check --workspace failed"
        return 1
    }
    if [[ -d "$E2E_REPO_ROOT/.git" ]]; then
        local dirty
        dirty="$(git -C "$E2E_REPO_ROOT" status --porcelain | grep 'calc-core/target/' || true)"
        if [[ -n "$dirty" ]]; then
            e2e_diag "calc-core/target/ untracked in git status: $dirty"
            return 1
        fi
    fi
}

t1_f1_04_workspace_tests() {
    local log="$E2E_TMPDIR/t1_f1_04_test.log"
    run_with_timeout 300 10 cargo test --manifest-path "$E2E_REPO_ROOT/calc-core/Cargo.toml" --workspace >"$log" 2>&1 || {
        e2e_diag "cargo test --workspace failed: $(tail -n 10 "$log" | tr '\n' ' ')"
        return 1
    }
    if ! grep -qE '[1-9][0-9]* passed' "$log"; then
        e2e_diag "cargo test --workspace executed 0 passing tests"
        return 1
    fi
}

t1_f1_05_clippy_and_fmt() {
    local manifest="$E2E_REPO_ROOT/calc-core/Cargo.toml"
    local log="$E2E_TMPDIR/t1_f1_05_clippy_fmt.log"
    run_with_timeout 300 10 cargo clippy --manifest-path "$manifest" --workspace --all-targets -- -D warnings >"$log" 2>&1 || {
        e2e_diag "cargo clippy failed: $(tail -n 10 "$log" | tr '\n' ' ')"
        return 1
    }
    run_with_timeout 60 5 cargo fmt --manifest-path "$manifest" --all -- --check >>"$log" 2>&1 || {
        e2e_diag "cargo fmt --check failed"
        return 1
    }
}

# --- F2..F5, F10 CLI helpers ---
t1_f3_01_literals() {
    cli_assert_value "42" '(^|[^0-9.-])42([^0-9.eE]|$)' &&
    cli_assert_value "0.5" '(^|[^0-9.-])0\.5([^0-9.eE]|$)' &&
    cli_assert_value ".5" '(^|[^0-9.-])0\.5([^0-9.eE]|$)' &&
    cli_assert_value "2." '(^|[^0-9.-])2([^0-9.eE]|$)'
}

t1_f3_02_scientific() {
    cli_assert_value "1e-5" '(^|[^0-9.-])(0\.00001|1[eE]-5)([^0-9.eE]|$)' &&
    cli_assert_value "2.5E+3" '(^|[^0-9.-])2500([^0-9.eE]|$)'
}

t1_f3_03_whitespace() {
    cli_assert_value "  8   /   2  " '(^|[^0-9.-])4([^0-9.eE]|$)' &&
    cli_assert_value "  7 - 4  " '(^|[^0-9.-])3([^0-9.eE]|$)'
}

t1_f3_04_unicode_ops() {
    cli_assert_value "6 × 7" '(^|[^0-9.-])42([^0-9.eE]|$)' &&
    cli_assert_value "8 ÷ 2" '(^|[^0-9.-])4([^0-9.eE]|$)' &&
    cli_assert_value "10 − 3" '(^|[^0-9.-])7([^0-9.eE]|$)'
}

t1_f4_01_precedence() {
    cli_assert_value "2 + 3 * 4" '(^|[^0-9.-])14([^0-9.eE]|$)' &&
    cli_assert_value "2 * 3 ^ 2" '(^|[^0-9.-])18([^0-9.eE]|$)'
}

t1_f4_03_unary_nested() {
    cli_assert_value "-(3 + 4)" '(^|[^0-9])-7([^0-9.eE]|$)' &&
    cli_assert_value "((2 + 3) * (4 - 1))" '(^|[^0-9.-])15([^0-9.eE]|$)'
}

t1_f4_05_implicit_mult_parens() {
    cli_assert_value "(2+3)(4+5)" '(^|[^0-9.-])45([^0-9.eE]|$)' &&
    cli_assert_value "(2+3)4" '(^|[^0-9.-])20([^0-9.eE]|$)'
}

t1_f4_06_live_preview_parens() {
    cli_assert_preview "2*(3+4" '(^|[^0-9.-])14([^0-9.eE]|$)' &&
    cli_assert_preview "((1+2)*(3+4" '(^|[^0-9.-])21([^0-9.eE]|$)'
}

t1_f5_04_ast_depth_bomb() {
    local unary_bomb parens_bomb
    unary_bomb="$(python3 -c 'print("-"*130 + "1")')"
    parens_bomb="$(python3 -c 'print("("*130 + "1" + ")"*130)')"
    cli_assert_error "$unary_bomb" 'ResourceLimitExceeded|AstDepth|resource_?limit|ast_?depth' '' 2000 &&
    cli_assert_error "$parens_bomb" 'ResourceLimitExceeded|AstDepth|resource_?limit|ast_?depth' '' 2000
}

t1_f10_01_eval_eof() {
    ensure_calc_cli_built || return 1
    cli_run_stdin $'2 + 3 * 4\n' 5 || return 1
    [[ "$E2E_CLI_LAST_RC" == "0" ]] || { e2e_diag "expected exit 0 on EOF, got $E2E_CLI_LAST_RC"; return 1; }
    python3 -c 'import re, sys; sys.exit(0 if re.search(r"(^|[^0-9.-])14([^0-9.eE]|$)", sys.argv[1]) else 1)' "$E2E_CLI_LAST_COMBINED" || {
        e2e_diag "expected 14 in stdout, got: $E2E_CLI_LAST_COMBINED"
        return 1
    }
}

t1_f10_03_limits_cmd() {
    ensure_calc_cli_built || return 1
    local payload=$':limits\n'
    [[ "$E2E_CLI_NEEDS_QUIT" == "1" ]] && payload+=$':quit\n'
    cli_run_stdin "$payload" 5 || return 1
    [[ "$E2E_CLI_LAST_RC" == "0" ]] || { e2e_diag ":limits exited $E2E_CLI_LAST_RC"; return 1; }
    python3 - "$E2E_CLI_LAST_COMBINED" <<'PY' || { e2e_diag ":limits output missing default bounds: $E2E_CLI_LAST_COMBINED"; return 1; }
import re, sys
t = sys.argv[1]
for pat in (r"\b128\b", r"\b10[_]?000\b", r"\b16[_]?384\b", r"\b64\b", r"\b24\b"):
    if not re.search(pat, t):
        sys.exit(1)
PY
}

t1_f10_04_quit_cmd() {
    ensure_calc_cli_built || return 1
    cli_run_stdin $':quit\n1+1\n' 5 || return 1
    [[ "$E2E_CLI_LAST_RC" == "0" ]] || { e2e_diag ":quit exited $E2E_CLI_LAST_RC"; return 1; }
    if python3 -c 'import re, sys; sys.exit(0 if re.search(r"(^|[^0-9.])2([^0-9.eE]|$)", sys.argv[1]) else 1)' "$E2E_CLI_LAST_COMBINED"; then
        e2e_diag "calc-cli evaluated post-:quit line '1+1': $E2E_CLI_LAST_COMBINED"
        return 1
    fi
}

# --- F11..F14 helpers ---
t1_f11_01_script_header() {
    local script="$E2E_REPO_ROOT/scripts/build-rust-android.sh"
    [[ -f "$script" && -x "$script" ]] || { e2e_diag "Missing or non-executable $script"; return 1; }
    grep -q 'set -euo pipefail' "$script" || { e2e_diag "$script missing 'set -euo pipefail'"; return 1; }
}

t1_f11_02_run_without_global_uniffi() {
    run_native_build_script 1
}

t1_f11_03_arm64_elf() {
    ensure_native_built || return 1
    python3 "$STATIC_PY" verify-elf --file "$E2E_REPO_ROOT/android/app/src/main/jniLibs/arm64-v8a/libcalc_ffi.so" --arch arm64 --check-symbols
}

t1_f11_04_x86_64_elf() {
    ensure_native_built || return 1
    python3 "$STATIC_PY" verify-elf --file "$E2E_REPO_ROOT/android/app/src/main/jniLibs/x86_64/libcalc_ffi.so" --arch x86_64 --check-symbols
}

t1_f11_05_calc_ffi_kt() {
    ensure_native_built || return 1
    python3 "$STATIC_PY" verify-calc-ffi-kt --repo "$E2E_REPO_ROOT"
}

t1_f12_03_assemble_apk() {
    ensure_native_built || return 1
    ensure_android_assembled || return 1
    python3 "$STATIC_PY" verify-apk --apk "$E2E_REPO_ROOT/android/app/build/outputs/apk/debug/app-debug.apk"
}

t1_f12_04_unit_tests() {
    ensure_android_tests_ran || return 1
    python3 "$STATIC_PY" junit-xml --dir "$E2E_REPO_ROOT/android/app/build/test-results/testDebugUnitTest" --min-tests 1
}

t1_f12_05_lint_debug() {
    ensure_android_lint_ran || return 1
    python3 "$STATIC_PY" lint-xml --file "$E2E_REPO_ROOT/android/app/build/reports/lint-results-debug.xml"
}

t1_f13_04_error_mapper_junit() {
    ensure_android_tests_ran || return 1
    python3 "$STATIC_PY" junit-xml --dir "$E2E_REPO_ROOT/android/app/build/test-results/testDebugUnitTest" --pattern "*CalcErrorMapperTest*" --min-tests 1
}

t1_f14_05_viewmodel_junit() {
    ensure_android_tests_ran || return 1
    python3 "$STATIC_PY" junit-xml --dir "$E2E_REPO_ROOT/android/app/build/test-results/testDebugUnitTest" --pattern "*CalculatorViewModelTest*" --min-tests 1
}

t1_f14_06_di_wiring() {
    python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode di-contract || return 1
    ensure_android_assembled
}

run_tier1() {
    e2e_log "=== Tier 1: Feature Coverage (73 tests across F1..F14) ==="

    # F1 (5)
    run_case "T1-F1-01" "Workspace manifest & members" t1_f1_01_workspace_manifest
    run_case "T1-F1-02" "math-kernel pure-Rust isolation" t1_f1_02_math_kernel_isolation
    run_case "T1-F1-03" "Root .gitignore excludes Rust build target" t1_f1_03_gitignore_and_check
    run_case "T1-F1-04" "Workspace test suite green" t1_f1_04_workspace_tests
    run_case "T1-F1-05" "Clippy & rustfmt workspace gates" t1_f1_05_clippy_and_fmt

    # F2 (6)
    run_case "T1-F2-01" "Exact decimal addition (0.1 + 0.2 == 0.3)" cli_assert_value "0.1 + 0.2" '(^|[^0-9.-])0\.3([^0-9.eE]|$)' '0\.30000+'
    run_case "T1-F2-02" "Exact decimal multiplication (1.5 * 1.5 == 2.25)" cli_assert_value "1.5 * 1.5" '(^|[^0-9.-])2\.25([^0-9.eE]|$)'
    run_case "T1-F2-03" "Exact decimal subtraction (1.0 - 0.9 == 0.1)" cli_assert_value "1.0 - 0.9" '(^|[^0-9.-])0\.1([^0-9.eE]|$)' '0\.0999+'
    run_case "T1-F2-04" "Exact rational preservation ((1/3)*3 == 1)" cli_assert_value "(1 / 3) * 3" '(^|[^0-9.-])1([^0-9.eE]|$)' '0\.9999+'
    run_case "T1-F2-05" "Arbitrary-precision integer (>64-bit)" cli_assert_value "100000000000000000000 + 1" '(^|[^0-9.-])100000000000000000001([^0-9.eE]|$)'
    run_case "T1-F2-06" "Non-terminating decimal bounded display (1/3)" cli_assert_value "1 / 3" '(^|[^0-9.-])0\.333333333333[0-9]*([^0-9.eE]|$)'

    # F3 (5)
    run_case "T1-F3-01" "Integer & decimal literal forms" t1_f3_01_literals
    run_case "T1-F3-02" "Scientific notation tokenization" t1_f3_02_scientific
    run_case "T1-F3-03" "ASCII operators & arbitrary whitespace" t1_f3_03_whitespace
    run_case "T1-F3-04" "Unicode arithmetic operators" t1_f3_04_unicode_ops
    run_case "T1-F3-05" "Invalid token source span reporting" run_rust_contract_test t1_f3_05_invalid_token_source_span

    # F4 (6)
    run_case "T1-F4-01" "Standard arithmetic precedence" t1_f4_01_precedence
    run_case "T1-F4-02" "Right-associative exponentiation (2^3^2 == 512)" cli_assert_value "2 ^ 3 ^ 2" '(^|[^0-9.-])512([^0-9.eE]|$)' '(^|[^0-9.])64([^0-9.eE]|$)'
    run_case "T1-F4-03" "Unary negation & nested parentheses" t1_f4_03_unary_nested
    run_case "T1-F4-04" "Implicit multiplication number(expr)" cli_assert_value "2(3+4)" '(^|[^0-9.-])14([^0-9.eE]|$)'
    run_case "T1-F4-05" "Implicit multiplication (expr)(expr) & (expr)num" t1_f4_05_implicit_mult_parens
    run_case "T1-F4-06" "LivePreview auto-closes trailing parens" t1_f4_06_live_preview_parens

    # F5 (5)
    run_case "T1-F5-01" "9^(9^9) OOM bomb blocked in <2s" cli_assert_error "9^(9^9)" 'ResourceLimitExceeded|ExponentTooLarge|resource_?limit|exponent_?too_?large' '' 2000
    run_case "T1-F5-02" "Direct division by zero (1/0)" cli_assert_error "1 / 0" 'DivisionByZero|division_?by_?zero' '\binf\b|Infinity'
    run_case "T1-F5-03" "Computed zero divisor (5/(2-2))" cli_assert_error "5 / (2 - 2)" 'DivisionByZero|division_?by_?zero' '\binf\b|Infinity'
    run_case "T1-F5-04" "AST / recursion depth guardrail" t1_f5_04_ast_depth_bomb
    run_case "T1-F5-05" "Operand bit-length guardrail ((2^9000)*(2^9000))" cli_assert_error "(2^9000) * (2^9000)" 'ResourceLimitExceeded|OperandTooLarge|resource_?limit|operand_?too_?large' '' 2000

    # F6 (5)
    run_case "T1-F6-01" "Fresh CancellationToken starts uncancelled" run_rust_contract_test t1_f6_01_fresh_token_uncancelled
    run_case "T1-F6-02" "cancel() flips atomic flag" run_rust_contract_test t1_f6_02_cancel_flips_flag
    run_case "T1-F6-03" "Cloned token shares state" run_rust_contract_test t1_f6_03_cloned_token_shares_state
    run_case "T1-F6-04" "Pre-cancelled evaluation aborts" run_rust_contract_test t1_f6_04_precancelled_eval_aborts
    run_case "T1-F6-05" "Concurrent thread cancellation" run_rust_contract_test t1_f6_05_concurrent_thread_cancellation

    # F7 (5)
    run_case "T1-F7-01" "EvalValue::Scalar exact formatted string" run_rust_contract_test t1_f7_01_eval_value_scalar_exact_decimal
    run_case "T1-F7-02" "EvalValue::Scalar rational metadata" run_rust_contract_test t1_f7_02_eval_value_scalar_rational_metadata
    run_case "T1-F7-03" "EvalValue #[non_exhaustive] forward compatibility" run_rust_contract_test t1_f7_03_eval_value_non_exhaustive_match
    run_case "T1-F7-04" "ExtensionDomain public abstraction" run_rust_contract_test t1_f7_04_extension_domain_public_trait
    run_case "T1-F7-05" "CalcSession state isolation on preview vs commit" run_rust_contract_test t1_f7_05_session_preview_commit_isolation

    # F8 (5)
    run_case "T1-F8-01" "CalcError standard traits implemented" run_rust_contract_test t1_f8_01_calc_error_traits
    run_case "T1-F8-02" "All core CalcError variants constructible & distinct" run_rust_contract_test t1_f8_02_calc_error_core_variants_distinct
    run_case "T1-F8-03" "Zero hardcoded English sentences in CalcError" python3 "$STATIC_PY" rust-error-prose --repo "$E2E_REPO_ROOT"
    run_case "T1-F8-04" "All SyntaxErrorKind subcodes covered" run_rust_contract_test t1_f8_04_syntax_error_kinds_covered
    run_case "T1-F8-05" "All ResourceLimitKind subcodes covered" run_rust_contract_test t1_f8_05_resource_limit_kinds_covered

    # F9 (5)
    run_case "T1-F9-01" "Proc-macro UniFFI only, zero manual JNI" python3 "$STATIC_PY" rust-ffi-boundary --repo "$E2E_REPO_ROOT"
    run_case "T1-F9-02" "CalcEngine::evaluate_preview success" run_rust_contract_test t1_f9_02_ffi_evaluate_preview_success
    run_case "T1-F9-03" "CalcEngine::commit_expression success" run_rust_contract_test t1_f9_03_ffi_commit_expression_success
    run_case "T1-F9-04" "CancelHandle cancels preview across FFI" run_rust_contract_test t1_f9_04_ffi_cancel_handle_cancels_preview
    run_case "T1-F9-05" "FFI error DTOs never panic" run_rust_contract_test t1_f9_05_ffi_error_dtos_never_panic

    # F10 (5)
    run_case "T1-F10-01" "REPL evaluates expression & exits cleanly on EOF" t1_f10_01_eval_eof
    run_case "T1-F10-02" "REPL :preview command mode" cli_assert_preview "2*(3+4" '(^|[^0-9.-])14([^0-9.eE]|$)'
    run_case "T1-F10-03" "REPL :limits command reports active bounds" t1_f10_03_limits_cmd
    run_case "T1-F10-04" "REPL :quit command exits immediately" t1_f10_04_quit_cmd
    run_case "T1-F10-05" "REPL error diagnostics stay alive across session" cli_assert_session $'1/0\n9^(9^9)\n2+2\n:quit\n' 5000 'DivisionByZero|division_?by_?zero' 'ResourceLimitExceeded|ExponentTooLarge|resource_?limit' '(^|[^0-9.-])4([^0-9.eE]|$)'

    # F11 (5)
    run_case "T1-F11-01" "build-rust-android.sh exists, executable, strict bash" t1_f11_01_script_header
    run_case "T1-F11-02" "build-rust-android.sh executes cleanly without global uniffi-bindgen" t1_f11_02_run_without_global_uniffi
    run_case "T1-F11-03" "Emits valid arm64-v8a ELF64 shared library" t1_f11_03_arm64_elf
    run_case "T1-F11-04" "Emits valid x86_64 ELF64 shared library" t1_f11_04_x86_64_elf
    run_case "T1-F11-05" "Generates UniFFI Kotlin bindings (calc_ffi.kt)" t1_f11_05_calc_ffi_kt

    # F12 (5)
    run_case "T1-F12-01" "Required Gradle dependencies configured" python3 "$STATIC_PY" gradle-deps --repo "$E2E_REPO_ROOT"
    run_case "T1-F12-02" "ABI filters & lint translation rules configured" python3 "$STATIC_PY" gradle-config --repo "$E2E_REPO_ROOT"
    run_case "T1-F12-03" "assembleDebug builds & packages .so libs" t1_f12_03_assemble_apk
    run_case "T1-F12-04" "testDebugUnitTest runs & passes" t1_f12_04_unit_tests
    run_case "T1-F12-05" "lintDebug passes with zero errors" t1_f12_05_lint_debug

    # F13 (5)
    run_case "T1-F13-01" "en and pt-rBR strings.xml key parity" python3 "$STATIC_PY" strings-parity --repo "$E2E_REPO_ROOT" --mode keys
    run_case "T1-F13-02" "Format specifier parity & actual translation" python3 "$STATIC_PY" strings-parity --repo "$E2E_REPO_ROOT" --mode formats
    run_case "T1-F13-03" "CalcErrorMapper variant coverage" python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode error-mapper
    run_case "T1-F13-04" "CalcErrorMapperTest passes in Gradle" t1_f13_04_error_mapper_junit
    run_case "T1-F13-05" "Zero hardcoded UI strings or hex colors" python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode strings-and-colors

    # F14 (6)
    run_case "T1-F14-01" "Package layout & zero math in Kotlin" python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode math-free
    run_case "T1-F14-02" "FFI isolation inside data/engine/" python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode ffi-isolation
    run_case "T1-F14-03" "Zero CalcEngine/DAO references in @Composable" python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode composable-purity
    run_case "T1-F14-04" "CalculatorViewModel UDF + cancellation contract" python3 "$STATIC_PY" kotlin-hygiene --repo "$E2E_REPO_ROOT" --mode viewmodel-contract
    run_case "T1-F14-05" "CalculatorViewModelTest passes in Gradle" t1_f14_05_viewmodel_junit
    run_case "T1-F14-06" "di/ factory wiring compiles cleanly" t1_f14_06_di_wiring
}

if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
    run_tier1
    e2e_print_summary
    [[ "$E2E_FAIL" -eq 0 ]]
fi
