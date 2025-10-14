package handy.sync.repository

import handy.sync.csv.StrokeCsvParser
import handy.sync.model.StrokePlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

class StrokeRepository(
    private val client: OkHttpClient,
    private val parser: StrokeCsvParser = StrokeCsvParser(),
) {
    suspend fun fetch(url: HttpUrl): StrokePlan {
        val request = Request.Builder().url(url).get().build()
        val csv = withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Failed to download stroke CSV (${response.code}) from $url")
                }
                response.body?.string() ?: error("Stroke CSV response body is empty")
            }
        }
        return parser.parse(csv)
    }
}
