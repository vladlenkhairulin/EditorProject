package com.by.syncope28.arnotes

import com.by.syncope28.arnotes.data.local.migrateSceneListSync
import com.by.syncope28.arnotes.data.local.createSceneSyncTable
import com.by.syncope28.arnotes.data.local.SceneDatabase
import com.by.syncope28.arnotes.data.repository.cacheIsStale
import com.by.syncope28.arnotes.data.repository.sceneKey
import java.sql.DriverManager
import java.sql.Statement
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneDatabaseTest {
    @Test
    fun migration2To3PreservesData() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.createStatement().use { sql ->
                sql.execute("PRAGMA foreign_keys = ON")
                createTables(sql, version = 2)
                sql.execute("INSERT INTO scenes VALUES ('user/kitchen', 'user', 'kitchen', 'Кухня', 'кухня', 'v1', 1000)")
                sql.execute("INSERT INTO notes VALUES ('user/kitchen', 'tea', 'Купить чай', 0)")
                sql.execute("INSERT INTO scene_list_sync (ownerId, syncedAt, ascending) VALUES ('user', 2000, 1)")

                db.autoCommit = false
                migrateSceneListSync { sql.execute(it) }
                db.commit()

                sql.executeQuery("""
                    SELECT s.name, n.text, s.syncedAt, sync.syncedAt
                    FROM scenes s
                    JOIN notes n ON n.sceneKey = s.`key`
                    JOIN scene_list_sync sync ON sync.ownerId = s.ownerId
                """.trimIndent()).use { saved ->
                    assertTrue(saved.next())
                    assertEquals("Кухня", saved.getString(1))
                    assertEquals("Купить чай", saved.getString(2))
                    assertEquals(1000L, saved.getLong(3))
                    assertEquals(2000L, saved.getLong(4))
                }
                sql.executeQuery("SELECT * FROM scene_list_sync").use { sync ->
                    assertEquals(2, sync.metaData.columnCount)
                }
            }
        }
    }

    @Test
    fun migration3To4KeepsCachedScenesAndAddsSyncState() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.createStatement().use { sql ->
                createTables(sql, version = 3)
                sql.execute("INSERT INTO scenes VALUES ('user/kitchen', 'user', 'kitchen', 'Kitchen', 'kitchen', 'v1', 1000)")
                sql.execute("INSERT INTO scene_list_sync VALUES ('user', 1000)")
                createSceneSyncTable { sql.execute(it) }
                sql.execute("""
                    INSERT INTO scene_sync_runs (ownerId, workId, phase, loadedScenes, retryAtMillis)
                    VALUES ('user', 'task', 'RUNNING', 3, 0)
                """.trimIndent())
                sql.executeQuery("""
                    SELECT s.name, cache.syncedAt, run.workId, run.loadedScenes
                    FROM scenes s
                    JOIN scene_list_sync cache ON cache.ownerId = s.ownerId
                    JOIN scene_sync_runs run ON run.ownerId = s.ownerId
                """.trimIndent()).use { row ->
                    assertTrue(row.next())
                    assertEquals("Kitchen", row.getString(1))
                    assertEquals(1000L, row.getLong(2))
                    assertEquals("task", row.getString(3))
                    assertEquals(3, row.getInt(4))
                }
            }
        }
    }

    @Test
    fun cacheBecomesStaleAfter15Minutes() {
        val syncedAt = 1000L
        val expiry = syncedAt + 15 * 60 * 1000L
        assertFalse(cacheIsStale(syncedAt, expiry - 1))
        assertTrue(cacheIsStale(syncedAt, expiry))
    }

    private fun createTables(sql: Statement, version: Int) {
        val schema = checkNotNull(javaClass.getResourceAsStream("/${SceneDatabase::class.java.name}/$version.json"))
        val tables = schema.bufferedReader().use { reader ->
            Json.parseToJsonElement(reader.readText()).jsonObject.getValue("database")
                .jsonObject.getValue("entities").jsonArray
        }
        for (table in tables) {
            val entity = table.jsonObject
            val name = entity.getValue("tableName").jsonPrimitive.content
            val createSql = entity.getValue("createSql").jsonPrimitive.content
            sql.execute(createSql.replace("\${TABLE_NAME}", name))
        }
    }
}
