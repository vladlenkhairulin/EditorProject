package com.by.syncope28.arnotes.di

import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.by.syncope28.arnotes.data.local.SCENE_MIGRATION_2_3
import com.by.syncope28.arnotes.data.local.SCENE_MIGRATION_3_4
import com.by.syncope28.arnotes.data.local.SceneDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object SceneStorageModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): SceneDatabase =
        Room.databaseBuilder(context, SceneDatabase::class.java, "scenes.db")
            .addMigrations(SCENE_MIGRATION_2_3, SCENE_MIGRATION_3_4)
            .build()

    @Provides
    fun sceneDao(database: SceneDatabase) = database.sceneDao()

    @Provides
    fun syncDao(database: SceneDatabase) = database.sceneSyncDao()

    @Provides
    fun workManager(@ApplicationContext context: Context): WorkManager =
        WorkManager.getInstance(context)
}
