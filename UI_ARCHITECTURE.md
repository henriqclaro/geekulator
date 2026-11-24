# UI & Ergonomics Architecture — Geekulator

## 1. Three-Layer Spatial Layout

- **Macro Navigation (Retractable & Expandable Overlay `FloatingToolbar`):** Centered floating pill dock at the bottom of the screen respecting `navigationBarsPadding()`. Supports two fluid, gesture-responsive states across all **6 core workspaces** (`Expression`, `Graphing`, `Matrix`, `Statistics`, `Converter`, and `Formulas`, plus future `CalculatorFeature` plugins):
  - **Compact (Retracted) Capsule (`36.dp`):** Default state sitting flush below the active workspace with virtually zero wasted vertical gap. Displays the active workspace icon, 6 subtle page dots, and the expansion chevron (`▴`). Tapping **anywhere** on the retracted capsule (icon, center dots, or chevron) or swiping up expands the dock; swiping horizontally anywhere across the full-width bottom dock container (not just the pill itself) switches workspaces directly.
  - **Expanded Overlay Workspace Dock (`54.dp`):** Overlaps the bottom edge of the keypad (`zIndex(2f)`) without resizing or pushing layout content. Displays all workspace destinations, supports horizontal drag scrubbing across tabs with synchronized haptic ticks (`HapticFeedbackType.TextHandleMove`), and **auto-retracts after 3 seconds of inactivity or immediately upon any touch outside the toolbar container**. Never use top `TabRow` tabs to split basic math buttons.
  - **Top-Anchored History Drawer (`HistoryTopSheet`):** Calculation history slides down from the top edge (`ExpressionDisplayShape` bottom corners, drag-up-to-dismiss handle) rather than a bottom sheet, and responds directly to pulling down on the top display container (`RichMathEditor`) in the Expression workspace.
- **Responsive Adaptation (`WindowSizeClass`):**
  - **Compact (Portrait Phone):** Vertical split — Expression Display (`~36%` height, internal scroll and dynamic font shrinking so long expressions never push the keypad off-screen) + Contextual Chip Strip (`~7%`) + `5×5` Expressive Keypad (`~57%`) + flush `38.dp` bottom retracted capsule (expanding as an overlay).
  - **Medium / Expanded (Landscape / Tablet / Foldable):** GNOME-inspired side-by-side split — Left pane holds the persistent Scientific/Calculus/Units palette; Right pane holds the Expression Display and `5×5` Keypad.

## 2. Invariant-Core & Contextual Keypad Architecture (`5×5` Grid)

- **Geometry & Legibility:** Fixed `5×5` visible grid of 25 uniform `1×1` keys with `8.dp` spacing, `>= 48.dp × 48.dp` touch targets, and `fontScale` clamped to `1.15f` inside key labels.
- **Invariant Anchor Zone (21 Fixed Keys):** Digits (`0`–`9`), decimal point (`.`), percentage (`%` at `Row 5, Col 4`), basic arithmetic operators (`+`, `−`, `×`, `÷`), grouping/editing keys (`(`, `)`, `C`, `⌫`), and the standard single-cell commit key (`=` at `Row 5, Col 5`, with no split dropdown indicator) NEVER change position or disappear across keypad modes, preserving muscle memory and preventing duplicate keys.
- **Contextual Keypad Modes (Cycle + Direct Long-Press):**
  - The top-left mode key (`Row 1, Col 1`) controls the active contextual keypad mode (`Sci`, `Im ∠`, `∫ dx`, `SI`).
  - **Single Tap:** Cycles sequentially to the next keypad mode with `spring()` shape morphing and synchronized crossfade of the contextual keys.
  - **Long-Press:** Opens a floating Material 3 Expressive popup menu directly anchored to the key, allowing immediate one-gesture selection of any specific mode.
  - **Synchronized Contextual Slots:** Switching modes updates the 3 contextual grid slots (`Row 2 Col 5`, `Row 3 Col 5`, `Row 5 Col 3`) and the 6 leading pills of the top Contextual Chip Strip in lockstep:
    1. **`Sci` (Scientific):** Grid `^` (`√`), `π` (`e`), `x` (`y`) | Strip `sin`, `cos`, `tan`, `ln`, `log`, `√`.
    2. **`Im ∠` (Complex & Phasors):** Grid `^` (`π`), `∠` (`°`), `i` (`|z|`) | Strip `re`, `im`, `conj`, `arg`, `|z|`, `polar`.
    3. **`∫ dx` (Calculus & CAS):** Grid `^` (`√`), `;` (`=`), `x` (`y`) | Strip `d/dx`, `∫`, `∑`, `∏`, `solve`, `expand`.
    4. **`SI` (Units & Constants):** Grid `^` (`e`), `to` (`π`), `Ans` (`x`) | Strip `km`, `m/s`, `N`, `J`, `W`, `c`.
