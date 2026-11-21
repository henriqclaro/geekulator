package com.geekulator.app.data.engine

import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.CalcError
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.ResourceLimitKind
import com.geekulator.app.domain.model.SyntaxErrorKind
import com.geekulator.app.ffi.CalcEngine
import com.geekulator.app.ffi.CancelHandle
import com.geekulator.app.ffi.EvalResult
import com.geekulator.app.ffi.FfiCalcError
import com.geekulator.app.ffi.FfiEvalValue
import com.geekulator.app.ffi.FfiResourceLimitKind
import com.geekulator.app.ffi.FfiSyntaxErrorKind
import com.geekulator.app.ffi.InternalException
import java.util.concurrent.atomic.AtomicBoolean

class UniFFiCalcEngineGateway(
    engineFactory: () -> CalcEngine = { CalcEngine() },
) : CalcEngineGateway, AutoCloseable {

    private val engineLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED, engineFactory)

    override fun createCancelToken(): CancelToken = UniFFiCancelToken()

    override fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome {
        if (cancelToken.isCancelled()) {
            return EvalOutcome.Failure(CalcError.Cancelled)
        }

        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return EvalOutcome.Failure(CalcError.InternalError)
        }

        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return EvalOutcome.Failure(CalcError.Cancelled)
        }

        return try {
            if (cancelToken.isCancelled()) {
                EvalOutcome.Failure(CalcError.Cancelled)
            } else {
                mapResult(engineLazy.value.evaluatePreview(input, ffiHandle))
            }
        } catch (_: InternalException) {
            EvalOutcome.Failure(CalcError.InternalError)
        } finally {
            if (cancelToken is UniFFiCancelToken) {
                cancelToken.detach()
            }
            ffiHandle.close()
        }
    }

    override fun commitExpression(input: String): EvalOutcome {
        return try {
            mapResult(engineLazy.value.commitExpression(input))
        } catch (_: InternalException) {
            EvalOutcome.Failure(CalcError.InternalError)
        }
    }

    override fun close() {
        if (engineLazy.isInitialized()) {
            engineLazy.value.close()
        }
    }

    private fun mapResult(result: EvalResult): EvalOutcome {
        val value = result.value
        if (result.ok && value != null) {
            return EvalOutcome.Success(mapValue(value))
        }
        val error = result.error?.let(::mapError) ?: CalcError.InternalError
        return EvalOutcome.Failure(error)
    }

    private fun mapValue(value: FfiEvalValue): CalcValue =
        when (value) {
            is FfiEvalValue.Scalar -> CalcValue.Scalar(
                formatted = value.formatted,
                exactRational = value.exactRational,
            )
        }

    private fun mapError(error: FfiCalcError): CalcError =
        when (error) {
            FfiCalcError.EmptyInput -> CalcError.EmptyInput
            is FfiCalcError.Syntax -> CalcError.Syntax(
                kind = mapSyntaxKind(error.kind),
                position = error.position.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
                length = error.length.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
            )

            FfiCalcError.DivisionByZero -> CalcError.DivisionByZero
            is FfiCalcError.ResourceLimitExceeded -> CalcError.ResourceLimitExceeded(
                kind = mapResourceLimitKind(error.kind),
            )

            FfiCalcError.Cancelled -> CalcError.Cancelled
            FfiCalcError.IndeterminateOrNonReal -> CalcError.IndeterminateOrNonReal
            FfiCalcError.InternalError -> CalcError.InternalError
        }

    private fun mapSyntaxKind(kind: FfiSyntaxErrorKind): SyntaxErrorKind =
        when (kind) {
            FfiSyntaxErrorKind.UNEXPECTED_TOKEN -> SyntaxErrorKind.UNEXPECTED_TOKEN
            FfiSyntaxErrorKind.UNEXPECTED_EOF -> SyntaxErrorKind.UNEXPECTED_EOF
            FfiSyntaxErrorKind.UNCLOSED_PARENTHESIS -> SyntaxErrorKind.UNCLOSED_PARENTHESIS
            FfiSyntaxErrorKind.UNEXPECTED_CLOSING_PARENTHESIS ->
                SyntaxErrorKind.UNEXPECTED_CLOSING_PARENTHESIS

            FfiSyntaxErrorKind.INVALID_NUMBER -> SyntaxErrorKind.INVALID_NUMBER
            FfiSyntaxErrorKind.TRAILING_OPERATOR -> SyntaxErrorKind.TRAILING_OPERATOR
        }

    private fun mapResourceLimitKind(kind: FfiResourceLimitKind): ResourceLimitKind =
        when (kind) {
            FfiResourceLimitKind.AST_DEPTH -> ResourceLimitKind.AST_DEPTH
            FfiResourceLimitKind.EXPONENT_TOO_LARGE -> ResourceLimitKind.EXPONENT_TOO_LARGE
            FfiResourceLimitKind.OPERAND_TOO_LARGE -> ResourceLimitKind.OPERAND_TOO_LARGE
            FfiResourceLimitKind.STEP_BUDGET -> ResourceLimitKind.STEP_BUDGET
        }

    private class UniFFiCancelToken : CancelToken {
        private val cancelled = AtomicBoolean(false)
        private val lock = Any()
        private var handle: CancelHandle? = null
        private var released: Boolean = false

        override fun cancel() {
            cancelled.set(true)
            synchronized(lock) {
                if (!released) {
                    handle?.cancel()
                }
            }
        }

        override fun isCancelled(): Boolean = cancelled.get()

        fun attach(ffiHandle: CancelHandle): Boolean =
            synchronized(lock) {
                if (cancelled.get()) {
                    false
                } else {
                    handle = ffiHandle
                    released = false
                    true
                }
            }

        fun detach() {
            synchronized(lock) {
                handle = null
                released = true
            }
        }
    }
}
