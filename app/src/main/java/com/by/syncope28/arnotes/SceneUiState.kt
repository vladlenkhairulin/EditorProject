package com.by.syncope28.arnotes

data class SceneUiState(
    val sceneName: String = "",
    val draft: String = "",
    val result: SceneResult = SceneResult.Loading,
    val userMessage: Int? = null,
    val loadNotice: SceneErrorUiState? = null,
    val saving: Boolean = false,
    val closeEditor: Boolean = false
)

data class SceneErrorUiState(val message: Int, val retryLabel: Int, val retryAtMillis: Long)
