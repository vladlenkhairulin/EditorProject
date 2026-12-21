package com.by.syncope28.arnotes.di

import androidx.work.WorkerFactory
import com.by.syncope28.arnotes.background.SceneWorkerFactory
import com.by.syncope28.arnotes.data.repository.OfflineSceneRepository
import com.by.syncope28.arnotes.data.repository.SceneRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SceneBindings {
    @Binds
    @Singleton
    abstract fun repository(implementation: OfflineSceneRepository): SceneRepository

    @Binds
    abstract fun workerFactory(implementation: SceneWorkerFactory): WorkerFactory
}
