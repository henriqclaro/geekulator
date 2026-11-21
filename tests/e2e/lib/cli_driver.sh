#!/usr/bin/env bash
# Non-interactive calc-cli driver, single-build locator, and opaque-box assertions.

set -euo pipefail

if [[ -n "${_E2E_CLI_DRIVER_SH_LOADED:-}" ]]; then
    return 0
fi
_E2E_CLI_DRIVER_SH_LOADED=1

# shellcheck source=common.sh
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/common.sh"

E2E_CLI_BIN="${E2E_CLI_BIN:-}"
E2E_CLI_PROBED="${E2E_CLI_PROBED:-0}"
E2E_CLI_NEEDS_QUIT="${E2E_CLI_NEEDS_QUIT:-0}"
E2E_CLI_PREVIEW_STYLE="${E2E_CLI_PREVIEW_STYLE:-inline}"
E2E_CLI_BANNER_FILE="$E2E_TMPDIR/cli_banner.txt"

ensure_calc_cli_built() {
    if [[ -n "$E2E_CLI_BIN" && -x "$E2E_CLI_BIN" ]]; then
        if [[ "$E2E_CLI_PROBED" != "1" ]]; then
            cli_probe_capabilities
        fi
        return 0
    fi

    local manifest="$E2E_REPO_ROOT/calc-core/Cargo.toml"
    if [[ ! -f "$manifest" ]]; then
        e2e_diag "Missing Cargo workspace manifest: $manifest"
        return 1
    fi

    if [[ "$E2E_SKIP_BUILD" != "1" ]]; then
        local build_log="$E2E_TMPDIR/calc_cli_build.log"
        if ! run_with_timeout 300 10 cargo build --manifest-path "$manifest" -p calc-cli >"$build_log" 2>&1; then
            local rc=$?
            e2e_diag "cargo build -p calc-cli failed (exit=$rc): $(tail -n 10 "$build_log" | tr '\n' ' ')"
            return 1
        fi
    fi

    local meta_json="$E2E_TMPDIR/cargo_metadata.json"
    if ! run_with_timeout 60 5 cargo metadata --manifest-path "$manifest" --no-deps --format-version 1 >"$meta_json" 2>/dev/null; then
        e2e_diag "cargo metadata failed for $manifest"
        return 1
    fi

    local target_dir
    target_dir="$(python3 -c 'import json, sys; print(json.load(open(sys.argv[1]))["target_directory"])' "$meta_json" 2>/dev/null || true)"
    if [[ -z "$target_dir" || ! -x "$target_dir/debug/calc-cli" ]]; then
        e2e_diag "Built calc-cli binary not found under target_directory='${target_dir:-}'"
        return 1
    fi

    E2E_CLI_BIN="$target_dir/debug/calc-cli"
    export E2E_CLI_BIN
    cli_probe_capabilities
}

cli_sanitize_file() {
    local infile="$1"
    local banner_file="${2:-$E2E_CLI_BANNER_FILE}"
    python3 - "$infile" "$banner_file" <<'PY'
import os, re, sys

infile, banner_file = sys.argv[1], sys.argv[2]
with open(infile, "r", encoding="utf-8", errors="replace") as f:
    raw = f.read()

ansi_re = re.compile(r"\x1b\[[0-9;?]*[ -/]*[@-~]|\x1b\][^\x07]*\x07")
prompt_re = re.compile(r"^\s*(?:(?:geekulator|calc|repl|math)[-_a-z0-9]*\s*)?[>$#]+\s*", re.IGNORECASE)

banner_lines = set()
if banner_file and os.path.isfile(banner_file):
    with open(banner_file, "r", encoding="utf-8", errors="replace") as bf:
        for line in bf:
            s = line.strip()
            if s:
                banner_lines.add(s)

out = []
for line in raw.replace("\r\n", "\n").replace("\r", "\n").splitlines():
    clean = ansi_re.sub("", line)
    stripped = prompt_re.sub("", clean).strip()
    if not stripped:
        continue
    if stripped in banner_lines or clean.strip() in banner_lines:
        continue
    out.append(stripped)

print("\n".join(out))
PY
}

