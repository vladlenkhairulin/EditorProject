package com.by.syncope28.arnotes.background

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.by.syncope28.arnotes.data.local.SceneDatabase
import com.by.syncope28.arnotes.data.local.SceneSyncPhase
import com.by.syncope28.arnotes.data.local.SceneSyncRun
import com.by.syncope28.arnotes.data.remote.NetworkProblem
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.combine

internal const val SYNC_OWNER_ID = "owner_id"

internal class SceneSync(context: Context) {
    private val workManager = WorkManager.getInstance(context)
    private val dao = SceneDatabase.get(context).sceneSyncDao()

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
        if (job == null) {
            saved?.takeIf { it.phase == SceneSyncPhase.SUCCEEDED || it.phase == SceneSyncPhase.FAILED }
        } else {
            val workId = job.id.toString()
            val run = saved?.takeIf { it.workId == workId } ?: SceneSyncRun(ownerId, workId, SceneSyncPhase.WAITING)
            val phase = when (job.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> SceneSyncPhase.WAITING
                WorkInfo.State.RUNNING -> SceneSyncPhase.RUNNING
                WorkInfo.State.SUCCEEDED -> SceneSyncPhase.SUCCEEDED
                WorkInfo.State.FAILED -> SceneSyncPhase.FAILED
                WorkInfo.State.CANCELLED -> SceneSyncPhase.CANCELLED
            }
            val problem = if (phase == SceneSyncPhase.FAILED) run.problem ?: NetworkProblem.OTHER else run.problem
            run.copy(phase = phase, problem = problem)
        }
    }

    private fun workName(ownerId: String) = "scene-sync:$ownerId"
}
