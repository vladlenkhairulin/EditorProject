package com.by.syncope28.arnotes.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

private const val DOCUMENTS = "projects/{project}/databases/(default)/documents"
private const val USER_DOCUMENT = "$DOCUMENTS/users/{uid}"
private const val SCENE_DOCUMENT = "$USER_DOCUMENT/scenes/{sceneId}"

internal interface FirestoreApi {
    @POST("$USER_DOCUMENT:runQuery")
    suspend fun runSceneQuery(
        @Path("project") project: String, @Path("uid") uid: String,
        @Tag session: FirebaseSession, @Body query: JsonObject
    ): Response<List<FirestoreRow>>

    @GET(SCENE_DOCUMENT)
    suspend fun get(
        @Path("project") project: String, @Path("uid") uid: String,
        @Path("sceneId") id: String, @Tag session: FirebaseSession
    ): Response<FirestoreDocument>

    @PATCH(SCENE_DOCUMENT)
    suspend fun create(
        @Path("project") project: String, @Path("uid") uid: String,
        @Path("sceneId") id: String, @Tag session: FirebaseSession,
        @Query("updateMask.fieldPaths") fields: List<String>,
        @Body document: JsonObject
    ): Response<FirestoreDocument>

    @POST("$DOCUMENTS:commit")
    suspend fun commit(
        @Path("project") project: String, @Tag session: FirebaseSession, @Body write: JsonObject
    ): Response<FirestoreCommit>
}

internal class FirebaseSession(val project: String, val uid: String, val token: String)

internal fun createFirestoreApi(baseUrl: String, client: OkHttpClient, json: Json): FirestoreApi =
    Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client.newBuilder().addInterceptor { chain ->
            val request = chain.request()
            val token = checkNotNull(request.tag(FirebaseSession::class.java)).token
            chain.proceed(request.newBuilder().header("Authorization", "Bearer $token").build())
        }.build())
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(FirestoreApi::class.java)
