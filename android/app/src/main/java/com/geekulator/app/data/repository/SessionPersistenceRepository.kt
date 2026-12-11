package com.geekulator.app.data.repository

import com.geekulator.app.data.local.db.CalculationHistoryDao
import com.geekulator.app.data.local.db.CalculationHistoryEntity
import com.geekulator.app.data.local.db.CustomFormulaDao
import com.geekulator.app.data.local.db.CustomFormulaEntity
import com.geekulator.app.data.local.db.PlottedFunctionEntity
import com.geekulator.app.data.local.db.SavedFunctionEntity
import com.geekulator.app.data.local.db.SavedVariableEntity
import com.geekulator.app.data.local.db.SessionScopeDao
import com.geekulator.app.data.local.db.SessionSnapshotEntity
import com.geekulator.app.data.local.db.StatDatasetRowEntity
import com.geekulator.app.data.local.db.WorkspaceDataDao
import com.geekulator.app.domain.gateway.CalcEngineGateway
import com.geekulator.app.domain.model.AngleUnit
import com.geekulator.app.domain.model.CustomFormulaDiscipline
import com.geekulator.app.domain.model.CustomFormulaRecord
import com.geekulator.app.domain.model.FormulaCategory
import com.geekulator.app.domain.model.HistoryRecord
import com.geekulator.app.domain.model.SessionFunction
import com.geekulator.app.domain.model.SessionVariable
import org.json.JSONObject

data class RestoredSessionState(
    val angleUnit: AngleUnit,
    val history: List<HistoryRecord>,
    val variables: List<SessionVariable>,
    val functions: List<SessionFunction>,
    val plottedFunctions: List<String> = emptyList(),
    val statRows: List<Pair<String, String>> = emptyList(),
)

interface SessionPersistenceRepository {
    suspend fun restoreIntoEngine(engine: CalcEngineGateway): RestoredSessionState

    suspend fun recordHistory(expression: String, resultDisplay: String): List<HistoryRecord>

    suspend fun deleteHistoryItem(id: Long): List<HistoryRecord> = emptyList()

    suspend fun setHistoryItemPinned(id: Long, isPinned: Boolean): List<HistoryRecord> = emptyList()

    suspend fun replaceHistory(records: List<HistoryRecord>): List<HistoryRecord> = emptyList()

    suspend fun clearHistory()

    suspend fun persistEngineScope(engine: CalcEngineGateway)

    suspend fun persistPlottedFunctions(functions: List<String>) {}

    suspend fun persistStatRows(rows: List<Pair<String, String>>) {}

    suspend fun getCustomFormulas(): List<CustomFormulaRecord> = emptyList()

    suspend fun upsertCustomFormula(record: CustomFormulaRecord): List<CustomFormulaRecord> = emptyList()

    suspend fun deleteCustomFormula(id: String): List<CustomFormulaRecord> = emptyList()
}

