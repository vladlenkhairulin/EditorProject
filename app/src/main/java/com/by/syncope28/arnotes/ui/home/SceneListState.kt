package com.by.syncope28.arnotes.ui.home

import com.by.syncope28.arnotes.data.local.SceneSyncPhase
import com.by.syncope28.arnotes.data.local.SceneSyncRun
import com.by.syncope28.arnotes.model.SceneSummary
import com.by.syncope28.arnotes.ui.scene.SceneErrorUiState

internal data class SceneListState(
    val uid: String? = null,
    val query: String = "",
    val ascending: Boolean = true,
    val scenes: List<SceneSummary> = emptyList(),
    val hasMore: Boolean = false,
    val hasCache: Boolean = false,
    val stale: Boolean = false,
    val loading: Boolean = true,
    val error: SceneErrorUiState? = null,
    val sync: SceneSyncRun? = null
) {
    val syncActive: Boolean
        get() = sync?.phase == SceneSyncPhase.WAITING || sync?.phase == SceneSyncPhase.RUNNING
}
