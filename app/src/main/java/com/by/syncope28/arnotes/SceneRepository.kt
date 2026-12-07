package com.by.syncope28.arnotes

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.UUID

internal class SceneRepository(private val context: Context) {
    suspend fun loadScene(sceneId: String, newSceneName: String?): Pair<String?, List<Note>> =
        coroutineScope {
            val name = async(Dispatchers.IO) {
                val names = context.getSharedPreferences(SceneKeys.PREF_SCENE_NAMES, Context.MODE_PRIVATE)
                if (newSceneName != null) {
                    names.edit { putString(sceneId, newSceneName) }
                }
                newSceneName ?: names.getString(sceneId, null)
                    ?: noteStorage(sceneId).getString(SceneKeys.PREF_SCENE_NAME, null)
            }
            val notes = async(Dispatchers.IO) { readNotes(sceneId) }
            name.await() to notes.await()
        }

    private fun readNotes(sceneId: String): List<Note> {
        val storage = noteStorage(sceneId)
        val savedIds = storage.getString(SceneKeys.PREF_NOTE_IDS, null)
        if (savedIds == null) {
            val legacyNotes = storage.getStringSet(SceneKeys.PREF_NOTES, emptySet()).orEmpty()
            val notes = legacyNotes.map { Note(UUID.randomUUID().toString(), it) }
            if (notes.isNotEmpty()) {
                saveNotes(sceneId, notes)
            }
            return notes
        }

        return savedIds.split(",").filter { it.isNotEmpty() }.map { id ->
            val text = checkNotNull(storage.getString("${SceneKeys.PREF_NOTE_TEXT_PREFIX}$id", null))
            Note(id, text)
        }
    }

    fun saveNotes(sceneId: String, notes: List<Note>) {
        val storage = noteStorage(sceneId)
        val oldIds = storage.getString(SceneKeys.PREF_NOTE_IDS, "").orEmpty()
            .split(",")
            .filter { it.isNotEmpty() }
        val newIds = notes.map { it.id }

        storage.edit {
            putString(SceneKeys.PREF_NOTE_IDS, newIds.joinToString(","))
            for (note in notes) {
                putString("${SceneKeys.PREF_NOTE_TEXT_PREFIX}${note.id}", note.text)
            }
            for (id in oldIds) {
                if (id !in newIds) {
                    remove("${SceneKeys.PREF_NOTE_TEXT_PREFIX}$id")
                }
            }
        }
    }

    private fun noteStorage(sceneId: String) = context.getSharedPreferences(
        "${SceneKeys.PREF_SCENE_PREFIX}$sceneId", Context.MODE_PRIVATE
    )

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