class RoomSessionPersistenceRepository(
    private val historyDao: CalculationHistoryDao,
    private val scopeDao: SessionScopeDao,
    private val workspaceDao: WorkspaceDataDao,
    private val customFormulaDao: CustomFormulaDao,
) : SessionPersistenceRepository {

    override suspend fun restoreIntoEngine(engine: CalcEngineGateway): RestoredSessionState {
        val snapshot = scopeDao.getSnapshot()
        if (snapshot != null && snapshot.jsonPayload.isNotBlank()) {
            engine.importSessionJson(snapshot.jsonPayload)
        }
        val history = historyDao.getRecent(limit = 100).map { it.toDomain() }
        val plotted = workspaceDao.getPlottedFunctions().map { it.expression }
        val statRows = workspaceDao.getStatRows().map { it.xValue to it.yValue }
        return RestoredSessionState(
            angleUnit = engine.getAngleMode(),
            history = history,
            variables = engine.listVariables(),
            functions = engine.listFunctions(),
            plottedFunctions = plotted,
            statRows = statRows,
        )
    }

    override suspend fun recordHistory(
        expression: String,
        resultDisplay: String,
    ): List<HistoryRecord> {
        val current = historyDao.getRecent(limit = 100).map { it.toDomain() }
        val latest = current.maxByOrNull { it.timestampMs }
        if (latest != null &&
            latest.expression.trim() == expression.trim() &&
            latest.resultDisplay == resultDisplay
        ) {
            return current
        }
        val now = System.currentTimeMillis()
        historyDao.insert(
            CalculationHistoryEntity(
                expression = expression,
                resultDisplay = resultDisplay,
                timestampMs = now,
            ),
        )
        return historyDao.getRecent(limit = 100).map { it.toDomain() }
    }

    override suspend fun deleteHistoryItem(id: Long): List<HistoryRecord> {
        historyDao.deleteById(id)
        return historyDao.getRecent(limit = 100).map { it.toDomain() }
    }

    override suspend fun setHistoryItemPinned(id: Long, isPinned: Boolean): List<HistoryRecord> {
        historyDao.setPinned(id = id, isPinned = isPinned)
        return historyDao.getRecent(limit = 100).map { it.toDomain() }
    }

    override suspend fun replaceHistory(records: List<HistoryRecord>): List<HistoryRecord> {
        historyDao.clearAll()
        records.take(100).forEach { record ->
            historyDao.insert(
                CalculationHistoryEntity(
                    expression = record.expression,
                    resultDisplay = record.resultDisplay,
                    timestampMs = record.timestampMs,
                    isPinned = record.isPinned,
                ),
            )
        }
        return historyDao.getRecent(limit = 100).map { it.toDomain() }
    }

    private fun CalculationHistoryEntity.toDomain(): HistoryRecord = HistoryRecord(
        id = id,
        expression = expression,
        resultDisplay = resultDisplay,
        timestampMs = timestampMs,
        isPinned = isPinned,
    )

    override suspend fun clearHistory() {
        historyDao.clearUnpinned()
    }

    override suspend fun persistEngineScope(engine: CalcEngineGateway) {
        val now = System.currentTimeMillis()
        val json = engine.exportSessionJson()
        if (json != null) {
            scopeDao.upsertSnapshot(
                SessionSnapshotEntity(
                    id = 1,
                    jsonPayload = json,
                    updatedAtMs = now,
                ),
            )
        }
        val vars = engine.listVariables().map {
            SavedVariableEntity(
                name = it.name,
                displayValue = it.displayValue,
                updatedAtMs = now,
            )
        }
        scopeDao.clearVariables()
        if (vars.isNotEmpty()) {
            scopeDao.upsertVariables(vars)
        }

        val funcs = engine.listFunctions().map {
            SavedFunctionEntity(
                name = it.name,
                paramsCsv = it.params.joinToString(";"),
                body = it.body,
                updatedAtMs = now,
            )
        }
        scopeDao.clearFunctions()
        if (funcs.isNotEmpty()) {
            scopeDao.upsertFunctions(funcs)
        }
    }

    override suspend fun persistPlottedFunctions(functions: List<String>) {
        val now = System.currentTimeMillis()
        workspaceDao.clearPlottedFunctions()
        if (functions.isNotEmpty()) {
            workspaceDao.upsertPlottedFunctions(
                functions.mapIndexed { idx, expr ->
                    PlottedFunctionEntity(position = idx, expression = expr, updatedAtMs = now)
                },
            )
        }
    }

    override suspend fun persistStatRows(rows: List<Pair<String, String>>) {
        val now = System.currentTimeMillis()
        workspaceDao.clearStatRows()
        if (rows.isNotEmpty()) {
            workspaceDao.upsertStatRows(
                rows.mapIndexed { idx, (x, y) ->
                    StatDatasetRowEntity(position = idx, xValue = x, yValue = y, updatedAtMs = now)
                },
            )
        }
    }

    override suspend fun getCustomFormulas(): List<CustomFormulaRecord> =
        customFormulaDao.getAll().map { it.toDomain() }

    override suspend fun upsertCustomFormula(record: CustomFormulaRecord): List<CustomFormulaRecord> {
        val now = System.currentTimeMillis()
        customFormulaDao.upsert(record.copy(updatedAtMs = now).toEntity())
        return customFormulaDao.getAll().map { it.toDomain() }
    }

    override suspend fun deleteCustomFormula(id: String): List<CustomFormulaRecord> {
        customFormulaDao.deleteById(id)
        return customFormulaDao.getAll().map { it.toDomain() }
    }

    private fun CustomFormulaEntity.toDomain(): CustomFormulaRecord {
        val parsedDiscipline = runCatching {
            CustomFormulaDiscipline.valueOf(discipline)
        }.getOrDefault(CustomFormulaDiscipline.NONE)
        val parsedCategory = categoryName?.let { name ->
            runCatching { FormulaCategory.valueOf(name) }.getOrNull()
        }
        val labels = parseStringMapJson(varLabelsJson)
        val units = parseStringMapJson(varUnitsJson)
        return CustomFormulaRecord(
            id = id,
            name = name,
            expression = expression,
            discipline = parsedDiscipline,
            category = parsedCategory,
            varLabels = labels,
            varUnits = units,
            updatedAtMs = updatedAtMs,
        )
    }

    private fun parseStringMapJson(rawJson: String): Map<String, String> = buildMap {
        runCatching {
            val obj = JSONObject(rawJson)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "").trim()
                if (v.isNotEmpty()) put(k, v)
            }
        }
    }

    private fun encodeStringMapJson(map: Map<String, String>): String {
        val obj = JSONObject()
        map.forEach { (k, v) ->
            val trimmed = v.trim()
            if (trimmed.isNotEmpty()) obj.put(k, trimmed)
        }
        return obj.toString()
    }

    private fun CustomFormulaRecord.toEntity(): CustomFormulaEntity {
        return CustomFormulaEntity(
            id = id,
            name = name.trim(),
            expression = expression.trim(),
            discipline = discipline.name,
            categoryName = category?.name,
            varLabelsJson = encodeStringMapJson(varLabels),
            varUnitsJson = encodeStringMapJson(varUnits),
            updatedAtMs = updatedAtMs,
        )
    }
}

