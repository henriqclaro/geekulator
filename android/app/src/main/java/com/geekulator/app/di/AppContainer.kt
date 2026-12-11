package com.geekulator.app.di

import android.content.Context
import com.geekulator.app.data.engine.UniFFiCalcEngineGateway
import com.geekulator.app.data.local.db.GeekulatorDatabase
import com.geekulator.app.data.local.prefs.ConverterPreferencesRepository
import com.geekulator.app.data.local.prefs.DataStoreConverterPreferencesRepository
import com.geekulator.app.data.local.prefs.DataStoreThemePreferencesRepository
import com.geekulator.app.data.local.prefs.InMemoryConverterPreferencesRepository
import com.geekulator.app.data.local.prefs.InMemoryThemePreferencesRepository
import com.geekulator.app.data.local.prefs.ThemePreferencesRepository
import com.geekulator.app.data.repository.AppUpdateRepository
import com.geekulator.app.data.repository.GitHubAppUpdateRepository
import com.geekulator.app.data.repository.InMemorySessionPersistenceRepository
import com.geekulator.app.data.repository.NoOpAppUpdateRepository
import com.geekulator.app.data.repository.RoomSessionPersistenceRepository
import com.geekulator.app.data.repository.SessionPersistenceRepository
import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.CalculatorFeaturePlugin
import com.geekulator.app.domain.model.DefaultFeatureRegistry
import com.geekulator.app.ui.features.calculator.CalcErrorMapper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

interface AppContainer {
    val calcEngineGateway: CalcEngineGateway
    val calcErrorMapper: CalcErrorMapper
    val evalDispatcher: CoroutineDispatcher
    val themePreferencesRepository: ThemePreferencesRepository
    val converterPreferencesRepository: ConverterPreferencesRepository
    val sessionPersistenceRepository: SessionPersistenceRepository
    val appUpdateRepository: AppUpdateRepository
    val registeredFeatures: List<CalculatorFeaturePlugin>
}

class DefaultAppContainer(
    private val context: Context? = null,
) : AppContainer {
    override val calcEngineGateway: CalcEngineGateway by lazy {
        UniFFiCalcEngineGateway()
    }

    override val calcErrorMapper: CalcErrorMapper by lazy {
        CalcErrorMapper()
    }

    override val evalDispatcher: CoroutineDispatcher = Dispatchers.Default

    override val themePreferencesRepository: ThemePreferencesRepository by lazy {
        if (context != null) {
            DataStoreThemePreferencesRepository(context.applicationContext)
        } else {
            InMemoryThemePreferencesRepository()
        }
    }

    override val converterPreferencesRepository: ConverterPreferencesRepository by lazy {
        if (context != null) {
            DataStoreConverterPreferencesRepository(context.applicationContext)
        } else {
            InMemoryConverterPreferencesRepository()
        }
    }

    override val sessionPersistenceRepository: SessionPersistenceRepository by lazy {
        if (context != null) {
            val db = GeekulatorDatabase.getInstance(context.applicationContext)
            RoomSessionPersistenceRepository(
                historyDao = db.calculationHistoryDao(),
                scopeDao = db.sessionScopeDao(),
                workspaceDao = db.workspaceDataDao(),
                customFormulaDao = db.customFormulaDao(),
            )
        } else {
            InMemorySessionPersistenceRepository()
        }
    }

    override val appUpdateRepository: AppUpdateRepository by lazy {
        if (context != null) {
            val appCtx = context.applicationContext
            val prefs = appCtx.getSharedPreferences("geekulator_updates", Context.MODE_PRIVATE)
            GitHubAppUpdateRepository(
                cacheRootDir = appCtx.cacheDir,
                readSkippedVersion = { prefs.getString("skipped_version", null) },
                writeSkippedVersion = { version ->
                    prefs.edit().apply {
                        if (version.isNullOrBlank()) remove("skipped_version")
                        else putString("skipped_version", version)
                    }.apply()
                },
            )
        } else {
            NoOpAppUpdateRepository()
        }
    }

    override val registeredFeatures: List<CalculatorFeaturePlugin> by lazy {
        DefaultFeatureRegistry.builtInFeatures()
    }
}
