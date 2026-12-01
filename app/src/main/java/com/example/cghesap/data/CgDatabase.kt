package com.example.cghesap.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "history_entries")
data class HistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val appId: String,
    val expr: String,
    val resultText: String,
    val resultExact: String? = null,
    val ts: Long = System.currentTimeMillis(),
    val pinned: Boolean = false,
    val starred: Boolean = false
)

@Entity(tableName = "variables")
data class VariableEntity(
    @PrimaryKey val name: String,
    val type: String,
    val valueBlob: String,
    val locked: Boolean = false
)

@Entity(tableName = "list_data")
data class ListDataEntity(
    @PrimaryKey val listIndex: Int,
    val name: String,
    val csvValues: String
)

@Entity(tableName = "matrix_data")
data class MatrixDataEntity(
    @PrimaryKey val name: String,
    val rows: Int,
    val cols: Int,
    val csvData: String
)

@Entity(tableName = "program_files")
data class ProgramFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String, // "BASIC" or "PY"
    val content: String,
    val ts: Long = System.currentTimeMillis()
)

@Entity(tableName = "activity_files")
data class ActivityFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val ts: Long = System.currentTimeMillis()
)

@Entity(tableName = "sheet_files")
data class SheetFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val csvContent: String,
    val ts: Long = System.currentTimeMillis()
)

@Entity(tableName = "graph_states")
data class GraphStateEntity(
    @PrimaryKey val appId: String,
    val json: String,
    val ts: Long = System.currentTimeMillis()
)

@Entity(tableName = "long_jobs")
data class LongJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val paramsJson: String,
    val state: String, // "QUEUED", "RUNNING", "PAUSED", "COMPLETED", "CANCELLED", "FAILED"
    val progress: Float = 0f,
    val checkpointBlob: String = "",
    val startedTs: Long = System.currentTimeMillis(),
    val updatedTs: Long = System.currentTimeMillis(),
    val resultText: String = ""
)

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history_entries ORDER BY pinned DESC, ts DESC LIMIT 200")
    fun observeAll(): Flow<List<HistoryEntry>>

    @Query("SELECT * FROM history_entries WHERE expr LIKE '%' || :q || '%' OR resultText LIKE '%' || :q || '%' ORDER BY ts DESC")
    suspend fun search(q: String): List<HistoryEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntry): Long

    @Query("DELETE FROM history_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history_entries")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM history_entries")
    suspend fun count(): Int
}

@Dao
interface StorageDao {
    @Query("SELECT * FROM variables ORDER BY name ASC")
    fun observeVariables(): Flow<List<VariableEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVariable(v: VariableEntity)

    @Query("DELETE FROM variables")
    suspend fun clearVariables()

    @Query("SELECT * FROM program_files ORDER BY ts DESC")
    fun observePrograms(): Flow<List<ProgramFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgram(p: ProgramFileEntity): Long

    @Query("DELETE FROM program_files WHERE id = :id")
    suspend fun deleteProgram(id: Long)

    @Query("SELECT * FROM activity_files ORDER BY ts DESC")
    fun observeActivities(): Flow<List<ActivityFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActivity(a: ActivityFileEntity): Long

    @Query("SELECT * FROM long_jobs ORDER BY updatedTs DESC")
    fun observeLongJobs(): Flow<List<LongJobEntity>>

    @Query("SELECT * FROM long_jobs WHERE id = :id")
    suspend fun getLongJob(id: Long): LongJobEntity?

    @Query("SELECT * FROM long_jobs WHERE state IN ('RUNNING', 'PAUSED', 'QUEUED') ORDER BY updatedTs DESC LIMIT 1")
    suspend fun getResumableJob(): LongJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLongJob(job: LongJobEntity): Long

    @Query("DELETE FROM long_jobs WHERE id = :id")
    suspend fun deleteLongJob(id: Long)
}

@Database(
    entities = [
        HistoryEntry::class,
        VariableEntity::class,
        ListDataEntity::class,
        MatrixDataEntity::class,
        ProgramFileEntity::class,
        ActivityFileEntity::class,
        SheetFileEntity::class,
        GraphStateEntity::class,
        LongJobEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class CgDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun storageDao(): StorageDao

    companion object {
        @Volatile private var INSTANCE: CgDatabase? = null

        fun getInstance(context: Context): CgDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                CgDatabase::class.java,
                "cg_hesap.db"
            ).build().also { INSTANCE = it }
        }
    }
}

