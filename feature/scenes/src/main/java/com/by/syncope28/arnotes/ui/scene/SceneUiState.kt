package com.by.syncope28.arnotes.ui.scene

data class SceneUiState(
    val sceneName: String = "",
    val draft: String = "",
    val result: SceneResult = SceneResult.Loading,
    val userMessage: Int? = null,
    val loadNotice: SceneErrorUiState? = null,
    val saving: Boolean = false,
    val closeEditor: Boolean = false,
    val cloudScene: Boolean = false,
    val stale: Boolean = false,
    val refreshing: Boolean = false
)

data class SceneErrorUiState(val message: Int, val retryLabel: Int, val retryAtMillis: Long)
