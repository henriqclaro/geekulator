package com.geekulator.app.ui.theme

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import com.geekulator.app.domain.model.HapticStyle

/**
 * Centralized expressive haptic dispatcher that respects both [enabled] and [HapticStyle]
 * (`SOFT`, `CRISP`, `TACTILE`) without requiring Compose recompositions.
 */
object ExpressiveHaptics {
    enum class Event {
        KEY_NUMERIC,
        KEY_OPERATOR,
        KEY_COMMIT,
        KEY_DESTRUCTIVE,
        SELECTION,
        BOUNDARY_REJECT,
    }

    fun perform(
        view: View,
        enabled: Boolean,
        style: HapticStyle,
        event: Event = Event.SELECTION,
    ) {
        if (!enabled) return
        val code = when (style) {
            HapticStyle.SOFT -> when (event) {
                Event.BOUNDARY_REJECT -> rejectOrLongPress()
                Event.KEY_COMMIT -> confirmOrClockTick()
                else -> HapticFeedbackConstants.CLOCK_TICK
            }
            HapticStyle.CRISP -> when (event) {
                Event.BOUNDARY_REJECT -> rejectOrLongPress()
                Event.KEY_COMMIT -> confirmOrKeyboardTap()
                else -> HapticFeedbackConstants.KEYBOARD_TAP
            }
            HapticStyle.TACTILE -> when (event) {
                Event.KEY_NUMERIC -> HapticFeedbackConstants.KEYBOARD_TAP
                Event.KEY_OPERATOR -> HapticFeedbackConstants.VIRTUAL_KEY
                Event.KEY_DESTRUCTIVE -> HapticFeedbackConstants.LONG_PRESS
                Event.KEY_COMMIT -> confirmOrLongPress()
                Event.BOUNDARY_REJECT -> rejectOrLongPress()
                Event.SELECTION -> HapticFeedbackConstants.CLOCK_TICK
            }
        }
        view.performHapticFeedback(code)
    }

    private fun rejectOrLongPress(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }

    private fun confirmOrClockTick(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }

    private fun confirmOrKeyboardTap(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.KEYBOARD_TAP
        }

    private fun confirmOrLongPress(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
}