class CgRepository(private val db: CgDatabase) {
    val history: Flow<List<HistoryEntry>> = db.historyDao().observeAll()
    val variables: Flow<List<VariableEntity>> = db.storageDao().observeVariables()
    val programs: Flow<List<ProgramFileEntity>> = db.storageDao().observePrograms()
    val activities: Flow<List<ActivityFileEntity>> = db.storageDao().observeActivities()
    val longJobs: Flow<List<LongJobEntity>> = db.storageDao().observeLongJobs()

    suspend fun addHistory(appId: String, expr: String, result: String, exact: String? = null) {
        db.historyDao().insert(HistoryEntry(appId = appId, expr = expr, resultText = result, resultExact = exact))
    }

    suspend fun searchHistory(query: String): List<HistoryEntry> = db.historyDao().search(query)
    suspend fun clearHistory() = db.historyDao().clearAll()
    suspend fun historyCount(): Int = db.historyDao().count()

    suspend fun saveVariable(name: String, type: String, blob: String, locked: Boolean = false) {
        db.storageDao().upsertVariable(VariableEntity(name, type, blob, locked))
    }

    suspend fun clearAllMemory() {
        db.historyDao().clearAll()
        db.storageDao().clearVariables()
    }

    suspend fun saveProgram(name: String, kind: String, content: String, id: Long = 0): Long =
        db.storageDao().upsertProgram(ProgramFileEntity(id = id, name = name, kind = kind, content = content))

    suspend fun saveActivity(title: String, content: String, id: Long = 0): Long =
        db.storageDao().upsertActivity(ActivityFileEntity(id = id, title = title, content = content))

    suspend fun upsertLongJob(job: LongJobEntity): Long = db.storageDao().upsertLongJob(job)
    suspend fun getLongJob(id: Long): LongJobEntity? = db.storageDao().getLongJob(id)
    suspend fun getResumableJob(): LongJobEntity? = db.storageDao().getResumableJob()

    /** Exports database snapshot as .cgbackup JSON string */
    suspend fun exportBackupJson(): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        val histArr = JSONArray()
        for (h in db.historyDao().search("")) {
            histArr.put(JSONObject().apply {
                put("appId", h.appId); put("expr", h.expr); put("resultText", h.resultText)
                put("resultExact", h.resultExact ?: ""); put("ts", h.ts)
            })
        }
        root.put("history", histArr)
        val progArr = JSONArray()
        for (p in db.storageDao().observePrograms().firstOrNull().orEmpty()) {
            progArr.put(JSONObject().apply {
                put("name", p.name); put("kind", p.kind); put("content", p.content); put("ts", p.ts)
            })
        }
        root.put("programs", progArr)
        return root.toString(2)
    }

    suspend fun importBackupJson(json: String): Int {
        val root = JSONObject(json)
        var imported = 0
        val histArr = root.optJSONArray("history")
        if (histArr != null) {
            for (i in 0 until histArr.length()) {
                val o = histArr.getJSONObject(i)
                db.historyDao().insert(
                    HistoryEntry(
                        appId = o.optString("appId", "RUN"),
                        expr = o.optString("expr", ""),
                        resultText = o.optString("resultText", ""),
                        resultExact = o.optString("resultExact", "").ifEmpty { null },
                        ts = o.optLong("ts", System.currentTimeMillis())
                    )
                )
                imported++
            }
        }
        val progArr = root.optJSONArray("programs")
        if (progArr != null) {
            for (i in 0 until progArr.length()) {
                val o = progArr.getJSONObject(i)
                db.storageDao().upsertProgram(
                    ProgramFileEntity(
                        name = o.optString("name", "PROG"),
                        kind = o.optString("kind", "BASIC"),
                        content = o.optString("content", ""),
                        ts = o.optLong("ts", System.currentTimeMillis())
                    )
                )
                imported++
            }
        }
        return imported
    }
}
