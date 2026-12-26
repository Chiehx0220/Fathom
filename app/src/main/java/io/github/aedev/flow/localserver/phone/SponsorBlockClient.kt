package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.repository.SponsorBlockRepository
import io.github.aedev.flow.localserver.serverLog
import kotlinx.coroutines.runBlocking

/** Native `SponsorBlockRepository` bridge (proxy-aware); preview/filler and POI segments excluded. */
object SponsorBlockClient {
    data class Segment(
        val startMs: Long,
        val endMs: Long,
        // Category id: web marker CSS class and label key.
        val category: String,
    )

    /** Blocking: background thread only. */
    @JvmStatic
    fun fetchSegments(videoId: String): List<Segment> {
        if (videoId.isBlank()) return emptyList()
        return try {
            runBlocking {
                SponsorBlockRepository()
                    .getSegments(videoId)
                    .filter { it.actionType == "skip" }
                    .map { Segment((it.startTime * 1000).toLong(), (it.endTime * 1000).toLong(), it.category) }
            }
        } catch (e: Exception) {
            serverLog("SponsorBlock fetch failed for $videoId: ${e.message}")
            emptyList()
        }
    }
}
