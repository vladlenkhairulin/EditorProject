package com.by.syncope28.arnotes.background

import android.database.sqlite.SQLiteException
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.by.syncope28.arnotes.data.local.SceneSyncDao
import com.by.syncope28.arnotes.data.local.SceneSyncRun
import com.by.syncope28.arnotes.data.remote.NetworkProblem
import com.by.syncope28.arnotes.data.remote.SceneNetworkException
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch

internal const val SYNC_OWNER_ID = "owner_id"

internal class SceneSync @Inject constructor(
    private val workManager: WorkManager,
    private val dao: SceneSyncDao
) {

    fun enqueue(ownerId: String) {
        val request = OneTimeWorkRequestBuilder<SceneSyncWorker>()
            .setInputData(workDataOf(SYNC_OWNER_ID to ownerId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(workName(ownerId), ExistingWorkPolicy.KEEP, request)
    }

    fun cancel(workId: String) {
        workManager.cancelWorkById(UUID.fromString(workId))
    }

    fun observe(ownerId: String) = combine(
        workManager.getWorkInfosForUniqueWorkFlow(workName(ownerId)),
        dao.observe(ownerId)
    ) { jobs, saved ->
        val job = jobs.firstOrNull { !it.state.isFinished } ?: jobs.singleOrNull()
        val run = if (job == null) {
            saved?.takeIf { it.phase == SceneSyncPhase.SUCCEEDED || it.phase == SceneSyncPhase.FAILED }
        } else {
            val workId = job.id.toString()
            val current = saved?.takeIf { it.workId == workId } ?: SceneSyncRun(ownerId, workId, SceneSyncPhase.WAITING)
            val phase = when (job.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> SceneSyncPhase.WAITING
                WorkInfo.State.RUNNING -> SceneSyncPhase.RUNNING
                WorkInfo.State.SUCCEEDED -> SceneSyncPhase.SUCCEEDED
                WorkInfo.State.FAILED -> SceneSyncPhase.FAILED
                WorkInfo.State.CANCELLED -> SceneSyncPhase.CANCELLED
            }
            val problem = if (phase == SceneSyncPhase.FAILED) current.problem ?: NetworkProblem.OTHER else current.problem
            current.copy(phase = phase, problem = problem)
        }
        run?.let { SceneSyncProgress(it.workId, it.phase, it.loadedScenes, it.problem, it.retryAtMillis) }
    }.catch { error ->
        if (error is SQLiteException) throw SceneNetworkException(NetworkProblem.OTHER)
        throw error
    }

    private fun workName(ownerId: String) = "scene-sync:$ownerId"
}
