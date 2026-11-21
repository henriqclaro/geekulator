# Design System & Visual Specification — Geekulator

## 1. Design Philosophy

**Geekulator** pairs utilitarian mathematical clarity with tactile **Material 3 Expressive** craftsmanship.

- **Content Over Chrome:** Mathematical expressions, numbers, curves, and matrices are the visual focal point. Avoid unnecessary borders, drop shadows, ornamental dividers, or decorative status labels.
- **Tonal Depth Over Elevation:** Establish visual hierarchy exclusively through Material 3 tonal surface stepping (`surfaceContainerLowest` through `surfaceContainerHighest`) rather than elevation shadows or hairline outlines.
- **Tactile Restraint:** Animations and shape morphing must feel crisp, mechanical, and responsive—never bouncy, floaty, or theatrical.

---

## 2. Color System (Material You + Classic Blue Default)

### Dynamic Color & Theme Modes

- **Material You First:** On Android 12+ (`API 31+`), initialize the theme using `dynamicLightColorScheme(context)` and `dynamicDarkColorScheme(context)` by default.
- **User Override:** Provide a clean theme setting allowing users to switch between **Dynamic (Wallpaper)** and **Classic Blue (Default)**, as well as **System / Light / Dark** appearance.

### Classic Blue Fallback Palette (Seed: `#1967D2`)

When Dynamic Color is unavailable or disabled, use a crisp Cobalt/Royal Blue tonal palette engineered for high contrast and zero eye fatigue:

| Token Role                | Light Theme (`#F8F9FC` base) | Dark Theme (`#111318` base) | Usage                                                                    |
| :------------------------ | :--------------------------- | :-------------------------- | :----------------------------------------------------------------------- |
| `primary`                 | `#1967D2`                    | `#A8C7FA`                   | Primary commit (`=`), active selection indicators, primary plotted curve |
| `onPrimary`               | `#FFFFFF`                    | `#062E6F`                   | High-contrast glyph on `primary`                                         |
| `primaryContainer`        | `#D3E3FD`                    | `#0842A0`                   | Active `ALT` lock state, emphasized action pills                         |
| `onPrimaryContainer`      | `#041E49`                    | `#D3E3FD`                   | Label on `primaryContainer`                                              |
| `secondaryContainer`      | `#E1E3E8`                    | `#333740`                   | Arithmetic & algebraic operator keys (`+`, `−`, `×`, `÷`, `^`)           |
| `onSecondaryContainer`    | `#191C22`                    | `#E2E5EC`                   | Glyphs on operator keys                                                  |
| `tertiaryContainer`       | `#D7E3F8`                    | `#2B3A4E`                   | Clear (`C`), backspace (`⌫`), and structural parentheses keys            |
| `onTertiaryContainer`     | `#101C2B`                    | `#D7E3F8`                   | Glyphs on utility keys                                                   |
| `surface`                 | `#F8F9FC`                    | `#111318`                   | Root screen background                                                   |
| `surfaceContainerLowest`  | `#FFFFFF`                    | `#0C0E12`                   | 2D graphing canvas & matrix cell wells                                   |
| `surfaceContainerLow`     | `#F1F3F8`                    | `#191C22`                   | Expression display card & history items                                  |
| `surfaceContainer`        | `#EBEEF4`                    | `#1E2128`                   | Contextual function strip & scientific keys                              |
| `surfaceContainerHigh`    | `#E4E8F0`                    | `#282C35`                   | Standard numeric keys (`0`–`9`, `.`) & `FloatingToolbar`                 |
| `surfaceContainerHighest` | `#DDE1EA`                    | `#333741`                   | Pressed key state & modal sheets                                         |
| `outlineVariant`          | `#C4C7D0`                    | `#434750`                   | Subtle graph gridlines (`alpha = 0.25f`) and matrix brackets             |

### Color Restraint Rules

- **Zero Artificial Gradients or Glows:** Never use radial glows, neon blurs, or multi-stop decorative gradients on buttons or cards.
- **No Static Status Chips:** Do not render decorative pills or badges indicating mode state, engine status, or precision metadata inside the display card. Communicate state purely through active button fills and clean inline typography.

---

## 3. Typography & Mathematical Legibility

### Font & Tabular Alignment

- Use clean geometric/humanist sans-serif typography (`MaterialTheme.typography`) with **`fontFeatureSettings = "tnum"` (tabular figures)** enforced globally across all numbers, live previews, matrix cells, and axis ticks so digits never jitter horizontally as values update.

