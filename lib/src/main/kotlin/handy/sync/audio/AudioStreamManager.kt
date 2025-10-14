package handy.sync.audio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import javax.sound.sampled.AudioSystem

class AudioStreamManager(
    private val client: OkHttpClient,
    private val durationEstimator: AudioDurationEstimator = JavaxAudioDurationEstimator(),
) {
    suspend fun fetchMetadata(url: HttpUrl): AudioStreamMetadata {
        val request = Request.Builder().url(url).get().build()
        return withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Unable to download audio (${response.code}) from $url")
                }
                val bytes = response.body?.bytes() ?: error("Audio stream missing body")
                val mimeType = response.body?.contentType()?.toString()
                val durationMs = durationEstimator.estimateDurationMs(bytes)
                AudioStreamMetadata(
                    url = url,
                    durationMs = durationMs,
                    contentLength = bytes.size.toLong(),
                    mimeType = mimeType,
                    bytes = bytes,
                )
            }
        }
    }
}

data class AudioStreamMetadata(
    val url: HttpUrl,
    val durationMs: Long?,
    val contentLength: Long,
    val mimeType: String?,
    val bytes: ByteArray,
)

fun interface AudioDurationEstimator {
    fun estimateDurationMs(bytes: ByteArray): Long?
}

class JavaxAudioDurationEstimator : AudioDurationEstimator {
    override fun estimateDurationMs(bytes: ByteArray): Long? =
        runCatching {
            AudioSystem.getAudioInputStream(ByteArrayInputStream(bytes)).use { stream ->
                val format = stream.format
                if (format.frameRate <= 0) return null
                val frameLength = stream.frameLength
                if (frameLength <= 0) return null
                ((frameLength.toDouble() / format.frameRate) * 1000).toLong()
            }
        }.getOrNull()
}
