# Geekulator Phase 0 E2E Test Suite (`tests/e2e/`)

Opaque-box, requirement-driven 4-tier E2E test suite covering Phase 0 Features `F1`–`F14` (**169 total test cases**), derived strictly from `ORIGINAL_REQUEST.md`, `PROJECT.md` (§ Feature Inventory & § Interface Contracts), `AGENTS.md`, `DESIGN.md`, and `UI_ARCHITECTURE.md`.

## Directory Layout

- `run_e2e.sh` — Main entrypoint (`--all`, `--tier <1|2|3|4>`, `--self-test`, `--fail-fast`, `--verbose`, `--cli-bin`, `--skip-build`)
- `self_test.sh` — Standalone isolated verification against ephemeral `mktemp -d` mock workspaces (positive full `--all` + negative fault-injection runs)
- `lib/common.sh` — Strict Bash helpers, `mktemp -d` + `trap` cleanup, `run_with_timeout` (`timeout -k`), summary reporting
- `lib/cli_driver.sh` — Single-build `calc-cli` locator (`cargo metadata`), banner/EOF/`:preview` probes, ANSI/prompt sanitization, boundary-aware numeric & error assertions
- `lib/rust_api_driver.sh` — Ephemeral external `rust_api_tests` compiler/runner (`--target-dir "$E2E_TMPDIR/cargo-target"`) and build/Gradle run caching
- `lib/static_checks.py` — XML (`strings.xml`, JUnit `TEST-*.xml`, `lint-results-debug.xml`), ELF64 (`readelf -h/-d/--dyn-syms`), APK (`zipfile`), Rust & Kotlin architectural hygiene checks
- `rust_api_tests/` — External opaque-box Rust test crate importing only contracted public symbols from `math-kernel` and `calc-ffi`
- `tiers/tier1_features.sh` — **73 tests** (Category-Partition feature coverage across `F1`–`F14`)
- `tiers/tier2_boundaries.sh` — **72 tests** (Boundary Value & corner-case coverage across `F1`–`F14`)
- `tiers/tier3_combinations.sh` — **16 tests** (Pairwise & cross-feature combinations `T3-01`..`T3-16`)
- `tiers/tier4_scenarios.sh` — **8 scenarios** (End-to-end REPL, live-typing, bomb recovery, financial, FFI burst, full build pipeline, Android MVVM/i18n, DoD audit `T4-01`..`T4-08`)

## Usage

Run all 4 tiers (169 tests):
```bash
bash tests/e2e/run_e2e.sh --all
```

Run a specific tier (e.g., M1 Rust/Native verification before M2 lands, or repeat `--tier`):
```bash
bash tests/e2e/run_e2e.sh --tier 1
bash tests/e2e/run_e2e.sh --tier 1 --tier 2
```

Run the isolated harness self-test (validates the E2E suite itself via positive & negative fault-injection mocks inside `mktemp -d`):
```bash
bash tests/e2e/run_e2e.sh --self-test
```

## M1 / M2 Concurrency & Strict Failure Semantics

- Real `--tier N` and `--all` invocations **always** target the real repository (`/home/hrkms/Documents/geekulator`) and exit non-zero if `calc-core/`, `scripts/build-rust-android.sh`, or `android/` targets are missing or fail.
- `--self-test` operates exclusively inside an ephemeral `mktemp -d` directory cleaned up on `EXIT`/`INT`/`TERM` so `tests/e2e/` and the repository working tree remain 100% clean (`Cargo.lock`, `target/`, and logs never touch the repo).