### Type Scale & Hierarchy

- **Active Expression Input:** `headlineLarge` (`32.sp`, `FontWeight.Normal`, `onSurface`), dynamically stepping down to `headlineMedium` (`26.sp`) and `titleLarge` (`22.sp`) as expression length increases so multi-term formulas remain legible without crowding.
- **Live Ghost Preview:** `headlineSmall` (`24.sp`, `FontWeight.Medium`, `onSurfaceVariant` at `0.72f` alpha), right-aligned below the expression.
- **Committed Result:** `displaySmall` (`36.sp`, `FontWeight.SemiBold`, `primary` or `onSurface`), tight tracking (`-0.5.sp`).
- **Keypad Primary Glyphs:** `titleLarge` (`22.sp`, `FontWeight.Medium`), with `fontScale` clamped to `1.15f` inside key buttons to preserve layout geometry.
- **Keypad Secondary Hints:** `labelSmall` (`11.sp`, `FontWeight.Normal`, `onSurfaceVariant` at `0.68f` alpha), anchored cleanly in the top-right corner of dual-function keys.

---

## 4. Shape System & Expressive Motion

### Corner Radius Hierarchy

- **Bottom Sheets & Large Modals:** `RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)`
- **Expression Display Surface:** `RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)` (seamless full-bleed top edge meeting the status bar)
- **`5×5` Keypad Keys:** `RoundedCornerShape(20.dp)` at rest
- **`FloatingToolbar` & Contextual Chips:** `CircleShape` (`50%` pill radius)

### `RoundedPolygon` Key Morphing (`androidx.graphics:graphics-shapes`)

- Dual and numeric keypad buttons use `RoundedPolygon` morphing on press: transitioning from a crisp rounded square (`cornerRadius = 0.28f`) at rest to a softer, fuller squircle (`cornerRadius = 0.48f`) while pressed, paired with a subtle tonal shift toward `surfaceContainerHighest`.
- The primary `SplitButtonLayout` (`=`) uses a pill-end geometry (`CircleShape` outer corners with a `6.dp` inner split gap between the commit action and the overflow trigger).

### Calibrated Spring Physics

Use deterministic, well-damped springs across all interactive transitions (avoid linear `tween()` animations):

- **Key Press & Shape Morph:** `spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium)`
- **Drawer, Sheet & `ALT` Flip Transitions:** `spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)`
- **2D Graph Pan/Zoom Settle:** `spring(dampingRatio = 0.90f, stiffness = Spring.StiffnessLow)`

---

## 5. Component & Layout Guidelines

### Expression Readout Card

- Occupies a fixed proportional height (`~34%` in portrait) inside a borderless `surfaceContainerLow` container with soft bottom corners (`28.dp`).
- Top utility row contains only essential, compact controls: angular unit cycler (`RAD` / `DEG` / `GRAD`), History icon button, Saved Variables icon button, and Settings icon button.
- Error feedback is quiet and contextual: syntax or dimensional errors highlight only the offending token span and show a single concise line in `error` color where the preview sits—never a modal alert or loud banner.

### `5×5` Tactile Keypad

- Maintain `8.dp` uniform spacing between keys and a minimum `48.dp × 48.dp` touch target.
- Keep glyph placement uncluttered: centered primary symbol, subtle top-right secondary hint, and zero extra borders around individual keys.
- Long-press variant popups (Gboard pattern) appear in a clean `surfaceContainerHighest` pill elevated above the touch point with `2.dp` tonal separation.

### Bottom `FloatingToolbar`

- Centered floating pill (`surfaceContainerHigh`, `64.dp` height) with `navigationBarsPadding()` and `12.dp` bottom margin.
- Active workspace destination uses a `secondaryContainer` pill indicator with icon + concise label; inactive destinations display clean `onSurfaceVariant` icons to prevent horizontal crowding.

### 2D Graphing & Matrix Surfaces

- **Graphing Canvas:** Uses `surfaceContainerLowest` background, subtle `outlineVariant` (`alpha = 0.22f`) major gridlines, `outlineVariant` (`alpha = 0.45f`) axes, and high-contrast categorical curve strokes (`2.5.dp` width, `StrokeCap.Round`) derived from `primary`, `tertiary`, and harmonized hue shifts.
- **Matrix Editor:** Clean grid of `surfaceContainerLowest` cells with `12.dp` corner radius and `8.dp` gaps, framed by minimal vector square brackets (`[ ]`) drawn in `onSurfaceVariant`.
