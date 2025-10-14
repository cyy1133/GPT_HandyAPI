package handy.sync.api

import handy.sync.model.StrokePlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

class HandyApiClient(
    private val baseUrl: HttpUrl,
    private val deviceKey: String,
    private val client: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    suspend fun syncSet(plan: StrokePlan): HandyResponse {
        val payload = SyncSetRequest(
            deviceKey = deviceKey,
            durationMs = plan.durationMs,
            strokes = plan.samples.map { StrokePointDto(at = it.timeMs, position = it.position) },
        )
        return put("syncSet", json.encodeToString(payload))
    }

    suspend fun syncPrepare(
        audioUrl: HttpUrl,
        estimatedDurationMs: Long,
        mode: PlaybackMode = PlaybackMode.STREAM,
    ): HandyResponse {
        val payload = SyncPrepareRequest(
            deviceKey = deviceKey,
            contentUrl = audioUrl.toString(),
            estimatedDurationMs = estimatedDurationMs,
            playbackMode = mode,
        )
        return put("syncPrepare", json.encodeToString(payload))
    }

    suspend fun syncPlay(startAtMs: Long = 0L): HandyResponse {
        val payload = SyncPlayRequest(deviceKey = deviceKey, startAtMs = startAtMs)
        return put("syncPlay", json.encodeToString(payload))
    }

    suspend fun syncStop(): HandyResponse {
        val payload = BasicKeyRequest(deviceKey = deviceKey)
        return put("syncStop", json.encodeToString(payload))
    }

    private suspend fun put(path: String, payload: String): HandyResponse =
        execute(Request.Builder().url(endpoint(path)).put(payload.toRequestBody(JSON_MEDIA_TYPE)))

    private suspend fun execute(requestBuilder: Request.Builder): HandyResponse {
        val request = requestBuilder
            .header("X-Device-Key", deviceKey)
            .build()
        return withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw HandyApiException("Handy API ${response.code} for ${request.url}")
                }
                response.parseHandyResponse(json)
            }
        }
    }

    private fun endpoint(path: String): HttpUrl =
        baseUrl.newBuilder().addPathSegment(path).build()
}

class HandyApiException(message: String) : RuntimeException(message)

@Serializable
data class HandyResponse(
    val success: Boolean,
    val message: String? = null,
)

@Serializable
data class SyncSetRequest(
    val deviceKey: String,
    val durationMs: Long,
    val strokes: List<StrokePointDto>,
)

@Serializable
data class StrokePointDto(
    val at: Long,
    val position: Double,
)

@Serializable
data class SyncPrepareRequest(
    val deviceKey: String,
    @SerialName("url") val contentUrl: String,
    val estimatedDurationMs: Long,
    val playbackMode: PlaybackMode,
)

@Serializable
data class SyncPlayRequest(
    val deviceKey: String,
    val startAtMs: Long,
)

@Serializable
data class BasicKeyRequest(
    val deviceKey: String,
)

@Serializable
enum class PlaybackMode {
    @SerialName("stream")
    STREAM,

    @SerialName("download")
    DOWNLOAD,
}

private fun Response.parseHandyResponse(json: Json): HandyResponse {
    val bodyString = body?.string().orEmpty()
    if (bodyString.isBlank()) {
        return HandyResponse(success = true, message = null)
    }
    return runCatching { json.decodeFromString(HandyResponse.serializer(), bodyString) }
        .getOrElse { HandyResponse(success = true, message = bodyString) }
}
