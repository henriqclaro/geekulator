package com.geekulator.app.ui.features.calculator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.CalcError
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.EvalOutcome
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CalculatorViewModel(
    private val engine: CalcEngineGateway,
    private val errorMapper: CalcErrorMapper = CalcErrorMapper(),
    private val evalDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CalculatorUiState())
    val uiState: StateFlow<CalculatorUiState> = _uiState.asStateFlow()

    private var evalJob: Job? = null
    private var activeCancelToken: CancelToken? = null
    private val requestGeneration = AtomicLong(0L)

    fun onExpressionChanged(newExpression: String) {
        cancelInFlightEvaluation()
        val generation = requestGeneration.incrementAndGet()

        if (newExpression.isBlank()) {
            _uiState.update {
                it.copy(
                    expression = newExpression,
                    previewDisplay = null,
                    previewExactRational = null,
                    committedDisplay = null,
                    committedExactRational = null,
                    error = null,
                    errorSpan = null,
                    isEvaluating = false,
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                expression = newExpression,
                previewDisplay = null,
                previewExactRational = null,
                committedDisplay = null,
                committedExactRational = null,
                error = null,
                errorSpan = null,
                isEvaluating = true,
            )
        }

        val token = engine.createCancelToken()
        activeCancelToken = token

        evalJob = viewModelScope.launch {
            val outcome = withContext(evalDispatcher) {
                engine.evaluatePreview(newExpression, token)
            }

            if (!isActive || generation != requestGeneration.get()) {
                return@launch
            }

            if (activeCancelToken === token) {
                activeCancelToken = null
            }

            when (outcome) {
                is EvalOutcome.Success -> {
                    if (token.isCancelled()) {
                        _uiState.update { it.copy(isEvaluating = false) }
                        return@launch
                    }
                    when (val value = outcome.value) {
                        is CalcValue.Scalar -> {
                            _uiState.update {
                                it.copy(
                                    previewDisplay = value.formatted,
                                    previewExactRational = value.exactRational,
                                    error = null,
                                    errorSpan = null,
                                    isEvaluating = false,
                                )
                            }
                        }
                    }
                }

                is EvalOutcome.Failure -> {
                    val mappedError = errorMapper.mapPreview(outcome.error)
                    if (mappedError == null) {
                        _uiState.update {
                            it.copy(
                                previewDisplay = null,
                                previewExactRational = null,
                                error = null,
                                errorSpan = null,
                                isEvaluating = false,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                previewDisplay = null,
                                previewExactRational = null,
                                error = mappedError,
                                errorSpan = spanOrNull(outcome.error),
                                isEvaluating = false,
                            )
                        }
                    }
                }
            }
        }
    }

    fun onCommit() {
        cancelInFlightEvaluation()
        val generation = requestGeneration.incrementAndGet()
        val expression = _uiState.value.expression

        _uiState.update {
            it.copy(
                error = null,
                errorSpan = null,
                isEvaluating = true,
            )
        }

        evalJob = viewModelScope.launch {
            val outcome = withContext(evalDispatcher) {
                engine.commitExpression(expression)
            }

            if (!isActive || generation != requestGeneration.get()) {
                return@launch
            }

            when (outcome) {
                is EvalOutcome.Success -> {
                    when (val value = outcome.value) {
                        is CalcValue.Scalar -> {
                            _uiState.update {
                                it.copy(
                                    previewDisplay = null,
                                    previewExactRational = null,
                                    committedDisplay = value.formatted,
                                    committedExactRational = value.exactRational,
                                    error = null,
                                    errorSpan = null,
                                    isEvaluating = false,
                                )
                            }
                        }
                    }
                }

                is EvalOutcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            previewDisplay = null,
                            previewExactRational = null,
                            error = errorMapper.mapCommit(outcome.error),
                            errorSpan = spanOrNull(outcome.error),
                            isEvaluating = false,
                        )
                    }
                }
            }
        }
    }

    fun onClear() {
        cancelInFlightEvaluation()
        requestGeneration.incrementAndGet()
        _uiState.value = CalculatorUiState()
    }

    override fun onCleared() {
        cancelInFlightEvaluation()
        super.onCleared()
    }

    private fun cancelInFlightEvaluation() {
        activeCancelToken?.cancel()
        activeCancelToken = null
        evalJob?.cancel()
        evalJob = null
    }

    private fun spanOrNull(error: CalcError): IntRange? {
        if (error !is CalcError.Syntax || error.length <= 0 || error.position < 0) {
            return null
        }
        val endExclusive = (error.position.toLong() + error.length.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        return if (endExclusive > error.position) {
            error.position until endExclusive
        } else {
            null
        }
    }
}
