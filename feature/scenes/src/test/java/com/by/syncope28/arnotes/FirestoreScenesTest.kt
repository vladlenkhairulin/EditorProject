package com.by.syncope28.arnotes

import com.by.syncope28.arnotes.data.remote.CloudScene
import com.by.syncope28.arnotes.data.remote.FirebaseSession
import com.by.syncope28.arnotes.data.remote.FirestoreScenes
import com.by.syncope28.arnotes.data.remote.FirestoreApi
import com.by.syncope28.arnotes.data.remote.createFirestoreRetrofit
import com.by.syncope28.arnotes.data.remote.NetworkProblem
import com.by.syncope28.arnotes.data.remote.PAGE_SIZE
import com.by.syncope28.arnotes.data.remote.SceneNetworkException
import com.by.syncope28.arnotes.data.remote.stringValue
import com.by.syncope28.arnotes.model.Note
import com.by.syncope28.arnotes.model.SceneSummary
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FirestoreScenesTest {
    @get:Rule val server = MockWebServer()
    private val parent = "projects/lab-project/databases/(default)/documents/users/user-1"

    @Test
    fun sendsSearchSortAndCursorAndMapsBothPages() = runBlocking {
        val firstRows = (1..PAGE_SIZE + 1).joinToString(",") { id ->
            """{"document":${document(id, "Кухня $id")}}"""
        }
        server.enqueue(MockResponse().setBody("[$firstRows]"))
        server.enqueue(MockResponse().setBody("""[{"document":${document(6, "Кухня 6")}}]"""))

        val repository = repository()
        val first = repository.loadScenePage(" КУХ ", ascending = false)
        val second = repository.loadScenePage(" КУХ ", ascending = false, after = first.next)

        assertEquals(SceneSummary("1", "Кухня 1"), first.scenes.first())
        assertEquals(PAGE_SIZE, first.scenes.size)
        assertEquals(listOf(SceneSummary("6", "Кухня 6")), second.scenes)
        assertNull(second.next)

        val firstRequest = server.takeRequest()
        assertEquals("POST", firstRequest.method)
        assertEquals("/v1/$parent:runQuery", firstRequest.path)
        assertEquals("Bearer token", firstRequest.getHeader("Authorization"))
        assertEquals("application/json", firstRequest.getHeader("Content-Type")?.substringBefore(';'))
        val firstQuery = Json.parseToJsonElement(firstRequest.body.readUtf8())
            .jsonObject.getValue("structuredQuery").jsonObject
        val order = firstQuery.getValue("orderBy").jsonArray
        assertEquals("DESCENDING", order.first().jsonObject.getValue("direction").jsonPrimitive.content)
        val bounds = firstQuery.getValue("where").jsonObject.getValue("compositeFilter").jsonObject
            .getValue("filters").jsonArray.map {
                it.jsonObject.getValue("fieldFilter").jsonObject.getValue("value").jsonObject
                    .getValue("stringValue").jsonPrimitive.content
            }
        assertEquals(listOf("кух", "куц"), bounds)
        assertEquals((PAGE_SIZE + 1).toString(), firstQuery.getValue("limit").jsonPrimitive.content)
        val secondQuery = Json.parseToJsonElement(server.takeRequest().body.readUtf8())
            .jsonObject.getValue("structuredQuery").jsonObject
        val cursor = secondQuery.getValue("startAt").jsonObject.getValue("values").jsonArray
        assertEquals("кухня $PAGE_SIZE", cursor.first().jsonObject.getValue("stringValue").jsonPrimitive.content)
        assertEquals("$parent/scenes/$PAGE_SIZE", cursor.last().jsonObject.getValue("referenceValue").jsonPrimitive.content)
    }

    @Test
    fun handlesEmptyListAndReadsAndWritesNotes() = runBlocking {
        server.enqueue(MockResponse().setBody("""[{"readTime":"2026-11-01T00:00:00Z"}]"""))
        server.enqueue(MockResponse().setBody(document(1, "Сцена")))
        server.enqueue(MockResponse().setBody("""{"writeResults":[{"updateTime":"2026-11-02T00:00:00Z"}]}"""))
        val repository = repository()
        assertTrue(repository.loadScenePage("", ascending = true).scenes.isEmpty())
        val scene = repository.get("1")
        assertEquals(SceneSummary("1", "Сцена"), scene.summary)
        val saved = repository.saveNotes(scene, listOf(Note("n1", "Текст")))
        assertEquals("2026-11-02T00:00:00Z", saved.version)

        server.takeRequest()
        val get = server.takeRequest()
        assertEquals("GET", get.method)
        assertEquals("/v1/$parent/scenes/1", get.path)
        val write = server.takeRequest()
        assertEquals("POST", write.method)
        assertEquals("/v1/projects/lab-project/databases/(default)/documents:commit", write.path)
        val operation = Json.parseToJsonElement(write.body.readUtf8()).jsonObject
            .getValue("writes").jsonArray.single().jsonObject
        assertEquals("notes", operation.getValue("updateMask").jsonObject
            .getValue("fieldPaths").jsonArray.single().jsonPrimitive.content)
        assertEquals(scene.version, operation.getValue("currentDocument").jsonObject
            .getValue("updateTime").jsonPrimitive.content)
        assertTrue(operation.getValue("update").toString().contains("Текст"))
    }

    @Test
    fun mapsHttpFailuresEvenWithInvalidErrorBodies() = runBlocking {
        for ((status, problem) in mapOf(
            401 to NetworkProblem.SIGN_IN,
            403 to NetworkProblem.FORBIDDEN,
            404 to NetworkProblem.NOT_FOUND,
            409 to NetworkProblem.CONFLICT,
            500 to NetworkProblem.UNAVAILABLE
        )) {
            server.enqueue(MockResponse().setResponseCode(status).setBody("<html>invalid JSON</html>"))
            assertEquals(problem, failure { repository().loadScenePage("", ascending = true) }.problem)
        }
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "5"))
        val before = System.currentTimeMillis()
        val error = failure { repository().loadScenePage("", ascending = true) }
        assertEquals(NetworkProblem.RATE_LIMIT, error.problem)
        assertTrue(error.retryAtMillis >= before + 5_000)
    }

    @Test
    fun mapsMalformedSuccessAndTimeout() = runBlocking {
        val client = OkHttpClient.Builder().readTimeout(300, TimeUnit.MILLISECONDS).build()
        server.enqueue(MockResponse().setBody("[broken"))
        assertEquals(NetworkProblem.INVALID_DATA, failure { repository().loadScenePage("", true) }.problem)
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        assertEquals(NetworkProblem.TIMEOUT, failure { repository(client).loadScenePage("", true) }.problem)
    }

    @Test
    fun mapsFirestoreWritePreconditionFailureAsConflict() = runBlocking {
        val scene = CloudScene(SceneSummary("1", "Кухня"), emptyList(), "2026-11-01T00:00:00Z")
        server.enqueue(MockResponse().setResponseCode(400)
            .setBody("""{"error":{"status":"FAILED_PRECONDITION"}}"""))
        assertEquals(NetworkProblem.CONFLICT, failure { repository().saveNotes(scene, emptyList()) }.problem)
    }

    @Test
    fun retriesReadUpToTwoTimesAndDoesNotRetryWrites() = runBlocking {
        repeat(3) { server.enqueue(MockResponse().setResponseCode(503)) }
        assertEquals(NetworkProblem.UNAVAILABLE, failure { repository().loadScenePage("", true) }.problem)
        assertEquals(3, server.requestCount)
        server.enqueue(MockResponse().setResponseCode(503))
        assertEquals(NetworkProblem.UNAVAILABLE, failure { repository().create("1", "Сцена") }.problem)
        assertEquals(4, server.requestCount)
    }

    @Test
    fun cancelsHttpCallWhenOldSearchIsCancelled() = runBlocking {
        val cancelled = CountDownLatch(1)
        val client = OkHttpClient.Builder().eventListener(object : EventListener() {
            override fun canceled(call: Call) {
                cancelled.countDown()
            }
        }).build()
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val oldSearch = async(start = CoroutineStart.UNDISPATCHED) {
            repository(client).loadScenePage("старый", ascending = true)
        }
        assertNotNull(server.takeRequest(3, TimeUnit.SECONDS))
        oldSearch.cancelAndJoin()
        assertTrue(oldSearch.isCancelled)
        assertTrue(cancelled.await(3, TimeUnit.SECONDS))
    }

    private fun repository(client: OkHttpClient = OkHttpClient()): FirestoreScenes {
        val json = Json { ignoreUnknownKeys = true }
        val api = createFirestoreRetrofit(server.url("/v1/").toString(), client, json)
            .create(FirestoreApi::class.java)
        return FirestoreScenes(api, { FirebaseSession("lab-project", "user-1", "token") }, json)
    }

    private fun document(id: Int, title: String) =
        """{"name":"$parent/scenes/$id","fields":{"name":{"stringValue":"$title"},"nameSearch":{"stringValue":"${title.lowercase()}"}},"updateTime":"2026-11-01T00:00:00Z"}"""

    private suspend fun failure(action: suspend () -> Unit): SceneNetworkException {
        try {
            action()
        } catch (error: SceneNetworkException) {
            return error
        }
        error("Request was expected to fail")
    }
}
