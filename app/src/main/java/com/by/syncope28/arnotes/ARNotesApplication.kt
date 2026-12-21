package com.by.syncope28.arnotes

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkerFactory
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ARNotesApplication : Application(), Configuration.Provider {
    @Inject lateinit var sceneWorkerFactory: WorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(sceneWorkerFactory).build()
}
