package com.by.syncope28.arnotes.data.remote

import com.by.syncope28.arnotes.feature.scenes.R
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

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

@Serializable
private data class FirestoreErrorBody(val error: FirestoreError)

@Serializable
private data class FirestoreError(val status: String)

internal fun invalidData(): Nothing = throw SceneNetworkException(NetworkProblem.INVALID_DATA)

internal fun failedPrecondition(body: String, json: Json): Boolean =
    try {
        json.decodeFromString<FirestoreErrorBody>(body).error.status == "FAILED_PRECONDITION"
    } catch (_: SerializationException) {
        false
    }

internal fun httpError(status: Int, retryAfter: String?): SceneNetworkException {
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
