package com.by.syncope28.arnotes

internal data class SceneListState(
    val uid: String? = null,
    val query: String = "",
    val ascending: Boolean = true,
    val scenes: List<SceneSummary> = emptyList(),
    val hasMore: Boolean = false,
    val hasCache: Boolean = false,
    val stale: Boolean = false,
    val loading: Boolean = true,
    val error: SceneErrorUiState? = null
)
