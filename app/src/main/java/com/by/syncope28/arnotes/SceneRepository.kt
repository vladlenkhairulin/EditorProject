package com.by.syncope28.arnotes

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class CachedSceneList(val scenes: List<SceneSummary>, val syncedAt: Long?)

internal data class CachedScene(
    val summary: SceneSummary,
    val notes: List<Note>,
    val version: String?,
    val syncedAt: Long?
)

internal class SceneRepository(
    private val local: SceneDao,
    private val remote: FirestoreScenes,
    private val legacy: LegacyScenes
) {
    private val updates = Mutex()

    fun observeList(ownerId: String): Flow<CachedSceneList> =
        local.observeList(ownerId).map { cached ->
            val scenes = cached.scenes
                .sortedWith(compareBy(SceneEntity::searchName, SceneEntity::sceneId))
                .map { SceneSummary(it.sceneId, it.name) }
            CachedSceneList(scenes, cached.syncedAt)
        }

    fun observeScene(ownerId: String, id: String): Flow<CachedScene?> =
        local.observeScene(sceneKey(ownerId, id)).map { cached ->
            cached?.takeIf { ownerId.isEmpty() || it.scene.version != null }?.let {
                CachedScene(
                    SceneSummary(it.scene.sceneId, it.scene.name),
                    it.notes.sortedBy(NoteEntity::position).map { note -> Note(note.id, note.text) },
                    it.scene.version,
                    it.scene.syncedAt
                )
            }
        }

    suspend fun refreshList(ownerId: String, refreshToken: Boolean = false) = updates.withLock {
        val loaded = mutableListOf<CloudScene>()
        var cursor: SceneCursor? = null
        do {
            val page = remote.loadScenePage("", true, cursor, refreshToken && cursor == null, ownerId)
            loaded.addAll(page.detailedScenes)
            cursor = page.next
        } while (cursor != null)

        val syncedAt = System.currentTimeMillis()
        val entries = loaded.distinctBy { it.summary.id }.map {
            it.summary.toEntry(ownerId, it.notes, it.version, syncedAt)
        }
        local.saveList(SceneListSync(ownerId, syncedAt), entries)
    }

    suspend fun refreshScene(
        ownerId: String, id: String, newName: String?, refreshToken: Boolean
    ) = updates.withLock {
        val scene = if (newName == null) remote.get(id, refreshToken, ownerId)
        else remote.create(id, newName, refreshToken, ownerId)
        local.saveScene(scene.summary.toEntry(ownerId, scene.notes, scene.version, System.currentTimeMillis()))
    }

    suspend fun importLocalScene(id: String, newName: String?): Boolean = updates.withLock {
        if (local.hasScene(sceneKey("", id))) return@withLock true
        val old = legacy.load(id)
        val name = newName ?: old?.first ?: return@withLock false
        local.saveScene(SceneSummary(id, name).toEntry("", old?.second.orEmpty()))
        true
    }

    suspend fun saveNotes(ownerId: String, scene: CachedScene, notes: List<Note>) = updates.withLock {
        if (ownerId.isEmpty()) {
            local.saveScene(scene.summary.toEntry(ownerId, notes))
        } else {
            val version = checkNotNull(scene.version)
            val updated = remote.saveNotes(CloudScene(scene.summary, scene.notes, version), notes, ownerId)
            local.saveScene(updated.summary.toEntry(ownerId, updated.notes, updated.version, System.currentTimeMillis()))
        }
    }

    private fun SceneSummary.toEntry(
        ownerId: String, notes: List<Note>, version: String? = null, syncedAt: Long? = null
    ): SceneWithNotes {
        val key = sceneKey(ownerId, id)
        val scene = SceneEntity(key, ownerId, id, name, name.lowercase(), version, syncedAt)
        return SceneWithNotes(scene, notes.mapIndexed { position, note ->
            NoteEntity(key, note.id, note.text, position)
        })
    }

    private fun sceneKey(ownerId: String, id: String) = "$ownerId/$id"

    companion object {
        suspend fun searchNotes(notes: List<Note>, query: String, alphabetical: Boolean): List<Note> =
            withContext(Dispatchers.Default) {
                val matching = notes.filter { note ->
                    ensureActive()
                    note.text.contains(query, ignoreCase = true)
                }
                if (alphabetical) {
                    matching.sortedWith { first, second ->
                        ensureActive()
                        String.CASE_INSENSITIVE_ORDER.compare(first.text, second.text)
                    }
                } else {
                    matching
                }
            }
    }
}

internal const val SCENE_CACHE_MAX_AGE = 15 * 60 * 1_000L

internal fun cacheIsStale(syncedAt: Long?, now: Long = System.currentTimeMillis()): Boolean =
    syncedAt == null || now < syncedAt || now - syncedAt >= SCENE_CACHE_MAX_AGE
