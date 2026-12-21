package com.by.syncope28.arnotes.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.migration.Migration
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteDatabase
import com.by.syncope28.arnotes.data.repository.sceneKey
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "scenes", indices = [Index("ownerId")])
internal data class SceneEntity(
    @PrimaryKey val key: String,
    val ownerId: String,
    val sceneId: String,
    val name: String,
    val searchName: String,
    val version: String?,
    val syncedAt: Long? = null
)

@Entity(
    tableName = "notes",
    primaryKeys = ["sceneKey", "id"],
    foreignKeys = [ForeignKey(
        entity = SceneEntity::class,
        parentColumns = ["key"],
        childColumns = ["sceneKey"],
        onDelete = ForeignKey.CASCADE
    )]
)
internal data class NoteEntity(val sceneKey: String, val id: String, val text: String, val position: Int)

@Entity(tableName = "scene_list_sync")
internal data class SceneListSync(
    @PrimaryKey val ownerId: String,
    val syncedAt: Long
)

internal data class SceneWithNotes(
    @Embedded val scene: SceneEntity,
    @Relation(parentColumn = "key", entityColumn = "sceneKey") val notes: List<NoteEntity>
)

internal data class SceneListWithSync(
    val ownerId: String,
    val syncedAt: Long?,
    @Relation(parentColumn = "ownerId", entityColumn = "ownerId") val scenes: List<SceneEntity>
)

@Dao
internal interface SceneDao {
    @Transaction
    @Query("""
        SELECT :ownerId AS ownerId, (
            SELECT syncedAt FROM scene_list_sync WHERE ownerId = :ownerId
        ) AS syncedAt
    """)
    fun observeList(ownerId: String): Flow<SceneListWithSync>

    @Transaction
    @Query("SELECT * FROM scenes WHERE `key` = :key")
    fun observeScene(key: String): Flow<SceneWithNotes?>

    @Query("SELECT EXISTS(SELECT 1 FROM scenes WHERE `key` = :key)")
    suspend fun hasScene(key: String): Boolean

    @Query("SELECT `key` FROM scenes WHERE ownerId = :ownerId")
    suspend fun sceneKeys(ownerId: String): List<String>

    @Query("DELETE FROM scenes WHERE `key` = :key")
    suspend fun deleteScene(key: String)

    @Upsert
    suspend fun upsertScene(scene: SceneEntity)

    @Query("DELETE FROM notes WHERE sceneKey = :key")
    suspend fun deleteNotes(key: String)

    @Insert
    suspend fun insertNotes(notes: List<NoteEntity>)

    @Upsert
    suspend fun saveListSync(sync: SceneListSync)

    @Transaction
    suspend fun saveScene(entry: SceneWithNotes) {
        upsertScene(entry.scene)
        deleteNotes(entry.scene.key)
        insertNotes(entry.notes)
    }

    @Transaction
    suspend fun saveList(sync: SceneListSync, entries: List<SceneWithNotes>) {
        val loadedKeys = entries.mapTo(mutableSetOf()) { it.scene.key }
        for (key in sceneKeys(sync.ownerId)) {
            if (key !in loadedKeys) deleteScene(key)
        }
        for (entry in entries) saveScene(entry)
        saveListSync(sync)
    }
}

internal val SCENE_MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        migrateSceneListSync(db::execSQL)
    }
}

internal fun migrateSceneListSync(execSql: (String) -> Unit) {
    execSql("""
        CREATE TABLE scene_list_sync_new (
            ownerId TEXT NOT NULL,
            syncedAt INTEGER NOT NULL,
            PRIMARY KEY(ownerId)
        )
    """.trimIndent())
    execSql("""
        INSERT INTO scene_list_sync_new (ownerId, syncedAt)
        SELECT ownerId, syncedAt FROM scene_list_sync
    """.trimIndent())
    execSql("DROP TABLE scene_list_sync")
    execSql("ALTER TABLE scene_list_sync_new RENAME TO scene_list_sync")
}

@Database(entities = [SceneEntity::class, NoteEntity::class, SceneListSync::class, SceneSyncRun::class], version = 4)
internal abstract class SceneDatabase : RoomDatabase() {
    abstract fun sceneDao(): SceneDao
    abstract fun sceneSyncDao(): SceneSyncDao

    companion object {
        private var database: SceneDatabase? = null

        @Synchronized
        fun get(context: Context): SceneDatabase = database ?: Room.databaseBuilder(
            context.applicationContext, SceneDatabase::class.java, "scenes.db"
        ).addMigrations(SCENE_MIGRATION_2_3, SCENE_MIGRATION_3_4).build().also { database = it }
    }
}
