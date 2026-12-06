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
    private val cloud = SceneCloud.repository
    private var cloudScene: CloudScene? = null
    var isLocalScene = false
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
        fromCloud: Boolean,
        sceneId: String?,
        newSceneName: String?,
        missingMessage: String,
        loadError: String,
        retry: Boolean,
        messageFor: (Int) -> String
    ) {
        if (sceneLoad?.isActive == true || (!retry && sceneLoad != null)) return
        val previousFailure = _uiState.value.loadFailure
        if (previousFailure != null && System.currentTimeMillis() < previousFailure.retryAtMillis) return
        _uiState.update { it.copy(result = SceneResult.Loading, loadFailure = null) }
        sceneLoad = viewModelScope.launch {
            if (sceneId == null) {
                _uiState.update { it.copy(result = SceneResult.Error(missingMessage)) }
                return@launch
            }
            val scene = try {
                val local = if (fromCloud) null else repository.loadScene(sceneId, newSceneName)
                isLocalScene = local?.first != null
                if (local?.first != null) {
                    local
                } else {
                    val refresh = previousFailure?.problem == NetworkProblem.SIGN_IN
                    val loaded = if (newSceneName == null) {
                        cloud.get(sceneId, refresh)
                    } else {
                        cloud.create(sceneId, newSceneName, refresh)
                    }
                    cloudScene = loaded
                    loaded.summary.name to loaded.notes
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: SceneNetworkException) {
                _uiState.update {
                    it.copy(result = SceneResult.Error(messageFor(error.problem.message)), loadFailure = error)
                }
                return@launch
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
        saveNotes(currentNotes() + note, R.string.note_added, closeEditor = true)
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
        saveNotes(notes, R.string.note_changed, closeEditor = true, editedNoteId = noteId)
    }
    fun deleteNote(noteId: String) {
        val current = currentNotes()
        val notes = current.filterNot { it.id == noteId }
        if (notes.size == current.size) {
            return
        }
        saveNotes(notes, R.string.note_deleted, closeEditor = false)
    }

    private fun saveNotes(
        notes: List<Note>,
        message: Int,
        closeEditor: Boolean,
        editedNoteId: String? = null
    ) {
        if (_uiState.value.saving) return
        val scene = cloudScene
        if (scene == null) {
            publishNotes(notes, message, closeEditor)
            return
        }
        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val saved = cloud.saveNotes(scene, notes)
                cloudScene = saved
                publishNotes(saved.notes, message, closeEditor)
            } catch (error: SceneNetworkException) {
                if (error.problem == NetworkProblem.CONFLICT) {
                    val latest = try {
                        cloud.get(scene.summary.id)
                    } catch (_: SceneNetworkException) {
                        null
                    }
                    if (latest != null) {
                        cloudScene = latest
                        if (latest.notes == notes) {
                            publishNotes(latest.notes, message, closeEditor)
                            return@launch
                        }
                        val conflictMessage = when {
                            editedNoteId != null && latest.notes.none { it.id == editedNoteId } ->
                                R.string.cloud_conflict_note_missing
                            closeEditor -> R.string.cloud_conflict_save_again
                            else -> R.string.cloud_conflict_delete_again
                        }
                        publishNotes(latest.notes, conflictMessage, closeEditor = false)
                        return@launch
                    }
                }
                _uiState.update { it.copy(userMessage = error.problem.message) }
            } finally {
                _uiState.update { it.copy(saving = false) }
            }
        }
    }

    private fun publishNotes(notes: List<Note>, message: Int, closeEditor: Boolean) {
        _uiState.update {
            it.copy(
                result = if (notes.isEmpty()) SceneResult.Empty else SceneResult.Content(notes),
                userMessage = message,
                closeEditor = closeEditor
            )
        }
    }

    fun editorClosed() {
        _uiState.update { it.copy(closeEditor = false) }
    }
    fun messageShown() {
        _uiState.update {
            it.copy (
                userMessage = null
            )
        }
    }

}
