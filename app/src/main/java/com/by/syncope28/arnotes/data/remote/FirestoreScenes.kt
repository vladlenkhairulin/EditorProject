package com.by.syncope28.arnotes.data.remote

import com.by.syncope28.arnotes.model.Note
import java.io.InterruptedIOException
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import retrofit2.Response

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
    private val json by lazy { Json { ignoreUnknownKeys = true } }
    private val api by lazy { createFirestoreApi(baseUrl, client, json) }

    suspend fun loadScenePage(
        query: String, ascending: Boolean, after: SceneCursor? = null, refresh: Boolean = false,
        ownerId: String? = null
    ): ScenePage {
        val body = sceneQuery(query, ascending, after)
        val documents = request(read = true, refresh = refresh, ownerId = ownerId) {
            api.runSceneQuery(it.project, it.uid, it, body)
        }.mapNotNull { it.document }
        val page = documents.take(PAGE_SIZE)
        val next = if (documents.size > PAGE_SIZE) {
            val last = page.last()
            SceneCursor(last.fields["nameSearch"]?.stringValue ?: invalidData(), last.name)
                .also { if (it == after) invalidData() }
        } else {
            null
        }
        return ScenePage(page.map { it.scene() }, next)
    }

    suspend fun get(id: String, refresh: Boolean = false, ownerId: String? = null): CloudScene =
        request(read = true, refresh = refresh, ownerId = ownerId) { api.get(it.project, it.uid, id, it) }.scene()

    suspend fun create(id: String, name: String, refresh: Boolean = false, ownerId: String? = null): CloudScene {
        val document = buildJsonObject {
            putJsonObject("fields") {
                put("name", stringValue(name))
                put("nameSearch", stringValue(name.lowercase()))
            }
        }
        return request(read = false, refresh = refresh, ownerId = ownerId) {
            api.create(it.project, it.uid, id, it, listOf("name", "nameSearch"), document)
        }.scene()
    }

    suspend fun saveNotes(scene: CloudScene, notes: List<Note>, ownerId: String? = null): CloudScene {
        val result = request(read = false, ownerId = ownerId) { credentials ->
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
        read: Boolean, refresh: Boolean = false, ownerId: String?,
        call: suspend (FirebaseSession) -> Response<T>
    ): T {
        val credentials = session(refresh)
        if (ownerId != null && credentials.uid != ownerId) {
            throw SceneNetworkException(NetworkProblem.SIGN_IN)
        }
        try {
            repeat(3) { attempt ->
                val response = call(credentials)
                if (response.isSuccessful) return response.body() ?: invalidData()
                val status = response.code()
                val preconditionFailed = response.errorBody()?.use { body ->
                    status == 400 && !read && failedPrecondition(body.string(), json)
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
