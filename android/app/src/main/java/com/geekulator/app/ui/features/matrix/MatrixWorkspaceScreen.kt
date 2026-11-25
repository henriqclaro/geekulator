package com.geekulator.app.ui.features.matrix

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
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
            cellProvider(r, c).trim().ifEmpty { "0" }
        }
        "[$colsText]"
    }
    return "[${rowStrings.joinToString(", ")}]"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MatrixWorkspaceScreen(
    resultValue: CalcValue?,
    resultDisplay: String?,
    error: LocalizedError?,
    onExecuteExpression: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val prefs = LocalUserThemePreferences.current

    var activeSlot by rememberSaveable { mutableStateOf("A") }
    var rows by rememberSaveable(activeSlot) { mutableIntStateOf(2) }
    var cols by rememberSaveable(activeSlot) { mutableIntStateOf(2) }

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

    fun currentLiteral(): String = formatMatrixLiteral(rows, cols, ::getCell)

    fun saveAndRun(exprBuilder: (String) -> String) {
        if (prefs.hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        val literal = currentLiteral()
        onExecuteExpression("$activeSlot = $literal")
        onExecuteExpression(exprBuilder(activeSlot))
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

                // Matrix Slot Selector Row (A, B, C) placed cleanly below header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MATRIX_SLOTS.forEach { slot ->
                        val selected = activeSlot == slot
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (prefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove,
                                    )
                                }
                                activeSlot = slot
                            },
                            label = {
                                Text(
                                    text = slot,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            shape = PillShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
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
                        onDecrement = { if (rows > MIN_MATRIX_DIM) rows-- },
                        onIncrement = { if (rows < MAX_MATRIX_DIM) rows++ },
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
                        onDecrement = { if (cols > MIN_MATRIX_DIM) cols-- },
                        onIncrement = { if (cols < MAX_MATRIX_DIM) cols++ },
                    )
                }

                // Dynamic Grid Editor inside Minimal Vector Square Brackets [ ]
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center,
                ) {
                    MatrixBracketContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (r in 0 until rows) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    for (c in 0 until cols) {
                                        val cellDesc = stringResource(
                                            R.string.cd_matrix_cell,
                                            r + 1,
                                            c + 1,
                                        )
                                        MatrixCellInput(
                                            value = getCell(r, c),
                                            contentDesc = cellDesc,
                                            onValueChange = { setCell(r, c, it) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Save active grid to slot A/B/C
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (prefs.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onExecuteExpression("$activeSlot = ${currentLiteral()}")
                        },
                        shape = PillShape,
                    ) {
                        Text(
                            text = saveSlotLabel,
                            style = MaterialTheme.typography.labelLarge,
                        )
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

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                unaryOps.forEach { (opLabel, builder) ->
                    MatrixActionPill(
                        label = opLabel,
                        onClick = { saveAndRun(builder) },
                    )
                }
                MatrixActionPill(
                    label = "A × B",
                    emphasized = true,
                    onClick = { saveAndRun { "A * B" } },
                )
                MatrixActionPill(
                    label = solveAbLabel,
                    emphasized = true,
                    onClick = { saveAndRun { "linsolve(A; B)" } },
                )
            }
        }

        // Matrix / Scalar Result Card
        AnimatedContent(
            targetState = Triple(resultValue, resultDisplay, error),
            transitionSpec = { expressiveContentTransform() },
            label = "matrix_result_anim",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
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
                        Text(
                            text = resultHeading,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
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
    val bounce = LocalUserThemePreferences.current.motionBounceMode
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
                onClick = onClick,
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
    emphasized: Boolean = false,
) {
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
    val bounce = LocalUserThemePreferences.current.motionBounceMode
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .expressivePressScale(
                isPressed = isPressed,
                pressedScale = bounce.pressedScale,
                dampingRatio = bounce.dampingRatio,
                stiffness = bounce.stiffness,
            )
            .clip(PillShape)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
        )
    }
}
