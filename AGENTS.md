# Project Architecture, Engineering Rules & Workflow — Geekulator

## Overview

**Geekulator** is an offline-first scientific, symbolic, matrix, statistical, graphing, unit-conversion, and math/physics formula calculator for Android.

- **Math Core (`calc-core/`):** 100% pure Rust (arbitrary-precision arithmetic, fault-tolerant parser, bounded lightweight CAS, inline dimensional analysis, linear algebra, numerical calculus, statistics, and adaptive 2D plot sampling).
- **FFI Bridge (`calc-core/crates/calc-ffi`):** Mozilla UniFFI using proc-macros (`#[uniffi::export]`). Manual JNI code is strictly forbidden.
- **Android UI (`android/`):** Kotlin + Jetpack Compose + Material 3 Expressive + Material You + Room + DataStore.

## Authoritative Reference Documents

Before implementing any feature, consult:

- `AGENTS.md` (this file): Core architecture, guardrails, Definition of Done, and Git workflow.
- `UI_ARCHITECTURE.md`: 3-layer spatial layout, retractable/expandable `FloatingToolbar`, responsive adaptation (`WindowSizeClass`), and three-way accessible input parity.
- `DESIGN.md`: Material 3 Expressive & Material You color tokens, Aperture expressive palettes, ImageToolbox mandatory animation/shape snippets, tabular typography (`tnum`), `RoundedPolygon` morphing, and spring physics.

## Repository Layout

- `calc-core/crates/math-kernel`: Pure mathematical engine (zero Android or FFI dependencies).
- `calc-core/crates/calc-ffi`: Thin UniFFI boundary exposing immutable DTOs, cancellation handles, and thread-safe session state (`Arc<RwLock<CalcSession>>`).
- `calc-core/crates/calc-cli`: Local CLI REPL for rapid manual testing and fuzzing without an Android emulator.
- `android/app/src/main/jniLibs/`: Cross-compiled `.so` binaries (`arm64-v8a`, `x86_64`).
- `android/app/src/main/java/com/geekulator/app/`: Android application organized by `di`, `data` (`local/db`, `local/prefs`, `repository`), `domain` (`model`, `usecase`), and `ui` (`theme`, `components`, `features`).
- `version.properties`: Single Source of Truth for application SemVer (`VERSION_MAJOR`, `VERSION_MINOR`, `VERSION_PATCH`), unique monotonic build number (`VERSION_BUILD`), `VERSION_CODE`, and `VERSION_CHANNEL`, consumed by Gradle (`BuildConfig` / `AppVersion`) and synchronized to `calc-core/Cargo.toml`, `README.md`, and `README_BR.md` via `scripts/bump-version.sh` (which calls `scripts/sync-readme-version.sh` on SemVer release bumps).
- `scripts/build-rust-android.sh`: Automated build script invoking `cargo-ndk` and `uniffi-bindgen`.
- `scripts/bump-version.sh`: Centralized version & build bumper (`build` for everyday builds/tasks; `patch|minor|major|X.Y.Z` exclusively for GitHub Releases, synchronizing `version.properties`, `calc-core/Cargo.toml`, `README.md`, and `README_BR.md`).
- `scripts/sync-readme-version.sh`: Synchronizes (or checks via `--check`) the version badges in `README.md` and `README_BR.md` against `version.properties`.
- `scripts/build-release-apk.sh`: Builds and signs the production release APK + `.sha256` (auto-incrementing `VERSION_BUILD` unless `--no-bump-build` is passed).
- `scripts/publish-github-release.sh`: Semi-automated GitHub Release publisher (verifies README sync, Rust + Android tests + lint, builds signed APK, pushes tag, and creates a Draft release by default).

---

## Non-Negotiable Engineering Rules

1. **Strict Separation of Concerns:**
   - Zero mathematical evaluation, expression parsing, unit conversion, or string manipulation of math formulas in Kotlin.
   - Kotlin only dispatches user input/commands to Rust and renders structured DTOs returned across FFI.

2. **Rust-First TDD Gate:**
   - Every mathematical feature, operator, unit rule, or numerical algorithm implemented in `math-kernel` MUST have comprehensive unit tests passing via `cargo test` before touching any Kotlin or Gradle code.

