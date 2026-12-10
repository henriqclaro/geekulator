package com.geekulator.app.ui.features.matrix

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.geekulator.app.R
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.ui.components.WorkspaceSettingsButton
import com.geekulator.app.ui.features.calculator.DisplayNumberFormatter
import com.geekulator.app.ui.features.calculator.LocalizedError
import com.geekulator.app.ui.theme.ExpressionDisplayShape
import com.geekulator.app.ui.theme.LocalUserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.expressiveContainer
import com.geekulator.app.ui.theme.expressiveContentTransform
import com.geekulator.app.ui.theme.expressivePressScale
import com.geekulator.app.ui.theme.expressiveSpringSpec

private val MATRIX_SLOTS = listOf("A", "B", "C")
private const val MIN_MATRIX_DIM = 1
private const val MAX_MATRIX_DIM = 6
private const val MINUS_SIGN = "−"
private const val PLUS_SIGN = "+"
private const val TIMES_SIGN = "×"

/**
 * Formats an `m × n` grid of cell strings into canonical Rust parser matrix literal syntax
 * (e.g., `[[1, 2], [3, 4]]`).
 */
fun formatMatrixLiteral(
    rows: Int,
    cols: Int,
    cellProvider: (Int, Int) -> String,
): String {
    val rowStrings = (0 until rows).map { r ->
        val colsText = (0 until cols).joinToString(", ") { c ->
            cellProvider(r, c).trim().replace(',', '.').ifEmpty { "0" }
        }
        "[$colsText]"
    }
    return "[${rowStrings.joinToString(", ")}]"
}

