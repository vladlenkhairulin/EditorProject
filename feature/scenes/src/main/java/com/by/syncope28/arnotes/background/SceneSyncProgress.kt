package com.by.syncope28.arnotes.background

import com.by.syncope28.arnotes.data.remote.NetworkProblem

internal enum class SceneSyncPhase { WAITING, RUNNING, SUCCEEDED, FAILED, CANCELLED }

internal data class SceneSyncProgress(
    val workId: String,
    val phase: SceneSyncPhase,
    val loadedScenes: Int,
    val problem: NetworkProblem?,
    val retryAtMillis: Long
)
