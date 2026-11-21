#!/usr/bin/env bash
# Shared cached drivers for external rust_api_tests, native Android script, and Gradle tasks.

set -euo pipefail

if [[ -n "${_E2E_RUST_API_DRIVER_SH_LOADED:-}" ]]; then
    return 0
fi
_E2E_RUST_API_DRIVER_SH_LOADED=1

# shellcheck source=common.sh
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/common.sh"

E2E_RUST_API_BUILT="${E2E_RUST_API_BUILT:-0}"
E2E_RUST_API_DIR="$E2E_TMPDIR/rust_api_tests"
E2E_RUST_API_TARGET="$E2E_TMPDIR/cargo-target"

E2E_NATIVE_BUILT="${E2E_NATIVE_BUILT:-0}"
E2E_GRADLE_ASSEMBLED="${E2E_GRADLE_ASSEMBLED:-0}"
E2E_GRADLE_TESTED="${E2E_GRADLE_TESTED:-0}"
E2E_GRADLE_LINTED="${E2E_GRADLE_LINTED:-0}"

ensure_rust_api_built() {
    if [[ "$E2E_RUST_API_BUILT" == "1" && -f "$E2E_RUST_API_DIR/Cargo.toml" ]]; then
        return 0
    fi

    local mk_dir="$E2E_REPO_ROOT/calc-core/crates/math-kernel"
    local ffi_dir="$E2E_REPO_ROOT/calc-core/crates/calc-ffi"
    if [[ ! -f "$mk_dir/Cargo.toml" || ! -f "$ffi_dir/Cargo.toml" ]]; then
        e2e_diag "Missing math-kernel or calc-ffi crate under $E2E_REPO_ROOT/calc-core/crates/"
        return 1
    fi

    rm -rf -- "$E2E_RUST_API_DIR"
    cp -R "$E2E_ROOT/rust_api_tests" "$E2E_RUST_API_DIR"

    python3 - "$E2E_RUST_API_DIR/Cargo.toml" "$mk_dir" "$ffi_dir" <<'PY'
import sys
toml_path, mk_dir, ffi_dir = sys.argv[1], sys.argv[2], sys.argv[3]
with open(toml_path, "r", encoding="utf-8") as f:
    txt = f.read()
txt = txt.replace("__MATH_KERNEL_PATH__", mk_dir).replace("__CALC_FFI_PATH__", ffi_dir)
with open(toml_path, "w", encoding="utf-8") as f:
    f.write(txt)
PY

    local log="$E2E_TMPDIR/rust_api_compile.log"
    if ! run_with_timeout 300 10 cargo test --no-run \
        --manifest-path "$E2E_RUST_API_DIR/Cargo.toml" \
        --target-dir "$E2E_RUST_API_TARGET" >"$log" 2>&1; then
        e2e_diag "rust_api_tests failed to compile: $(tail -n 12 "$log" | tr '\n' ' ')"
        return 1
    fi

    E2E_RUST_API_BUILT=1
    export E2E_RUST_API_BUILT
    return 0
}

run_rust_contract_test() {
    local test_name="$1"
    ensure_rust_api_built || return 1

    local log="$E2E_TMPDIR/rust_contract_${test_name}.log"
    if ! run_with_timeout 60 5 cargo test \
        --manifest-path "$E2E_RUST_API_DIR/Cargo.toml" \
        --target-dir "$E2E_RUST_API_TARGET" \
        "$test_name" -- --exact >"$log" 2>&1; then
        e2e_diag "Rust contract test '$test_name' failed: $(tail -n 10 "$log" | tr '\n' ' ')"
        return 1
    fi

    if ! grep -qE '[1-9][0-9]* passed' "$log"; then
        e2e_diag "Rust contract test '$test_name' matched 0 tests (output: $(cat "$log" | tr '\n' ' '))"
        return 1
    fi
    return 0
}

