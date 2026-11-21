#!/usr/bin/env bash
# Shared harness primitives for Geekulator Phase 0 E2E test suite.

set -euo pipefail

if [[ -n "${_E2E_COMMON_SH_LOADED:-}" ]]; then
    return 0
fi
_E2E_COMMON_SH_LOADED=1

export PYTHONDONTWRITEBYTECODE=1

E2E_LIB_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
E2E_ROOT="$(cd "$E2E_LIB_DIR/.." && pwd)"
E2E_DEFAULT_REPO_ROOT="$(cd "$E2E_ROOT/../.." && pwd)"

if [[ "${E2E_SELFTEST_ACTIVE:-0}" == "1" && -n "${E2E_SELFTEST_REPO:-}" ]]; then
    E2E_REPO_ROOT="$E2E_SELFTEST_REPO"
else
    E2E_REPO_ROOT="$E2E_DEFAULT_REPO_ROOT"
fi
export E2E_ROOT E2E_REPO_ROOT

E2E_VERBOSE="${E2E_VERBOSE:-0}"
E2E_FAIL_FAST="${E2E_FAIL_FAST:-0}"
E2E_SKIP_BUILD="${E2E_SKIP_BUILD:-0}"

if [[ -z "${E2E_TMPDIR:-}" ]]; then
    E2E_TMPDIR="$(mktemp -d "${TMPDIR:-/tmp}/geekulator-e2e.XXXXXX")"
    export E2E_TMPDIR
    E2E_OWNS_TMPDIR=1
else
    E2E_OWNS_TMPDIR="${E2E_OWNS_TMPDIR:-0}"
fi

E2E_PASS="${E2E_PASS:-0}"
E2E_FAIL="${E2E_FAIL:-0}"
E2E_SKIP="${E2E_SKIP:-0}"
E2E_START_MS="${E2E_START_MS:-}"
declare -a E2E_FAIL_ITEMS=()
declare -a E2E_TRACKED_PIDS=()
E2E_LAST_DIAG=""

e2e_now_ms() {
    local ms
    ms="$(date +%s%3N 2>/dev/null || true)"
    if [[ "$ms" =~ ^[0-9]+$ ]]; then
        printf '%s\n' "$ms"
    else
        python3 -c 'import time; print(int(time.monotonic() * 1000))'
    fi
}

if [[ -z "$E2E_START_MS" ]]; then
    E2E_START_MS="$(e2e_now_ms)"
fi

e2e_cleanup() {
    local rc=$?
    local pid
    for pid in "${E2E_TRACKED_PIDS[@]:-}"; do
        if [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null; then
            kill -TERM "$pid" 2>/dev/null || true
            kill -KILL "$pid" 2>/dev/null || true
        fi
    done
    if [[ "${E2E_OWNS_TMPDIR:-0}" == "1" && -n "${E2E_TMPDIR:-}" && -d "$E2E_TMPDIR" ]]; then
        rm -rf -- "$E2E_TMPDIR"
    fi
    return "$rc"
}

if [[ "${E2E_OWNS_TMPDIR:-0}" == "1" ]]; then
    trap 'e2e_cleanup' EXIT INT TERM
fi

e2e_log() {
    printf '[e2e] %s\n' "$*"
}

e2e_debug() {
    if [[ "$E2E_VERBOSE" == "1" ]]; then
        printf '[e2e:debug] %s\n' "$*" >&2
    fi
}

e2e_diag() {
    E2E_LAST_DIAG="$*"
    if [[ "$E2E_VERBOSE" == "1" ]]; then
        printf '[e2e:diag] %s\n' "$*" >&2
    fi
}

# Execute a command with wall-clock timeout and SIGKILL grace period.
# Usage: run_with_timeout <secs> <kill_after_secs> <cmd...>
# Sets E2E_LAST_EXIT and E2E_LAST_ELAPSED_MS; returns the command exit code.
run_with_timeout() {
    local secs="$1"
    local kill_after="$2"
    shift 2

    local t0 t1 rc=0
    t0="$(e2e_now_ms)"
    if timeout -k "$kill_after" "$secs" "$@"; then
        rc=0
    else
        rc=$?
    fi
    t1="$(e2e_now_ms)"
    E2E_LAST_EXIT="$rc"
    E2E_LAST_ELAPSED_MS=$(( t1 - t0 ))
    return "$rc"
}

e2e_record_pass() {
    local id="$1"
    local desc="$2"
    local detail="${3:-}"
    E2E_PASS=$((E2E_PASS + 1))
    if [[ -n "$detail" && "$E2E_VERBOSE" == "1" ]]; then
        printf '  [PASS] %-10s %s (%s)\n' "$id" "$desc" "$detail"
    else
        printf '  [PASS] %-10s %s\n' "$id" "$desc"
    fi
}

e2e_record_fail() {
    local id="$1"
    local desc="$2"
    local detail="${3:-$E2E_LAST_DIAG}"
    E2E_FAIL=$((E2E_FAIL + 1))
    E2E_FAIL_ITEMS+=("$id: $desc — ${detail:-failed}")
    printf '  [FAIL] %-10s %s\n' "$id" "$desc" >&2
    if [[ -n "$detail" ]]; then
        printf '         -> %s\n' "$detail" >&2
    fi
    if [[ "$E2E_FAIL_FAST" == "1" ]]; then
        e2e_print_summary
        exit 1
    fi
}

run_case() {
    local id="$1"
    local desc="$2"
    shift 2
    E2E_LAST_DIAG=""
    if "$@"; then
        e2e_record_pass "$id" "$desc" "$E2E_LAST_DIAG"
    else
        e2e_record_fail "$id" "$desc" "$E2E_LAST_DIAG"
    fi
}

e2e_print_summary() {
    local end_ms total_ms total_cases
    end_ms="$(e2e_now_ms)"
    total_ms=$(( end_ms - E2E_START_MS ))
    total_cases=$(( E2E_PASS + E2E_FAIL + E2E_SKIP ))
    printf '\n============================================================\n'
    printf 'Geekulator E2E Summary: %d total | %d passed | %d failed | %d skipped (%d ms)\n' \
        "$total_cases" "$E2E_PASS" "$E2E_FAIL" "$E2E_SKIP" "$total_ms"
    if [[ "${#E2E_FAIL_ITEMS[@]}" -gt 0 ]]; then
        printf 'Failures:\n'
        local item
        for item in "${E2E_FAIL_ITEMS[@]}"; do
            printf '  - %s\n' "$item"
        done
    fi
    printf '============================================================\n'
}

e2e_check_panic_markers() {
    local text="$1"
    if printf '%s' "$text" | grep -qiE 'panicked at|RUST_BACKTRACE|SIGSEGV|SIGABRT|thread .* panicked'; then
        return 1
    fi
    return 0
}
