package com.by.syncope28.arnotes.data.repository

import com.by.syncope28.arnotes.data.local.NoteEntity
import com.by.syncope28.arnotes.data.local.SceneEntity
import com.by.syncope28.arnotes.data.local.SceneListWithSync
import com.by.syncope28.arnotes.data.local.SceneWithNotes
import com.by.syncope28.arnotes.model.Note
import com.by.syncope28.arnotes.model.SceneSummary
import javax.inject.Inject

internal class SceneMapper @Inject constructor() {
    fun toCachedList(cached: SceneListWithSync): CachedSceneList {
        val scenes = cached.scenes
            .sortedWith(compareBy(SceneEntity::searchName, SceneEntity::sceneId))
            .map { SceneSummary(it.sceneId, it.name) }
        return CachedSceneList(scenes, cached.syncedAt)
    }

    fun toCachedScene(cached: SceneWithNotes): CachedScene = CachedScene(
        summary = SceneSummary(cached.scene.sceneId, cached.scene.name),
        notes = cached.notes.sortedBy(NoteEntity::position).map { Note(it.id, it.text) },
        version = cached.scene.version,
        syncedAt = cached.scene.syncedAt
    )

    fun toEntry(
        ownerId: String,
        summary: SceneSummary,
        notes: List<Note>,
        version: String? = null,
        syncedAt: Long? = null
    ): SceneWithNotes {
        val key = sceneKey(ownerId, summary.id)
        val scene = SceneEntity(
            key, ownerId, summary.id, summary.name, summary.name.lowercase(), version, syncedAt
        )
        val entries = notes.mapIndexed { position, note ->
            NoteEntity(key, note.id, note.text, position)
        }
        return SceneWithNotes(scene, entries)
    }
}

internal fun sceneKey(ownerId: String, id: String) = "$ownerId/$id"
