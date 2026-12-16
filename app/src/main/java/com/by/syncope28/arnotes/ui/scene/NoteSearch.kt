package com.by.syncope28.arnotes.ui.scene

import android.util.Log
import com.by.syncope28.arnotes.model.Note
import com.by.syncope28.arnotes.SceneKeys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.withContext

internal suspend fun searchNotes(notes: List<Note>, query: String, alphabetical: Boolean): List<Note> =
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

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
internal fun observeNoteSearch(
    query: StateFlow<String>,
    alphabetical: StateFlow<Boolean>,
    sceneResult: Flow<SceneResult>,
    search: suspend (List<Note>, String, Boolean) -> List<Note>
): Flow<SceneResult> {
    val debouncedQuery = query
        .map { it.trim() }
        .debounce { if (it.isEmpty()) 0L else 300L }
        .distinctUntilChanged()

    return combine(debouncedQuery, alphabetical, sceneResult, ::Triple)
        .flatMapLatest { (text, sort, result) ->
            flow {
                if (result is SceneResult.Content) {
                    if (text.isEmpty() && !sort) {
                        emit(result)
                    } else {
                        val matches = search(result.notes, text, sort)
                        emit(if (matches.isEmpty()) SceneResult.EmptySearch else SceneResult.Content(matches))
                    }
                } else {
                    emit(result)
                }
            }.catch { error ->
                if (error is CancellationException || error !is Exception) throw error
                emit(SceneResult.SearchError)
            }.onCompletion { cause ->
                if (cause is CancellationException) {
                    Log.d(SceneKeys.LOG_SEARCH_TAG, SceneKeys.LOG_NOTE_SEARCH_CANCELLED)
                }
            }
        }
}
