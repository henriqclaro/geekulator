# UI & Ergonomics Architecture — Geekulator

## 1. Three-Layer Spatial Layout

- **Macro Navigation (Retractable & Expandable Overlay `FloatingToolbar`):** Centered floating pill dock at the bottom of the screen respecting `navigationBarsPadding()`. Supports two fluid, gesture-responsive states:
  - **Compact (Retracted) Capsule (`38.dp`):** Default state sitting flush below the keypad with virtually zero wasted vertical gap. Displays the active workspace icon, label, and subtle page dots. Tapping or swiping up expands the dock; swiping left/right switches workspaces directly.
  - **Expanded Overlay Workspace Dock (`56.dp`):** Overlaps the bottom edge of the keypad (`zIndex(2f)`) without resizing or pushing the keypad. Displays all workspace destinations (`Expression`, `Graphing`, `Matrix`, and `Statistics`, plus future `CalculatorFeature` plugins), supports horizontal drag scrubbing across tabs with synchronized haptic ticks (`HapticFeedbackType.TextHandleMove`), and **auto-retracts after 3 seconds of inactivity or immediately upon any touch outside the toolbar container**. Never use top `TabRow` tabs to split basic math buttons.
- **Responsive Adaptation (`WindowSizeClass`):**
  - **Compact (Portrait Phone):** Vertical split — Expression Display (`~36%` height, internal scroll and dynamic font shrinking so long expressions never push the keypad off-screen) + Contextual Chip Strip (`~7%`) + `5×5` Expressive Keypad (`~57%`) + flush `38.dp` bottom retracted capsule (expanding as an overlay).
  - **Medium / Expanded (Landscape / Tablet / Foldable):** GNOME-inspired side-by-side split — Left pane holds the persistent Scientific/Calculus/Units palette; Right pane holds the Expression Display and `5×5` Keypad.

## 2. Accessible Hybrid Keypad (`5×5` Grid)

- **Geometry, Tonal Hierarchy & Legibility:** Maximum `5×5` visible grid with `8.dp` spacing, `>= 48.dp × 48.dp` touch targets, aspect-correct isotropic `RoundedPolygon` squircle geometry, and `fontScale` clamped to `1.15f` inside key labels. Dual-function keys render their primary symbol centered and a crisp secondary hint badge in the top-right corner, with balanced luminance across numeric, operator, and top-row utility keys.
- **Three-Way Input Parity (Zero Gesture-Only Features):**
  1. **Tap:** Inserts the primary symbol.
  2. **Swipe-Up (`detectVerticalDragGestures`):** Fast power-user shortcut inserting the secondary glyph with synchronized `HapticFeedbackType.TextHandleMove` and `RoundedPolygon` spring morph.
  3. **`ALT` / `2nd` Key (Accessibility Toggle):** Dedicated toggle key. Single tap activates one-shot `ALT` mode (smoothly interpolating all dual-keys in place to their secondary glyphs via a single shared spring and GPU `graphicsLayer` transforms, auto-reverting after one key press); double-tap locks `ALT` mode. Announces state changes via `Modifier.semantics` for TalkBack.
  4. **Long-Press Key Popups & `...` Overflow Drawer (Gboard Pattern):**
     - Long-pressing keys with symbol families (e.g., `(`, `=`, `π`, `^`, `<`) displays a floating Gboard-style variant selector pill directly above the finger.
     - Tapping the `...` (More) button on the contextual strip opens a full, searchable categorized symbol/function sheet (`Trig`, `Hyperbolic`, `Calculus`, `CAS`, `Units`, `Constants`, `Greek`) so 100% of functions are discoverable by tap alone.

## 3. Smart Expression Display & Progressive Disclosure

- **Cursor Scrubbing & Autocomplete:** Horizontal drag gesture across the formula bar moves the text cursor smoothly; typing alphabetic characters surfaces an inline autocomplete bar above the keypad.
- **Interactive Argument Chips:** Multi-parameter templates (e.g., `integrate(expr; var; a; b)`) render clickable parameter slots in the formula bar paired with a contextual `Next Slot →` key action.
- **Type-Driven Result Card (`EvalValue`):** Contextual actions appear dynamically on the committed result card based on the Rust return type (`Prime Factors` / `Scientific` for Scalars, `Polar Form` for Complex, clickable `Unit Badge` for Quantities, `Plot 2D` / `d/dx` / `Expand` for Symbolic expressions, and `det` / `inv` / `rref` for Matrices).
