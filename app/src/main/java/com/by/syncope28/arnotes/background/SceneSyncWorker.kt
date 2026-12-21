package com.by.syncope28.arnotes.background

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.by.syncope28.arnotes.data.local.SceneDatabase
import com.by.syncope28.arnotes.data.local.SceneSyncPhase
import com.by.syncope28.arnotes.data.local.SceneSyncRun
import com.by.syncope28.arnotes.data.remote.NetworkProblem
import com.by.syncope28.arnotes.data.remote.SceneNetworkException
import com.by.syncope28.arnotes.data.repository.SceneCloud
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class SceneSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    private val dao = SceneDatabase.get(context).sceneSyncDao()
    private val notification = SceneSyncNotification(applicationContext, id.toString())

    override suspend fun doWork(): Result {
        val ownerId = inputData.getString(SYNC_OWNER_ID) ?: return Result.failure()
        return try {
            sync(ownerId)
        } catch (_: SQLiteException) {
            Result.failure()
        } finally {
            notification.clearProgress()
        }
    }

    private suspend fun sync(ownerId: String): Result {
        val workId = id.toString()
        val lastRun = dao.get(ownerId)
        val previous = lastRun?.takeIf { it.workId == workId }
        if (previous?.phase == SceneSyncPhase.SUCCEEDED || previous?.phase == SceneSyncPhase.FAILED) {
            return reportResult(previous)
        }

        var run = SceneSyncRun(ownerId, workId, SceneSyncPhase.RUNNING)
        if (SceneCloud.uid(applicationContext) != ownerId) {
            return finish(run, NetworkProblem.SIGN_IN)
        }
        if (previous != null && System.currentTimeMillis() < previous.retryAtMillis) {
            return retryOrFinish(previous, NetworkProblem.RATE_LIMIT, previous.retryAtMillis)
        }
        if (runAttemptCount >= MAX_ATTEMPTS) return finish(run, NetworkProblem.OTHER)

        dao.save(run)
        notification.showProgress(run.loadedScenes)
        try {
            val refreshToken = lastRun?.problem == NetworkProblem.SIGN_IN
            SceneCloud.repository(applicationContext).refreshList(ownerId, refreshToken) { loaded ->
                run = run.copy(loadedScenes = loaded)
                dao.save(run)
                notification.showProgress(loaded)
            }
        } catch (error: SceneNetworkException) {
            return retryOrFinish(run, error.problem, error.retryAtMillis)
        }
        return finish(run)
    }

    private suspend fun retryOrFinish(run: SceneSyncRun, problem: NetworkProblem, retryAt: Long): Result {
        val waiting = run.copy(problem = problem, retryAtMillis = retryAt)
        if (problem in TEMPORARY_PROBLEMS && runAttemptCount + 1 < MAX_ATTEMPTS) {
            dao.save(waiting.copy(phase = SceneSyncPhase.WAITING))
            return Result.retry()
        }
        return finish(waiting, problem)
    }

    private suspend fun finish(run: SceneSyncRun, problem: NetworkProblem? = null): Result {
        val phase = if (problem == null) SceneSyncPhase.SUCCEEDED else SceneSyncPhase.FAILED
        val completed = run.copy(phase = phase, problem = problem)
        dao.save(completed)
        return reportResult(completed)
    }

    private suspend fun reportResult(run: SceneSyncRun): Result {
        currentCoroutineContext().ensureActive()
        if (SceneCloud.uid(applicationContext) == run.ownerId) {
            notification.showResult(run.problem)
        }
        return if (run.phase == SceneSyncPhase.SUCCEEDED) Result.success() else Result.failure()
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
        val TEMPORARY_PROBLEMS = setOf(
            NetworkProblem.CONNECTION, NetworkProblem.TIMEOUT, NetworkProblem.UNAVAILABLE, NetworkProblem.RATE_LIMIT
        )
    }
}
