package com.by.syncope28.arnotes

import java.io.IOException
import java.io.InterruptedIOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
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

enum class NetworkProblem(val message: Int) {
    SIGN_IN(R.string.cloud_sign_in_error),
    FORBIDDEN(R.string.cloud_forbidden),
    NOT_FOUND(R.string.scene_not_found),
    CONFLICT(R.string.cloud_conflict),
    RATE_LIMIT(R.string.cloud_rate_limit),
    UNAVAILABLE(R.string.cloud_unavailable),
    TIMEOUT(R.string.cloud_timeout),
    CONNECTION(R.string.cloud_connection_error),
    INVALID_DATA(R.string.cloud_invalid_data),
    OTHER(R.string.cloud_request_error)
}

class SceneNetworkException(
    val problem: NetworkProblem,
    val retryAtMillis: Long = 0
) : Exception(problem.name)

internal data class CloudScene(val summary: SceneSummary, val notes: List<Note>, val version: String)
internal class FirebaseSession(val project: String, val uid: String, val token: String)

private val firestoreJson = Json { ignoreUnknownKeys = true }

@Serializable
private data class FirestoreRow(val document: FirestoreDocument? = null)

@Serializable
private data class FirestoreErrorBody(val error: FirestoreError)

@Serializable
private data class FirestoreError(val status: String)

@Serializable
private data class FirestoreCommit(val writeResults: List<FirestoreWriteResult>)

@Serializable
private data class FirestoreWriteResult(val updateTime: String)

@Serializable
private data class FirestoreDocument(
    val name: String,
    val fields: Map<String, FirestoreValue>,
    val updateTime: String? = null
) {
    fun summary(): SceneSummary {
        val id = name.substringAfterLast('/')
        val title = fields["name"]?.stringValue
        if (id.isBlank() || title.isNullOrBlank()) invalidData()
        return SceneSummary(id, title)
    }

    fun scene(): CloudScene {
        val values = fields["notes"]?.let { it.arrayValue?.values ?: invalidData() }.orEmpty()
        val savedNotes = values.map { value ->
            val note = value.mapValue?.fields ?: invalidData()
            val id = note["id"]?.stringValue ?: invalidData()
            val text = note["text"]?.stringValue ?: invalidData()
            Note(id, text)
        }
        return CloudScene(summary(), savedNotes, updateTime ?: invalidData())
    }
}

@Serializable
private data class FirestoreValue(
    val stringValue: String? = null,
    val arrayValue: FirestoreArray? = null,
    val mapValue: FirestoreMap? = null
)

@Serializable
private data class FirestoreArray(val values: List<FirestoreValue> = emptyList())

@Serializable
private data class FirestoreMap(val fields: Map<String, FirestoreValue>)

private const val DOCUMENTS = "projects/{project}/databases/(default)/documents"
private const val USER_DOCUMENT = "$DOCUMENTS/users/{uid}"
private const val SCENE_DOCUMENT = "$USER_DOCUMENT/scenes/{sceneId}"

