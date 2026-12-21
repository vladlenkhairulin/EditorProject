package com.by.syncope28.arnotes.ui.scene

import com.by.syncope28.arnotes.model.Note

sealed interface SceneResult {
    object Loading : SceneResult
    data class Content(val notes: List<Note>) : SceneResult
    object Empty : SceneResult
    object EmptySearch : SceneResult
    object SearchError : SceneResult
    data class Error(val message: String) : SceneResult
}
