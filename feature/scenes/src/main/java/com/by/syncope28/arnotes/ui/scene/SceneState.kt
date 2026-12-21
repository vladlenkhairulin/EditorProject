package com.by.syncope28.arnotes.ui.scene

import com.by.syncope28.arnotes.model.Note

internal sealed interface SceneState {
    object Loading : SceneState
    data class Success(val name: String, val notes: List<Note>) : SceneState
    data class Error(val cause: Exception? = null) : SceneState
}
