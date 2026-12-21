package com.by.syncope28.arnotes.data.repository

import com.by.syncope28.arnotes.data.local.SceneLocalSource
import com.by.syncope28.arnotes.data.remote.CloudScene
import com.by.syncope28.arnotes.data.remote.FirestoreScenes
import com.by.syncope28.arnotes.data.remote.SceneCursor
import com.by.syncope28.arnotes.model.Note
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class OfflineSceneRepository @Inject constructor(
    private val local: SceneLocalSource,
    private val remote: FirestoreScenes
) : SceneRepository {
    private val updates = Mutex()

    override fun observeList(ownerId: String): Flow<CachedSceneList> = local.observeList(ownerId)

    override fun observeScene(ownerId: String, id: String): Flow<CachedScene?> =
        local.observeScene(ownerId, id)

    override suspend fun refreshList(
        ownerId: String, refreshToken: Boolean, onProgress: suspend (Int) -> Unit
    ) = updates.withLock {
        val loaded = mutableListOf<CloudScene>()
        var cursor: SceneCursor? = null
        do {
            val page = remote.loadScenePage("", true, cursor, refreshToken && cursor == null, ownerId)
            loaded.addAll(page.detailedScenes)
            onProgress(loaded.size)
            cursor = page.next
        } while (cursor != null)

        local.saveList(ownerId, loaded)
    }

    override suspend fun refreshScene(
        ownerId: String, id: String, newName: String?, refreshToken: Boolean
    ) = updates.withLock {
        val scene = if (newName == null) remote.get(id, refreshToken, ownerId)
        else remote.create(id, newName, refreshToken, ownerId)
        local.saveRemoteScene(ownerId, scene)
    }

    override suspend fun importLocalScene(id: String, newName: String?): Boolean = updates.withLock {
        local.importScene(id, newName)
    }

    override suspend fun saveNotes(ownerId: String, scene: CachedScene, notes: List<Note>) = updates.withLock {
        if (ownerId.isEmpty()) {
            local.saveScene(scene.summary, notes)
        } else {
            val version = checkNotNull(scene.version)
            val updated = remote.saveNotes(CloudScene(scene.summary, scene.notes, version), notes, ownerId)
            local.saveRemoteScene(ownerId, updated)
        }
    }
}
