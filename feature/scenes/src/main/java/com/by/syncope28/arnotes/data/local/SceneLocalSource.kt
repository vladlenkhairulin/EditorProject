package com.by.syncope28.arnotes.data.local

import android.database.sqlite.SQLiteException
import com.by.syncope28.arnotes.data.remote.CloudScene
import com.by.syncope28.arnotes.data.remote.NetworkProblem
import com.by.syncope28.arnotes.data.remote.SceneNetworkException
import com.by.syncope28.arnotes.data.repository.SceneMapper
import com.by.syncope28.arnotes.data.repository.sceneKey
import com.by.syncope28.arnotes.model.Note
import com.by.syncope28.arnotes.model.SceneSummary
import javax.inject.Inject
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

internal class SceneLocalSource @Inject constructor(
    private val dao: SceneDao,
    private val legacy: LegacyScenes,
    private val mapper: SceneMapper
) {
    fun observeList(ownerId: String) = dao.observeList(ownerId).map(mapper::toCachedList).catch { error ->
        if (error is SQLiteException) throw SceneNetworkException(NetworkProblem.OTHER)
        throw error
    }

    fun observeScene(ownerId: String, id: String) = dao.observeScene(sceneKey(ownerId, id)).map { cached ->
        cached?.takeIf { ownerId.isEmpty() || it.scene.version != null }?.let(mapper::toCachedScene)
    }

    suspend fun saveList(ownerId: String, scenes: List<CloudScene>) {
        val syncedAt = System.currentTimeMillis()
        val entries = scenes.distinctBy { it.summary.id }.map {
            mapper.toEntry(ownerId, it.summary, it.notes, it.version, syncedAt)
        }
        dao.saveList(SceneListSync(ownerId, syncedAt), entries)
    }

    suspend fun saveRemoteScene(ownerId: String, scene: CloudScene) {
        dao.saveScene(mapper.toEntry(ownerId, scene.summary, scene.notes, scene.version, System.currentTimeMillis()))
    }

    suspend fun saveScene(summary: SceneSummary, notes: List<Note>) {
        dao.saveScene(mapper.toEntry("", summary, notes))
    }

    suspend fun importScene(id: String, newName: String?): Boolean {
        if (dao.hasScene(sceneKey("", id))) return true
        val old = legacy.load(id)
        val name = newName ?: old?.first ?: return false
        saveScene(SceneSummary(id, name), old?.second.orEmpty())
        return true
    }
}