cli_probe_capabilities() {
    : >"$E2E_CLI_BANNER_FILE"
    local out_file="$E2E_TMPDIR/probe_banner.out"
    local err_file="$E2E_TMPDIR/probe_banner.err"
    local raw_combined="$E2E_TMPDIR/probe_banner.combined"

    run_with_timeout 5 2 "$E2E_CLI_BIN" </dev/null >"$out_file" 2>"$err_file" || true
    cat "$out_file" "$err_file" >"$raw_combined"
    cli_sanitize_file "$raw_combined" "" >"$E2E_CLI_BANNER_FILE" || true

    local eof_stdin="$E2E_TMPDIR/probe_eof.stdin"
    local eof_out="$E2E_TMPDIR/probe_eof.out"
    printf '1+1\n' >"$eof_stdin"
    local eof_rc=0
    if run_with_timeout 5 2 "$E2E_CLI_BIN" <"$eof_stdin" >"$eof_out" 2>&1; then
        eof_rc=0
    else
        eof_rc=$?
    fi
    local sanitized_eof
    sanitized_eof="$(cli_sanitize_file "$eof_out")"
    if [[ "$eof_rc" == "0" ]] && python3 -c 'import re, sys; sys.exit(0 if re.search(r"(?:^|[^0-9.-])2(?:[^0-9.eE]|$)", sys.argv[1]) else 1)' "$sanitized_eof"; then
        E2E_CLI_NEEDS_QUIT=0
    else
        E2E_CLI_NEEDS_QUIT=1
    fi

    local prev_stdin="$E2E_TMPDIR/probe_preview.stdin"
    local prev_out="$E2E_TMPDIR/probe_preview.out"
    local payload=$':preview 2*(3+4\n'
    if [[ "$E2E_CLI_NEEDS_QUIT" == "1" ]]; then
        payload+=$':quit\n'
    fi
    printf '%s' "$payload" >"$prev_stdin"
    run_with_timeout 5 2 "$E2E_CLI_BIN" <"$prev_stdin" >"$prev_out" 2>&1 || true
    local sanitized_prev
    sanitized_prev="$(cli_sanitize_file "$prev_out")"
    if python3 -c 'import re, sys; sys.exit(0 if re.search(r"(?:^|[^0-9.-])14(?:[^0-9.eE]|$)", sys.argv[1]) else 1)' "$sanitized_prev"; then
        E2E_CLI_PREVIEW_STYLE="inline"
    else
        local tog_payload=$':preview\n2*(3+4\n:preview\n'
        if [[ "$E2E_CLI_NEEDS_QUIT" == "1" ]]; then
            tog_payload+=$':quit\n'
        fi
        printf '%s' "$tog_payload" >"$prev_stdin"
        run_with_timeout 5 2 "$E2E_CLI_BIN" <"$prev_stdin" >"$prev_out" 2>&1 || true
        sanitized_prev="$(cli_sanitize_file "$prev_out")"
        if python3 -c 'import re, sys; sys.exit(0 if re.search(r"(?:^|[^0-9.-])14(?:[^0-9.eE]|$)", sys.argv[1]) else 1)' "$sanitized_prev"; then
            E2E_CLI_PREVIEW_STYLE="toggle"
        else
            E2E_CLI_PREVIEW_STYLE="inline"
        fi
    fi

    E2E_CLI_PROBED=1
    export E2E_CLI_PROBED E2E_CLI_NEEDS_QUIT E2E_CLI_PREVIEW_STYLE
    e2e_debug "CLI probed: bin=$E2E_CLI_BIN needs_quit=$E2E_CLI_NEEDS_QUIT preview_style=$E2E_CLI_PREVIEW_STYLE"
}

