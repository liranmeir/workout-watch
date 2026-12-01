package com.liranmeir.workoutwatch

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/* Client for the workout-tracker watch API (/api/watch/*, see docs/watch-api.md there). */

@Serializable
data class WorkoutItem(val id: Int, val name: String, val day: String? = null, val today: Boolean = false)

@Serializable
data class OpenSession(val id: Int, val workoutId: Int, val name: String, val startedAt: String)

@Serializable
data class Home(val workouts: List<WorkoutItem>, val openSession: OpenSession? = null)

@Serializable
data class StartResult(val sessionId: Int)

@Serializable
data class SessionInfo(
    val id: Int,
    val workoutId: Int,
    val name: String,
    val startedAt: String,
    val finishedAt: String? = null,
)

@Serializable
data class Step(
    val key: String,
    val exerciseId: Int,
    val setIndex: Int,
    val setNumber: Int,
    val totalSets: Int,
    val name: String,
    val section: String,
    val kind: String,
    val reps: String,
    val pair: String? = null,
    val timedSeconds: Int? = null,
    val timedRounds: Int = 1,
    val restSec: Int = 0,
    val cues: List<String> = emptyList(),
    val done: Boolean = false,
    val weight: Double? = null,
    val weightLogged: Boolean = false,
) {
    val isCheck get() = kind == "check"
}

@Serializable
data class SessionState(
    val session: SessionInfo,
    val steps: List<Step>,
    val nextIndex: Int,
    val doneCount: Int,
)

class ApiException(val status: Int, message: String) : Exception(message)

class WatchApi(private val baseUrl: String, private val token: String) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonType = "application/json".toMediaType()
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun home(): Home = json.decodeFromString(call("GET", "/api/watch/home"))

    suspend fun start(workoutId: Int): Int =
        json.decodeFromString<StartResult>(
            call("POST", "/api/watch/sessions", buildJsonObject { put("workoutId", workoutId) }.toString()),
        ).sessionId

    suspend fun session(id: Int): SessionState = json.decodeFromString(call("GET", "/api/watch/sessions/$id"))

    suspend fun setDone(sessionId: Int, exerciseId: Int, setIndex: Int, done: Boolean) {
        call(
            "POST", "/api/watch/sessions/$sessionId/sets",
            buildJsonObject {
                put("exerciseId", exerciseId)
                put("setIndex", setIndex)
                put("done", done)
            }.toString(),
        )
    }

    suspend fun setWeight(sessionId: Int, exerciseId: Int, weight: Double?) {
        call(
            "PUT", "/api/watch/sessions/$sessionId/weight",
            buildJsonObject {
                put("exerciseId", exerciseId)
                put("weight", weight)
            }.toString(),
        )
    }

    suspend fun finish(sessionId: Int) {
        call("POST", "/api/watch/sessions/$sessionId/finish")
    }

    private suspend fun call(method: String, path: String, body: String? = null): String =
        withContext(Dispatchers.IO) {
            val reqBody = when {
                body != null -> body.toRequestBody(jsonType)
                method == "GET" -> null
                else -> "{}".toRequestBody(jsonType)
            }
            val req = Request.Builder()
                .url(baseUrl.trimEnd('/') + path)
                .header("Authorization", "Bearer $token")
                .method(method, reqBody)
                .build()
            http.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) throw ApiException(res.code, "HTTP ${res.code}: $text")
                text
            }
        }
}
