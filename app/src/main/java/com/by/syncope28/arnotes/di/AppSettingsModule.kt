package com.by.syncope28.arnotes.di

import android.content.Context
import com.by.syncope28.arnotes.core.settings.AppSettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object AppSettingsModule {
    @Provides
    @Singleton
    fun settings(@ApplicationContext context: Context): AppSettings = AppSettings(context)
}
