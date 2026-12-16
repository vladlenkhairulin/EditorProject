package com.by.syncope28.arnotes

internal sealed interface SceneState {
    object Loading : SceneState
    data class Success(val name: String, val notes: List<Note>) : SceneState
    data class Error(val cause: Exception? = null) : SceneState
}
