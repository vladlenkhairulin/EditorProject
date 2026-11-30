package com.by.syncope28.arnotes

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class SceneViewModel(
    private val savedStateHandle : SavedStateHandle
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        SceneUiState(
            draft = savedStateHandle[SceneKeys.DRAFT_KEY] ?: ""
        )
    )
    val uiState : StateFlow<SceneUiState> = _uiState.asStateFlow()
    private var sceneLoad: Job? = null
    private val _query = MutableStateFlow("")
    val query = _query.asStateFlow()
    private val _alphabetical = MutableStateFlow(false)
    val alphabetical = _alphabetical.asStateFlow()

    val searchResult = observeNoteSearch(
        query, alphabetical, uiState.map { it.result }.distinctUntilChanged(),
        SceneRepository.Companion::searchNotes
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SceneResult.Loading)

    fun changeQuery(value: String) {
        _query.value = value
    }

    fun changeSort(alphabetical: Boolean) {
        _alphabetical.value = alphabetical
    }

    internal fun loadScene(
        repository: SceneRepository,
        sceneId: String?,
        newSceneName: String?,
        missingMessage: String,
        loadError: String
    ) {
        if (sceneLoad != null) return
        sceneLoad = viewModelScope.launch {
            if (sceneId == null) {
                _uiState.update { it.copy(result = SceneResult.Error(missingMessage)) }
                return@launch
            }
            val scene = try {
                repository.loadScene(sceneId, newSceneName)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(SceneKeys.LOG_TAG, SceneKeys.LOG_LOAD_SCENE, error)
                _uiState.update { it.copy(result = SceneResult.Error(loadError)) }
                return@launch
            }
            val (name, notes) = scene
            _uiState.update {
                it.copy(
                    sceneName = name.orEmpty(),
                    result = when {
                        name == null -> SceneResult.Error(missingMessage)
                        notes.isEmpty() -> SceneResult.Empty
                        else -> SceneResult.Content(notes)
                    }
                )
            }
        }
    }

    fun changeDraft(value: String) {
        savedStateHandle[SceneKeys.DRAFT_KEY] = value
        _uiState.update {
            it.copy(draft = value)
        }
    }

    fun currentNotes() : List<Note> {
        val result = _uiState.value.result
        return when (result) {
            is SceneResult.Content -> result.notes
            else -> emptyList()
        }
    }

    fun addNote() {
        val draft = _uiState.value.draft
        if (draft.isBlank()) {
            return
        }
        val note = Note(UUID.randomUUID().toString(), draft)
        val notes = currentNotes() + note
        _uiState.update {
            it.copy (
                result = SceneResult.Content(notes),
                userMessage = R.string.note_added
            )
        }
    }
    fun saveNote(noteId: String) {
        val draft = _uiState.value.draft
        if (draft.isBlank()) {
            return
        }
        val notes = currentNotes().toMutableList()
        val index = notes.indexOfFirst { it.id == noteId }
        if (index == -1) {
            return
        }
        notes[index] = notes[index].copy(text = draft)
        _uiState.update {
            it.copy (
                result = SceneResult.Content(notes),
                userMessage = R.string.note_changed
            )
        }
    }
    fun deleteNote(noteId: String) {
        val current = currentNotes()
        val notes = current.filterNot { it.id == noteId }
        if (notes.size == current.size) {
            return
        }
        _uiState.update {
            it.copy (
                result = if (notes.isEmpty()) {
                    SceneResult.Empty
                } else {
                    SceneResult.Content(notes)
                },
                userMessage = R.string.note_deleted
            )
        }
    }
    fun messageShown() {
        _uiState.update {
            it.copy (
                userMessage = null
            )
        }
    }

}
