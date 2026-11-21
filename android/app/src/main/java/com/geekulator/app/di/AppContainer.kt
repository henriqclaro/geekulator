package com.geekulator.app.di

import com.geekulator.app.data.engine.UniFFiCalcEngineGateway
import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.ui.features.calculator.CalcErrorMapper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

interface AppContainer {
    val calcEngineGateway: CalcEngineGateway
    val calcErrorMapper: CalcErrorMapper
    val evalDispatcher: CoroutineDispatcher
}

class DefaultAppContainer : AppContainer {
    override val calcEngineGateway: CalcEngineGateway by lazy {
        UniFFiCalcEngineGateway()
    }

    override val calcErrorMapper: CalcErrorMapper by lazy {
        CalcErrorMapper()
    }

    override val evalDispatcher: CoroutineDispatcher = Dispatchers.Default
}