make_path_without_uniffi_bindgen() {
    local clean_root="$E2E_TMPDIR/no_uniffi_path"
    mkdir -p "$clean_root"
    local new_path=""
    local IFS=':'
    local dir idx=0
    for dir in $PATH; do
        [[ -z "$dir" ]] && continue
        if [[ -e "$dir/uniffi-bindgen" ]]; then
            local sub="$clean_root/bin_$idx"
            mkdir -p "$sub"
            local entry base
            for entry in "$dir"/*; do
                [[ -e "$entry" ]] || continue
                base="$(basename "$entry")"
                [[ "$base" == "uniffi-bindgen" ]] && continue
                ln -sf "$entry" "$sub/$base"
            done
            new_path="${new_path:+$new_path:}$sub"
        else
            new_path="${new_path:+$new_path:}$dir"
        fi
        idx=$((idx + 1))
    done
    printf '%s\n' "$new_path"
}

run_native_build_script() {
    local scrub_uniffi="${1:-0}"
    local script="$E2E_REPO_ROOT/scripts/build-rust-android.sh"
    if [[ ! -x "$script" ]]; then
        e2e_diag "Missing or non-executable build script: $script"
        return 1
    fi

    local run_path="$PATH"
    if [[ "$scrub_uniffi" == "1" ]]; then
        run_path="$(make_path_without_uniffi_bindgen)"
    fi

    local log="$E2E_TMPDIR/build_rust_android.log"
    if ! (cd "$E2E_REPO_ROOT" && PATH="$run_path" run_with_timeout 600 15 bash "$script") >"$log" 2>&1; then
        e2e_diag "build-rust-android.sh failed: $(tail -n 12 "$log" | tr '\n' ' ')"
        return 1
    fi

    E2E_NATIVE_BUILT=1
    export E2E_NATIVE_BUILT
    return 0
}

ensure_native_built() {
    if [[ "$E2E_NATIVE_BUILT" == "1" ]]; then
        return 0
    fi
    run_native_build_script 0
}

run_gradle_task() {
    local task_arg="$1"
    local log_name="$2"
    local gradle_dir="$E2E_REPO_ROOT/android"
    if [[ ! -x "$gradle_dir/gradlew" ]]; then
        e2e_diag "Missing or non-executable $gradle_dir/gradlew"
        return 1
    fi
    local log="$E2E_TMPDIR/${log_name}.log"
    if ! (cd "$gradle_dir" && run_with_timeout 600 15 ./gradlew "$task_arg" --console=plain) >"$log" 2>&1; then
        e2e_diag "gradlew $task_arg failed: $(tail -n 15 "$log" | tr '\n' ' ')"
        return 1
    fi
    return 0
}

ensure_android_assembled() {
    if [[ "$E2E_GRADLE_ASSEMBLED" == "1" && -f "$E2E_REPO_ROOT/android/app/build/outputs/apk/debug/app-debug.apk" ]]; then
        return 0
    fi
    run_gradle_task "assembleDebug" "gradle_assemble_debug" || return 1
    E2E_GRADLE_ASSEMBLED=1
    export E2E_GRADLE_ASSEMBLED
    return 0
}

ensure_android_tests_ran() {
    if [[ "$E2E_GRADLE_TESTED" == "1" && -d "$E2E_REPO_ROOT/android/app/build/test-results/testDebugUnitTest" ]]; then
        return 0
    fi
    run_gradle_task "testDebugUnitTest" "gradle_test_debug" || return 1
    E2E_GRADLE_TESTED=1
    export E2E_GRADLE_TESTED
    return 0
}

ensure_android_lint_ran() {
    if [[ "$E2E_GRADLE_LINTED" == "1" && -f "$E2E_REPO_ROOT/android/app/build/reports/lint-results-debug.xml" ]]; then
        return 0
    fi
    run_gradle_task "lintDebug" "gradle_lint_debug" || return 1
    E2E_GRADLE_LINTED=1
    export E2E_GRADLE_LINTED
    return 0
}
