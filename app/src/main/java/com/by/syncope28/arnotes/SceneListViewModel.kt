package com.by.syncope28.arnotes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class SceneListState(
    val uid: String? = null,
    val query: String = "",
    val ascending: Boolean = true,
    val scenes: List<SceneSummary> = emptyList(),
    val next: SceneCursor? = null,
    val loading: Boolean = true,
    val error: SceneNetworkException? = null
)

internal class SceneListViewModel : ViewModel() {
    private val repository = SceneCloud.repository
    private val _state = MutableStateFlow(SceneListState())
    val state = _state.asStateFlow()
    private var request: Job? = null
    private var retryAtMillis = 0L

    fun changeAccount(uid: String?) {
        if (_state.value.uid == uid) return
        request?.cancel()
        retryAtMillis = 0
        _state.value = SceneListState(uid = uid)
        if (uid != null) refresh()
    }

    fun changeQuery(query: String) {
        if (query.length > MAX_SCENE_NAME_LENGTH || query == _state.value.query) return
        val previousQuery = _state.value.query.trim().lowercase()
        _state.update { it.copy(query = query) }
        if (query.trim().lowercase() != previousQuery) {
            load(after = null, pauseMillis = if (query.isBlank()) 0L else 300L)
        }
    }

    fun toggleSort() {
        _state.update { it.copy(ascending = !it.ascending) }
        load(after = null)
    }

    fun refresh() = load(after = null)

    fun loadMore() {
        if (_state.value.loading) return
        val cursor = _state.value.next ?: return
        load(after = cursor)
    }

    private fun load(after: SceneCursor?, pauseMillis: Long = 0) {
        val current = _state.value
        if (current.uid == null) return
        request?.cancel()
        _state.update {
            it.copy(
                scenes = if (after == null) emptyList() else it.scenes,
                next = after,
                loading = true,
                error = null
            )
        }
        request = viewModelScope.launch {
            delay(pauseMillis)
            try {
                if (System.currentTimeMillis() < retryAtMillis) {
                    throw SceneNetworkException(NetworkProblem.RATE_LIMIT, retryAtMillis)
                }
                val page = repository.list(
                    current.query,
                    current.ascending,
                    after,
                    refresh = current.error?.problem == NetworkProblem.SIGN_IN
                )
                _state.update {
                    it.copy(
                        scenes = (it.scenes + page.scenes).distinctBy(SceneSummary::id),
                        next = page.next,
                        loading = false
                    )
                }
            } catch (error: SceneNetworkException) {
                retryAtMillis = error.retryAtMillis
                _state.update { it.copy(loading = false, error = error) }
            }
        }
    }
}
