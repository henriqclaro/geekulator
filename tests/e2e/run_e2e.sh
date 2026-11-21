#!/usr/bin/env bash
# Main entrypoint for Geekulator Phase 0 E2E test suite (169 opaque-box tests across 4 tiers).

set -euo pipefail

export PYTHONDONTWRITEBYTECODE=1

RUN_E2E_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

usage() {
    cat <<'EOF'
Usage: run_e2e.sh [OPTIONS]

Modes (select at least one):
  --all               Run Tiers 1 -> 2 -> 3 -> 4 sequentially (169 tests)
  --tier <1|2|3|4>    Run a specific tier (repeatable, e.g. --tier 1 --tier 2)
  --self-test         Run isolated mock positive & fault-injection self-tests

Options:
  --fail-fast         Abort immediately on first failed test case
  --verbose           Print diagnostic details and passing case details
  --cli-bin <path>    Override calc-cli binary path
  --skip-build        Skip cargo build -p calc-cli (use existing binary)
  -h, --help          Show this help message
EOF
}

RUN_ALL=0
RUN_SELFTEST=0
declare -a SELECTED_TIERS=()

while [[ $# -gt 0 ]]; do
    case "$1" in
        --all)
            RUN_ALL=1
            shift
            ;;
        --tier)
            if [[ $# -lt 2 ]]; then
                echo "Error: --tier requires an argument (1, 2, 3, or 4)" >&2
                exit 2
            fi
            case "$2" in
                1|2|3|4) SELECTED_TIERS+=("$2") ;;
                *)
                    echo "Error: invalid tier '$2' (expected 1, 2, 3, or 4)" >&2
                    exit 2
                    ;;
            esac
            shift 2
            ;;
        --self-test)
            RUN_SELFTEST=1
            shift
            ;;
        --fail-fast)
            export E2E_FAIL_FAST=1
            shift
            ;;
        --verbose)
            export E2E_VERBOSE=1
            shift
            ;;
        --cli-bin)
            if [[ $# -lt 2 ]]; then
                echo "Error: --cli-bin requires a path" >&2
                exit 2
            fi
            export E2E_CLI_BIN="$2"
            shift 2
            ;;
        --skip-build)
            export E2E_SKIP_BUILD=1
            shift
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        *)
            echo "Error: unknown argument '$1'" >&2
            usage >&2
            exit 2
            ;;
    esac
done

if [[ "$RUN_SELFTEST" == "1" && ( "$RUN_ALL" == "1" || "${#SELECTED_TIERS[@]}" -gt 0 ) ]]; then
    echo "Error: --self-test cannot be combined with --all or --tier" >&2
    exit 2
fi

if [[ "$RUN_SELFTEST" == "1" ]]; then
    exec bash "$RUN_E2E_DIR/self_test.sh"
fi

if [[ "$RUN_ALL" == "1" ]]; then
    SELECTED_TIERS=(1 2 3 4)
fi

if [[ "${#SELECTED_TIERS[@]}" -eq 0 ]]; then
    usage >&2
    exit 2
fi

# shellcheck source=lib/common.sh
source "$RUN_E2E_DIR/lib/common.sh"

# Deduplicate while preserving requested order
declare -A _SEEN_TIER=()
for t in "${SELECTED_TIERS[@]}"; do
    if [[ -n "${_SEEN_TIER[$t]:-}" ]]; then
        continue
    fi
    _SEEN_TIER[$t]=1
    case "$t" in
        1)
            # shellcheck source=tiers/tier1_features.sh
            source "$RUN_E2E_DIR/tiers/tier1_features.sh"
            run_tier1
            ;;
        2)
            # shellcheck source=tiers/tier2_boundaries.sh
            source "$RUN_E2E_DIR/tiers/tier2_boundaries.sh"
            run_tier2
            ;;
        3)
            # shellcheck source=tiers/tier3_combinations.sh
            source "$RUN_E2E_DIR/tiers/tier3_combinations.sh"
            run_tier3
            ;;
        4)
            # shellcheck source=tiers/tier4_scenarios.sh
            source "$RUN_E2E_DIR/tiers/tier4_scenarios.sh"
            run_tier4
            ;;
    esac
done

e2e_print_summary
if [[ "$E2E_FAIL" -ne 0 ]]; then
    exit 1
fi
exit 0