- **Three-Way Input Parity:**
  1. **Tap** inserts the primary glyph of any key.
  2. **Swipe-Up** on dual keys inserts the subtle top-right secondary glyph with haptic feedback (including `≠` on `=` and `‰` on `%`).
  3. **Cycle / Long-Press Mode Key, `=` Long-Press Variants (`≠`, `==`, `<`, `≤`, `>`, `≥`), & `...` Overflow Sheet:** Every function, relational operator, and logical connective remains reachable via simple taps without relying on swipe gestures.

## 3. Natural Inline Notation, Integral Composer & Catalog Sheet

- **Wolfram-Inspired Natural Inline Syntax (Zero LaTeX Box-Editor Overhead):**
  - The parser and templates use clean, self-documenting inline mathematical notation:
    - **Percentage (`%`):** Supports standalone postfix scaling (`50%` $\rightarrow$ `0.5`, `(20 + 30)%` $\rightarrow$ `0.5`), multiplicative scaling (`200 * 10%` $\rightarrow$ `20`), and calculator-intuitive additive/subtractive percentage (`200 + 10%` $\rightarrow$ `220`, `200 - 15%` $\rightarrow$ `170`).
    - **Relational & Logical Validation:** Supports `>`, `>=` (`≥`), `<`, `<=` (`≤`), `!=` (`≠`, `<>`), and `==` (distinguishing top-level `x = 5` variable assignment from `==` equality checks), **chained inequalities** (`0 < x <= 10`, `0 <= 50 cm < 1 m`), boolean connectives (`and`/`&&`/`∧`, `or`/`||`/`∨`, `xor`/`⊕`, `not`/`!`/`¬`), and piecewise conditional `if(cond; then_expr; else_expr)`.
    - **Symbolic Derivative:** `d/dx(x^3 * sin(x))` (supports any differential variable `d/dt(...)`, `d/dy(...)`).
    - **Point Derivative:** `d/dx(x^3 * sin(x)) | x = 2` (with `nderiv(...)` retained as a parser alias).
    - **Definite Integral:** `∫(a, b) sin(x) dx` (auto-detects the integration variable from the trailing differential `dx`/`dt`/`du` and supports `,` or `;` between bounds; `integrate(expr; var; a; b)` retained as an alias).
    - **Indefinite Integral:** `∫ sin(x) dx` (no parenthesized bounds; `integrate(expr; var)` retained as an alias). Evaluates symbolically with an appended `+ C` constant of integration.
    - **Summation & Product:** `∑(k = 1, 10) k^2` and `∏(k = 1, 5) k`.
    - **Equation Solver:** `solve(x^2 - 2 = 0, x)` or `solve(x^2 - 2 = 0, x, 1.5)`.
