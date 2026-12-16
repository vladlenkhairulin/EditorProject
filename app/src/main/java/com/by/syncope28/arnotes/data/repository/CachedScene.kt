package com.by.syncope28.arnotes.data.repository

import com.by.syncope28.arnotes.model.Note
import com.by.syncope28.arnotes.model.SceneSummary

internal data class CachedSceneList(val scenes: List<SceneSummary>, val syncedAt: Long?)

internal data class CachedScene(
    val summary: SceneSummary,
    val notes: List<Note>,
    val version: String?,
    val syncedAt: Long?
)
