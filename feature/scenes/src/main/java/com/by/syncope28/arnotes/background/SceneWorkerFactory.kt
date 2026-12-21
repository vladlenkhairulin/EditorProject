package com.by.syncope28.arnotes.background

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.by.syncope28.arnotes.data.local.SceneSyncDao
import com.by.syncope28.arnotes.data.remote.SceneAccount
import com.by.syncope28.arnotes.data.repository.SceneRepository
import javax.inject.Inject

internal class SceneWorkerFactory @Inject constructor(
    private val dao: SceneSyncDao,
    private val repository: SceneRepository,
    private val account: SceneAccount
) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters
    ): ListenableWorker? {
        if (workerClassName != SceneSyncWorker::class.java.name) return null
        return SceneSyncWorker(appContext, workerParameters, dao, repository, account)
    }
}
