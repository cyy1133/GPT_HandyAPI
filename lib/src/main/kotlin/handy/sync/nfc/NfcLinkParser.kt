package handy.sync.nfc

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Parses NFC payloads that describe where to fetch audio and stroke CSV assets. */
class NfcLinkParser(
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    fun parse(payload: String): NfcPayload {
        val trimmed = payload.trim()
        return if (trimmed.startsWith("{")) {
            parseJson(trimmed)
        } else {
            parseQueryLike(trimmed)
        }
    }

    private fun parseJson(raw: String): NfcPayload {
        val dto = json.decodeFromString<NfcLinkDto>(raw)
        return dto.toDomain()
    }

    private fun parseQueryLike(raw: String): NfcPayload {
        val query = raw.substringAfter('?', raw)
        val params = query.split('&')
            .mapNotNull { pair ->
                if (pair.isBlank()) return@mapNotNull null
                val parts = pair.split('=')
                if (parts.size != 2) return@mapNotNull null
                val key = parts[0].trim().lowercase()
                val value = decode(parts[1])
                key to value
            }
            .toMap()

        val audio = params["audio"]
            ?: error("NFC payload missing 'audio' parameter: $raw")
        val strokes = params["strokes"] ?: params["stroke"]
            ?: error("NFC payload missing 'strokes' parameter: $raw")
        return NfcPayload(audioUrl = audio.requireHttpUrl(), strokeUrl = strokes.requireHttpUrl())
    }

    private fun decode(value: String): String =
        value.replace('+', ' ').let { java.net.URLDecoder.decode(it, Charsets.UTF_8.name()) }

}

@Serializable
private data class NfcLinkDto(
    @SerialName("audio") val audioUrl: String,
    @SerialName("strokes") val strokeUrl: String,
)

/** Holds remote asset URLs resolved from NFC data. */
data class NfcPayload(
    val audioUrl: HttpUrl,
    val strokeUrl: HttpUrl,
)

private fun NfcLinkDto.toDomain(): NfcPayload = NfcPayload(
    audioUrl = audioUrl.requireHttpUrl(),
    strokeUrl = strokeUrl.requireHttpUrl(),
)

private fun String.requireHttpUrl(): HttpUrl =
    this.toHttpUrlOrNull() ?: error("Value is not a valid HTTP/HTTPS URL: $this")