cli_run_stdin() {
    local stdin_text="$1"
    local timeout_secs="${2:-5}"
    local stdin_file="$E2E_TMPDIR/cli_case.stdin"
    local out_file="$E2E_TMPDIR/cli_case.out"
    local err_file="$E2E_TMPDIR/cli_case.err"
    local combined_file="$E2E_TMPDIR/cli_case.combined"

    ensure_calc_cli_built || return 1

    printf '%s' "$stdin_text" >"$stdin_file"

    local rc=0
    if run_with_timeout "$timeout_secs" 2 "$E2E_CLI_BIN" <"$stdin_file" >"$out_file" 2>"$err_file"; then
        rc=0
    else
        rc=$?
    fi
    cat "$out_file" "$err_file" >"$combined_file"
    E2E_CLI_LAST_OUT="$(cli_sanitize_file "$out_file")"
    E2E_CLI_LAST_COMBINED="$(cli_sanitize_file "$combined_file")"
    E2E_CLI_LAST_RC="$rc"
    return 0
}

cli_assert_value() {
    local expr="$1"
    local expected_regex="$2"
    local forbidden_regex="${3:-}"
    local timeout_secs="${4:-5}"

    ensure_calc_cli_built || return 1

    local payload="$expr"
    if [[ "$payload" != *$'\n' ]]; then
        payload+=$'\n'
    fi
    if [[ "$E2E_CLI_NEEDS_QUIT" == "1" ]]; then
        payload+=":quit"$'\n'
    fi

    cli_run_stdin "$payload" "$timeout_secs" || return 1

    if [[ "$E2E_CLI_LAST_RC" == "124" || "$E2E_CLI_LAST_RC" == "137" ]]; then
        e2e_diag "calc-cli timed out (${timeout_secs}s) on '$expr'"
        return 1
    fi
    if [[ "$E2E_CLI_LAST_RC" != "0" ]]; then
        e2e_diag "calc-cli exited $E2E_CLI_LAST_RC on '$expr'; out='$E2E_CLI_LAST_COMBINED'"
        return 1
    fi
    if ! e2e_check_panic_markers "$E2E_CLI_LAST_COMBINED"; then
        e2e_diag "calc-cli panicked on '$expr': $E2E_CLI_LAST_COMBINED"
        return 1
    fi
    if printf '%s' "$E2E_CLI_LAST_COMBINED" | grep -qiE 'DivisionByZero|ResourceLimitExceeded|IndeterminateOrNonReal|SyntaxError|UnclosedParenthesis|UnexpectedToken|InvalidNumber|TrailingOperator'; then
        e2e_diag "calc-cli reported unexpected error for '$expr': $E2E_CLI_LAST_COMBINED"
        return 1
    fi

    if ! python3 - "$E2E_CLI_LAST_COMBINED" "$expected_regex" "$forbidden_regex" <<'PY'
import re, sys
text, exp_re, forb_re = sys.argv[1], sys.argv[2], sys.argv[3]
if not re.search(exp_re, text, re.MULTILINE):
    print(f"Expected regex /{exp_re}/ not found in: {text!r}", file=sys.stderr)
    sys.exit(1)
if forb_re and re.search(forb_re, text, re.MULTILINE):
    print(f"Forbidden regex /{forb_re}/ matched in: {text!r}", file=sys.stderr)
    sys.exit(1)
PY
    then
        e2e_diag "Output mismatch for '$expr': got '$E2E_CLI_LAST_COMBINED'"
        return 1
    fi
    return 0
}

