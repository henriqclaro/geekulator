package com.geekulator.app.domain.gateway

import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.EvalOutcome
import com.geekulator.app.domain.model.SessionFunction
import com.geekulator.app.domain.model.SessionVariable

interface CalcEngineGateway {
    fun createCancelToken(): CancelToken

    fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome

    fun commitExpression(input: String): EvalOutcome

    fun setAngleMode(unit: AngleUnit) {}

    fun getAngleMode(): AngleUnit = AngleUnit.RAD

    fun listVariables(): List<SessionVariable> = emptyList()

    fun deleteVariable(name: String): Boolean = false

    fun listFunctions(): List<SessionFunction> = emptyList()

    fun deleteFunction(name: String): Boolean = false

    fun exportSessionJson(): String? = null

    fun importSessionJson(json: String): Boolean = false

    fun primeFactorize(input: String, cancelToken: CancelToken): String? = null

    fun formatScientific(input: String): String? = null
}