class InMemorySessionPersistenceRepository : SessionPersistenceRepository {
    private val history = mutableListOf<HistoryRecord>()
    private val customFormulas = mutableListOf<CustomFormulaRecord>()
    private var snapshotJson: String? = null
    private var plottedFunctions: List<String> = emptyList()
    private var statRows: List<Pair<String, String>> = emptyList()
    private var nextId = 1L

    override suspend fun restoreIntoEngine(engine: CalcEngineGateway): RestoredSessionState {
        snapshotJson?.let { engine.importSessionJson(it) }
        return RestoredSessionState(
            angleUnit = engine.getAngleMode(),
            history = history.toList(),
            variables = engine.listVariables(),
            functions = engine.listFunctions(),
            plottedFunctions = plottedFunctions,
            statRows = statRows,
        )
    }

    override suspend fun recordHistory(
        expression: String,
        resultDisplay: String,
    ): List<HistoryRecord> {
        val latest = history.maxByOrNull { it.timestampMs }
        if (latest != null &&
            latest.expression.trim() == expression.trim() &&
            latest.resultDisplay == resultDisplay
        ) {
            return history.toList()
        }
        val record = HistoryRecord(
            id = nextId++,
            expression = expression,
            resultDisplay = resultDisplay,
            timestampMs = System.currentTimeMillis(),
        )
        history.add(0, record)
        sortInPlace()
        if (history.size > 100) {
            history.removeAt(history.lastIndex)
        }
        return history.toList()
    }

    override suspend fun deleteHistoryItem(id: Long): List<HistoryRecord> {
        history.removeAll { it.id == id }
        return history.toList()
    }

    override suspend fun setHistoryItemPinned(id: Long, isPinned: Boolean): List<HistoryRecord> {
        val idx = history.indexOfFirst { it.id == id }
        if (idx >= 0) {
            history[idx] = history[idx].copy(isPinned = isPinned)
            sortInPlace()
        }
        return history.toList()
    }

    override suspend fun replaceHistory(records: List<HistoryRecord>): List<HistoryRecord> {
        history.clear()
        records.take(100).forEach { rec ->
            history.add(
                rec.copy(id = nextId++),
            )
        }
        sortInPlace()
        return history.toList()
    }

    private fun sortInPlace() {
        history.sortWith(
            compareByDescending<HistoryRecord> { it.isPinned }
                .thenByDescending { it.timestampMs }
                .thenByDescending { it.id },
        )
    }

    override suspend fun clearHistory() {
        history.removeAll { !it.isPinned }
    }

    override suspend fun persistEngineScope(engine: CalcEngineGateway) {
        snapshotJson = engine.exportSessionJson()
    }

    override suspend fun persistPlottedFunctions(functions: List<String>) {
        plottedFunctions = functions.toList()
    }

    override suspend fun persistStatRows(rows: List<Pair<String, String>>) {
        statRows = rows.toList()
    }

    override suspend fun getCustomFormulas(): List<CustomFormulaRecord> =
        customFormulas.sortedByDescending { it.updatedAtMs }

    override suspend fun upsertCustomFormula(record: CustomFormulaRecord): List<CustomFormulaRecord> {
        val stamped = record.copy(updatedAtMs = System.currentTimeMillis())
        customFormulas.removeAll { it.id == stamped.id }
        customFormulas.add(0, stamped)
        return getCustomFormulas()
    }

    override suspend fun deleteCustomFormula(id: String): List<CustomFormulaRecord> {
        customFormulas.removeAll { it.id == id }
        return getCustomFormulas()
    }
}
