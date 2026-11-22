package com.geekulator.app.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.geekulator.app.ui.features.calculator.CalculatorViewModel

class CalculatorViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CalculatorViewModel::class.java)) {
            return CalculatorViewModel(
                engine = container.calcEngineGateway,
                errorMapper = container.calcErrorMapper,
                evalDispatcher = container.evalDispatcher,
                themePreferencesRepository = container.themePreferencesRepository,
                converterPreferencesRepository = container.converterPreferencesRepository,
                sessionPersistenceRepository = container.sessionPersistenceRepository,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
