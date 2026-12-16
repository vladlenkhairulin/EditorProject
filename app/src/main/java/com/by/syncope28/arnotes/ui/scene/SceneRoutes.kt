package com.by.syncope28.arnotes.ui.scene

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("com.by.syncope28.arnotes.NoteList")
data object NoteList : NavKey

@Serializable
@SerialName("com.by.syncope28.arnotes.NoteDetail")
data class NoteDetail(val noteId: String) : NavKey

@Serializable
@SerialName("com.by.syncope28.arnotes.NoteEdit")
data class NoteEdit(val noteId: String? = null) : NavKey

@Serializable
@SerialName("com.by.syncope28.arnotes.NoteLink")
data class NoteLink(val sceneId: String, val noteId: String) : NavKey