cli_assert_error() {
    local expr="$1"
    local expected_error_regex="$2"
    local forbidden_value_regex="${3:-}"
    local max_ms="${4:-5000}"

    ensure_calc_cli_built || return 1

    local payload="$expr"
    if [[ "$payload" != *$'\n' ]]; then
        payload+=$'\n'
    fi
    if [[ "$E2E_CLI_NEEDS_QUIT" == "1" ]]; then
        payload+=":quit"$'\n'
    fi

    cli_run_stdin "$payload" 5 || return 1

    if [[ "$E2E_CLI_LAST_RC" == "124" || "$E2E_CLI_LAST_RC" == "137" ]]; then
        e2e_diag "calc-cli timed out on error case '$expr'"
        return 1
    fi
    if [[ "$E2E_CLI_LAST_RC" -ge 128 ]]; then
        e2e_diag "calc-cli crashed with signal exit code $E2E_CLI_LAST_RC on '$expr': $E2E_CLI_LAST_COMBINED"
        return 1
    fi
    if [[ "$E2E_CLI_LAST_RC" == "101" ]] || ! e2e_check_panic_markers "$E2E_CLI_LAST_COMBINED"; then
        e2e_diag "calc-cli panicked on '$expr': $E2E_CLI_LAST_COMBINED"
        return 1
    fi
    if [[ "$E2E_LAST_ELAPSED_MS" -ge "$max_ms" ]]; then
        e2e_diag "calc-cli exceeded latency SLA (${E2E_LAST_ELAPSED_MS}ms >= ${max_ms}ms) on '$expr'"
        return 1
    fi

    if ! python3 - "$E2E_CLI_LAST_COMBINED" "$expected_error_regex" "$forbidden_value_regex" <<'PY'
import re, sys
text, exp_re, forb_re = sys.argv[1], sys.argv[2], sys.argv[3]
if not re.search(exp_re, text, re.MULTILINE | re.IGNORECASE):
    print(f"Expected error regex /{exp_re}/i not found in: {text!r}", file=sys.stderr)
    sys.exit(1)
if forb_re and re.search(forb_re, text, re.MULTILINE | re.IGNORECASE):
    print(f"Forbidden regex /{forb_re}/i matched in: {text!r}", file=sys.stderr)
    sys.exit(1)
PY
    then
        e2e_diag "Error token mismatch for '$expr': got '$E2E_CLI_LAST_COMBINED'"
        return 1
    fi
    return 0
}

cli_format_preview_payload() {
    local expr="$1"
    ensure_calc_cli_built || return 1
    if [[ "$E2E_CLI_PREVIEW_STYLE" == "toggle" ]]; then
        printf ':preview\n%s\n:preview\n' "$expr"
    else
        printf ':preview %s\n' "$expr"
    fi
}

cli_assert_preview() {
    local expr="$1"
    local expected_regex="$2"
    local forbidden_regex="${3:-}"
    local payload
    payload="$(cli_format_preview_payload "$expr")" || return 1
    cli_assert_value "$payload" "$expected_regex" "$forbidden_regex"
}

cli_assert_preview_error() {
    local expr="$1"
    local expected_error_regex="$2"
    local forbidden_regex="${3:-}"
    local payload
    payload="$(cli_format_preview_payload "$expr")" || return 1
    cli_assert_error "$payload" "$expected_error_regex" "$forbidden_regex"
}

cli_assert_session() {
    local stdin_text="$1"
    local max_ms="$2"
    shift 2

    cli_run_stdin "$stdin_text" 5 || return 1

    if [[ "$E2E_CLI_LAST_RC" == "124" || "$E2E_CLI_LAST_RC" == "137" ]]; then
        e2e_diag "calc-cli session timed out"
        return 1
    fi
    if [[ "$E2E_CLI_LAST_RC" != "0" ]]; then
        e2e_diag "calc-cli session exited $E2E_CLI_LAST_RC: $E2E_CLI_LAST_COMBINED"
        return 1
    fi
    if ! e2e_check_panic_markers "$E2E_CLI_LAST_COMBINED"; then
        e2e_diag "calc-cli session panicked: $E2E_CLI_LAST_COMBINED"
        return 1
    fi
    if [[ "$E2E_LAST_ELAPSED_MS" -ge "$max_ms" ]]; then
        e2e_diag "calc-cli session exceeded ${max_ms}ms (${E2E_LAST_ELAPSED_MS}ms)"
        return 1
    fi

    if ! python3 - "$E2E_CLI_LAST_COMBINED" "$@" <<'PY'
import re, sys
text = sys.argv[1]
patterns = sys.argv[2:]
pos = 0
for pat in patterns:
    m = re.search(pat, text[pos:], re.MULTILINE | re.IGNORECASE)
    if not m:
        print(f"Ordered pattern /{pat}/i not found after offset {pos} in: {text!r}", file=sys.stderr)
        sys.exit(1)
    pos += m.end()
PY
    then
        e2e_diag "Session ordered match failed; out='$E2E_CLI_LAST_COMBINED'"
        return 1
    fi
    return 0
}
