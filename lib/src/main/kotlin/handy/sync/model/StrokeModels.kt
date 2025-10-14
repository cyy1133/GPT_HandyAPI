package handy.sync.model

import kotlin.math.roundToInt

/**
 * A single position command for The Handy device.
 *
 * @param timeMs absolute time from playback start in milliseconds.
 * @param position relative position in the range [0.0, 100.0].
 */
data class StrokeSample(
    val timeMs: Long,
    val position: Double,
) {
    init {
        require(timeMs >= 0) { "timeMs must be >= 0" }
        require(position in 0.0..100.0) { "position must be inside 0-100 percent" }
    }
}

/**
 * A parsed stroke plan with a fixed duration that mirrors the accompanying audio track.
 */
data class StrokePlan(
    val durationMs: Long,
    val samples: List<StrokeSample>,
) {
    init {
        require(durationMs > 0) { "durationMs must be > 0" }
        require(samples.isNotEmpty()) { "samples cannot be empty" }
        val lastTime = samples.maxOf { it.timeMs }
        require(lastTime <= durationMs + 5) {
            "Stroke samples exceed plan duration by ${lastTime - durationMs} ms"
        }
    }

    /** Returns the number of samples per second rounded to the nearest integer. */
    val samplesPerSecond: Int
        get() = (samples.size.toDouble() / (durationMs.toDouble() / 1000.0)).roundToInt()
}

/**
 * Output returned by [handy.sync.HandySyncCoordinator] after successfully preparing playback.
 */
data class SyncSession(
    val audioUrl: String,
    val strokeCount: Int,
    val durationMs: Long,
)

class StrokePlanMismatchException(message: String) : IllegalStateException(message)
