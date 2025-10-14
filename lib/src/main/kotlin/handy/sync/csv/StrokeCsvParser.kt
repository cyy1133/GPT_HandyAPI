package handy.sync.csv

import handy.sync.model.StrokePlan
import handy.sync.model.StrokeSample

/**
 * Parses stroke CSV files containing `time_ms,position` columns.
 */
class StrokeCsvParser {
    fun parse(csv: String): StrokePlan {
        val samples = csv.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot { it.startsWith("#") }
            .dropWhile { looksLikeHeader(it) }
            .map { line ->
                val parts = line.split(',', ';', '\t')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                require(parts.size >= 2) { "Invalid stroke row: '$line'" }
                val timeMs = parts[0].toLongOrNull()
                    ?: error("Stroke timestamp is not a number: '${parts[0]}'")
                val position = parts[1].toDoubleOrNull()
                    ?: error("Stroke position is not a number: '${parts[1]}'")
                StrokeSample(timeMs = timeMs, position = position)
            }
            .toList()

        require(samples.isNotEmpty()) { "No stroke samples parsed from CSV" }
        val durationMs = samples.maxOf { it.timeMs }
        return StrokePlan(durationMs = durationMs, samples = samples)
    }

    private fun looksLikeHeader(line: String): Boolean {
        val normalized = line.lowercase()
        return normalized.contains("time") && normalized.contains("position")
    }
}
