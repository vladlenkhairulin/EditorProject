package com.by.syncope28.arnotes.ui.scene

import android.app.Application
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.by.syncope28.arnotes.data.remote.hasInternetConnection
import com.by.syncope28.arnotes.data.remote.NetworkProblem
import com.by.syncope28.arnotes.data.remote.SceneNetworkException
import com.by.syncope28.arnotes.data.repository.CachedScene
import com.by.syncope28.arnotes.domain.cacheIsStale
import com.by.syncope28.arnotes.domain.SCENE_CACHE_MAX_AGE
import com.by.syncope28.arnotes.data.remote.SceneAccount
import com.by.syncope28.arnotes.data.repository.SceneRepository
import com.by.syncope28.arnotes.domain.SearchNotes
import com.by.syncope28.arnotes.model.Note
import com.by.syncope28.arnotes.feature.scenes.R
import com.by.syncope28.arnotes.SceneKeys
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@HiltViewModel
class SceneViewModel @Inject internal constructor(
    private val application: Application,
    private val savedStateHandle: SavedStateHandle,
    private val repository: SceneRepository,
    private val account: SceneAccount,
    searchNotes: SearchNotes
) : AndroidViewModel(application) {
    private class SceneRequest(
        val id: String,
        val newName: String?,
        val loadError: String
    )

    private val _uiState = MutableStateFlow(SceneUiState(draft = savedStateHandle[SceneKeys.DRAFT_KEY] ?: ""))
    val uiState: StateFlow<SceneUiState> = _uiState.asStateFlow()
    private var request: SceneRequest? = null
    private var ownerId: String? = null
    private var cached: CachedScene? = null
    private var observation: Job? = null
    private var sceneLoad: Job? = null
    private var refreshTimer: Job? = null
    private var lastLoadFailure: SceneNetworkException? = null
    private var readCache = false

    private val _query = MutableStateFlow("")
    val query = _query.asStateFlow()
    private val _alphabetical = MutableStateFlow(false)
    val alphabetical = _alphabetical.asStateFlow()

    val searchResult = observeNoteSearch(
        query, alphabetical, uiState.map { it.result }.distinctUntilChanged(),
        searchNotes::invoke
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SceneResult.Loading)

    fun changeQuery(value: String) {
        _query.value = value
    }

    fun changeSort(alphabetical: Boolean) {
        _alphabetical.value = alphabetical
    }

    fun loadScene(
        fromCloud: Boolean,
        sceneId: String?,
        newSceneName: String?,
        missingMessage: String,
        loadError: String
    ) {
        if (observation?.isActive == true || request != null) return
        if (sceneId == null) {
            _uiState.update { it.copy(result = SceneResult.Error(missingMessage)) }
            return
        }
        val target = SceneRequest(sceneId, newSceneName, loadError)
        request = target
        observeScene(target, fromCloud)
    }

    private fun observeScene(target: SceneRequest, fromCloud: Boolean) {
        observation = viewModelScope.launch {
            try {
                ownerId = if (!fromCloud && repository.importLocalScene(target.id, target.newName)) {
                    ""
                } else {
                    account.uid()
                }
                val owner = ownerId
                if (owner == null) {
                    publishScene(SceneState.Error(SceneNetworkException(NetworkProblem.SIGN_IN)))
                    return@launch
                }
                repository.observeScene(owner, target.id).collect { scene ->
                    val firstRead = !readCache
                    val previous = cached
                    readCache = true
                    if (scene != null) {
                        if (previous != null && previous.syncedAt != scene.syncedAt) {
                            lastLoadFailure = null
                            _uiState.update { it.copy(loadNotice = null) }
                        }
                        publishScene(SceneState.Success(scene.summary.name, scene.notes))
                    } else if (previous != null) {
                        publishScene(SceneState.Error(SceneNetworkException(NetworkProblem.NOT_FOUND)))
                    }
                    cached = scene
                    showFreshness()
                    if (firstRead) refreshIfStale()
                    if (owner.isNotEmpty() && previous?.syncedAt != scene?.syncedAt) {
                        scheduleRefresh(scene?.syncedAt)
                    }
                }
            } catch (error: SQLiteException) {
                Log.e(SceneKeys.LOG_TAG, SceneKeys.LOG_LOAD_SCENE, error)
                publishScene(SceneState.Error(error))
            }
        }
    }

    fun refreshIfStale() {
        if (!readCache || ownerId.isNullOrEmpty()) return
        if (cacheIsStale(cached?.syncedAt) || !hasInternetConnection(application) ||
            lastLoadFailure?.problem == NetworkProblem.CONNECTION
        ) {
            refresh()
        }
    }

    fun refresh() {
        val target = request ?: return
        val owner = ownerId
        if (owner == null) {
            if (account.uid() != null) observeScene(target, fromCloud = true)
            return
        }
        if (owner.isEmpty() || sceneLoad?.isActive == true || _uiState.value.saving) return
        val previousFailure = lastLoadFailure
        if (previousFailure != null && System.currentTimeMillis() < previousFailure.retryAtMillis) return

        lastLoadFailure = null
        if (cached == null) publishScene(SceneState.Loading)
        _uiState.update { it.copy(refreshing = true, loadNotice = null) }
        showFreshness()
        sceneLoad = viewModelScope.launch {
            try {
                if (!hasInternetConnection(application)) throw SceneNetworkException(NetworkProblem.CONNECTION)
                repository.refreshScene(
                    owner, target.id, target.newName.takeIf { cached == null },
                    refreshToken = previousFailure?.problem == NetworkProblem.SIGN_IN
                )
            } catch (error: SceneNetworkException) {
                lastLoadFailure = error
                if (cached == null) {
                    publishScene(SceneState.Error(error))
                } else {
                    _uiState.update { it.copy(loadNotice = error.toErrorUiState()) }
                }
                showFreshness()
            } catch (error: SQLiteException) {
                Log.e(SceneKeys.LOG_TAG, SceneKeys.LOG_LOAD_SCENE, error)
                if (cached == null) publishScene(SceneState.Error(error))
                else _uiState.update { it.copy(loadNotice = SceneNetworkException(NetworkProblem.OTHER).toErrorUiState()) }
            } finally {
                _uiState.update { it.copy(refreshing = false) }
            }
        }
    }

    private fun scheduleRefresh(syncedAt: Long?) {
        refreshTimer?.cancel()
        if (cacheIsStale(syncedAt)) return
        refreshTimer = viewModelScope.launch {
            delay(checkNotNull(syncedAt) + SCENE_CACHE_MAX_AGE - System.currentTimeMillis())
            showFreshness()
            refreshIfStale()
        }
    }

    private fun showFreshness() {
        val scene = cached
        val availableInCloud = !ownerId.isNullOrEmpty()
        _uiState.update {
            it.copy(
                cloudScene = availableInCloud,
                stale = availableInCloud && scene != null &&
                    (cacheIsStale(scene.syncedAt) || lastLoadFailure != null)
            )
        }
    }

    private fun publishScene(scene: SceneState) {
        val target = request ?: return
        _uiState.update { state ->
            when (scene) {
                SceneState.Loading -> state.copy(result = SceneResult.Loading, loadNotice = null)
                is SceneState.Success -> state.copy(
                    sceneName = scene.name,
                    result = if (scene.notes.isEmpty()) SceneResult.Empty else SceneResult.Content(scene.notes)
                )
                is SceneState.Error -> {
                    val notice = (scene.cause as? SceneNetworkException)?.toErrorUiState(withoutCache = true)
                    val message = when {
                        notice != null -> application.getString(notice.message)
                        else -> target.loadError
                    }
                    state.copy(result = SceneResult.Error(message), loadNotice = notice)
                }
            }
        }
    }

    fun changeDraft(value: String) {
        savedStateHandle[SceneKeys.DRAFT_KEY] = value
        _uiState.update { it.copy(draft = value) }
    }

    fun addNote() {
        val draft = _uiState.value.draft
        val scene = cached ?: return
        if (draft.isBlank()) return
        val note = Note(UUID.randomUUID().toString(), draft)
        saveNotes(scene, scene.notes + note, R.string.note_added, closeEditor = true)
    }

    fun saveNote(noteId: String) {
        val draft = _uiState.value.draft
        val scene = cached ?: return
        if (draft.isBlank() || scene.notes.none { it.id == noteId }) return
        val notes = scene.notes.map { if (it.id == noteId) it.copy(text = draft) else it }
        saveNotes(scene, notes, R.string.note_changed, closeEditor = true, editedNoteId = noteId)
    }

    fun deleteNote(noteId: String) {
        val scene = cached ?: return
        val notes = scene.notes.filterNot { it.id == noteId }
        if (notes.size == scene.notes.size) return
        saveNotes(scene, notes, R.string.note_deleted, closeEditor = false)
    }

    private fun saveNotes(
        scene: CachedScene,
        notes: List<Note>,
        message: Int,
        closeEditor: Boolean,
        editedNoteId: String? = null
    ) {
        val owner = ownerId ?: return
        if (_uiState.value.saving) return
        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                repository.saveNotes(owner, scene, notes)
                publishSave(message, closeEditor)
            } catch (error: SceneNetworkException) {
                val latest = if (error.problem == NetworkProblem.CONFLICT) reloadAfterConflict(owner, scene) else null
                when {
                    latest == null -> publishSave(error.problem.message)
                    latest.notes == notes -> publishSave(message, closeEditor)
                    editedNoteId != null && latest.notes.none { it.id == editedNoteId } ->
                        publishSave(R.string.cloud_conflict_note_missing)
                    closeEditor -> publishSave(R.string.cloud_conflict_save_again)
                    else -> publishSave(R.string.cloud_conflict_delete_again)
                }
            } catch (error: SQLiteException) {
                Log.e(SceneKeys.LOG_TAG, SceneKeys.LOG_LOAD_SCENE, error)
                publishSave(R.string.cannot_load_scene)
            } finally {
                _uiState.update { it.copy(saving = false) }
            }
        }
    }

    private suspend fun reloadAfterConflict(owner: String, scene: CachedScene): CachedScene? =
        try {
            repository.refreshScene(owner, scene.summary.id, newName = null, refreshToken = false)
            lastLoadFailure = null
            _uiState.update { it.copy(loadNotice = null) }
            repository.observeScene(owner, scene.summary.id).first()
        } catch (_: SceneNetworkException) {
            null
        } catch (_: SQLiteException) {
            null
        }

    private fun publishSave(message: Int, closeEditor: Boolean = false) {
        _uiState.update { it.copy(userMessage = message, closeEditor = closeEditor) }
    }

    fun editorClosed() {
        _uiState.update { it.copy(closeEditor = false) }
    }

    fun messageShown() {
        _uiState.update { it.copy(userMessage = null) }
    }
}

internal fun SceneNetworkException.toErrorUiState(withoutCache: Boolean = false): SceneErrorUiState {
    val label = when (problem) {
        NetworkProblem.SIGN_IN -> R.string.cloud_sign_in_again
        NetworkProblem.CONFLICT -> R.string.cloud_reload
        else -> R.string.cloud_retry
    }
    val message = if (withoutCache && problem == NetworkProblem.CONNECTION) R.string.scene_offline_no_cache
    else problem.message
    return SceneErrorUiState(message, label, retryAtMillis)
}
