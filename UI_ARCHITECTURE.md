# UI & Ergonomics Architecture — Geekulator

## 1. Three-Layer Spatial Layout

- **Macro Navigation (`FloatingToolbar`):** Centered floating pill at the bottom of the screen respecting `navigationBarsPadding()`. Switches between independent workspaces: `Expression`, `Graphing`, `Matrix`, and `Statistics` (plus future `CalculatorFeature` plugins such as `Programmer` and `Financial`). Never use top `TabRow` tabs to split basic math buttons.
- **Responsive Adaptation (`WindowSizeClass`):**
  - **Compact (Portrait Phone):** Vertical split — Expression Display (`~34%` height, internal scroll and dynamic font shrinking so long expressions never push the keypad off-screen) + Contextual Chip Strip (`~7%`) + `5×5` Expressive Keypad (`~45%`) + Bottom `FloatingToolbar` (`~8%`).
  - **Medium / Expanded (Landscape / Tablet / Foldable):** GNOME-inspired side-by-side split — Left pane holds the persistent Scientific/Calculus/Units palette; Right pane holds the Expression Display and `5×5` Keypad.

## 2. Accessible Hybrid Keypad (`5×5` Grid)

- **Geometry & Legibility:** Maximum `5×5` visible grid with `8.dp` spacing, `>= 48.dp × 48.dp` touch targets, and `fontScale` clamped to `1.15f` inside key labels. Each dual-function key renders its primary symbol centered and a subtle secondary hint glyph in the top-right corner.
- **Three-Way Input Parity (Zero Gesture-Only Features):**
  1. **Tap:** Inserts the primary symbol.
  2. **Swipe-Up (`detectVerticalDragGestures`):** Fast power-user shortcut inserting the secondary glyph with synchronized `HapticFeedbackType.TextHandleMove` and `RoundedPolygon` spring morph.
  3. **`ALT` / `2nd` Key (Accessibility Toggle):** Dedicated toggle key. Single tap activates one-shot `ALT` mode (flips all dual-keys in place to their secondary glyphs using `primaryContainer` fill, auto-reverting after one key press); double-tap locks `ALT` mode. Announces state changes via `Modifier.semantics` for TalkBack.
  4. **Long-Press Key Popups & `...` Overflow Drawer (Gboard Pattern):**
     - Long-pressing keys with symbol families (e.g., `(`, `=`, `π`, `^`, `<`) displays a floating Gboard-style variant selector pill directly above the finger.
     - Tapping the `...` (More) button on the contextual strip opens a full, searchable categorized symbol/function sheet (`Trig`, `Hyperbolic`, `Calculus`, `CAS`, `Units`, `Constants`, `Greek`) so 100% of functions are discoverable by tap alone.

## 3. Smart Expression Display & Progressive Disclosure

- **Cursor Scrubbing & Autocomplete:** Horizontal drag gesture across the formula bar moves the text cursor smoothly; typing alphabetic characters surfaces an inline autocomplete bar above the keypad.
- **Interactive Argument Chips:** Multi-parameter templates (e.g., `integrate(expr; var; a; b)`) render clickable parameter slots in the formula bar paired with a contextual `Next Slot →` key action.
- **Type-Driven Result Card (`EvalValue`):** Contextual actions appear dynamically on the committed result card based on the Rust return type (`Prime Factors` / `Scientific` for Scalars, `Polar Form` for Complex, clickable `Unit Badge` for Quantities, `Plot 2D` / `d/dx` / `Expand` for Symbolic expressions, and `det` / `inv` / `rref` for Matrices).
