package com.geekulator.app.data.engine

import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.CalcError
import com.geekulator.app.domain.model.CalcValue
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.ResourceLimitKind
import com.geekulator.app.domain.model.SessionFunction
import com.geekulator.app.domain.model.SessionVariable
import com.geekulator.app.domain.model.SyntaxErrorKind
import com.geekulator.app.ffi.CalcEngine
import com.geekulator.app.ffi.CancelHandle
import com.geekulator.app.ffi.EvalResult
import com.geekulator.app.ffi.FfiAngleMode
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

    override fun setAngleMode(unit: AngleUnit) {
        try {
            engineLazy.value.setAngleMode(mapAngleToFfi(unit))
        } catch (_: InternalException) {
            // No-op if native engine failed to initialize
        }
    }

    override fun getAngleMode(): AngleUnit {
        return try {
            mapAngleFromFfi(engineLazy.value.getAngleMode())
        } catch (_: InternalException) {
            AngleUnit.RAD
        }
    }

    override fun listVariables(): List<SessionVariable> {
        return try {
            engineLazy.value.listVariables().map {
                SessionVariable(name = it.name, displayValue = it.displayValue)
            }
        } catch (_: InternalException) {
            emptyList()
        }
    }

    override fun deleteVariable(name: String): Boolean {
        return try {
            engineLazy.value.deleteVariable(name)
        } catch (_: InternalException) {
            false
        }
    }

    override fun listFunctions(): List<SessionFunction> {
        return try {
            engineLazy.value.listFunctions().map {
                SessionFunction(name = it.name, params = it.params, body = it.body)
            }
        } catch (_: InternalException) {
            emptyList()
        }
    }

    override fun deleteFunction(name: String): Boolean {
        return try {
            engineLazy.value.deleteFunction(name)
        } catch (_: InternalException) {
            false
        }
    }

    override fun exportSessionJson(): String? {
        return try {
            engineLazy.value.exportSessionJson()
        } catch (_: InternalException) {
            null
        }
    }

    override fun importSessionJson(json: String): Boolean {
        return try {
            engineLazy.value.importSessionJson(json)
        } catch (_: InternalException) {
            false
        }
    }

    override fun primeFactorize(input: String, cancelToken: CancelToken): String? {
        if (cancelToken.isCancelled()) return null
        val ffiHandle = try {
            CancelHandle()
        } catch (_: InternalException) {
            return null
        }
        if (cancelToken is UniFFiCancelToken && !cancelToken.attach(ffiHandle)) {
            ffiHandle.close()
            return null
        }
        return try {
            engineLazy.value.primeFactorize(input, ffiHandle)
        } catch (_: InternalException) {
            null
        } finally {
            if (cancelToken is UniFFiCancelToken) {
                cancelToken.detach()
            }
            ffiHandle.close()
        }
    }

    override fun formatScientific(input: String): String? {
        return try {
            engineLazy.value.formatScientific(input)
        } catch (_: InternalException) {
            null
        }
    }

    override fun close() {
        if (engineLazy.isInitialized()) {
            engineLazy.value.close()
        }
    }

    private fun mapAngleToFfi(unit: AngleUnit): FfiAngleMode =
        when (unit) {
            AngleUnit.RAD -> FfiAngleMode.RADIANS
            AngleUnit.DEG -> FfiAngleMode.DEGREES
            AngleUnit.GRAD -> FfiAngleMode.GRADIANS
        }

    private fun mapAngleFromFfi(mode: FfiAngleMode): AngleUnit =
        when (mode) {
            FfiAngleMode.RADIANS -> AngleUnit.RAD
            FfiAngleMode.DEGREES -> AngleUnit.DEG
            FfiAngleMode.GRADIANS -> AngleUnit.GRAD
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

            is FfiEvalValue.Complex -> CalcValue.Complex(
                re = value.re,
                im = value.im,
                formattedRect = value.formattedRect,
                formattedPolar = value.formattedPolar,
                magnitude = value.magnitude,
                angle = value.angle,
            )

            is FfiEvalValue.Quantity -> CalcValue.Quantity(
                value = value.value,
                unit = value.unit,
                formatted = value.formatted,
                dimension = value.dimension,
                compatibleUnits = value.compatibleUnits,
            )

            is FfiEvalValue.Symbolic -> CalcValue.Symbolic(
                expression = value.expression,
                pretty = value.pretty,
                variables = value.variables,
            )

            is FfiEvalValue.Matrix -> CalcValue.Matrix(
                rows = value.rows.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
                cols = value.cols.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
                cells = value.cells,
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
            is FfiCalcError.UndefinedIdentifier -> CalcError.UndefinedIdentifier(
                name = error.name,
            )

            is FfiCalcError.WrongArgumentCount -> CalcError.WrongArgumentCount(
                name = error.name,
                expected = error.expected.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
                found = error.found.coerceAtMost(Int.MAX_VALUE.toUInt()).toInt(),
            )

            FfiCalcError.DomainError -> CalcError.DomainError
            FfiCalcError.InvalidDefinition -> CalcError.InvalidDefinition
            is FfiCalcError.DimensionMismatch -> CalcError.DimensionMismatch(
                expected = error.expected,
                found = error.found,
            )

            FfiCalcError.SingularMatrix -> CalcError.SingularMatrix
            FfiCalcError.InvalidMatrixDimensions -> CalcError.InvalidMatrixDimensions
            FfiCalcError.SerializationError -> CalcError.SerializationError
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
            FfiResourceLimitKind.CALL_DEPTH -> ResourceLimitKind.CALL_DEPTH
            FfiResourceLimitKind.MATRIX_TOO_LARGE -> ResourceLimitKind.MATRIX_TOO_LARGE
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
