package com.by.syncope28.arnotes.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.by.syncope28.arnotes.data.remote.NetworkProblem
import kotlinx.coroutines.flow.Flow

internal enum class SceneSyncPhase { WAITING, RUNNING, SUCCEEDED, FAILED, CANCELLED }

@Entity(tableName = "scene_sync_runs")
internal data class SceneSyncRun(
    @PrimaryKey val ownerId: String,
    val workId: String,
    val phase: SceneSyncPhase,
    val loadedScenes: Int = 0,
    val problem: NetworkProblem? = null,
    val retryAtMillis: Long = 0
)

@Dao
internal interface SceneSyncDao {
    @Query("SELECT * FROM scene_sync_runs WHERE ownerId = :ownerId")
    fun observe(ownerId: String): Flow<SceneSyncRun?>

    @Query("SELECT * FROM scene_sync_runs WHERE ownerId = :ownerId")
    suspend fun get(ownerId: String): SceneSyncRun?

    @Upsert
    suspend fun save(run: SceneSyncRun)
}

internal val SCENE_MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        createSceneSyncTable(db::execSQL)
    }
}

internal fun createSceneSyncTable(execSql: (String) -> Unit) {
    execSql("""
        CREATE TABLE scene_sync_runs (
            ownerId TEXT NOT NULL PRIMARY KEY,
            workId TEXT NOT NULL,
            phase TEXT NOT NULL,
            loadedScenes INTEGER NOT NULL,
            problem TEXT,
            retryAtMillis INTEGER NOT NULL
        )
    """.trimIndent())
}