private sealed interface MatrixDecompDisplay {
    data class Lu(val result: com.geekulator.app.domain.model.MatrixLuDecomposition) : MatrixDecompDisplay
    data class Qr(val result: com.geekulator.app.domain.model.MatrixQrDecomposition) : MatrixDecompDisplay
    data class Svd(val result: com.geekulator.app.domain.model.MatrixSvdAnalysis) : MatrixDecompDisplay
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MatrixWorkspaceScreen(
    resultValue: CalcValue?,
    resultDisplay: String?,
    error: LocalizedError?,
    onExecuteExpression: (String) -> Unit,
    onDecomposeLu: (Int, Int, List<Double>, (com.geekulator.app.domain.model.MatrixLuDecomposition) -> Unit) -> Unit = { _, _, _, _ -> },
    onDecomposeQr: (Int, Int, List<Double>, (com.geekulator.app.domain.model.MatrixQrDecomposition) -> Unit) -> Unit = { _, _, _, _ -> },
    onDecomposeSvd: (Int, Int, List<Double>, (com.geekulator.app.domain.model.MatrixSvdAnalysis) -> Unit) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current

    var activeSlot by rememberSaveable { mutableStateOf("A") }
    val slotDims = remember {
        mutableStateMapOf(
            "A" to (2 to 2),
            "B" to (2 to 2),
            "C" to (2 to 2),
        )
    }
    val rows = slotDims[activeSlot]?.first ?: 2
    val cols = slotDims[activeSlot]?.second ?: 2
    fun setRows(newRows: Int) {
        slotDims[activeSlot] = newRows.coerceIn(MIN_MATRIX_DIM, MAX_MATRIX_DIM) to cols
    }
    fun setCols(newCols: Int) {
        slotDims[activeSlot] = rows to newCols.coerceIn(MIN_MATRIX_DIM, MAX_MATRIX_DIM)
    }

    // Per-slot cell values keyed by "$slot:$r:$c"
    val cellValues = remember {
        mutableStateMapOf(
            "A:0:0" to "1",
            "A:0:1" to "2",
            "A:1:0" to "3",
            "A:1:1" to "4",
            "B:0:0" to "5",
            "B:0:1" to "6",
            "B:1:0" to "7",
            "B:1:1" to "8",
            "C:0:0" to "1",
            "C:0:1" to "0",
            "C:1:0" to "0",
            "C:1:1" to "1",
        )
    }

    fun getCell(r: Int, c: Int): String = cellValues["$activeSlot:$r:$c"] ?: "0"
    fun setCell(r: Int, c: Int, v: String) {
        cellValues["$activeSlot:$r:$c"] = v
    }

    fun literalForSlot(slot: String): String {
        val (sr, sc) = slotDims[slot] ?: (2 to 2)
        return formatMatrixLiteral(sr, sc) { r, c -> cellValues["$slot:$r:$c"] ?: "0" }
    }

    fun currentLiteral(): String = formatMatrixLiteral(rows, cols, ::getCell)

    var showResultCard by remember { mutableStateOf(false) }

    fun fillActiveIdentity() {
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                setCell(r, c, if (r == c) "1" else "0")
            }
        }
        showResultCard = false
        onExecuteExpression("$activeSlot = ${currentLiteral()}")
    }

    fun fillActiveZero() {
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                setCell(r, c, "0")
            }
        }
        showResultCard = false
        onExecuteExpression("$activeSlot = ${currentLiteral()}")
    }

    fun swapSlotsAB() {
        val dimA = slotDims["A"] ?: (2 to 2)
        val dimB = slotDims["B"] ?: (2 to 2)
        val snapshotA = mutableMapOf<Pair<Int, Int>, String>()
        val snapshotB = mutableMapOf<Pair<Int, Int>, String>()
        for (r in 0 until MAX_MATRIX_DIM) {
            for (c in 0 until MAX_MATRIX_DIM) {
                cellValues["A:$r:$c"]?.let { snapshotA[r to c] = it }
                cellValues["B:$r:$c"]?.let { snapshotB[r to c] = it }
            }
        }
        slotDims["A"] = dimB
        slotDims["B"] = dimA
        for (r in 0 until MAX_MATRIX_DIM) {
            for (c in 0 until MAX_MATRIX_DIM) {
                val fromB = snapshotB[r to c]
                if (fromB != null) cellValues["A:$r:$c"] = fromB else cellValues.remove("A:$r:$c")
                val fromA = snapshotA[r to c]
                if (fromA != null) cellValues["B:$r:$c"] = fromA else cellValues.remove("B:$r:$c")
            }
        }
        showResultCard = false
        onExecuteExpression("A = ${literalForSlot("A")}")
        onExecuteExpression("B = ${literalForSlot("B")}")
    }

    fun loadMatrixIntoActiveSlot(matrix: CalcValue.Matrix) {
        val targetR = matrix.rows.coerceIn(MIN_MATRIX_DIM, MAX_MATRIX_DIM)
        val targetC = matrix.cols.coerceIn(MIN_MATRIX_DIM, MAX_MATRIX_DIM)
        slotDims[activeSlot] = targetR to targetC
        for (r in 0 until targetR) {
            for (c in 0 until targetC) {
                val cell = matrix.cells.getOrNull(r * matrix.cols + c).orEmpty().ifEmpty { "0" }
                cellValues["$activeSlot:$r:$c"] = cell
            }
        }
        showResultCard = false
        onExecuteExpression("$activeSlot = ${literalForSlot(activeSlot)}")
    }

    fun saveAndRun(exprBuilder: (String) -> String) {
        val literal = currentLiteral()
        showResultCard = true
        onExecuteExpression("$activeSlot = $literal")
        onExecuteExpression(exprBuilder(activeSlot))
    }

    fun syncABAndRun(expr: String) {
        showResultCard = true
        onExecuteExpression("A = ${literalForSlot("A")}")
        onExecuteExpression("B = ${literalForSlot("B")}")
        onExecuteExpression(expr)
    }

    val titleText = stringResource(R.string.matrix_workspace_title)
    val rowsLabel = stringResource(R.string.matrix_rows_label)
    val colsLabel = stringResource(R.string.matrix_cols_label)
    val saveSlotLabel = stringResource(R.string.matrix_save_slot, activeSlot)
    val opsHeading = stringResource(R.string.matrix_ops_heading)
    val solveAbLabel = stringResource(R.string.matrix_op_solve_ab)
    val resultHeading = stringResource(R.string.matrix_result_heading)

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Top Header + Dynamic Grid Editor Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .expressiveContainer(
                    shape = ExpressionDisplayShape,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    drawBorder = prefs.showKeyBorders,
                    borderAlpha = 0.22f,
                ),
            shape = ExpressionDisplayShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header row matching 2D Graphing & Formulas (Title + Settings button)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    WorkspaceSettingsButton(onOpenSettings = onOpenSettings)
                }

                // Matrix Slot Selector Row (A, B, C) with expressive press scale, animated colors & haptics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val bounce = prefs.motionBounceMode
                    MATRIX_SLOTS.forEach { slot ->
                        val selected = activeSlot == slot
                        val slotBg by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            animationSpec = tween(180),
                            label = "matrix_slot_bg_$slot",
                        )
                        val slotFg by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(180),
                            label = "matrix_slot_fg_$slot",
                        )
                        val slotInteraction = remember { MutableInteractionSource() }
                        val slotPressed by slotInteraction.collectIsPressedAsState()
                        Box(
                            modifier = Modifier
                                .expressivePressScale(
                                    isPressed = slotPressed,
                                    pressedScale = bounce.pressedScale,
                                    dampingRatio = bounce.dampingRatio,
                                    stiffness = bounce.stiffness,
                                )
                                .clip(PillShape)
                                .background(slotBg)
                                .clickable(
                                    interactionSource = slotInteraction,
                                    indication = null,
                                ) {
                                    if (prefs.hapticsEnabled) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    activeSlot = slot
                                }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = slot,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = slotFg,
                            )
                        }
                    }
                }

                // Dimension Steppers (m × n)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DimensionStepper(
                        label = rowsLabel,
                        value = rows,
                        decDesc = stringResource(R.string.cd_matrix_dec_rows),
                        incDesc = stringResource(R.string.cd_matrix_inc_rows),
                        onDecrement = { if (rows > MIN_MATRIX_DIM) setRows(rows - 1) },
                        onIncrement = { if (rows < MAX_MATRIX_DIM) setRows(rows + 1) },
                    )
                    Text(
                        text = TIMES_SIGN,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DimensionStepper(
                        label = colsLabel,
                        value = cols,
                        decDesc = stringResource(R.string.cd_matrix_dec_cols),
                        incDesc = stringResource(R.string.cd_matrix_inc_cols),
                        onDecrement = { if (cols > MIN_MATRIX_DIM) setCols(cols - 1) },
                        onIncrement = { if (cols < MAX_MATRIX_DIM) setCols(cols + 1) },
                    )
                }

                // Dynamic Grid Editor inside Minimal Vector Square Brackets [ ] with directional A/B/C transition
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = activeSlot,
                        transitionSpec = {
                            val forward = MATRIX_SLOTS.indexOf(targetState) >= MATRIX_SLOTS.indexOf(initialState)
                            val dir = if (forward) 1 else -1
                            (
                                slideInHorizontally(
                                    animationSpec = tween(210, easing = FastOutSlowInEasing),
                                    initialOffsetX = { fullWidth -> (fullWidth * 0.22f * dir).toInt() },
                                ) + fadeIn(tween(180))
                                ) togetherWith (
                                slideOutHorizontally(
                                    animationSpec = tween(170, easing = FastOutSlowInEasing),
                                    targetOffsetX = { fullWidth -> (-fullWidth * 0.22f * dir).toInt() },
                                ) + fadeOut(tween(130))
                                )
                        },
                        label = "matrix_slot_grid_transition",
                    ) { slotKey ->
                        val (slotR, slotC) = slotDims[slotKey] ?: (2 to 2)
                        MatrixBracketContainer {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (r in 0 until slotR) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        for (c in 0 until slotC) {
                                            val cellDesc = stringResource(
                                                R.string.cd_matrix_cell,
                                                r + 1,
                                                c + 1,
                                            )
                                            MatrixCellInput(
                                                value = cellValues["$slotKey:$r:$c"] ?: "0",
                                                contentDesc = cellDesc,
                                                onValueChange = { cellValues["$slotKey:$r:$c"] = it },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick-fill shortcuts (Identity I, Zero 0, Swap A ↔ B) evenly distributed + full-width Save button
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MatrixActionPill(
                            label = stringResource(R.string.matrix_fill_identity),
                            onClick = ::fillActiveIdentity,
                            modifier = Modifier.weight(1f),
                        )
                        MatrixActionPill(
                            label = stringResource(R.string.matrix_fill_zero),
                            onClick = ::fillActiveZero,
                            modifier = Modifier.weight(1f),
                        )
                        MatrixActionPill(
                            label = stringResource(R.string.matrix_swap_ab),
                            onClick = ::swapSlotsAB,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    val saveInteraction = remember { MutableInteractionSource() }
                    val savePressed by saveInteraction.collectIsPressedAsState()
                    val saveBounce = prefs.motionBounceMode
                    var saveTapPulse by remember { mutableStateOf(false) }
                    LaunchedEffect(saveTapPulse) {
                        if (saveTapPulse) {
                            kotlinx.coroutines.delay(95L)
                            saveTapPulse = false
                        }
                    }
                    FilledTonalButton(
                        interactionSource = saveInteraction,
                        onClick = {
                            saveTapPulse = true
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            showResultCard = false
                            onExecuteExpression("$activeSlot = ${currentLiteral()}")
                        },
                        shape = PillShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .expressivePressScale(
                                isPressed = savePressed || saveTapPulse,
                                pressedScale = saveBounce.pressedScale,
                                dampingRatio = saveBounce.dampingRatio,
                                stiffness = saveBounce.stiffness,
                            ),
                    ) {
                        AnimatedContent(
                            targetState = saveSlotLabel,
                            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                            label = "matrix_save_slot_label",
                        ) { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }

        // One-Tap Matrix Operations
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = opsHeading,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )

            val unaryOps = listOf(
                "det" to { s: String -> "det($s)" },
                "inv" to { s: String -> "inv($s)" },
                "transpose" to { s: String -> "transpose($s)" },
                "rref" to { s: String -> "rref($s)" },
                "rank" to { s: String -> "rank($s)" },
                "trace" to { s: String -> "trace($s)" },
                "eigenvals" to { s: String -> "eigenvals($s)" },
            )

            var decompDisplay by remember { mutableStateOf<MatrixDecompDisplay?>(null) }
            var lastDecompDisplay by remember { mutableStateOf<MatrixDecompDisplay?>(null) }
            if (decompDisplay != null) {
                lastDecompDisplay = decompDisplay
            }

            fun currentNumericData(): List<Double> {
                val out = ArrayList<Double>(rows * cols)
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val raw = (cellValues["$activeSlot:$r:$c"] ?: "0").trim().replace(',', '.')
                        out.add(raw.toDoubleOrNull() ?: 0.0)
                    }
                }
                return out
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                unaryOps.forEach { (opLabel, builder) ->
                    MatrixActionPill(
                        label = opLabel,
                        onClick = {
                            decompDisplay = null
                            saveAndRun(builder)
                        },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MatrixActionPill(
                    label = stringResource(R.string.matrix_op_lu),
                    onClick = {
                        showResultCard = false
                        onDecomposeLu(rows, cols, currentNumericData()) { res ->
                            decompDisplay = MatrixDecompDisplay.Lu(res)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                MatrixActionPill(
                    label = stringResource(R.string.matrix_op_qr),
                    onClick = {
                        showResultCard = false
                        onDecomposeQr(rows, cols, currentNumericData()) { res ->
                            decompDisplay = MatrixDecompDisplay.Qr(res)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                MatrixActionPill(
                    label = stringResource(R.string.matrix_op_svd),
                    onClick = {
                        showResultCard = false
                        onDecomposeSvd(rows, cols, currentNumericData()) { res ->
                            decompDisplay = MatrixDecompDisplay.Svd(res)
                        }
                    },
                    modifier = Modifier.weight(1.4f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MatrixActionPill(
                    label = "A × B",
                    emphasized = true,
                    onClick = {
                        decompDisplay = null
                        syncABAndRun("A * B")
                    },
                    modifier = Modifier.weight(1f),
                )
                MatrixActionPill(
                    label = solveAbLabel,
                    emphasized = true,
                    onClick = {
                        decompDisplay = null
                        syncABAndRun("linsolve(A; B)")
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = decompDisplay != null,
                enter = fadeIn(tween(200)) + androidx.compose.animation.expandVertically(
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    clip = true,
                ),
                exit = fadeOut(tween(150)) + androidx.compose.animation.shrinkVertically(
                    animationSpec = tween(190, easing = FastOutSlowInEasing),
                    clip = true,
                ),
            ) {
                lastDecompDisplay?.let { display ->
                    MatrixDecompositionCard(
                        display = display,
                        numberFormatStyle = prefs.numberFormatStyle,
                        onDismiss = {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            decompDisplay = null
                        },
                    )
                }
            }
        }

        // Matrix / Scalar Result Card (dismisses smoothly after "Send to A/B/C" or decomposition ops)
        androidx.compose.animation.AnimatedVisibility(
            visible = showResultCard && (error != null || resultValue != null || resultDisplay != null),
            enter = fadeIn(tween(180)) + androidx.compose.animation.expandVertically(clip = true),
            exit = fadeOut(tween(140)) + androidx.compose.animation.shrinkVertically(clip = true),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
        AnimatedContent(
            targetState = Triple(resultValue, resultDisplay, error),
            transitionSpec = { expressiveContentTransform() },
            label = "matrix_result_anim",
            modifier = Modifier.fillMaxWidth(),
        ) { (resVal, resText, resErr) ->
            if (resErr != null || resVal != null || resText != null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = resultHeading,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (resVal is CalcValue.Matrix) {
                                MatrixActionPill(
                                    label = stringResource(R.string.matrix_send_to_slot, activeSlot),
                                    emphasized = true,
                                    onClick = { loadMatrixIntoActiveSlot(resVal) },
                                )
                            }
                        }
                        when {
                            resErr != null -> {
                                val errMsg = if (resErr.formatArgs.isEmpty()) {
                                    stringResource(resErr.messageRes)
                                } else {
                                    stringResource(
                                        resErr.messageRes,
                                        *resErr.formatArgs.toTypedArray(),
                                    )
                                }
                                Text(
                                    text = errMsg,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            resVal is CalcValue.Matrix -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    MatrixBracketContainer {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            for (r in 0 until resVal.rows) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    for (c in 0 until resVal.cols) {
                                                        val rawCell = resVal.cells
                                                            .getOrNull(r * resVal.cols + c)
                                                            .orEmpty()
                                                        val formattedCell = DisplayNumberFormatter
                                                            .formatForDisplay(
                                                                rawCell,
                                                                prefs.numberFormatStyle,
                                                            )
                                                        Box(
                                                            modifier = Modifier
                                                                .widthIn(min = 52.dp)
                                                                .clip(RoundedCornerShape(12.dp))
                                                                .background(
                                                                    MaterialTheme.colorScheme
                                                                        .surfaceContainerLowest,
                                                                )
                                                                .padding(
                                                                    horizontal = 10.dp,
                                                                    vertical = 8.dp,
                                                                ),
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            SelectionContainer {
                                                                Text(
                                                                    text = formattedCell,
                                                                    style = MaterialTheme.typography
                                                                        .titleMedium,
                                                                    color = MaterialTheme.colorScheme
                                                                        .onSurface,
                                                                    textAlign = TextAlign.Center,
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            resText != null -> {
                                val display = DisplayNumberFormatter.formatForDisplay(
                                    resText,
                                    prefs.numberFormatStyle,
                                )
                                SelectionContainer {
                                    Text(
                                        text = display,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun DimensionStepper(
    label: String,
    value: Int,
    decDesc: String,
    incDesc: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        StepperButton(glyph = MINUS_SIGN, contentDesc = decDesc, onClick = onDecrement)
        AnimatedContent(
            targetState = value,
            transitionSpec = { expressiveContentTransform() },
            label = "matrix_dim_anim",
        ) { targetVal ->
            Text(
                text = targetVal.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.widthIn(min = 20.dp),
                textAlign = TextAlign.Center,
            )
        }
        StepperButton(glyph = PLUS_SIGN, contentDesc = incDesc, onClick = onIncrement)
    }
}

@Composable
private fun StepperButton(
    glyph: String,
    contentDesc: String,
    onClick: () -> Unit,
) {
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bounce = prefs.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .size(32.dp)
            .expressivePressScale(
                isPressed = isPressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .semantics {
                role = Role.Button
                contentDescription = contentDesc
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun MatrixCellInput(
    value: String,
    contentDesc: String,
    onValueChange: (String) -> Unit,
) {
    val cellShape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .width(64.dp)
            .height(46.dp)
            .clip(cellShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .semantics { contentDescription = contentDesc }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MatrixBracketContainer(
    content: @Composable () -> Unit,
) {
    val bracketColor = MaterialTheme.colorScheme.outline
    Box(
        modifier = Modifier
            .animateContentSize(animationSpec = expressiveSpringSpec(dampingRatio = 0.82f))
            .drawBehind {
                val stroke = 2.dp.toPx()
                val arm = 8.dp.toPx()
                val h = size.height
                val w = size.width
                // Left square bracket `[`
                drawLine(bracketColor, Offset(0f, 0f), Offset(0f, h), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(0f, 0f), Offset(arm, 0f), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(0f, h), Offset(arm, h), stroke, StrokeCap.Round)
                // Right square bracket `]`
                drawLine(bracketColor, Offset(w, 0f), Offset(w, h), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(w - arm, 0f), Offset(w, 0f), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(w - arm, h), Offset(w, h), stroke, StrokeCap.Round)
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        content()
    }
}

@Composable
private fun MatrixActionPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    val prefs = LocalUserThemePreferences.current
    val haptic = LocalHapticFeedback.current
    val bg = if (emphasized) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (emphasized) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val bounce = prefs.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var tapPulse by remember { mutableStateOf(false) }
    LaunchedEffect(tapPulse) {
        if (tapPulse) {
            kotlinx.coroutines.delay(95L)
            tapPulse = false
        }
    }
    Box(
        modifier = modifier
            .expressivePressScale(
                isPressed = isPressed || tapPulse,
                pressedScale = (bounce.pressedScale - 0.02f).coerceAtLeast(0.86f),
                dampingRatio = (bounce.dampingRatio - 0.06f).coerceAtLeast(0.45f),
                stiffness = bounce.stiffness,
            )
            .clip(PillShape)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    tapPulse = true
                    if (prefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                },
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MatrixDecompositionCard(
    display: MatrixDecompDisplay,
    numberFormatStyle: com.geekulator.app.domain.model.NumberFormatStyle,
    onDismiss: () -> Unit = {},
) {
    fun fmt(v: Double): String {
        val cleaned = if (kotlin.math.abs(v) < 1e-10) 0.0 else v
        val raw = if (kotlin.math.abs(cleaned - kotlin.math.round(cleaned)) < 1e-7) {
            kotlin.math.round(cleaned).toLong().toString()
        } else {
            String.format(java.util.Locale.US, "%.4f", cleaned).trimEnd('0').trimEnd('.')
        }
        return DisplayNumberFormatter.formatForDisplay(raw, numberFormatStyle)
    }

    fun decompOrder(d: MatrixDecompDisplay): Int = when (d) {
        is MatrixDecompDisplay.Lu -> 0
        is MatrixDecompDisplay.Qr -> 1
        is MatrixDecompDisplay.Svd -> 2
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .animateContentSize(animationSpec = expressiveSpringSpec(dampingRatio = 0.82f)),
    ) {
        AnimatedContent(
            targetState = display,
            transitionSpec = {
                val forward = decompOrder(targetState) >= decompOrder(initialState)
                val dir = if (forward) 1 else -1
                (
                    slideInHorizontally(
                        animationSpec = tween(210, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> (fullWidth * 0.18f * dir).toInt() },
                    ) + fadeIn(tween(180))
                    ) togetherWith (
                    slideOutHorizontally(
                        animationSpec = tween(160, easing = FastOutSlowInEasing),
                        targetOffsetX = { fullWidth -> (-fullWidth * 0.18f * dir).toInt() },
                    ) + fadeOut(tween(120))
                    )
            },
            label = "matrix_decomp_mode_transition",
        ) { activeDisplay ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (activeDisplay) {
                is MatrixDecompDisplay.Lu -> {
                    if (!activeDisplay.result.ok) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.error_invalid_matrix_dimensions),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "×",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onDismiss)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "P · A = L · U",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "×",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onDismiss)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        activeDisplay.result.p?.let { MatrixGridPreview("P", it, ::fmt) }
                        activeDisplay.result.l?.let { MatrixGridPreview("L", it, ::fmt) }
                        activeDisplay.result.u?.let { MatrixGridPreview("U", it, ::fmt) }
                    }
                }
                is MatrixDecompDisplay.Qr -> {
                    if (!activeDisplay.result.ok) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.error_invalid_matrix_dimensions),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "×",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onDismiss)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "A = Q · R",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "×",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onDismiss)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        activeDisplay.result.q?.let { MatrixGridPreview("Q", it, ::fmt) }
                        activeDisplay.result.r?.let { MatrixGridPreview("R", it, ::fmt) }
                    }
                }
                is MatrixDecompDisplay.Svd -> {
                    if (!activeDisplay.result.ok) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.error_invalid_matrix_dimensions),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "×",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onDismiss)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.matrix_op_svd),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "×",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onDismiss)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        val svText = activeDisplay.result.singularValues.joinToString(", ") { fmt(it) }
                        MatrixMetricRow(stringResource(R.string.matrix_svd_singular_values), svText)
                        MatrixMetricRow(stringResource(R.string.matrix_svd_frobenius), fmt(activeDisplay.result.frobeniusNorm))
                        MatrixMetricRow(stringResource(R.string.matrix_svd_spectral), fmt(activeDisplay.result.spectralNorm))
                        val condText = activeDisplay.result.conditionNumber?.let(::fmt)
                            ?: stringResource(R.string.matrix_svd_singular)
                        MatrixMetricRow(stringResource(R.string.matrix_svd_cond), condText)
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun MatrixMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun MatrixGridPreview(
    title: String,
    grid: com.geekulator.app.domain.model.MatrixGridData,
    fmt: (Double) -> String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "$title (${grid.rows}×${grid.cols})",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (r in 0 until grid.rows) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (c in 0 until grid.cols) {
                            Text(
                                text = fmt(grid.values[r * grid.cols + c]),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}