- **Dedicated Calculus Composer Panels (`IntegralBuilderPanel` & `DerivativeBuilderPanel`):**
  - Selecting `∫` or `d/dx` from the contextual chip strip, keypad swipe, or catalog hides the top `ContextualFunctionStrip` and smoothly transitions the `5×5` keypad zone into the dedicated composer (`expressiveContentTransform()`), sharing a docked compact math keypad (with an `f(x)` catalog shortcut below `π` and `GeekulatorIcons.Backspace`) so the system QWERTY keyboard never pops up:
    - **Integral Composer (`IntegralBuilderPanel`):** Function (`f(x)`) + cycling `dx` pill → collapsible Limits (`a`, `b` + quick chips `0`, `1`, `π`, `-1`, `2`) → **Indefinite** checkbox (collapses Limits via `expressiveSpringSpec(0.78f)` and switches `∫(a, b) f(x) dx` ↔ `∫ f(x) dx`) + primary **Insert** pill.
    - **Derivative Composer (`DerivativeBuilderPanel`):** Function (`f(x)`) + cycling `dx` pill → collapsible **Evaluation Point** (`x = a` + quick chips `0`, `1`, `π`, `-1`, `2`) → **Symbolic** checkbox (collapses Evaluation Point via `expressiveSpringSpec(0.78f)` and switches `d/dx(f(x)) | x = a` ↔ `d/dx(f(x))`) + primary **Insert** pill.
    - **Summation & Product Composer (`SeriesBuilderPanel`):** Function (`f(k)`) + cycling index pill (`k`, `n`, `i`, `j`) → Limits (`Start (k =)` and `End (b)` + quick chips `0`, `1`, `5`, `10`, `20`) → live notation preview + primary **Insert** pill (`∑(k = a, b) f(k)` / `∏(k = a, b) f(k)`). All composers share the dynamic compact keypad where `x`, `eˣ`, `1/x`, and `x²` animate smoothly to match the active variable.
- **Type-Driven Result Card & `Plot 2D` Constant Stripping (`EvalValue`):**
  - Contextual actions appear dynamically on the committed result card based on the Rust return type (`Boolean` displays localized `"True"` / `"False"`; `Prime Factors` / `Scientific` for Scalars, `Polar Form` for Complex, clickable `Unit Badge` for Quantities, `Plot 2D` / `d/dx` / `Expand` for Symbolic expressions, and `det` / `inv` / `rref` for Matrices).
  - When tapping **`Plot 2D`** on an indefinite integral result (e.g., `x^2 / 2 + C`), the UI automatically passes the Rust-provided `plottable_expression` (`x^2 / 2`, omitting `+ C`) to the Graphing workspace so the principal antiderivative plots immediately without unbound-variable errors.
- **Inviting Categorized `...` Catalog Sheet:**
  - Organizes entries under clear category headers (`Calculus`, `Symbolic CAS`, `Logic & Relations`, `Trigonometry`, `Hyperbolic`, `Linear Algebra`, `Statistics`, `Units`, `Constants`) with instant search and tappable working example pills.
  - Multi-argument and advanced operators render structured positional cards (`ExpressiveShapeDefaults.byIndex`) showing the clean syntax template, a concise localized description, and a **tappable working example pill** (e.g., `∫(0, π) sin(x) dx`) that users can insert and evaluate immediately.
- **Type-Driven Result Card (`EvalValue`):** Contextual actions appear dynamically on the committed result card based on the Rust return type (`Prime Factors` / `Scientific` for Scalars, `Polar Form` for Complex, clickable `Unit Badge` for Quantities, `Plot 2D` / `d/dx` / `Expand` for Symbolic expressions, and `det` / `inv` / `rref` for Matrices).

## 4. Dedicated Unit Converter Workspace (`Converter`)

