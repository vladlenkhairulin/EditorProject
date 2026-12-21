package com.by.syncope28.arnotes.ui.home

import android.app.Application
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.by.syncope28.arnotes.background.SceneSync
import com.by.syncope28.arnotes.data.local.SceneSyncPhase
import com.by.syncope28.arnotes.data.remote.MAX_SCENE_NAME_LENGTH
import com.by.syncope28.arnotes.data.remote.NetworkProblem
import com.by.syncope28.arnotes.data.remote.PAGE_SIZE
import com.by.syncope28.arnotes.data.remote.SceneNetworkException
import com.by.syncope28.arnotes.data.repository.CachedSceneList
import com.by.syncope28.arnotes.data.repository.cacheIsStale
import com.by.syncope28.arnotes.data.repository.SCENE_CACHE_MAX_AGE
import com.by.syncope28.arnotes.data.repository.SceneCloud
import com.by.syncope28.arnotes.data.settings.AppSettings
import com.by.syncope28.arnotes.SceneKeys
import com.by.syncope28.arnotes.ui.scene.toErrorUiState
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class SceneListViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SceneCloud.repository(application)
    private val sync = SceneSync(application)
    private val settings = AppSettings(application)
    private val _state = MutableStateFlow(SceneListState())
    val state = _state.asStateFlow()

    private var cached: CachedSceneList? = null
    private var visibleCount = PAGE_SIZE
    private var observation: Job? = null
    private var refreshTimer: Job? = null

    init {
        viewModelScope.launch {
            settings.scenesAscending.collect { ascending ->
                _state.update { it.copy(ascending = ascending) }
                showCached()
            }
        }
    }

    fun changeAccount(uid: String?) {
        if (_state.value.uid == uid) return
        observation?.cancel()
        refreshTimer?.cancel()
        cached = null
        visibleCount = PAGE_SIZE
        _state.value = SceneListState(uid = uid, ascending = _state.value.ascending)
        if (uid == null) return

        observation = viewModelScope.launch {
            combine(repository.observeList(uid), sync.observe(uid)) { data, run -> data to run }
                .catch { error ->
                    if (error !is SQLiteException) throw error
                    val failure = SceneNetworkException(NetworkProblem.OTHER).toErrorUiState()
                    _state.update { it.copy(loading = false, error = failure) }
                }.collect { (data, run) ->
                    val firstRead = cached == null
                    val newTimestamp = cached?.syncedAt != data.syncedAt
                    cached = data
                    val error = if (run?.phase == SceneSyncPhase.FAILED) {
                        SceneNetworkException(run.problem ?: NetworkProblem.OTHER, run.retryAtMillis)
                            .toErrorUiState(withoutCache = data.syncedAt == null && data.scenes.isEmpty())
                    } else null
                    _state.update { it.copy(loading = false, sync = run, error = error) }
                    showCached()
                    if (firstRead) refreshIfStale()
                    if (newTimestamp) scheduleRefresh(data.syncedAt)
                }
        }
    }

    fun changeQuery(query: String) {
        if (query.length > MAX_SCENE_NAME_LENGTH || query == _state.value.query) return
        visibleCount = PAGE_SIZE
        _state.update { it.copy(query = query) }
        showCached()
    }

    fun toggleSort() {
        viewModelScope.launch {
            try {
                settings.toggleSceneOrder()
            } catch (error: IOException) {
                Log.e(SceneKeys.LOG_TAG, "Could not save scene sort order", error)
            }
        }
    }

    fun loadMore() {
        visibleCount += PAGE_SIZE
        showCached()
    }

    fun refreshIfStale() {
        val data = cached ?: return
        val phase = _state.value.sync?.phase
        if (cacheIsStale(data.syncedAt) && (phase == null || phase == SceneSyncPhase.SUCCEEDED)) refresh()
    }

    fun refresh() {
        val uid = _state.value.uid ?: return
        sync.enqueue(uid)
    }

    fun cancelSync() {
        if (_state.value.syncActive) _state.value.sync?.let { sync.cancel(it.workId) }
    }

    private fun showCached() {
        val data = cached ?: return
        _state.update { state ->
            val prefix = state.query.trim().lowercase()
            val matches = data.scenes.filter { it.name.lowercase().startsWith(prefix) }
            val sorted = if (state.ascending) matches else matches.asReversed()
            val hasCache = data.syncedAt != null || data.scenes.isNotEmpty()
            state.copy(
                scenes = sorted.take(visibleCount),
                hasMore = sorted.size > visibleCount,
                hasCache = hasCache,
                stale = hasCache && (cacheIsStale(data.syncedAt) || state.error != null)
            )
        }
    }

    private fun scheduleRefresh(syncedAt: Long?) {
        refreshTimer?.cancel()
        if (cacheIsStale(syncedAt)) return
        refreshTimer = viewModelScope.launch {
            delay(checkNotNull(syncedAt) + SCENE_CACHE_MAX_AGE - System.currentTimeMillis())
            refreshIfStale()
        }
    }
}
