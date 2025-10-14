package handy.sync

import handy.sync.api.HandyApiClient
import handy.sync.api.PlaybackMode
import handy.sync.api.SyncPlayRequest
import handy.sync.api.SyncPrepareRequest
import handy.sync.api.SyncSetRequest
import handy.sync.audio.AudioStreamManager
import handy.sync.csv.StrokeCsvParser
import handy.sync.nfc.NfcLinkParser
import handy.sync.repository.StrokeRepository
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random
import kotlin.test.assertEquals

class HandySyncCoordinatorTest {
    private lateinit var assetServer: MockWebServer
    private lateinit var apiServer: MockWebServer

    private val json = Json { ignoreUnknownKeys = true }

    @BeforeEach
    fun setUp() {
        assetServer = MockWebServer().apply { start() }
        apiServer = MockWebServer().apply { start() }
    }

    @AfterEach
    fun tearDown() {
        assetServer.shutdown()
        apiServer.shutdown()
    }

    @Test
    fun `streams audio and strokes triggered by NFC payload`() = runTest {
        val durationMs = 2_000L
        val strokeCsv = generateRandomStrokeCsv(durationMs = durationMs, sampleCount = 120)
        val wavBytes = generateSilenceWav(durationMs.toInt())

        val strokeUrl = assetServer.url("/strokes.csv")
        val audioUrl = assetServer.url("/audio.wav")

        assetServer.enqueue(MockResponse().setHeader("Content-Type", "text/csv").setBody(strokeCsv))
        assetServer.enqueue(MockResponse().setHeader("Content-Type", "audio/wav").setBody(Buffer().write(wavBytes)))

        repeat(3) {
            apiServer.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("""{"success":true}"""))
        }

        val httpClient = OkHttpClient.Builder().build()
        val apiClient = HandyApiClient(
            baseUrl = apiServer.url("/"),
            deviceKey = "test-device",
            client = httpClient,
        )
        val coordinator = HandySyncCoordinator(
            nfcParser = NfcLinkParser(),
            strokeRepository = StrokeRepository(httpClient, StrokeCsvParser()),
            audioStreamManager = AudioStreamManager(httpClient),
            apiClient = apiClient,
            acceptableMismatchMs = 500,
        )

        val payload = buildQueryPayload(audioUrl.toString(), strokeUrl.toString())
        val session = coordinator.handleNfcPayload(payload)

        assertEquals(audioUrl.toString(), session.audioUrl)
        assertEquals(120, session.strokeCount)
        assertEquals(durationMs, session.durationMs)

        val strokeRequest = apiServer.takeRequest()
        val prepareRequest = apiServer.takeRequest()
        val playRequest = apiServer.takeRequest()

        assertEquals("/syncSet", strokeRequest.path)
        assertEquals("PUT", strokeRequest.method)
        val setDto = json.decodeFromString(SyncSetRequest.serializer(), strokeRequest.body.readUtf8())
        assertEquals(durationMs, setDto.durationMs)
        assertEquals(120, setDto.strokes.size)

        assertEquals("/syncPrepare", prepareRequest.path)
        val prepareDto = json.decodeFromString(SyncPrepareRequest.serializer(), prepareRequest.body.readUtf8())
        assertEquals(audioUrl.toString(), prepareDto.contentUrl)
        assertEquals(durationMs, prepareDto.estimatedDurationMs)
        assertEquals(PlaybackMode.STREAM, prepareDto.playbackMode)

        assertEquals("/syncPlay", playRequest.path)
        val playDto = json.decodeFromString(SyncPlayRequest.serializer(), playRequest.body.readUtf8())
        assertEquals(0L, playDto.startAtMs)

        val strokeAssetRequest = assetServer.takeRequest()
        val audioAssetRequest = assetServer.takeRequest()
        assertEquals("/strokes.csv", strokeAssetRequest.path)
        assertEquals("/audio.wav", audioAssetRequest.path)
    }

    private fun buildQueryPayload(audioUrl: String, strokeUrl: String): String {
        val audio = URLEncoder.encode(audioUrl, Charsets.UTF_8.name())
        val strokes = URLEncoder.encode(strokeUrl, Charsets.UTF_8.name())
        return "audio=$audio&strokes=$strokes"
    }

    private fun generateRandomStrokeCsv(durationMs: Long, sampleCount: Int, seed: Int = 1234): String {
        val random = Random(seed)
        val step = if (sampleCount <= 1) durationMs else durationMs / (sampleCount - 1)
        return buildString {
            appendLine("time_ms,position")
            for (i in 0 until sampleCount) {
                val t = if (i == sampleCount - 1) durationMs else step * i
                val position = random.nextDouble(0.0, 100.0)
                appendLine("$t,${"%.2f".format(position)}")
            }
        }
    }

    private fun generateSilenceWav(durationMs: Int, sampleRate: Int = 44_100, channels: Int = 1): ByteArray {
        val bytesPerSample = 2
        val totalSamples = (durationMs / 1000.0 * sampleRate).toInt()
        val dataSize = totalSamples * channels * bytesPerSample
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray())
        buffer.putInt(36 + dataSize)
        buffer.put("WAVE".toByteArray())
        buffer.put("fmt ".toByteArray())
        buffer.putInt(16)
        buffer.putShort(1) // PCM
        buffer.putShort(channels.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * channels * bytesPerSample)
        buffer.putShort((channels * bytesPerSample).toShort())
        buffer.putShort((bytesPerSample * 8).toShort())
        buffer.put("data".toByteArray())
        buffer.putInt(dataSize)
        repeat(dataSize) { buffer.put(0) }
        return buffer.array()
    }
}