3. **Resource Guardrails & Cooperative Cancellation (Performance & Battery Safety):**
   - Every evaluation and sampling entry point in `math-kernel` MUST accept an `EvalLimits` config and a cooperative `CancellationToken` (`Arc<AtomicBool>`).
   - Hot loops (transcendental series, Gauss-Kronrod quadrature, matrix elimination, CAS rewrite passes, adaptive plot subdivision) MUST periodically check the cancellation flag and abort immediately with `CalcError::Cancelled` when superseded by newer keystrokes.
   - Enforce hard bounds in `EvalLimits` to prevent OOM or CPU hangs on pathological inputs (e.g., `9^(9^9)`): cap maximum AST recursion depth, maximum exponent/integer bit-length, maximum matrix dimensions, and maximum quadrature/iteration step budgets, returning `CalcError::ResourceLimitExceeded`.

4. **Pragmatic CAS Scope:**
   - Keep the symbolic engine strictly bounded to deterministic, terminating rewrite passes: basic algebraic simplification, polynomial expansion, exact symbolic differentiation (`diff`, also used first for point derivatives `d/dx(expr) | x = a` with arbitrary-precision evaluation before falling back to Ridders' numerical method), table-driven symbolic indefinite integration (`∫ f(x) dx`), symbolic identity verification (`lhs - rhs == 0`) for `==` / `!=` comparisons with unbound variables, and bounded algebraic variable isolation (linear, reciprocal, power/root, log/exp, basic trigonometric inverses, and domain-constrained quadratic equations) for the Math & Physics Formula solver.
   - Indefinite symbolic results MUST include the integration constant (`+ C`) in their display representation while also exposing a `plottable_expression` with `+ C` omitted so the `Plot 2D` shortcut plots the principal antiderivative cleanly. Do not implement unbounded heuristic integration searches or symbolic inequality solving.

5. **Lean FFI Boundary:**
   - Never expose Rust generics, lifetimes, or fine-grained per-point callbacks across `calc-ffi`.
   - Heavy workloads (2D graph sampling, matrix decompositions, regression fits) must execute in batch inside Rust and return flat arrays/vectors in a single FFI call.

6. **Android Architecture (UDF + MVVM):**
   - `@Composable` functions must NEVER hold references to `CalcEngine` or repositories; they observe immutable `StateFlow<UiState>` and emit discrete UI events to a `ViewModel`.
   - Live preview evaluation must cancel any in-flight `Job` on new keystrokes (triggering Rust's `CancellationToken`) and execute on `Dispatchers.Default`.

7. **Material 3 Expressive & Material You Standard:**
   - Follow `DESIGN.md` strictly for all colors, typography, shape morphing, reusable code snippets (`Aperture` & `ImageToolbox`), and mandatory state animations.
   - Prioritize authentic Material You (`dynamicLightColorScheme` / `dynamicDarkColorScheme` preserved without overriding system dynamic colors) alongside the Classic Cobalt Blue (`#1967D2`) fallback and Aperture expressive palettes in the interactive customization studio.
   - Rely on `MaterialExpressiveTheme`, accent-tinted Material 3 tonal surface stepping (`surfaceContainerLowest`–`surfaceContainerHighest`), subtle luminance key outlines, tabular numerals (`tnum`), aspect-correct `RoundedPolygon` press morphing, and draw/layer-phase (`drawBehind` / `graphicsLayer`) spring animations—avoiding full-tree `LocalColorScheme` frame recompositions, drop shadows, or decorative status badges.

8. **Spatial UI Architecture & Contextual Keypad Parity:**
   - Follow `UI_ARCHITECTURE.md`: maintain a fixed `5×5` grid (`>= 48dp` touch targets) where all 25 keys share uniform single-cell (`1×1`) dimensions and the **21 invariant core keys** (`0`–`9`, `.`, `%`, `+`, `−`, `×`, `÷`, `(`, `)`, `C`, `⌫`, `=`) remain permanently anchored across all keypad modes.
   - Render `=` as a standard single-cell key (`Row 5, Col 5`) without a split chevron indicator, placing `%` in the adjacent slot (`Row 5, Col 4`) and surfacing result-specific actions directly as chips on the committed result card.
   - Replace the old `ALT`/`2nd` full-grid flip with a **Contextual Mode Cycle Key** (`Row 1, Col 1`) that cycles through focused contexts (`Sci`, `Im ∠`, `∫ dx`, `SI`) on single tap and opens a direct mode-picker popup on long-press, updating the 3 contextual grid slots and top contextual chip strip in sync.
   - Keep secondary swipe-up glyphs strictly additive and ensure 100% of functions remain accessible by tap via the mode cycle key, long-press popups, and the `...` categorized sheet.
   - Clamp `fontScale` (`coerceAtMost(1.15f)`) strictly inside keypad button labels while preserving full system font scaling in the expression display and sheets.

9. **Localization-Ready Architecture (i18n):**
   - Zero hardcoded human-readable UI strings in Kotlin or Rust.
   - Rust `CalcError`, boolean results (`EvalValue::Boolean(bool)`), and unit/diagnostic enums carry structured codes and raw values only; Kotlin maps them to Android string resources (`res/values/strings.xml`, `values-pt-rBR`, `values-es`, `values-fr`, `values-de`, including localized `"True"` / `"False"` labels).
   - Keep natural mathematical syntax tokens (`sin`, `cos`, `det`, `d/dx(...)`, `∫(a, b) ... dx`, `∫ ... dx`, `∑(k=a, b) ...`, `∏(k=a, b) ...`, `solve(...)`, `if(...)`, `and`, `or`, `xor`, `not`, `!=`, `<=`, `>=`, `==`, `%`, `to`) language-invariant so saved expressions and functions remain portable across locales.

10. **Future Pluggability (Programmer & Financial Modes):**
    - Keep `EvalValue` and `ExtensionDomain` in `math-kernel`, as well as `CalculatorFeature` in Kotlin, modular and decoupled so Programmer Mode (bitwise/radix/IEEE-754) and Financial Mode (TVM/amortization/cashflows) can be added later without refactoring the core parser or navigation shell.

---

## Definition of Done (DoD) — Post-Task Verification Checklist

A task or phase is ONLY considered complete when **all** of the following checks pass:

1. **Rust Kernel & FFI Verification:**
   - `cargo test --workspace` runs inside `calc-core/` with 100% passing unit, regression, and resource-limit tests.
   - `cargo clippy --workspace --all-targets -- -D warnings` passes with zero warnings.
   - `cargo fmt --all -- --check` reports clean formatting.
   - Whenever `calc-ffi` exports or types are modified, `./scripts/build-rust-android.sh` has been executed and updated `.so` binaries (`arm64-v8a`, `x86_64`) and generated Kotlin bindings are up to date.

2. **Android Build, Tests & Lint:**
   - `./gradlew assembleDebug` compiles cleanly with zero errors.
   - `./gradlew testDebugUnitTest` passes all ViewModel, Mapper, and Repository unit tests.
   - `./gradlew lintDebug` passes with zero critical or missing-translation errors.

3. **Localization & Theme Hygiene:**
   - Zero hardcoded user-facing strings in `.kt` or `.rs` files; all new keys added to `res/values/strings.xml` are mirrored across all configured locale bundles (`pt-rBR`, `es`, `fr`, `de`).
   - Zero hardcoded hex colors in UI components; all colors resolve through `MaterialTheme.colorScheme` or `DESIGN.md` tokens.

4. **Architecture & Accessibility Compliance:**
   - Zero direct calls to `CalcEngine` or Room DAOs inside `@Composable` functions.
   - All Rust calls execute off the main thread (`Dispatchers.Default`) and wire up cooperative `CancelHandle` cancellation.
   - Every secondary key symbol is verified reachable by tap (`ALT`/`2nd`, long-press popup, or `...` sheet).

5. **Centralized Versioning (SemVer for GitHub Releases + Unique Build Number on Every Build):**
   - `version.properties` at the repository root is the **Single Source of Truth** for Geekulator's version (`AppVersion.current` in Android and `[workspace.package].version` in `calc-core/Cargo.toml`).
   - **SemVer (`MAJOR.MINOR.PATCH`)** MUST ONLY be bumped when preparing a **GitHub Release**, using `./scripts/bump-version.sh <patch|minor|major|X.Y.Z>` according to the accumulated scope since the last release:
     - `patch` (`X.Y.Z+1`): bug fixes (`fix`), visual/style polish (`style`), performance improvements (`perf`), localization updates (`i18n`), or internal refactors (`refactor`).
     - `minor` (`X.Y+1.0`): new backwards-compatible features (`feat`), new keypad/workspace modes, new formulas, or new math kernel capabilities.
     - `major` (`X+1.0.0`): breaking architectural/storage changes or explicit major release milestones.
   - **Unique Build Number (`VERSION_BUILD`):** For every regular task between GitHub Releases that changes app behavior, UI, or math core (before the final commit and APK install), increment **only** the unique monotonic build number via `./scripts/bump-version.sh build` (without bumping SemVer). Standalone calls to `./scripts/build-release-apk.sh` or `./scripts/install-release-debug-signed.sh` also auto-increment `VERSION_BUILD` unless `--no-bump-build` is passed.
   - **GitHub Release Notes Format:** When creating a GitHub Release (`./scripts/publish-github-release.sh`), write concise user-facing bullet points (`- ...`) under `## Highlights` (automatically generated from `feat`/`fix`/`perf`/`style`/`i18n` commits since the last tag, or via `--notes-file`) so the in-app updater (`ReleaseNotesFormatter`) displays clean changelog highlights directly in the update popup and Settings.
   - Purely documentation-only (`docs`) or internal maintenance tasks with no APK impact may keep both SemVer and `VERSION_BUILD` unchanged.

6. **Clean Working Tree & Atomic Commit:**
   - No temporary build artifacts, untracked scratch files, or stray debug logs (`println!`, `Log.d`) remain in `git status`.
   - All changes are committed following the **Commit Guide** below.

7. **Post-Task Release Build & Install:**
   - Unless explicitly instructed otherwise by the user, ALWAYS build and install the release APK at the end of every task using `./scripts/build-release-apk.sh --install --no-bump-build` (production-signed, after running `./scripts/bump-version.sh build` and committing, or `./scripts/install-release-debug-signed.sh --no-bump-build` when targeting a debug-signed installation).

---

## Commit Guide (Conventional Commits in Brazilian Portuguese)

All Git commits in this repository MUST follow the **Conventional Commits** specification written in **Brazilian Portuguese (`pt-BR`)**.

### Format

```text
<tipo>(<escopo>): <descrição curta no imperativo em português>

[corpo opcional explicando o porquê da mudança, em português]

[rodapé opcional, ex.: BREAKING CHANGE: ...]

```

### Rules

- **Language:** Write the subject, optional body, and footers strictly in **Brazilian Portuguese** (`pt-BR`). Keep technical identifiers (`UniFFI`, `PrattParser`, `Room`, `CancelHandle`) in their original form.
- **Imperative Mood & Style:** Use lowercase after the colon, imperative verb form (`adicionar`, `corrigir`, `implementar`, `refatorar`, `otimizar`), maximum **72 characters** in the subject line, and **no trailing period**.
- **Atomic Commits:** Group changes logically (e.g., commit Rust kernel + tests separately from Android UI changes when practical).

### Allowed Types (`<tipo>`)

- `feat`: Nova funcionalidade no motor matemático ou na interface
- `fix`: Correção de bug matemático, visual, de concorrência ou de build
- `perf`: Melhoria de desempenho, uso de memória ou cancelamento cooperativo
- `refactor`: Reestruturação interna sem alterar comportamento externo
- `test`: Adição ou atualização de testes unitários (`cargo test` / JUnit)
- `i18n`: Adição ou atualização de traduções (`strings.xml`) e formatação regional
- `style`: Ajustes visuais, tokens de tema, animações ou formatação (`cargo fmt`)
- `build`: Alterações em Gradle, Cargo, `cargo-ndk`, UniFFI ou scripts de build
- `docs`: Atualização de documentação (`AGENTS.md`, `DESIGN.md`, `UI_ARCHITECTURE.md`)
- `chore`: Manutenção geral, atualização de dependências ou limpeza

### Allowed Scopes (`<escopo>`)

`kernel`, `parser`, `logic`, `cas`, `units`, `converter`, `formulas`, `linalg`, `calculus`, `stats`, `plot`, `ffi`, `cli`, `ui`, `keypad`, `theme`, `db`, `i18n`, `build`, `docs`

### Examples

- `feat(parser): adicionar suporte a multiplicação implícita com parênteses aninhados`
- `perf(kernel): implementar cancelamento cooperativo na quadratura de Gauss-Kronrod`
- `feat(theme): configurar paleta dinâmica Material You com fallback azul clássico`
- `feat(keypad): adicionar alternância de modo ALT e popups de variantes estilo Gboard`
- `fix(units): corrigir conversão afim entre graus Celsius e Kelvin`
- `test(linalg): cobrir inversão de matrizes mal condicionadas com precisão arbitrária`
- `i18n(ui): adicionar pacotes de tradução em português, espanhol, francês e alemão`
- `build(ffi): automatizar compilação cargo-ndk e geração de bindings UniFFI`
- `docs(agents): incluir checklist de DoD e guia de commits em português`
