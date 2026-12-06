package com.by.syncope28.arnotes

data class SceneUiState(
    val sceneName: String = "",
    val draft: String = "",
    val result: SceneResult = SceneResult.Loading,
    val userMessage: Int? = null,
    val loadFailure: SceneNetworkException? = null,
    val saving: Boolean = false,
    val closeEditor: Boolean = false
)
