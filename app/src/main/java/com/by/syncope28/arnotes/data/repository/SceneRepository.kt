package com.by.syncope28.arnotes.data.repository

import com.by.syncope28.arnotes.data.local.LegacyScenes
import com.by.syncope28.arnotes.data.local.SceneDao
import com.by.syncope28.arnotes.data.local.SceneListSync
import com.by.syncope28.arnotes.data.remote.CloudScene
import com.by.syncope28.arnotes.data.remote.FirestoreScenes
import com.by.syncope28.arnotes.data.remote.SceneCursor
import com.by.syncope28.arnotes.model.Note
import com.by.syncope28.arnotes.model.SceneSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class SceneRepository(
    private val local: SceneDao,
    private val remote: FirestoreScenes,
    private val legacy: LegacyScenes
) {
    private val updates = Mutex()
    private val mapper = SceneMapper()

    fun observeList(ownerId: String): Flow<CachedSceneList> =
        local.observeList(ownerId).map(mapper::toCachedList)

    fun observeScene(ownerId: String, id: String): Flow<CachedScene?> =
        local.observeScene(sceneKey(ownerId, id)).map { cached ->
            cached?.takeIf { ownerId.isEmpty() || it.scene.version != null }
                ?.let(mapper::toCachedScene)
        }

    suspend fun refreshList(
        ownerId: String, refreshToken: Boolean = false, onProgress: suspend (Int) -> Unit
    ) = updates.withLock {
        val loaded = mutableListOf<CloudScene>()
        var cursor: SceneCursor? = null
        do {
            val page = remote.loadScenePage("", true, cursor, refreshToken && cursor == null, ownerId)
            loaded.addAll(page.detailedScenes)
            onProgress(loaded.size)
            cursor = page.next
        } while (cursor != null)

        val syncedAt = System.currentTimeMillis()
        val entries = loaded.distinctBy { it.summary.id }.map {
            mapper.toEntry(ownerId, it.summary, it.notes, it.version, syncedAt)
        }
        local.saveList(SceneListSync(ownerId, syncedAt), entries)
    }

    suspend fun refreshScene(
        ownerId: String, id: String, newName: String?, refreshToken: Boolean
    ) = updates.withLock {
        val scene = if (newName == null) remote.get(id, refreshToken, ownerId)
        else remote.create(id, newName, refreshToken, ownerId)
        local.saveScene(
            mapper.toEntry(ownerId, scene.summary, scene.notes, scene.version, System.currentTimeMillis())
        )
    }

    suspend fun importLocalScene(id: String, newName: String?): Boolean = updates.withLock {
        if (local.hasScene(sceneKey("", id))) return@withLock true
        val old = legacy.load(id)
        val name = newName ?: old?.first ?: return@withLock false
        local.saveScene(mapper.toEntry("", SceneSummary(id, name), old?.second.orEmpty()))
        true
    }

    suspend fun saveNotes(ownerId: String, scene: CachedScene, notes: List<Note>) = updates.withLock {
        if (ownerId.isEmpty()) {
            local.saveScene(mapper.toEntry(ownerId, scene.summary, notes))
        } else {
            val version = checkNotNull(scene.version)
            val updated = remote.saveNotes(CloudScene(scene.summary, scene.notes, version), notes, ownerId)
            local.saveScene(
                mapper.toEntry(ownerId, updated.summary, updated.notes, updated.version, System.currentTimeMillis())
            )
        }
    }
}
