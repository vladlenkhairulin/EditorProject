package com.by.syncope28.arnotes.di

import com.by.syncope28.arnotes.data.remote.FirestoreApi
import com.by.syncope28.arnotes.data.remote.FirestoreScenes
import com.by.syncope28.arnotes.data.remote.SceneAccount
import com.by.syncope28.arnotes.data.remote.buildFirestoreHttpClient
import com.by.syncope28.arnotes.data.remote.createFirestoreRetrofit
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import retrofit2.Retrofit

@Module
@InstallIn(SingletonComponent::class)
internal object SceneNetworkModule {
    @Provides
    @Singleton
    fun json(): Json = Json { ignoreUnknownKeys = true }

    @Provides
    @Singleton
    fun httpClient(): OkHttpClient = buildFirestoreHttpClient()

    @Provides
    @Singleton
    fun retrofit(client: OkHttpClient, json: Json): Retrofit =
        createFirestoreRetrofit("https://firestore.googleapis.com/v1/", client, json)

    @Provides
    fun api(retrofit: Retrofit): FirestoreApi = retrofit.create(FirestoreApi::class.java)

    @Provides
    fun remoteSource(api: FirestoreApi, account: SceneAccount, json: Json): FirestoreScenes =
        FirestoreScenes(api, account::session, json)
}
