package com.by.syncope28.arnotes

import com.by.syncope28.arnotes.data.local.migrateSceneListSync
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
                createVersion2(sql)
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
    fun cacheBecomesStaleAfter15Minutes() {
        val syncedAt = 1000L
        val expiry = syncedAt + 15 * 60 * 1000L
        assertFalse(cacheIsStale(syncedAt, expiry - 1))
        assertTrue(cacheIsStale(syncedAt, expiry))
    }

    private fun createVersion2(sql: Statement) {
        val schema = checkNotNull(javaClass.getResourceAsStream("/${SceneDatabase::class.java.name}/2.json"))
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