private interface FirestoreApi {
    @POST("$USER_DOCUMENT:runQuery")
    suspend fun list(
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

internal class FirestoreScenes(
    baseUrl: String,
    private val session: suspend (refresh: Boolean) -> FirebaseSession,
    client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()
) {
    private val api = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client.newBuilder().addInterceptor { chain ->
            val request = chain.request()
            val token = checkNotNull(request.tag(FirebaseSession::class.java)).token
            chain.proceed(request.newBuilder().header("Authorization", "Bearer $token").build())
        }.build())
        .addConverterFactory(firestoreJson.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(FirestoreApi::class.java)

    suspend fun list(
        query: String, ascending: Boolean, after: SceneCursor? = null, refresh: Boolean = false
    ): ScenePage {
        val body = sceneQuery(query, ascending, after)
        val documents = request(read = true, refresh = refresh) {
            api.list(it.project, it.uid, it, body)
        }.mapNotNull { it.document }
        val page = documents.take(PAGE_SIZE)
        val next = if (documents.size > PAGE_SIZE) {
            val last = page.last()
            SceneCursor(last.fields["nameSearch"]?.stringValue ?: invalidData(), last.name)
                .also { if (it == after) invalidData() }
        } else {
            null
        }
        return ScenePage(page.map { it.summary() }, next)
    }

    suspend fun get(id: String, refresh: Boolean = false): CloudScene =
        request(read = true, refresh = refresh) { api.get(it.project, it.uid, id, it) }.scene()

    suspend fun create(id: String, name: String, refresh: Boolean = false): CloudScene {
        val document = buildJsonObject {
            putJsonObject("fields") {
                put("name", stringValue(name))
                put("nameSearch", stringValue(name.lowercase()))
            }
        }
        return request(read = false, refresh = refresh) {
            api.create(it.project, it.uid, id, it, listOf("name", "nameSearch"), document)
        }.scene()
    }

    suspend fun saveNotes(scene: CloudScene, notes: List<Note>): CloudScene {
        val result = request(read = false) { credentials ->
            val document = "projects/${credentials.project}/databases/(default)/documents" +
                "/users/${credentials.uid}/scenes/${scene.summary.id}"
            api.commit(credentials.project, credentials, notesWrite(document, scene.version, notes))
        }
        val version = result.writeResults.singleOrNull()?.updateTime ?: invalidData()
        return scene.copy(notes = notes, version = version)
    }

    private fun notesWrite(document: String, version: String, notes: List<Note>) = buildJsonObject {
        putJsonArray("writes") {
            addJsonObject {
                putJsonObject("update") {
                    put("name", document)
                    putJsonObject("fields") { put("notes", notesValue(notes)) }
                }
                putJsonObject("updateMask") { putJsonArray("fieldPaths") { add("notes") } }
                putJsonObject("currentDocument") { put("updateTime", version) }
            }
        }
    }

    private fun notesValue(notes: List<Note>) = buildJsonObject {
        putJsonObject("arrayValue") {
            putJsonArray("values") {
                for (note in notes) {
                    addJsonObject {
                        putJsonObject("mapValue") {
                            putJsonObject("fields") {
                                put("id", stringValue(note.id))
                                put("text", stringValue(note.text))
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun <T> request(
        read: Boolean, refresh: Boolean = false, call: suspend (FirebaseSession) -> Response<T>
    ): T {
        val credentials = session(refresh)
        try {
            repeat(3) { attempt ->
                val response = call(credentials)
                if (response.isSuccessful) return response.body() ?: invalidData()
                val status = response.code()
                val preconditionFailed = response.errorBody()?.use { body ->
                    status == 400 && !read && failedPrecondition(body.string())
                } ?: false
                if (preconditionFailed) throw SceneNetworkException(NetworkProblem.CONFLICT)
                if (!read || status !in 502..504 || attempt == 2) {
                    throw httpError(status, response.headers()["Retry-After"])
                }
                delay((200L shl attempt) + Random.nextLong(100))
            }
        } catch (_: SerializationException) {
            invalidData()
        } catch (_: InterruptedIOException) {
            throw SceneNetworkException(NetworkProblem.TIMEOUT)
        } catch (_: IOException) {
            throw SceneNetworkException(NetworkProblem.CONNECTION)
        }
        error("Request loop exhausted")
    }
}

private fun invalidData(): Nothing = throw SceneNetworkException(NetworkProblem.INVALID_DATA)

private fun failedPrecondition(body: String): Boolean =
    try {
        firestoreJson.decodeFromString<FirestoreErrorBody>(body).error.status == "FAILED_PRECONDITION"
    } catch (_: SerializationException) {
        false
    }

private fun httpError(status: Int, retryAfter: String?): SceneNetworkException {
    val problem = when (status) {
        401 -> NetworkProblem.SIGN_IN
        403 -> NetworkProblem.FORBIDDEN
        404 -> NetworkProblem.NOT_FOUND
        409, 412 -> NetworkProblem.CONFLICT
        429 -> NetworkProblem.RATE_LIMIT
        in 500..599 -> NetworkProblem.UNAVAILABLE
        else -> NetworkProblem.OTHER
    }
    return SceneNetworkException(problem, if (status == 429) retryAt(retryAfter) else 0)
}

private fun retryAt(header: String?): Long {
    val now = System.currentTimeMillis()
    val seconds = header?.trim()?.toLongOrNull()
    if (seconds != null && seconds >= 0) {
        return now + seconds.coerceAtMost((Long.MAX_VALUE - now) / 1_000) * 1_000
    }
    val date = header?.let {
        runCatching {
            SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).parse(it)?.time
        }.getOrNull()
    }
    return date ?: (now + 5_000)
}
