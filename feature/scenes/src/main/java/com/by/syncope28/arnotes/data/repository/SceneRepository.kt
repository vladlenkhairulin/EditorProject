package com.by.syncope28.arnotes.data.repository

import com.by.syncope28.arnotes.model.Note
import kotlinx.coroutines.flow.Flow

internal interface SceneRepository {
    fun observeList(ownerId: String): Flow<CachedSceneList>
    fun observeScene(ownerId: String, id: String): Flow<CachedScene?>
    suspend fun refreshList(ownerId: String, refreshToken: Boolean, onProgress: suspend (Int) -> Unit)
    suspend fun refreshScene(ownerId: String, id: String, newName: String?, refreshToken: Boolean)
    suspend fun importLocalScene(id: String, newName: String?): Boolean
    suspend fun saveNotes(ownerId: String, scene: CachedScene, notes: List<Note>)
}
