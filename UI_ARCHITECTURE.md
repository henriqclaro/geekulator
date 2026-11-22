# UI & Ergonomics Architecture — Geekulator

## 1. Three-Layer Spatial Layout

- **Macro Navigation (Retractable & Expandable Overlay `FloatingToolbar`):** Centered floating pill dock at the bottom of the screen respecting `navigationBarsPadding()`. Supports two fluid, gesture-responsive states:
  - **Compact (Retracted) Capsule (`38.dp`):** Default state sitting flush below the keypad with virtually zero wasted vertical gap. Displays the active workspace icon, label, and subtle page dots. Tapping or swiping up expands the dock; swiping left/right switches workspaces directly.
  - **Expanded Overlay Workspace Dock (`56.dp`):** Overlaps the bottom edge of the keypad (`zIndex(2f)`) without resizing or pushing the keypad. Displays all workspace destinations (`Expression`, `Graphing`, `Matrix`, and `Statistics`, plus future `CalculatorFeature` plugins), supports horizontal drag scrubbing across tabs with synchronized haptic ticks (`HapticFeedbackType.TextHandleMove`), and **auto-retracts after 3 seconds of inactivity or immediately upon any touch outside the toolbar container**. Never use top `TabRow` tabs to split basic math buttons.
- **Responsive Adaptation (`WindowSizeClass`):**
  - **Compact (Portrait Phone):** Vertical split — Expression Display (`~36%` height, internal scroll and dynamic font shrinking so long expressions never push the keypad off-screen) + Contextual Chip Strip (`~7%`) + `5×5` Expressive Keypad (`~57%`) + flush `38.dp` bottom retracted capsule (expanding as an overlay).
  - **Medium / Expanded (Landscape / Tablet / Foldable):** GNOME-inspired side-by-side split — Left pane holds the persistent Scientific/Calculus/Units palette; Right pane holds the Expression Display and `5×5` Keypad.

## 2. Invariant-Core & Contextual Keypad Architecture (`5×5` Grid)

- **Geometry & Legibility:** Fixed `5×5` visible grid with `8.dp` spacing, `>= 48.dp × 48.dp` touch targets, and `fontScale` clamped to `1.15f` inside key labels.
- **Invariant Anchor Zone (20 Fixed Keys):** Digits (`0`–`9`), decimal point (`.`), basic arithmetic operators (`+`, `−`, `×`, `÷`), grouping/editing keys (`(`, `)`, `C`, `⌫`), and the commit `SplitButtonLayout` (`=`) NEVER change position or disappear across keypad modes, preserving muscle memory and preventing duplicate keys.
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
  2. **Swipe-Up** on dual keys inserts the subtle top-right secondary glyph with haptic feedback.
  3. **Cycle / Long-Press Mode Key + `...` Overflow Sheet:** Every function and symbol remains reachable via simple taps without relying on swipe gestures.

## 3. Smart Expression Display & Progressive Disclosure

- **Cursor Scrubbing & Autocomplete:** Horizontal drag gesture across the formula bar moves the text cursor smoothly; typing alphabetic characters surfaces an inline autocomplete bar above the keypad.
- **Interactive Argument Chips:** Multi-parameter templates (e.g., `integrate(expr; var; a; b)`) render clickable parameter slots in the formula bar paired with a contextual `Next Slot →` key action.
- **Type-Driven Result Card (`EvalValue`):** Contextual actions appear dynamically on the committed result card based on the Rust return type (`Prime Factors` / `Scientific` for Scalars, `Polar Form` for Complex, clickable `Unit Badge` for Quantities, `Plot 2D` / `d/dx` / `Expand` for Symbolic expressions, and `det` / `inv` / `rref` for Matrices).
