package com.geekulator.app.data.local.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(tableName = "calculation_history")
data class CalculationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val expression: String,
    val resultDisplay: String,
    val timestampMs: Long,
)

@Entity(tableName = "saved_variables")
data class SavedVariableEntity(
    @PrimaryKey val name: String,
    val displayValue: String,
    val updatedAtMs: Long,
)

@Entity(tableName = "saved_functions")
data class SavedFunctionEntity(
    @PrimaryKey val name: String,
    val paramsCsv: String,
    val body: String,
    val updatedAtMs: Long,
)

@Entity(tableName = "session_snapshot")
data class SessionSnapshotEntity(
    @PrimaryKey val id: Int = 1,
    val jsonPayload: String,
    val updatedAtMs: Long,
)

@Dao
interface CalculationHistoryDao {
    @Query("SELECT * FROM calculation_history ORDER BY timestampMs DESC, id DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 100): List<CalculationHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: CalculationHistoryEntity): Long

    @Query("DELETE FROM calculation_history")
    suspend fun clearAll()
}

@Dao
interface SessionScopeDao {
    @Query("SELECT * FROM saved_variables ORDER BY name ASC")
    suspend fun getAllVariables(): List<SavedVariableEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVariables(variables: List<SavedVariableEntity>)

    @Query("DELETE FROM saved_variables")
    suspend fun clearVariables()

    @Query("SELECT * FROM saved_functions ORDER BY name ASC")
    suspend fun getAllFunctions(): List<SavedFunctionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFunctions(functions: List<SavedFunctionEntity>)

    @Query("DELETE FROM saved_functions")
    suspend fun clearFunctions()

    @Query("SELECT * FROM session_snapshot WHERE id = 1 LIMIT 1")
    suspend fun getSnapshot(): SessionSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshot(snapshot: SessionSnapshotEntity)
}

@Database(
    entities = [
        CalculationHistoryEntity::class,
        SavedVariableEntity::class,
        SavedFunctionEntity::class,
        SessionSnapshotEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class GeekulatorDatabase : RoomDatabase() {
    abstract fun calculationHistoryDao(): CalculationHistoryDao
    abstract fun sessionScopeDao(): SessionScopeDao

    companion object {
        @Volatile
        private var instance: GeekulatorDatabase? = null

        fun getInstance(context: Context): GeekulatorDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    GeekulatorDatabase::class.java,
                    "geekulator.db",
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
