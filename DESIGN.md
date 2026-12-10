# Design System, Expressive Motion & Visual Specification — Geekulator

## 1. Design Philosophy & Mandatory Animation Rule

**Geekulator** pairs utilitarian mathematical clarity with tactile **Material 3 Expressive** craftsmanship inspired by **Aperture** ([XDanfr/Aperture](https://github.com/XDanfr/Aperture)) for visual hierarchy, expressive color tokens, and interactive swatches/toggles, and **ImageToolbox** ([T8RIN/ImageToolbox](https://github.com/T8RIN/ImageToolbox)) for spring-driven micro-animations, positional container shapes, and interactive press morphing.

- **Animations Are Mandatory (Always Animate State Changes):** Every visual state change—key press, corner radius change, color palette switch, primary/secondary (`2nd`) glyph flip, live preview appearance, autocomplete bar expansion, floating toolbar tab selection, and settings toggle—**MUST** be animated. Never render abrupt, un-animated state jumps.
- **Accent-Tinted Tonal Depth:** Establish visual hierarchy through Material 3 tonal surface stepping (`surfaceContainerLowest` through `surfaceContainerHighest`) subtly tinted (`3%–8%` linear blend) with the active `primary` accent color (Aperture `apertureNeutrals` pattern), eliminating flat, lifeless monochrome gray surfaces.
- **Grouped Positional Geometry:** Stacked preference cards, history rows, and segmented controls use positional corner rounding (`ShapeDefaults.byIndex` from ImageToolbox)—generous outer corners (`24.dp`) paired with tight inner seams (`6.dp`) that morph smoothly on interaction.
- **Crisp Vector Iconography:** Never use bitmap emojis (such as `📈`) or raw unstyled text glyphs for UI controls. Always use crisp `ImageVector` icons inside tonal squircle/pill `IconShapeContainer` badges.

---

## 2. Color System (Material You + Aperture Expressive Palettes)

### Dynamic Color, Named Palettes & Cross-Fading (`Aperture` Pattern)

- **Material You First:** On Android 12+ (`API 31+`), initialize the theme using `dynamicLightColorScheme(context)` and `dynamicDarkColorScheme(context)` by default.
- **Expressive Multi-Palette Studio:** Provide user-selectable palettes inspired by `XDanfr/Aperture` (`ThemeOptions.kt` & `CompanionTheme.kt`):
  1. **Dynamic (Material You)** — Wallpaper-extracted tonal scheme
  2. **Classic Cobalt Blue (Default Fallback, `#1967D2`)** — High-clarity scientific cobalt palette
  3. **Aperture Purple (`#D0BCFF` / `#6750A4`)** — Signature expressive violet-indigo palette
  4. **Emerald Green (`#7DDA9A` / `#006D3B`)** — Crisp botanical Mint/Emerald contrast
  5. **Cinema Red (`#FFB4AB` / `#B3261E`)** — Warm crimson-amber mathematical studio palette
  6. **Sunset Orange (`#FFB86B` / `#9A4500`)** — High-warmth solar orange tonal palette
  7. **Ocean Teal (`#7CD8D2` / `#006A66`)** — Deep cyan-teal precision palette
  8. **Neon Pink (`#FFB0D0` / `#984062`)** — Expressive magenta-violet palette
- **Pure Black (AMOLED) Mode:** Optional toggle that lowers dark `surface` and `surfaceContainerLowest` to true OLED pitch black (`#000000`) while preserving accent-tinted elevated key containers.

### Reusable Snippet 1: Animated Expressive Theme & Accent-Tinted Neutrals (`Aperture`)

```kotlin
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AnimatedExpressiveTheme(
    targetScheme: ColorScheme,
    typography: Typography,
    shapes: Shapes,
    content: @Composable () -> Unit,
) {
    val motionScheme = remember { MotionScheme.expressive() }
    val colorSpec = remember(motionScheme) { motionScheme.fastEffectsSpec<Color>() }

    @Composable
    fun Color.anim(label: String): Color =
        animateColorAsState(targetValue = this, animationSpec = colorSpec, label = label).value

    val animatedScheme = targetScheme.copy(
        primary = targetScheme.primary.anim("primary"),
        onPrimary = targetScheme.onPrimary.anim("onPrimary"),
        primaryContainer = targetScheme.primaryContainer.anim("primaryContainer"),
        onPrimaryContainer = targetScheme.onPrimaryContainer.anim("onPrimaryContainer"),
        secondary = targetScheme.secondary.anim("secondary"),
        onSecondary = targetScheme.onSecondary.anim("onSecondary"),
        secondaryContainer = targetScheme.secondaryContainer.anim("secondaryContainer"),
        onSecondaryContainer = targetScheme.onSecondaryContainer.anim("onSecondaryContainer"),
        tertiary = targetScheme.tertiary.anim("tertiary"),
        onTertiary = targetScheme.onTertiary.anim("onTertiary"),
        tertiaryContainer = targetScheme.tertiaryContainer.anim("tertiaryContainer"),
        onTertiaryContainer = targetScheme.onTertiaryContainer.anim("onTertiaryContainer"),
        background = targetScheme.background.anim("background"),
        surface = targetScheme.surface.anim("surface"),
        onSurface = targetScheme.onSurface.anim("onSurface"),
        onSurfaceVariant = targetScheme.onSurfaceVariant.anim("onSurfaceVariant"),
        surfaceContainerLowest = targetScheme.surfaceContainerLowest.anim("surfaceContainerLowest"),
        surfaceContainerLow = targetScheme.surfaceContainerLow.anim("surfaceContainerLow"),
        surfaceContainer = targetScheme.surfaceContainer.anim("surfaceContainer"),
        surfaceContainerHigh = targetScheme.surfaceContainerHigh.anim("surfaceContainerHigh"),
        surfaceContainerHighest = targetScheme.surfaceContainerHighest.anim("surfaceContainerHighest"),
    )

    MaterialExpressiveTheme(
        colorScheme = animatedScheme,
        motionScheme = motionScheme,
        typography = typography,
        shapes = shapes,
        content = content,
    )
}

/** Tints neutral surface containers with the active primary accent so dark/light themes never look lifeless. */
fun ColorScheme.withAccentTintedSurfaces(
    isDark: Boolean,
    amoledPitchBlack: Boolean = false,
): ColorScheme {
    fun lerpColor(base: Color, tint: Color, fraction: Float): Color = Color(
        red = base.red + (tint.red - base.red) * fraction,
        green = base.green + (tint.green - base.green) * fraction,
        blue = base.blue + (tint.blue - base.blue) * fraction,
        alpha = 1f,
    )
    val accent = primary
    return if (isDark) {
        val rootSurface = if (amoledPitchBlack) Color.Black else lerpColor(surface, accent, 0.02f)
        copy(
            background = rootSurface,
            surface = rootSurface,
            surfaceContainerLowest = if (amoledPitchBlack) Color.Black else lerpColor(surfaceContainerLowest, accent, 0.02f),
            surfaceContainerLow = lerpColor(surfaceContainerLow, accent, 0.045f),
            surfaceContainer = lerpColor(surfaceContainer, accent, 0.065f),
            surfaceContainerHigh = lerpColor(surfaceContainerHigh, accent, 0.085f),
            surfaceContainerHighest = lerpColor(surfaceContainerHighest, accent, 0.11f),
        )
    } else {
        copy(
            surfaceContainerLow = lerpColor(surfaceContainerLow, accent, 0.025f),
            surfaceContainer = lerpColor(surfaceContainer, accent, 0.04f),
            surfaceContainerHigh = lerpColor(surfaceContainerHigh, accent, 0.055f),
            surfaceContainerHighest = lerpColor(surfaceContainerHighest, accent, 0.075f),
        )
    }
}
```

### Reusable Snippet 2: Tri-Color Palette Swatch (`ApertureThemeSwatch`)

```kotlin
@Composable
fun ExpressiveThemeSwatch(
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    isDynamicSweep: Boolean,
    dynamicSweepColors: List<Color>,
    outlineColor: Color,
    modifier: Modifier = Modifier,
    outlineWidth: Dp = 1.5.dp,
) {
    Canvas(modifier = modifier) {
        val strokeWidth = outlineWidth.toPx()
        if (isDynamicSweep && dynamicSweepColors.size >= 2) {
            drawCircle(brush = Brush.sweepGradient(dynamicSweepColors))
        } else {
            drawArc(color = primaryColor, startAngle = 180f, sweepAngle = 180f, useCenter = true)
            drawArc(color = secondaryColor, startAngle = 90f, sweepAngle = 90f, useCenter = true)
            drawArc(color = tertiaryColor, startAngle = 0f, sweepAngle = 90f, useCenter = true)
        }
        drawCircle(
            color = outlineColor,
            radius = size.minDimension / 2f - strokeWidth / 2f,
            style = Stroke(width = strokeWidth),
        )
    }
}
```

---

## 3. Mandatory Animations & Motion System (`ImageToolbox` + `Aperture`)

Every interactive widget and state change in Geekulator MUST use the following motion primitives:

### Reusable Snippet 3: Expressive Easing, Value Animation Extensions & Spring Specs (`ImageToolbox`)

```kotlin
// Custom cubic-bezier curves from T8RIN/ImageToolbox (Easing.kt)
val FancyTransitionEasing = CubicBezierEasing(0.48f, 0.19f, 0.05f, 1.03f)
val AlphaEasing = CubicBezierEasing(0.4f, 0.4f, 0.17f, 0.9f)
val PointToPointEasing = CubicBezierEasing(0.55f, 0.55f, 0f, 1f)
val SoftEasing = CubicBezierEasing(0.46f, 0.41f, 0.29f, 0.92f)

fun <T> expressiveSpringSpec(
    dampingRatio: Float = 0.65f,
    stiffness: Float = Spring.StiffnessMedium,
): SpringSpec<T> = spring(
    dampingRatio = dampingRatio,
    stiffness = stiffness,
)

@Composable
fun Float.animate(
    animationSpec: AnimationSpec<Float> = expressiveSpringSpec(),
    label: String = "FloatAnimation",
): Float = animateFloatAsState(
    targetValue = this,
    animationSpec = animationSpec,
    label = label,
).value

@Composable
fun Dp.animate(
    animationSpec: AnimationSpec<Dp> = expressiveSpringSpec(dampingRatio = 0.78f),
    label: String = "DpAnimation",
): Dp = animateDpAsState(
    targetValue = this,
    animationSpec = animationSpec,
    label = label,
).value

fun expressiveContentTransform(): ContentTransform =
    (fadeIn(animationSpec = tween(220, easing = AlphaEasing)) +
        scaleIn(initialScale = 0.92f, animationSpec = expressiveSpringSpec())) togetherWith
        (fadeOut(animationSpec = tween(150, easing = AlphaEasing)) +
            scaleOut(targetScale = 0.92f, animationSpec = tween(150, easing = PointToPointEasing)))
```

### Reusable Snippet 4: Positional Grouped Container Shapes & Interaction Morphing (`ImageToolbox`)

```kotlin
object ExpressiveShapeDefaults {
    @Composable
    fun byIndex(
        index: Int,
        size: Int,
        outerCorner: Dp = 24.dp,
        innerCorner: Dp = 6.dp,
    ): RoundedCornerShape {
        val allRounded = index == -1 || size <= 1
        val roundTop = allRounded || index == 0
        val roundBottom = allRounded || index == size - 1

        val topCorner = (if (roundTop) outerCorner else innerCorner).animate(label = "topCorner")
        val bottomCorner = (if (roundBottom) outerCorner else innerCorner).animate(label = "bottomCorner")

        return RoundedCornerShape(
            topStart = topCorner,
            topEnd = topCorner,
            bottomStart = bottomCorner,
            bottomEnd = bottomCorner,
        )
    }
}
```

### Reusable Snippet 5: Tactile Scale-Bounce & Tonal Border Container (`Aperture` + `ImageToolbox`)

```kotlin
@Composable
fun Modifier.expressivePressScale(
    isPressed: Boolean,
    pressedScale: Float = 0.93f,
    dampingRatio: Float = 0.65f,
    stiffness: Float = 450f,
): Modifier {
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = dampingRatio, stiffness = stiffness),
        label = "expressive_press_scale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun Modifier.expressiveContainer(
    shape: Shape,
    containerColor: Color,
    drawBorder: Boolean = true,
    borderAlpha: Float = 0.16f,
): Modifier {
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = borderAlpha)
    return this
        .clip(shape)
        .background(color = containerColor, shape = shape)
        .then(
            if (drawBorder) {
                Modifier.border(width = 1.dp, color = borderColor, shape = shape)
            } else {
                Modifier
            },
        )
}
```

### Motion & Clipping Guardrails (Anti-Regression)

- **Zero Final-Frame Layout Jumps on `AnimatedVisibility`:** Never apply spacing for a collapsible child via the parent container's `Arrangement.spacedBy(...)`. Place the `Spacer` or `padding` **inside** the `AnimatedVisibility` content block so spacing collapses smoothly to `0.dp` alongside the child instead of snapping abruptly on the final frame.
- **Rounded Container Clipping on Scrollable Containers:** Apply `Modifier.clip(RoundedCornerShape(20.dp..24.dp))` (matching the outer corner radius of inner `ExpressiveShapeDefaults` cards) to scrollable lists and workspace containers above the floating bottom dock so scrolled cards are framed cleanly by rounded corners instead of harsh straight edges or fade gradients.
- **Mandatory Shared `ExpressiveHapticSlider` Reuse:** Always use the shared `ExpressiveHapticSlider` (`ui/components/ExpressiveHapticSlider.kt`) for all continuous sliders across the application (settings, parameter sliders, customizers) instead of raw `Slider(...)`, ensuring consistent spring-animated pill thumbs and range-normalized tactile haptics. Never fire haptics on programmatic/auto-play slider animations (`hapticsEnabled = prefs.hapticsEnabled && !isPlaying`).

### Reusable Snippet 6: Tactile `ExpressiveToggle` (`Aperture`)

```kotlin
@Composable
fun ExpressiveToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "toggle_track",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "toggle_thumb",
    )
    val thumbSize by animateDpAsState(
        targetValue = if (checked) 24.dp else 16.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 400f),
        label = "toggle_thumb_size",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 400f),
        label = "toggle_thumb_offset",
    )

    Box(
        modifier = modifier
            .width(52.dp)
            .height(32.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(
                width = if (checked) 0.dp else 1.5.dp,
                color = if (checked) Color.Transparent else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(thumbSize)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}
```

### Material 3 Motion Extensions (`m3.material.io/styles/motion`)

The following complementary snippets cover contexts distinct from Snippets 1–6 (spatial vs. effects physics tokens, navigational transitions, and horizontal carousel edge scaling) without overriding any existing primitives above.

#### Reusable Snippet 7: M3 Spatial vs. Effects Spring Tokens (`M3MotionTokens`)

- **Spatial springs** animate position, scale, and bounds with controlled expressive overshoot.
- **Effects springs** animate non-geometric properties (opacity, color) with critical damping (`1.0f`, zero overshoot).

```kotlin
object M3MotionTokens {
    fun <T> fastSpatial(): SpringSpec<T> = spring(dampingRatio = 0.72f, stiffness = 700f)
    fun <T> defaultSpatial(): SpringSpec<T> = spring(dampingRatio = 0.75f, stiffness = 380f)
    fun <T> slowSpatial(): SpringSpec<T> = spring(dampingRatio = 0.80f, stiffness = 200f)

    fun <T> fastEffects(): SpringSpec<T> = spring(dampingRatio = 1.0f, stiffness = 1600f)
    fun <T> defaultEffects(): SpringSpec<T> = spring(dampingRatio = 1.0f, stiffness = 800f)
    fun <T> slowEffects(): SpringSpec<T> = spring(dampingRatio = 1.0f, stiffness = 400f)
}
```

#### Reusable Snippet 8: M3 Navigational Transitions (`Shared-Axis X/Y` & `Fade-Through`)

- Use `sharedAxisXTransform` for peer lateral navigation (tabs, keypad modes, steppers).
- Use `sharedAxisYTransform` for hierarchical vertical drill-down or category filter switches.
- Use `fadeThroughTransform` for structurally unrelated destinations or empty-to-populated swaps (sequential fade-out followed by fade-in + subtle scale-in).

```kotlin
fun sharedAxisXTransform(forward: Boolean = true): ContentTransform {
    val direction = if (forward) 1 else -1
    val spatial = M3MotionTokens.defaultSpatial<IntOffset>()
    val effects = M3MotionTokens.fastEffects<Float>()
    return (
        slideInHorizontally(animationSpec = spatial) { (it * 0.14f * direction).toInt() } +
            fadeIn(animationSpec = effects)
        ) togetherWith (
        slideOutHorizontally(animationSpec = spatial) { (-it * 0.14f * direction).toInt() } +
            fadeOut(animationSpec = effects)
        )
}

fun sharedAxisYTransform(forward: Boolean = true): ContentTransform {
    val direction = if (forward) 1 else -1
    val spatial = M3MotionTokens.defaultSpatial<IntOffset>()
    val effects = M3MotionTokens.fastEffects<Float>()
    return (
        slideInVertically(animationSpec = spatial) { (it * 0.12f * direction).toInt() } +
            fadeIn(animationSpec = effects)
        ) togetherWith (
        slideOutVertically(animationSpec = spatial) { (-it * 0.12f * direction).toInt() } +
            fadeOut(animationSpec = effects)
        )
}

fun fadeThroughTransform(): ContentTransform =
    (
        fadeIn(animationSpec = tween(durationMillis = 210, delayMillis = 90, easing = AlphaEasing)) +
            scaleIn(initialScale = 0.94f, animationSpec = M3MotionTokens.defaultSpatial())
        ) togetherWith fadeOut(animationSpec = tween(durationMillis = 90, easing = AlphaEasing))
```

#### Reusable Snippet 9: M3 Carousel Lateral & Vertical Edge Transitions (`carouselViewport` + `carouselEdgeItem` / `verticalCarouselEdgeItem`)

- **Horizontal strips:** Apply `carouselViewport` + `carouselEdgeItem(scrollState, viewport, itemKey)` to **all** horizontal scrollable chip/pill strips (contextual strip above the keypad, catalog category filters, unit converter categories, statistics selectors, autocomplete/action chips, and calculus quick bounds). On tap, invoke `carouselViewport.centerItem(scrollState, itemKey)` to smoothly spring-center the tapped pill inside the viewport (clamped naturally at scroll boundaries).
- **Vertical grouped lists:** Apply `verticalCarouselEdgeItem(listState, index)` (for `LazyColumn`) or `verticalCarouselEdgeItem(scrollState, viewport)` (for `verticalScroll`) exclusively to compact grouped card lists such as **History** and Converter **"All Units"** (and structurally equivalent grouped lists).
- Both variants run 100% in the GPU `graphicsLayer` phase (zero recomposition while scrolling), smoothly compressing and softening items as they enter or exit the viewport edges while keeping boundary items crisp at scroll rest.

```kotlin
val scrollState = rememberScrollState()
val carouselViewport = rememberCarouselViewportState()
val scope = rememberCoroutineScope()

Row(
    modifier = Modifier
        .fillMaxWidth()
        .carouselViewport(carouselViewport)
        .clip(PillShape)
        .horizontalScroll(scrollState),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    items.forEach { item ->
        Chip(
            onClick = { scope.launch { carouselViewport.centerItem(scrollState, item) } },
            modifier = Modifier.carouselEdgeItem(scrollState, carouselViewport, itemKey = item),
        )
    }
}
```

---

## 4. Typography & Mathematical Legibility

- Use clean geometric/humanist sans-serif typography (`MaterialTheme.typography`) with **`fontFeatureSettings = "tnum"` (tabular figures)** enforced globally across all numbers, live previews, matrix cells, and axis ticks so digits never jitter horizontally as values update.
- **Active Expression Input:** `headlineLarge` (`32.sp`, `FontWeight.Normal`, `onSurface`), dynamically stepping down to `headlineMedium` (`26.sp`) and `titleLarge` (`22.sp`) as expression length increases, animated via `animateContentSize()`.
- **Live Ghost Preview:** `headlineSmall` (`24.sp`, `FontWeight.Medium`, `onSurfaceVariant` at `0.78f` alpha), animated with `AnimatedContent(transitionSpec = { expressiveContentTransform() })`.
- **Committed Result:** `displaySmall` (`36.sp`, `FontWeight.SemiBold`, `primary`), tight tracking (`-0.5.sp`), animated with `AnimatedContent`.
- **Keypad Primary Glyphs:** `titleLarge` (`22.sp`, `FontWeight.SemiBold`), with `fontScale` clamped to `1.15f` inside key buttons and wrapped in `AnimatedContent` so toggling `2nd` (`ALT`) flips labels with a crisp spring transition.
- **Keypad Secondary Hints:** `labelSmall` (`11.sp`, `FontWeight.Medium`, `onSurfaceVariant` at `0.78f` alpha), anchored in the top-right corner of dual-function keys.
- **Inline Formula Visual Polish (`VisualTransformation`):** Keep plain-text cursor editing fast and predictable (no nested LaTeX box trees), while applying subtle typographic refinements in the display:
  - Render `∫` at `1.25em` scale and `d/dx` with clean italic differential variable styling.
  - Dim structural template punctuation (`,`, `;`, `dx`) slightly (`onSurface` at `0.65f` alpha) so bounds and integrands stand out effortlessly.
  - Highlight empty template slots (e.g., between `(` and `,`) with a soft accent-tinted `surfaceContainerHighest` pill background (`6.dp` corner radius) and highlight matching parenthesis pairs when adjacent to the cursor.
- **Boolean Validation Readout (`EvalValue::Boolean`):** Render localized truth values (`"True"` / `"False"` / `"Verdadeiro"` / `"Falso"`) in `displaySmall` (`32.sp`, `FontWeight.SemiBold`) using `primary` for `true` and `tertiary` (or `onSurfaceVariant`) for `false`, animated smoothly via `AnimatedContent(transitionSpec = { expressiveContentTransform() })`—never using loud alert banners or decorative status pills.

---

## 5. Component & Layout Guidelines

### Expression Readout Card

- Occupies `~34%` height in portrait inside an accent-tinted `surfaceContainerLow` container with `28.dp` bottom corners (`ExpressionDisplayShape`) and a subtle bottom tonal rim.
- Top utility row contains the animated angular unit pill (`RAD` / `DEG` / `GRAD`) with an active tonal indicator dot, plus crisp vector icon buttons inside `surfaceContainer` circular wells for History, Saved Variables, and Appearance Studio (Settings).

### `5×5` Tactile Expressive Keypad

- Maintain `8.dp` uniform spacing between keys and a minimum `48.dp × 48.dp` touch target.
- Every key combines:
  1. **Aspect-Correct Isotropic `RoundedPolygon` Morphing** (`androidx.graphics:graphics-shapes`) where corner radii are computed against `minOf(size.width, size.height)` so rectangular keys never distort into ellipses, and cached at rest (`progress == 0f`) to avoid redundant per-frame path allocations.
  2. **Single-Spring GPU-Accelerated `2nd` (`ALT`) Glyph Interpolation:** Rather than spawning 48 `AnimatedContent` subcompositions when toggling `2nd`, `ExpressiveKeypad` animates a single shared `altFlipProgress: Float` (`0f..1f`) and interpolates primary and secondary glyph scale, opacity, and vertical offset via `Modifier.graphicsLayer`.
  3. **Spring press scale physics** (`expressivePressScale`) controlled by the user's selected `MotionBounceMode` (`SUBTLE`, `EXPRESSIVE`, `BOUNCY`).
  4. **Balanced Luminance & Tonal Border Hierarchy:** Safeguards against monochrome Material You wallpapers by ensuring `primary` and container roles preserve expressive contrast, and prevents top-row utility keys (`2nd`, `(`, `)`, `C`, `⌫`) from glaring brighter than the primary `=` commit button.

### Retractable & Expandable Gesture-Driven `FloatingToolbar`

```kotlin
@Composable
fun RetractableExpressiveToolbar(
    activeFeature: CalculatorFeature,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelectFeature: (CalculatorFeature) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Supports 6 core workspaces (Expression, Graphing, Matrix, Statistics, Converter, Formulas)
    // plus dynamic CalculatorFeature plugins:
    // - 36.dp retracted capsule with active icon, 6 page dots, and chevron
    // - 54.dp expanded overlay dock with horizontal drag scrubbing and haptic ticks
}
```

### Unit Converter Surfaces

- **Dual Conversion Cards (`From` / `To`):** Built with `Modifier.expressiveContainer` (`surfaceContainerLow` at rest, `surfaceContainer` when actively focused for input, `24.dp` corner radius), tabular numerals (`tnum`), right-aligned value readout, and a tappable unit selector pill (`secondaryContainer` + `expressivePressScale`) displaying the unit symbol and localized name.
- **Swap Action:** Centered `44.dp` circular `secondaryContainer` button with a crisp `ImageVector` swap icon overlapping the seam between the `From` and `To` cards, animating a `180°` rotation via `expressiveSpringSpec()` on click.
- **Comparison Rows ("All Units"):** Grouped positional cards using `ExpressiveShapeDefaults.byIndex(index, size, outerCorner = 20.dp, innerCorner = 6.dp)` with `surfaceContainerLowest` fill, `expressivePressScale`, unit symbol, localized name, and tabular converted value—zero decorative status pills or bitmap emojis.

### Categorized Function & Unit Catalog Sheet (`...`)

- Organize entries under clear `titleSmall` section headers (`primary` color) instead of an ungrouped wall of chips.
- Render elementary single-argument functions (`sin( )`, `cos( )`, `ln( )`) as `48.dp`-high `surfaceContainer` pills styled with `expressiveContainer` and `expressivePressScale`.
- Render multi-parameter Calculus, CAS, Matrix, and Statistics templates as positional grouped cards (`ExpressiveShapeDefaults.byIndex`) with `surfaceContainerLow` fill featuring:

1. Localized title + clean inline template signature (`titleMedium` / `tnum`),
2. Concise one-line explanation (`bodySmall`, `onSurfaceVariant`),
3. A compact `secondaryContainer` example pill (`labelMedium` + `expressivePressScale`) that inserts a working formula on tap.

### Interactive Visual Customization Studio (`SettingsBottomSheet`)

- Features an **Interactive Live Preview Mini-Keypad & Readout Card** at the top so users can tap preview keys and immediately feel their chosen palette, corner geometry, border style, and bounce physics.
- Includes the **Aperture 8-Palette Swatch Grid** (`ExpressiveThemeSwatch`), **Appearance Mode** (`System` / `Light` / `Dark`), **Pure Black (AMOLED) Toggle** (`ExpressiveToggle`), **Corner Roundness Slider**, **Spring Bounce Preset Selector**, **Tonal Key Borders Toggle**, and **Haptic Feedback Toggle**, all organized inside ImageToolbox-style positional grouped cards (`ExpressiveShapeDefaults.byIndex`).

### Dedicated Integral Composer Panel (`IntegralBuilderPanel`)

- Occupies the exact `5×5` keypad footprint (`~57%` portrait height) inside a smooth `expressiveContentTransform()` transition, preserving the Expression Readout Card above and the `RetractableExpressiveToolbar` below.
- **Vertical Hierarchy:**
  1. **Header Row:** Crisp `ImageVector` integral icon badge (`IconShapeContainer`), localized title, and a `Close` icon button (`expressivePressScale`) to return to the keypad.
  2. **Function Input Card (`Função`):** Borderless `expressiveContainer` (`surfaceContainerLow`, `20.dp` corner radius, highlighted with a `1.5.dp` `primary` border when actively focused) with tabular numerals (`tnum`) and a trailing `secondaryContainer` differential chip (`dx`).
  3. **Grouped Limits Container (`Limites`):** Two stacked positional fields (`a` and `b`) styled with `ExpressiveShapeDefaults.byIndex(index, 2, outerCorner = 20.dp, innerCorner = 6.dp)` and `surfaceContainerLowest` wells. When **Indefinite** is checked, animate opacity (`0.38f`) and collapse/disable interaction smoothly using `expressiveSpringSpec(dampingRatio = 0.78f)`.
  4. **Indefinite Toggle Row (`Indefinida`):** Clean tactile row with Material 3 `Checkbox` (or `ExpressiveToggle`) and `expressivePressScale`.
  5. **Docked Compact Entry & Action Bar:** Provides quick mathematical input keys (`0`–`9`, `x`, `π`, `∞`, `^`, `(`, `)`, `+`, `−`, `×`, `÷`, `⌫`) while a field is focused, alongside a primary `primary` pill **Insert** button (`expressivePressScale`).

### Math & Physics Formulas Surfaces (`Formulas`)

- **Highlighted Hero Formula Card (`FormulaHeroCard`):** Accent-tinted `expressiveContainer` (`surfaceContainer`, `24.dp` corner radius) featuring a subtle `primary` tonal accent strip, localized title, and the active equation rendered in crisp `headlineMedium` tabular typography (`tnum`). Transitions between isolated variable rearrangements using `AnimatedContent(transitionSpec = { sharedAxisXTransform() })`.
- **Variable Isolation Pills:** Horizontal `carouselViewport` + `carouselEdgeItem` strip of selectable variable chips; the active isolated target variable uses `primary` fill (`onPrimary` text) with `expressivePressScale`, while known variables use `surfaceContainerHigh`.
- **Parameter & Solved Cards:** Known variable inputs use `ExpressiveShapeDefaults.byIndex` (`surfaceContainerLow`, `1.5.dp` `primary` outline when focused) with trailing `secondaryContainer` unit pills (`m/s`, `kg`, `J`). The solved target output sits in a prominent `primaryContainer` card (`20.dp` corner radius) with `headlineSmall` `tnum` readout—zero decorative status badges or bitmap emojis.