- **Purpose:** Complements inline expression unit math (`(120 km/h) to m/s`) with an exploratory conversion workspace supporting both 1-to-1 bidirectional conversion and simultaneous multi-unit comparison across 16 physical and digital categories.
- **Spatial Structure:**
  - **Category Selector Strip:** Horizontal scrollable pill strip (plus searchable category picker sheet) covering Digital Storage (`b`, `B`, `KB`–`EB`, `KiB`–`EiB`), Data Transfer Rate, Length, Mass, Time, Frequency, Area, Volume, Speed, Temperature (affine), Pressure, Energy, Power, Force, Angle, and Fuel Economy (non-linear reciprocal `km/L` $\leftrightarrow$ `L/100km` $\leftrightarrow$ `mpg`).
  - **Dual Conversion Cards (`From` / `To`):** Stacked in Portrait (`Compact`) or side-by-side in Landscape (`Medium`/`Expanded`), separated by a centered `44.dp` circular **Swap** `ImageVector` button with `180°` `expressiveSpringSpec()` rotation. Tapping either card focuses it for direct numeric entry and opens a searchable unit selector sheet for that category.
  - **Live "All Units" Comparison List:** Below the target card, displays real-time converted values for every unit in the active category (computed in a single batch FFI call) inside positional grouped rows (`ExpressiveShapeDefaults.byIndex`), allowing one-tap copy or promotion to the primary target card.
  - **Compact Numeric Keypad:** Clean `4×4` numeric/utility keypad (`0`–`9`, `.`, `±`, `⌫`, `C`, `EE`, and `Send to Expression` `ImageVector` action) built with `MorphingExpressiveKey` and `expressivePressScale`, transferring `<value> <unit>` directly into the main calculator workspace.

  ## 5. Dedicated Math & Physics Formulas Workspace (`Formulas`)

- **Purpose:** Provides an inviting, searchable library of the most essential closed-form **Physics** (primary focus) and **Mathematics** equations—deliberately excluding calculus-heavy differential/integral formulas for now—with interactive **symbolic variable isolation** and real-time unit-aware calculation.
- **Spatial Structure:**
  - **Catalog Browsing & Search (`Compact` / `Expanded`):**
    - Top instant search field filtering formulas by localized title, symbol, or domain keyword.
    - Horizontal category strip (`carouselViewport` + `carouselEdgeItem`) organized into Physics-first categories (_Kinematics_, _Dynamics & Forces_, _Work, Energy & Power_, _Impulse & Momentum_, _Circular Motion & Gravitation_, _Statics & Torque_, _Hydrostatics_, _Thermal & Calorimetry_, _Ideal Gases & Thermodynamics_, _Waves & Acoustics_, _Geometric Optics_, _Electrostatics_, _Circuits & Electrodynamics_, _Electromagnetism_) followed by Mathematics (_Plane Geometry_, _Solid Geometry_, _Trigonometry_, _Algebra & Quadratics_, _Sequences_, _Analytic Geometry_).
    - Formula list rendered as positional grouped cards (`ExpressiveShapeDefaults.byIndex`) displaying the title and canonical formula preview.
  - **Formula Solver & Interactive Variable Isolation View:**
    - **Highlighted Hero Formula Card (`FormulaHeroCard`):** Prominent top card displaying the active equation in large tabular typography (`headlineMedium` / `displaySmall`). Whenever the user selects a different target variable to isolate, the hero equation animates smoothly (`sharedAxisXTransform()`) into its symbolically rearranged form (e.g., `E_k = (1/2) · m · v²` $\rightarrow$ `v = √(2 · E_k / m)`).
    - **Target Variable Selector ("Isolate Variable"):** Horizontal `carouselViewport` row of variable pills (`[ E_k ]`, `[ m ]`, `[ v ]`) allowing one-tap selection of which variable to isolate and solve for.
    - **Known Variable Input Cards & Live Solved Output:** Remaining variables appear as stacked positional cards (`ExpressiveShapeDefaults.byIndex`) displaying the symbol, localized physical meaning, and tappable SI unit badge (automatically converting compatible input units such as `km/h` $\rightarrow$ `m/s` via the Rust unit engine). Tapping any input field opens a docked compact math/constants keypad (`0`–`9`, `.`, `±`, `EE`, `π`, `g`, `c`, `G`, `k_0`, `R`, `⌫`) while keeping the Hero Formula Card visible above.
    - **Solved Result Card & Expression Transfer:** Displays the calculated target variable in real time with its unit and a **"Send to Expression"** `ImageVector` action to transfer either the isolated formula or the computed value to the main calculator.
