package com.by.syncope28.arnotes.data.local

import android.content.Context
import com.by.syncope28.arnotes.model.Note
import com.by.syncope28.arnotes.SceneKeys
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class LegacyScenes @Inject constructor(@param:ApplicationContext private val context: Context) {
    suspend fun load(sceneId: String): Pair<String, List<Note>>? = withContext(Dispatchers.IO) {
        val storage = context.getSharedPreferences(
            SceneKeys.PREF_SCENE_PREFIX + sceneId, Context.MODE_PRIVATE
        )
        val names = context.getSharedPreferences(SceneKeys.PREF_SCENE_NAMES, Context.MODE_PRIVATE)
        val name = names.getString(sceneId, null)
            ?: storage.getString(SceneKeys.PREF_SCENE_NAME, null)
            ?: return@withContext null
        val ids = storage.getString(SceneKeys.PREF_NOTE_IDS, null)
        val notes = if (ids == null) {
            storage.getStringSet(SceneKeys.PREF_NOTES, emptySet()).orEmpty()
                .map { Note(UUID.randomUUID().toString(), it) }
        } else {
            ids.split(",").filter { it.isNotEmpty() }.mapNotNull { id ->
                storage.getString(SceneKeys.PREF_NOTE_TEXT_PREFIX + id, null)?.let { Note(id, it) }
            }
        }
        name to notes
    }
}
