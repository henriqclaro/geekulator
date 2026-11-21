package com.geekulator.app.domain.gateway

import com.geekulator.app.domain.model.CancelToken
import com.geekulator.app.domain.model.EvalOutcome

interface CalcEngineGateway {
    fun createCancelToken(): CancelToken

    fun evaluatePreview(input: String, cancelToken: CancelToken): EvalOutcome

    fun commitExpression(input: String): EvalOutcome
}
