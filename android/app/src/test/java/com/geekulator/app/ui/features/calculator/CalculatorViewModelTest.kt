package com.geekulator.app.ui.features.calculator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.geekulator.app.R
import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.CalcError
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.ResourceLimitKind
import com.geekulator.app.domain.model.SyntaxErrorKind
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class CalculatorViewModelTest {

    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = StandardTestDispatcher(scheduler)

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(mainDispatcher)

    @Test
    fun initial_state_is_empty_and_idle() {
        val gateway = FakeCalcEngineGateway()
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        val state = viewModel.uiState.value
        assertEquals("", state.expression)
        assertNull(state.previewDisplay)
        assertNull(state.previewExactRational)
        assertNull(state.committedDisplay)
        assertNull(state.committedExactRational)
        assertNull(state.error)
        assertNull(state.errorSpan)
        assertFalse(state.isEvaluating)
    }

    @Test
    fun onExpressionChanged_dispatches_preview_on_evalDispatcher_and_updates_previewDisplay() {
        val gateway = FakeCalcEngineGateway(
            onPreview = { input, _ ->
                if (input == "1/3") {
                    EvalOutcome.Success(CalcValue.Scalar("0.333333", "1/3"))
                } else {
                    EvalOutcome.Failure(CalcError.InternalError)
                }
            },
        )
        val recordingDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler))
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = recordingDispatcher,
        )

        viewModel.onExpressionChanged("1/3")
        assertTrue(viewModel.uiState.value.isEvaluating)
        assertEquals("1/3", viewModel.uiState.value.expression)

        scheduler.advanceUntilIdle()

        assertTrue(recordingDispatcher.dispatchCount.get() > 0)
        val state = viewModel.uiState.value
        assertFalse(state.isEvaluating)
        assertEquals("0.333333", state.previewDisplay)
        assertEquals("1/3", state.previewExactRational)
        assertNull(state.error)
        assertNull(state.errorSpan)
    }

    @Test
    fun rapid_typing_cancels_prior_job_and_cancelToken() {
        val gateway = FakeCalcEngineGateway(
            onPreview = { input, _ ->
                when (input) {
                    "9^(9^" -> EvalOutcome.Success(CalcValue.Scalar("9"))
                    "9^(9^9)" -> EvalOutcome.Failure(
                        CalcError.ResourceLimitExceeded(ResourceLimitKind.EXPONENT_TOO_LARGE),
                    )
                    else -> EvalOutcome.Failure(CalcError.InternalError)
                }
            },
        )
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        viewModel.onExpressionChanged("9^(9^")
        assertEquals(1, gateway.createdTokens.size)
        val firstToken = gateway.createdTokens[0]
        assertFalse(firstToken.isCancelled())

        viewModel.onExpressionChanged("9^(9^9)")
        assertTrue(firstToken.isCancelled())
        assertEquals(2, gateway.createdTokens.size)
        val secondToken = gateway.createdTokens[1]
        assertFalse(secondToken.isCancelled())

        scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("9^(9^9)", state.expression)
        assertNull(state.previewDisplay)
        assertEquals(
            LocalizedError(R.string.error_limit_exponent_too_large),
            state.error,
        )
        assertFalse(state.isEvaluating)
    }

    @Test
    fun stale_preview_result_is_ignored_even_if_it_returns_late_without_cancelled_error() {
        val firstStarted = CountDownLatch(1)
        val allowFirstFinish = CountDownLatch(1)
        val firstFinished = CountDownLatch(1)

        val gateway = FakeCalcEngineGateway(
            onPreview = { input, _ ->
                when (input) {
                    "1+1" -> {
                        firstStarted.countDown()
                        try {
                            allowFirstFinish.await(5, TimeUnit.SECONDS)
                            EvalOutcome.Success(CalcValue.Scalar("2"))
                        } finally {
                            firstFinished.countDown()
                        }
                    }
                    "1+2" -> EvalOutcome.Success(CalcValue.Scalar("3"))
                    else -> EvalOutcome.Failure(CalcError.InternalError)
                }
            },
        )
        val pool = Executors.newFixedThreadPool(2)
        val poolDispatcher = pool.asCoroutineDispatcher()
        try {
            val viewModel = CalculatorViewModel(
                engine = gateway,
                errorMapper = CalcErrorMapper(),
                evalDispatcher = poolDispatcher,
            )

            viewModel.onExpressionChanged("1+1")
            scheduler.runCurrent()
            assertTrue(firstStarted.await(5, TimeUnit.SECONDS))

            viewModel.onExpressionChanged("1+2")
            scheduler.runCurrent()

            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (viewModel.uiState.value.previewDisplay != "3" && System.nanoTime() < deadline) {
                Thread.sleep(10)
                scheduler.runCurrent()
            }
            assertEquals("3", viewModel.uiState.value.previewDisplay)

            allowFirstFinish.countDown()
            assertTrue(firstFinished.await(5, TimeUnit.SECONDS))
            scheduler.advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("1+2", state.expression)
            assertEquals("3", state.previewDisplay)
            assertNull(state.error)
            assertFalse(state.isEvaluating)
        } finally {
            allowFirstFinish.countDown()
            pool.shutdown()
            pool.awaitTermination(5, TimeUnit.SECONDS)
            scheduler.advanceUntilIdle()
            poolDispatcher.close()
        }
    }

    @Test
    fun cancelled_preview_outcome_produces_no_error() {
        val gateway = FakeCalcEngineGateway(
            onPreview = { _, _ -> EvalOutcome.Failure(CalcError.Cancelled) },
        )
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        viewModel.onExpressionChanged("2+2")
        scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.error)
        assertNull(state.errorSpan)
        assertNull(state.previewDisplay)
        assertFalse(state.isEvaluating)
    }

    @Test
    fun blank_input_cancels_active_preview_and_clears_preview_and_error() {
        val gateway = FakeCalcEngineGateway(
            onPreview = { _, _ -> EvalOutcome.Failure(CalcError.DivisionByZero) },
        )
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        viewModel.onExpressionChanged("1/0")
        scheduler.advanceUntilIdle()
        assertEquals(LocalizedError(R.string.error_division_by_zero), viewModel.uiState.value.error)

        viewModel.onExpressionChanged("2+2")
        val pendingToken = gateway.createdTokens.last()
        viewModel.onExpressionChanged("   ")
        scheduler.advanceUntilIdle()

        assertTrue(pendingToken.isCancelled())
        val state = viewModel.uiState.value
        assertEquals("   ", state.expression)
        assertNull(state.previewDisplay)
        assertNull(state.previewExactRational)
        assertNull(state.error)
        assertNull(state.errorSpan)
        assertFalse(state.isEvaluating)
    }

    @Test
    fun syntax_error_sets_localized_error_and_errorSpan() {
        val gateway = FakeCalcEngineGateway(
            onPreview = { input, _ ->
                if (input == "2×3@") {
                    EvalOutcome.Failure(
                        CalcError.Syntax(
                            kind = SyntaxErrorKind.UNEXPECTED_TOKEN,
                            position = 3,
                            length = 1,
                        ),
                    )
                } else {
                    EvalOutcome.Failure(
                        CalcError.Syntax(
                            kind = SyntaxErrorKind.UNEXPECTED_EOF,
                            position = 1,
                            length = 0,
                        ),
                    )
                }
            },
            onCommit = {
                EvalOutcome.Failure(
                    CalcError.Syntax(
                        kind = SyntaxErrorKind.UNEXPECTED_EOF,
                        position = 1,
                        length = 0,
                    ),
                )
            },
        )
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        viewModel.onExpressionChanged("2×3@")
        scheduler.advanceUntilIdle()
        assertEquals(
            LocalizedError(R.string.error_syntax_unexpected_token, listOf(4)),
            viewModel.uiState.value.error,
        )
        assertEquals(3 until 4, viewModel.uiState.value.errorSpan)

        viewModel.onExpressionChanged("(")
        scheduler.advanceUntilIdle()
        assertNull(viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.errorSpan)

        viewModel.onCommit()
        scheduler.advanceUntilIdle()
        assertEquals(
            LocalizedError(R.string.error_syntax_unexpected_eof),
            viewModel.uiState.value.error,
        )
        assertNull(viewModel.uiState.value.errorSpan)
    }

    @Test
    fun resource_limit_error_maps_to_expected_string() {
        val gateway = FakeCalcEngineGateway(
            onPreview = { _, _ ->
                EvalOutcome.Failure(
                    CalcError.ResourceLimitExceeded(ResourceLimitKind.EXPONENT_TOO_LARGE),
                )
            },
        )
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        viewModel.onExpressionChanged("9^(9^9)")
        scheduler.advanceUntilIdle()

        assertEquals(
            LocalizedError(R.string.error_limit_exponent_too_large),
            viewModel.uiState.value.error,
        )
        assertNull(viewModel.uiState.value.errorSpan)
    }

    @Test
    fun onCommit_updates_committedDisplay_and_exactRational_and_clears_preview() {
        val gateway = FakeCalcEngineGateway(
            onPreview = { _, _ -> EvalOutcome.Success(CalcValue.Scalar("0.333333", "1/3")) },
            onCommit = { EvalOutcome.Success(CalcValue.Scalar("0.333333", "1/3")) },
        )
        val recordingDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler))
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = recordingDispatcher,
        )

        viewModel.onExpressionChanged("1/3")
        scheduler.advanceUntilIdle()
        assertEquals("0.333333", viewModel.uiState.value.previewDisplay)

        viewModel.onCommit()
        scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.previewDisplay)
        assertNull(state.previewExactRational)
        assertEquals("0.333333", state.committedDisplay)
        assertEquals("1/3", state.committedExactRational)
        assertNull(state.error)
        assertNull(state.errorSpan)
        assertFalse(state.isEvaluating)
        assertTrue(recordingDispatcher.dispatchCount.get() >= 2)
    }

    @Test
    fun onCommit_failure_maps_error_and_preserves_previous_committedDisplay() {
        var shouldFailCommit = false
        val statefulVm = CalculatorViewModel(
            engine = object : CalcEngineGateway {
                override fun createCancelToken(): CancelToken = FakeCancelToken()
                override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome =
                    EvalOutcome.Success(CalcValue.Scalar("4"))

                override fun commitExpression(input: String): EvalOutcome =
                    if (input.isBlank()) {
                        EvalOutcome.Failure(CalcError.EmptyInput)
                    } else if (shouldFailCommit) {
                        EvalOutcome.Failure(CalcError.DivisionByZero)
                    } else {
                        EvalOutcome.Success(CalcValue.Scalar("4", "4/1"))
                    }
            },
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        statefulVm.onExpressionChanged("2+2")
        scheduler.advanceUntilIdle()
        statefulVm.onCommit()
        scheduler.advanceUntilIdle()
        assertEquals("4", statefulVm.uiState.value.committedDisplay)
        assertEquals("4/1", statefulVm.uiState.value.committedExactRational)

        shouldFailCommit = true
        statefulVm.onCommit()
        scheduler.advanceUntilIdle()
        assertEquals("4", statefulVm.uiState.value.committedDisplay)
        assertEquals("4/1", statefulVm.uiState.value.committedExactRational)
        assertEquals(LocalizedError(R.string.error_division_by_zero), statefulVm.uiState.value.error)

        val emptyCommitVm = CalculatorViewModel(
            engine = FakeCalcEngineGateway(
                onCommit = { EvalOutcome.Failure(CalcError.EmptyInput) },
            ),
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )
        emptyCommitVm.onCommit()
        scheduler.advanceUntilIdle()
        assertEquals(LocalizedError(R.string.error_empty_input), emptyCommitVm.uiState.value.error)
        assertNull(emptyCommitVm.uiState.value.committedDisplay)
    }

    @Test
    fun onCommit_cancels_active_preview_token_before_committing() {
        val gateway = FakeCalcEngineGateway(
            onPreview = { _, _ -> EvalOutcome.Success(CalcValue.Scalar("4")) },
            onCommit = { EvalOutcome.Success(CalcValue.Scalar("4")) },
        )
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        viewModel.onExpressionChanged("2+2")
        val previewToken = gateway.createdTokens.single()
        assertFalse(previewToken.isCancelled())

        viewModel.onCommit()
        assertTrue(previewToken.isCancelled())

        scheduler.advanceUntilIdle()
        assertEquals("4", viewModel.uiState.value.committedDisplay)
    }

    @Test
    fun onClear_cancels_in_flight_work_and_resets_state() {
        val gateway = FakeCalcEngineGateway(
            onPreview = { _, _ -> EvalOutcome.Success(CalcValue.Scalar("4")) },
            onCommit = { EvalOutcome.Success(CalcValue.Scalar("4", "4/1")) },
        )
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        viewModel.onExpressionChanged("2+2")
        scheduler.advanceUntilIdle()
        viewModel.onCommit()
        scheduler.advanceUntilIdle()
        assertEquals("4", viewModel.uiState.value.committedDisplay)

        viewModel.onExpressionChanged("5+5")
        val inFlightToken = gateway.createdTokens.last()
        assertFalse(inFlightToken.isCancelled())

        viewModel.onClear()
        scheduler.advanceUntilIdle()

        assertTrue(inFlightToken.isCancelled())
        val cleared = viewModel.uiState.value
        assertEquals("", cleared.expression)
        assertNull(cleared.previewDisplay)
        assertNull(cleared.committedDisplay)
        assertNull(cleared.committedValue)
        assertNull(cleared.error)
        assertFalse(cleared.isEvaluating)
        assertEquals(listOf("2+2" to "4"), cleared.committedHistory)
    }

    @Test
    fun onCleared_cancels_in_flight_cancelToken() {
        val gateway = FakeCalcEngineGateway()
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        val store = ViewModelStore()
        val provider = ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = viewModel as T
            },
        )
        provider[CalculatorViewModel::class.java]

        viewModel.onExpressionChanged("2+2")
        val token = gateway.createdTokens.single()
        assertFalse(token.isCancelled())

        store.clear()

        assertTrue(token.isCancelled())
    }

    @Test
    fun undo_and_redo_restore_edits_and_accidental_clear() {
        val gateway = FakeCalcEngineGateway()
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        assertFalse(viewModel.uiState.value.canUndo)
        assertFalse(viewModel.uiState.value.canRedo)

        viewModel.onInsertToken("12")
        viewModel.onInsertToken("+34")
        scheduler.advanceUntilIdle()
        assertEquals("12+34", viewModel.uiState.value.expression)
        assertTrue(viewModel.uiState.value.canUndo)
        assertFalse(viewModel.uiState.value.canRedo)

        // Accidental Clear can be undone cleanly
        viewModel.onClear()
        assertEquals("", viewModel.uiState.value.expression)
        assertTrue(viewModel.uiState.value.canUndo)

        viewModel.onUndo()
        scheduler.advanceUntilIdle()
        assertEquals("12+34", viewModel.uiState.value.expression)
        assertTrue(viewModel.uiState.value.canRedo)

        viewModel.onUndo()
        scheduler.advanceUntilIdle()
        assertEquals("12", viewModel.uiState.value.expression)

        viewModel.onRedo()
        scheduler.advanceUntilIdle()
        assertEquals("12+34", viewModel.uiState.value.expression)

        // New edit clears redo stack
        viewModel.onInsertToken("+5")
        scheduler.advanceUntilIdle()
        assertEquals("12+34+5", viewModel.uiState.value.expression)
        assertFalse(viewModel.uiState.value.canRedo)
    }

    @Test
    fun paste_and_insert_history_result_insert_at_cursor() {
        val gateway = FakeCalcEngineGateway()
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        viewModel.onExpressionChanged("10+")
        viewModel.onPasteText("  2*3\n ")
        scheduler.advanceUntilIdle()
        assertEquals("10+2*3", viewModel.uiState.value.expression)

        viewModel.onCursorChanged(3)
        viewModel.onInsertHistoryResult("42")
        scheduler.advanceUntilIdle()
        assertEquals("10+422*3", viewModel.uiState.value.expression)
    }

    @Test
    fun pin_and_delete_history_items_keep_pinned_first() {
        val gateway = FakeCalcEngineGateway(
            onCommit = { expr -> EvalOutcome.Success(CalcValue.Scalar("${expr}_res")) },
        )
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        viewModel.onExpressionChanged("1+1")
        viewModel.onCommit()
        scheduler.advanceUntilIdle()

        viewModel.onExpressionChanged("2+2")
        viewModel.onCommit()
        scheduler.advanceUntilIdle()

        val initial = viewModel.uiState.value.historyItems
        assertEquals(2, initial.size)
        val older = initial.first { it.expression == "1+1" }
        val newer = initial.first { it.expression == "2+2" }

        // Pin older item -> moves to top
        viewModel.onTogglePinHistoryItem(older.id)
        scheduler.advanceUntilIdle()
        assertEquals(older.id, viewModel.uiState.value.historyItems.first().id)
        assertTrue(viewModel.uiState.value.historyItems.first().isPinned)

        // Delete newer item -> only pinned item remains
        viewModel.onDeleteHistoryItem(newer.id)
        scheduler.advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.historyItems.size)
        assertEquals(older.id, viewModel.uiState.value.historyItems.single().id)
    }

    @Test
    fun display_quick_action_preferences_have_expected_defaults_and_toggle() {
        val gateway = FakeCalcEngineGateway()
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        assertTrue(viewModel.themePreferences.value.showUndoRedoButtons)
        assertFalse(viewModel.themePreferences.value.showCopyPasteButtons)

        viewModel.onSetShowUndoRedoButtons(false)
        viewModel.onSetShowCopyPasteButtons(true)
        scheduler.advanceUntilIdle()

        assertFalse(viewModel.themePreferences.value.showUndoRedoButtons)
        assertTrue(viewModel.themePreferences.value.showCopyPasteButtons)
    }

    @Test
    fun stats_import_parses_1d_and_2d_datasets() {
        val gateway = FakeCalcEngineGateway()
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        assertTrue(viewModel.onImportStatsDataset("10 12 15 18"))
        assertEquals(
            listOf("10" to "", "12" to "", "15" to "", "18" to ""),
            viewModel.uiState.value.statistics.rows,
        )

        assertTrue(viewModel.onImportStatsDataset("1, 2.5\n2, 4.5\n3, 6.5"))
        assertEquals(
            listOf("1" to "2.5", "2" to "4.5", "3" to "6.5"),
            viewModel.uiState.value.statistics.rows,
        )

        assertFalse(viewModel.onImportStatsDataset("not numbers at all"))
    }

    @Test
    fun session_backup_codec_roundtrips_session_and_pinned_history() {
        val sampleSession = """{"version":1,"angle_mode":"Radians","variables":[],"functions":[]}"""
        val records = listOf(
            com.geekulator.app.domain.model.HistoryRecord(
                id = 1L,
                expression = "2+2",
                resultDisplay = "4",
                timestampMs = 123456L,
                isPinned = true,
            ),
        )
        val encoded = com.geekulator.app.data.repository.SessionBackupCodec.encode(
            sessionJson = sampleSession,
            history = records,
        )
        val decoded = com.geekulator.app.data.repository.SessionBackupCodec.decode(encoded)
        assertTrue(decoded != null)
        assertEquals(sampleSession, decoded?.sessionJson)
        assertEquals(1, decoded?.history?.size)
        assertEquals("2+2", decoded?.history?.first()?.expression)
        assertEquals("4", decoded?.history?.first()?.resultDisplay)
        assertTrue(decoded?.history?.first()?.isPinned == true)
    }

    @Test
    fun display_precision_keep_screen_on_and_formula_favorites_update_preferences() {
        val gateway = FakeCalcEngineGateway()
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        assertEquals(
            com.geekulator.app.domain.model.DisplayPrecisionConfig.AUTO,
            viewModel.themePreferences.value.displayPrecision,
        )
        assertFalse(viewModel.themePreferences.value.keepScreenOn)

        val customPrecision = com.geekulator.app.domain.model.DisplayPrecisionConfig(
            isAuto = false,
            digits = 9,
        )
        viewModel.onSetDisplayPrecision(customPrecision)
        viewModel.onSetKeepScreenOn(true)
        viewModel.onToggleFavoriteFormula("math_geo_pythagoras")
        scheduler.advanceUntilIdle()

        assertEquals(
            customPrecision,
            viewModel.themePreferences.value.displayPrecision,
        )
        assertEquals(9, viewModel.themePreferences.value.displayPrecision.effectiveDigits)

        // Clamping test: values outside 1..12 are clamped to [1, 12]
        viewModel.onSetDisplayPrecision(
            com.geekulator.app.domain.model.DisplayPrecisionConfig(isAuto = false, digits = 0),
        )
        scheduler.advanceUntilIdle()
        assertEquals(1, viewModel.themePreferences.value.displayPrecision.digits)

        viewModel.onSetDisplayPrecision(
            com.geekulator.app.domain.model.DisplayPrecisionConfig(isAuto = false, digits = 25),
        )
        scheduler.advanceUntilIdle()
        assertEquals(12, viewModel.themePreferences.value.displayPrecision.digits)
        assertTrue(viewModel.themePreferences.value.keepScreenOn)
        assertTrue("math_geo_pythagoras" in viewModel.themePreferences.value.favoriteFormulaIds)

        viewModel.onToggleFavoriteFormula("math_geo_pythagoras")
        scheduler.advanceUntilIdle()
        assertFalse("math_geo_pythagoras" in viewModel.themePreferences.value.favoriteFormulaIds)
    }

    @Test
    fun app_font_family_defaults_to_inter_and_updates_preference() {
        val gateway = FakeCalcEngineGateway()
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        assertEquals(
            com.geekulator.app.domain.model.AppFontFamily.INTER,
            viewModel.themePreferences.value.fontFamily,
        )

        viewModel.onSetFontFamily(com.geekulator.app.domain.model.AppFontFamily.GOOGLE_SANS_FLEX)
        scheduler.advanceUntilIdle()
        assertEquals(
            com.geekulator.app.domain.model.AppFontFamily.GOOGLE_SANS_FLEX,
            viewModel.themePreferences.value.fontFamily,
        )

        viewModel.onSetFontFamily(com.geekulator.app.domain.model.AppFontFamily.GOOGLE_SANS_TEXT)
        scheduler.advanceUntilIdle()
        assertEquals(
            com.geekulator.app.domain.model.AppFontFamily.GOOGLE_SANS_TEXT,
            viewModel.themePreferences.value.fontFamily,
        )

        assertFalse(viewModel.themePreferences.value.useLatexFontForFormulas)
        viewModel.onSetUseLatexFontForFormulas(true)
        viewModel.onSetFontFamily(com.geekulator.app.domain.model.AppFontFamily.COMPUTER_MODERN)
        scheduler.advanceUntilIdle()
        assertTrue(viewModel.themePreferences.value.useLatexFontForFormulas)
        assertEquals(
            com.geekulator.app.domain.model.AppFontFamily.COMPUTER_MODERN,
            viewModel.themePreferences.value.fontFamily,
        )
    }

    @Test
    fun expressive_customization_preferences_update_and_clamp_properly() {
        val gateway = FakeCalcEngineGateway()
        val viewModel = CalculatorViewModel(
            engine = gateway,
            errorMapper = CalcErrorMapper(),
            evalDispatcher = RecordingDispatcher(StandardTestDispatcher(scheduler)),
        )

        viewModel.onSetPaletteStyle(com.geekulator.app.domain.model.PaletteStyle.EXPRESSIVE)
        viewModel.onSetCustomSeedColor(hue = 410f, chroma = 0.10f)
        viewModel.onSetKeyColorLayout(com.geekulator.app.domain.model.KeyColorLayout.VIBRANT)
        viewModel.onSetHapticStyle(com.geekulator.app.domain.model.HapticStyle.TACTILE)
        viewModel.onSetNeighborRippleEnabled(false)
        scheduler.advanceUntilIdle()

        val prefs = viewModel.themePreferences.value
        assertEquals(com.geekulator.app.domain.model.ThemePaletteMode.CUSTOM, prefs.paletteMode)
        assertEquals(com.geekulator.app.domain.model.PaletteStyle.EXPRESSIVE, prefs.paletteStyle)
        assertEquals(360f, prefs.customSeedHue, 0.001f)
        assertEquals(0.25f, prefs.customSeedChroma, 0.001f)
        assertEquals(com.geekulator.app.domain.model.KeyColorLayout.VIBRANT, prefs.keyColorLayout)
        assertEquals(com.geekulator.app.domain.model.HapticStyle.TACTILE, prefs.hapticStyle)
        assertFalse(prefs.neighborRippleEnabled)
    }

    @Test
    fun history_skips_consecutive_identical_calculations() = kotlinx.coroutines.test.runTest(scheduler) {
        val repo = com.geekulator.app.data.repository.InMemorySessionPersistenceRepository()
        val first = repo.recordHistory("2+2", "4")
        assertEquals(1, first.size)

        // Identical consecutive calculation is ignored
        val duplicate = repo.recordHistory("2+2", "4")
        assertEquals(1, duplicate.size)

        // Different calculation is recorded, and repeating the previous one later is allowed
        val second = repo.recordHistory("3*3", "9")
        assertEquals(2, second.size)

        val repeatLater = repo.recordHistory("2+2", "4")
        assertEquals(3, repeatLater.size)

        // Pin one item and clear history -> pinned item must remain
        val pinnedId = repeatLater.first().id
        repo.setHistoryItemPinned(pinnedId, true)
        repo.clearHistory()
        val afterClear = repo.recordHistory("5+5", "10")
        assertEquals(2, afterClear.size)
        assertTrue(afterClear.any { it.id == pinnedId && it.isPinned })
    }

    class MainDispatcherRule(
        private val dispatcher: TestDispatcher,
    ) : TestWatcher() {
        override fun starting(description: Description) {
            Dispatchers.setMain(dispatcher)
        }

        override fun finished(description: Description) {
            Dispatchers.resetMain()
        }
    }

    private class RecordingDispatcher(
        private val delegate: CoroutineDispatcher,
    ) : CoroutineDispatcher() {
        val dispatchCount = AtomicInteger(0)

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount.incrementAndGet()
            delegate.dispatch(context, block)
        }
    }

    private class FakeCancelToken : CancelToken {
        private val cancelled = AtomicBoolean(false)

        override fun cancel() {
            cancelled.set(true)
        }

        override fun isCancelled(): Boolean = cancelled.get()
    }

    private class FakeCalcEngineGateway(
        private val onPreview: (String, CancelToken) -> EvalOutcome = { _, _ ->
            EvalOutcome.Success(CalcValue.Scalar("0"))
        },
        private val onCommit: (String) -> EvalOutcome = {
            EvalOutcome.Success(CalcValue.Scalar("0"))
        },
    ) : CalcEngineGateway {
        val createdTokens = CopyOnWriteArrayList<FakeCancelToken>()

        override fun createCancelToken(): CancelToken {
            val token = FakeCancelToken()
            createdTokens += token
            return token
        }

        override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome =
            onPreview(input, cancelToken)

        override fun commitExpression(input: String): EvalOutcome = onCommit(input)
    }
}
