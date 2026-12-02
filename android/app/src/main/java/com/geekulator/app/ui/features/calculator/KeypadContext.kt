package com.geekulator.app.ui.features.calculator

import androidx.annotation.StringRes
import com.geekulator.app.R

/**
 * Contextual keypad modes sharing a permanently anchored 20-key invariant core.
 *
 * Switching contexts swaps only the 3 contextual grid slots (`Row 2 Col 5`, `Row 3 Col 5`,
 * `Row 5 Col 3`) and the leading chips in the top Contextual Strip.
 */
enum class KeypadContext(
    val compactLabel: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
) {
    SCIENTIFIC(
        compactLabel = "Sci",
        titleRes = R.string.keypad_ctx_scientific,
        subtitleRes = R.string.keypad_ctx_scientific_desc,
    ),
    COMPLEX(
        compactLabel = "Im ∠",
        titleRes = R.string.keypad_ctx_complex,
        subtitleRes = R.string.keypad_ctx_complex_desc,
    ),
    CALCULUS(
        compactLabel = "∫ dx",
        titleRes = R.string.keypad_ctx_calculus,
        subtitleRes = R.string.keypad_ctx_calculus_desc,
    ),
    UNITS(
        compactLabel = "SI",
        titleRes = R.string.keypad_ctx_units,
        subtitleRes = R.string.keypad_ctx_units_desc,
    ),
    LOGIC(
        compactLabel = "Log",
        titleRes = R.string.keypad_ctx_logic,
        subtitleRes = R.string.keypad_ctx_logic_desc,
    );

    fun next(enabledOrder: List<KeypadContext> = entries): KeypadContext {
        val list = enabledOrder.ifEmpty { entries }
        val idx = list.indexOf(this)
        return if (idx < 0) list.first() else list[(idx + 1) % list.size]
    }

    fun previous(enabledOrder: List<KeypadContext> = entries): KeypadContext {
        val list = enabledOrder.ifEmpty { entries }
        val idx = list.indexOf(this)
        return if (idx < 0) list.first() else list[(idx - 1 + list.size) % list.size]
    }
}
