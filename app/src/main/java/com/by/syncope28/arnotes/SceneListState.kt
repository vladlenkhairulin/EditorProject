package com.by.syncope28.arnotes

internal data class SceneListState(
    val uid: String? = null,
    val query: String = "",
    val ascending: Boolean = true,
    val scenes: List<SceneSummary> = emptyList(),
    val next: SceneCursor? = null,
    val loading: Boolean = true,
    val error: SceneErrorUiState? = null
)
