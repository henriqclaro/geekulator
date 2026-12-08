<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/readme/banner-dark.svg" />
    <source media="(prefers-color-scheme: light)" srcset="docs/readme/banner-light.svg" />
    <img src="docs/readme/banner-dark.svg" width="880" alt="Geekulator: Offline Scientific, Symbolic, Matrix & Graphing Calculator for Android" />
  </picture>
</p>

<div align="center">

**English** &nbsp;|&nbsp; [Português (Brasil)](README_BR.md)

<br />

[![Android API 26+](https://img.shields.io/badge/Android-API%2026+-3DDC84?style=for-the-badge&logo=android&logoColor=0B1C12)](https://developer.android.com/tools/releases/platforms#8.0)
[![Rust](https://img.shields.io/badge/Rust-Math%20Kernel-DEA584?style=for-the-badge&logo=rust&logoColor=1B130E)](calc-core/crates/math-kernel)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=FFFFFF)](https://developer.android.com/compose)
[![Material 3 Expressive](https://img.shields.io/badge/Material%203-Expressive-1967D2?style=for-the-badge&logo=materialdesign&logoColor=FFFFFF)](#material-3-expressive)
[![UniFFI](https://img.shields.io/badge/Bridge-Mozilla%20UniFFI-3B5BDB?style=for-the-badge)](https://mozilla.github.io/uniffi-rs/)
[![Offline](https://img.shields.io/badge/Mode-100%25%20Offline-006A66?style=for-the-badge)](#architecture)
[![Version](https://img.shields.io/badge/Version-1.9.0-4F378B?style=for-the-badge)](https://github.com/henriqclaro/geekulator/releases/latest)

</div>

<p align="center">
  <a href="#overview">Overview</a> &middot;
  <a href="#workspaces">Workspaces</a> &middot;
  <a href="#features">Features</a> &middot;
  <a href="#material-3-expressive">Material 3 Expressive</a> &middot;
  <a href="#architecture">Architecture</a> &middot;
  <a href="#building">Building</a> &middot;
  <a href="#credits-and-inspirations">Credits</a>
</p>

---

<a id="overview"></a>
## Overview

**Geekulator** is an **offline-first** scientific, symbolic, matrix, statistical, graphing, unit-conversion, and physics/math formula calculator for Android.

All mathematical computation — arbitrary-precision arithmetic, fault-tolerant parsing, deterministic symbolic CAS, inline dimensional analysis, linear algebra, numerical calculus, statistics, and adaptive 2D graph sampling — runs inside a **100% pure Rust core** (`calc-core/`). The Android interface (`android/`) is built in **Kotlin + Jetpack Compose** and communicates with Rust through **Mozilla UniFFI** with zero manual JNI code and zero math evaluation in Kotlin.

> [!NOTE]
> **AI-Assisted Development Disclaimer:** This application was conceived, directed, tested, and iteratively refined by its author with **intensive assistance from Antigravity** (Google DeepMind's agentic coding assistant), which collaborated extensively on the Rust math kernel, UniFFI bridge, Jetpack Compose interface, automated test suites, and technical documentation.

---

<a id="workspaces"></a>
## Six Integrated Workspaces

Geekulator organizes its capabilities into six focused workspaces accessible through a retractable, gesture-driven floating bottom dock:

| Workspace | Core Capabilities |
| :--- | :--- |
| **Expression** | Arbitrary-precision scientific, complex, symbolic CAS, calculus, unit-aware, and logical/identity evaluation with a `5×5` invariant-core keypad and interactive history drawer. |
| **Graphing 2D** | Multi-function & Desmos-style point `(x; y)` adaptive 2D plotting with pan/pinch & double-tap zoom, numeric & `π`-multiple axis ticks, long-press **Trace** mode with magnetic snap, per-curve visibility/color/dash styling, dashed **`f'(x)` derivative overlay**, high-res **PNG export/share**, interactive **Viewport & Presets** sheet, asymptote handling, root/extrema/intersection detection, and direct `Plot 2D` transfer from symbolic results and regressions. |
| **Matrix** | Tabular matrix editor (`A`, `B`, `C`) with quick-fill shortcuts (`I`, `0`, `A ↔ B`, reuse result matrix), determinant (`det`), inverse (`inv`), transpose, trace, `rank`, reduced row echelon form (`rref`), `Ax = b` solver, eigenvalues, and arbitrary-precision arithmetic. |
| **Statistics** | Editable X/Y dataset table with 1D/2D paste import, formatted summary copy, descriptive statistics, multi-model regressions (linear, polynomial, exponential, log, power with R² and one-tap **Plot in 2D Graphing**), and probability distributions. |
| **Unit Converter** | Bidirectional 1-to-1 conversion, persisted **favorite pairs** quick-access strip, and simultaneous all-units comparison across **16 physical and digital categories** (SI/IEC storage, data rates, affine temperatures, reciprocal fuel economy, and more) with unit-aware search. |
| **Formulas** | Searchable Physics & Mathematics library featuring **native 2D mathematical rendering** (fractions, roots, powers, subscripts), **interactive symbolic variable isolation**, a canonical **Standard** equation mode, ASCII/LaTeX copy buttons, localized contextual search tags, persisted **favorites**, and a **recent formulas** strip. |

---

<a id="features"></a>
## Key Features

### Scientific, Symbolic & Logical Engine
- **Arbitrary-Precision Arithmetic:** exact rationals and high-precision decimals powered by `dashu`, with fine-grained display precision (`Auto` or `1`–`12` digits via an accelerated hold-to-repeat stepper), single-line horizontally scrollable input and results (showing up to 14 decimals in live preview / 12 in committed results with animated `…` overflow indicators on both ends), and progressive result disclosure (**Standard**, **Exact Fraction**, **Round/Ceil/Floor**, **Scientific**, **Engineering**, **Prime Factors**, and **Polar Form**).
- **Natural Inline Math Syntax:** implicit multiplication, superscript/caret powers (`cos²(x)`, `cos^2(x)`), symbolic and point derivatives (`d/dx(...)`), definite and indefinite integrals (`∫(a, b) ... dx`, `∫ ... dx` with `+ C`), summations (`∑`), products (`∏`), equation solving (`solve(...)`), combinatorics and number theory (`nCr`, `nPr`, `gcd`/`mdc`, `lcm`/`mmc`, `mod`, `floor`, `ceil`, `round`, `sign`, `log2`, `log(x; base)`).
- **Logic, Relations & Identity Verification:** relational operators (`==`, `!=`, `<`, `<=`, `>`, `>=`), chained inequalities (`0 < x <= 10`), boolean connectives (`and`, `or`, `xor`, `not`), `if(...)`, and symbolic verification of algebraic, trigonometric, hyperbolic, exponential, and logarithmic identities (e.g., `cosh(x) + senh(x) == e^x`).
- **Resource Guardrails & Cooperative Cancellation:** every evaluation runs off the main thread with hard AST/bit-length/step budgets and instant cooperative cancellation (`CancellationToken`) on new keystrokes.

### Ergonomic `5×5` Contextual Keypad & Display QoL
- **Invariant-Core `5×5` Grid:** 21 core keys (`0`–`9`, `.`, `%`, `+`, `−`, `×`, `÷`, `(`, `)`, `C`, `⌫`, `=`) stay permanently anchored across all modes for muscle memory.
- **Synchronized Contextual Modes:** cycle or drag-scrub the mode key to switch contextual slots and the top chip strip in lockstep:

| Mode | Contextual Grid Keys | Leading Chip Strip |
| :--- | :--- | :--- |
| **`Sci` (Scientific)** | `^` (`√`), `π` (`e`), `x` (`y`) | `sin`, `cos`, `tan`, `ln`, `log`, `√` |
| **`Im ∠` (Complex)** | `^` (`π`), `∠` (`°`), `i` (`\|z\|`) | `re`, `im`, `conj`, `arg`, `\|z\|`, `polar` |
| **`∫ dx` (Calculus)** | `^` (`√`), `;` (`=`), `x` (`y`) | `d/dx`, `∫`, `∑`, `∏`, `solve`, `expand` |
| **`SI` (Units)** | `^` (`e`), `to` (`π`), `Ans` (`x`) | `km`, `m/s`, `N`, `J`, `W`, `c` |
| **`Log` (Logic)** | `==` (`≠`), `and` (`or`), `x` (`y`), `if` (`not`) | `and`, `or`, `xor`, `not`, `if`, `==` |

- **Three-Way Input Parity:** tap primary glyphs, swipe up for secondary glyphs, or long-press for Gboard-style drag-to-select variant popups; dedicated visual composers for integrals, derivatives, and series; searchable `...` symbol catalog with runnable examples.
- **Display & History Quality of Life:** ghost auto-closing parentheses, Undo/Redo stack (recovering even an accidental `C`), optional symbolic Undo/Redo and Copy/Paste buttons, a one-tap **Send Result to Input (`↑`)** button, inline variable/function creation & editing in the `fx` drawer, searchable History drawer with **pin-to-top**, **swipe-left to delete**, **swipe-right to insert result**, and full 24-prefix **SI unit prefix selector** in the symbol catalog.

<details>
<summary><strong>Natural Inline Syntax Examples</strong></summary>

```text
# Calculus & Symbolic CAS
d/dx(x^3 * sin(x))
d/dx(x^3 * sin(x)) | x = 2
∫(0, π) sin(x) dx
∫ x^2 * e^x dx
∑(k = 1, 10) k^2
solve(x^2 - 2 = 0, x)

# Identities & Logic
cosh(x) + senh(x) == e^x
sin²(x) + cos²(x) == 1
0 < 50 cm <= 1 m
if(x > 0; sqrt(x); 0)

# Units, Complex & Number Theory
(120 km/h) to m/s
(3 + 4i) * (2 ∠ 30°)
lcm(12; 18) + gcd(48; 18)
nCr(10; 3)
```

</details>

### Customization, Localization & Portability
- **5 Languages:** English, Português (Brasil), Español, Français, and Deutsch — switching live without Activity recreation flicker.
- **Session Backup (JSON):** export and import variables, saved functions, angle mode, pinned calculation history, and optionally **appearance & layout preferences** locally via Android's Storage Access Framework.
- **Custom Fonts & Configurable Workspace:** import your own `.ttf`, `.otf`, `.ttc`, or `.otc` font files (with Android fallback), reorder or toggle keypad modes and navigation tabs, toggle **Keep Screen On**, and configure decimal separators, multiplication sign (`×` vs `*`), and percentage behavior (`Relative` vs `Literal`).
- **In-App GitHub Updater, Splash Screen & Adaptive Icon:** native Android 12+ Splash Screen and minimalist `2×2` adaptive icon with **Material You** monochrome theming, plus automatic startup update notifications displaying release highlights (with *Later* and *Skip this version* options) and verified APK caching in Settings.

---

<a id="material-3-expressive"></a>
## Material 3 Expressive Craftsmanship

Geekulator is built around **Material 3 Expressive** and **Material You** tokens, treating motion, shape, and typography as functional clarity rather than decoration:

| Pillar | Implementation in Geekulator |
| :--- | :--- |
| **Material You & Theme Studio** | Native dynamic wallpaper colors (`dynamicLightColorScheme` / `dynamicDarkColorScheme` on Android 12+), 13 curated expressive palettes plus a **Custom Seed Color** generator (Hue & Chroma sliders), **Palette Personality** (`Tonal`, `Vibrant`, `Expressive`, `Monochrome`), Light/Dark/System appearance, **AMOLED Pure Black**, 3 contrast tiers (`Standard`, `Medium`, `High`), and haptic expressive surface-tint intensity slider. |
| **Interactive Live Preview** | Real-time preview card inside Settings with a live 2D equation (`E = m·c²`) and 4 interactive morphing keys reacting instantly to palette, personality, custom seed color, key color layout (`Minimal`, `Balanced`, `Vibrant`), roundness, outlines, neighbor ripple, bounce, haptics, and typography. |
| **Positional Geometry & Morphing** | Stacked settings, history, converter, and formula cards use positional grouped corners (`20–24dp` outer, `6dp` inner seams); keys morph via `RoundedPolygon` paths, `MaterialShapes.Sunny` celebrates favorite formulas, and an optional **Neighbor Key Ripple** subtly pulses adjacent keys on press. |
| **Expressive Spring Motion & Haptics** | Powered by `MaterialExpressiveTheme` + `MotionScheme.expressive()`, **Container Transform** (`SharedTransitionLayout`) when opening formulas, single-element GPU preview-to-result morphing on `=`, configurable **Haptic Styles** (`Soft`, `Crisp`, `Tactile`), and a fullscreen **`ContainedLoadingIndicator`** overlay when switching fonts or languages. |
| **Offline Tabular & LaTeX Typography** | 100% offline fonts with `tnum` (tabular numerals) — **Inter** (default), **Rubik** (boosted weights 500–800), **Google Sans** (`opsz = 18`), **Google Sans Text** (`opsz = 17`), **Google Sans Flex** (`ROND = 100`), **Computer Modern / LaTeX** (**New Computer Modern Book** with authentic math italics, available app-wide or via a dedicated toggle for 2D formulas), plus **Device Default**. |

---

<a id="architecture"></a>
## Architecture

```mermaid
flowchart LR
    UI["Jetpack Compose UI<br/>Material 3 Expressive"] -->|Discrete UI Events| VM["CalculatorViewModel<br/>UDF + StateFlow"]
    VM -->|Dispatchers.Default + CancelToken| FFI["calc-ffi<br/>Mozilla UniFFI Bridge"]
    FFI -->|Thread-Safe RwLock| KERNEL["math-kernel (Pure Rust)<br/>Parser, CAS, Units, Plot, LinAlg, Stats"]
    VM <-->|Persistence| DB["Room DB + DataStore<br/>History, Session, Theme Prefs"]
```

<details>
<summary><strong>Repository Layout</strong></summary>

```text
geekulator/
├── calc-core/
│   └── crates/
│       ├── math-kernel/   # Pure Rust mathematical engine (zero Android/FFI deps)
│       ├── calc-ffi/      # Thin Mozilla UniFFI boundary + cooperative cancellation
│       └── calc-cli/      # Local CLI REPL for rapid testing & fuzzing
├── android/
│   └── app/               # Kotlin + Jetpack Compose + Material 3 Expressive + Room + DataStore
├── docs/
│   └── readme/            # Light/dark adaptive SVG banners
├── scripts/
│   ├── build-rust-android.sh           # cargo-ndk + uniffi-bindgen automation
│   ├── bump-version.sh                 # Centralized SemVer bumper (Android + Cargo + READMEs)
│   ├── sync-readme-version.sh          # Synchronizes/checks README version badges
│   ├── build-release-apk.sh            # Signed production release APK + SHA-256 generator
│   ├── publish-github-release.sh       # Semi-automated GitHub Release publisher (draft by default)
│   └── install-release-debug-signed.sh # Minified release build, sign & ADB install
├── version.properties     # Single Source of Truth for app version
├── AGENTS.md              # Engineering guardrails, DoD & Git workflow
├── DESIGN.md              # Visual system, color tokens & motion specification
└── UI_ARCHITECTURE.md     # Spatial layout, contextual keypad & workspace specs
```

</details>

---

<a id="building"></a>
## Building & Verification

<details>
<summary><strong>Prerequisites & Commands (Rust, UniFFI, Android)</strong></summary>

### 1. Rust Math Kernel & FFI Checks
```bash
cd calc-core
cargo test --workspace
cargo clippy --workspace --all-targets -- -D warnings
cargo fmt --all -- --check
```

### 2. Cross-Compile Native Libraries & Generate UniFFI Kotlin Bindings
Requires `cargo-ndk` and Android NDK targets (`aarch64-linux-android`, `x86_64-linux-android`):
```bash
./scripts/build-rust-android.sh
```

### 3. Android Build, Unit Tests & Lint
```bash
cd android
./gradlew assembleDebug testDebugUnitTest lintDebug
```

### 4. Local CLI REPL (No Emulator Needed)
```bash
cd calc-core
cargo run -p calc-cli
```

</details>

---

<a id="credits-and-inspirations"></a>
## Credits & Inspirations

Geekulator builds upon and draws inspiration from outstanding open-source projects, developers, type designers, and libraries:

| Project / Author | Role & Inspiration |
| :--- | :--- |
| **[XDanfr/Aperture](https://github.com/XDanfr/Aperture)** | Visual hierarchy, Material 3 Expressive Theme Studio, curated color palettes, tri-color swatches (`ApertureThemeSwatch`), and accent-tinted neutral surfaces (`apertureNeutrals`). |
| **[T8RIN/ImageToolbox](https://github.com/T8RIN/ImageToolbox)** | Positional grouped container shapes (`ShapeDefaults.byIndex`), tonal icon badges (`IconShapeContainer`), spring-driven micro-animations (`expressivePressScale`), and interactive press morphing. |
| **Google Calculator, Gboard, Wolfram & GNOME Calculator** | UX ergonomics inspiration: rounded numeric typography, long-press drag-to-select variant popups, natural inline math syntax, and scientific side panels. |
| **Rasmus Andersson — [Inter](https://github.com/rsms/inter)** | Default offline UI & tabular numeral typeface. |
| **Hubert & Fischer, Meir Sadan, Cyreal — [Rubik](https://github.com/googlefonts/rubik)** | Offline geometric rounded typeface option. |
| **Google — [Google Sans, Text & Flex](https://github.com/google/fonts)** | Offline Google Sans (`opsz=18`), Google Sans Text (`opsz=17`), and Google Sans Flex (`ROND=100`) options ([googlesans-flex](https://github.com/googlefonts/googlesans-flex)). |
| **[Mozilla UniFFI](https://github.com/mozilla/uniffi-rs)** | Safe, ergonomic Rust-to-Kotlin FFI bindings. |
| **[dashu](https://github.com/cmpute/dashu)** | Arbitrary-precision integer, rational, and decimal arithmetic in Rust. |
| **[AndroidX Jetpack Compose & Material 3 Expressive](https://github.com/androidx/androidx)** | Declarative UI framework, `MaterialExpressiveTheme`, `ContainedLoadingIndicator`, `androidx.graphics.shapes`, Room, and DataStore. |
| **[fontTools](https://github.com/fonttools/fonttools)** | Static font instancing and Unicode subsetting for compact offline typography. |
