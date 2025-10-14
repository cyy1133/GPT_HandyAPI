package handy.sync

import handy.sync.api.HandyApiClient
import handy.sync.api.PlaybackMode
import handy.sync.audio.AudioStreamManager
import handy.sync.model.StrokePlanMismatchException
import handy.sync.model.SyncSession
import handy.sync.nfc.NfcLinkParser
import handy.sync.repository.StrokeRepository
import kotlin.math.abs

class HandySyncCoordinator(
    private val nfcParser: NfcLinkParser,
    private val strokeRepository: StrokeRepository,
    private val audioStreamManager: AudioStreamManager,
    private val apiClient: HandyApiClient,
    private val acceptableMismatchMs: Long = 250,
) {
    suspend fun handleNfcPayload(payload: String): SyncSession {
        val nfcPayload = nfcParser.parse(payload)
        val strokePlan = strokeRepository.fetch(nfcPayload.strokeUrl)
        val audioMetadata = audioStreamManager.fetchMetadata(nfcPayload.audioUrl)

        val audioDuration = audioMetadata.durationMs
        if (audioDuration != null) {
            val delta = abs(audioDuration - strokePlan.durationMs)
            if (delta > acceptableMismatchMs) {
                throw StrokePlanMismatchException(
                    "Audio duration ${audioDuration}ms differs from stroke plan ${strokePlan.durationMs}ms"
                )
            }
        }

        apiClient.syncSet(strokePlan)
        apiClient.syncPrepare(
            audioUrl = nfcPayload.audioUrl,
            estimatedDurationMs = strokePlan.durationMs,
            mode = PlaybackMode.STREAM,
        )
        apiClient.syncPlay()

        return SyncSession(
            audioUrl = nfcPayload.audioUrl.toString(),
            strokeCount = strokePlan.samples.size,
            durationMs = strokePlan.durationMs,
        )
    }
}
