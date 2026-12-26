package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.localserver.media.LocalServerMedia
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

internal val pageStage = PageStage(watchRelay)

/** Pages playing right now: view to video. */
internal class PageStage(
    private val relay: WatchRelay,
) {
    private val playing = MutableStateFlow(emptyMap<String, String>())

    /**
     * Stopping hands over the final position before the page leaves, so a waiting [awaitYield] sees
     * it. History is written by the page's progress report.
     */
    fun update(
        view: String,
        videoUrl: String,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
    ) {
        if (!isPlaying && view in playing.value && durationMs > 0) relay.hand(view, videoUrl, positionMs, durationMs)
        val videoId = LocalServerMedia.getVideoId(videoUrl)
        playing.update { if (isPlaying) it + (view to videoId) else it - view }
    }

    /** Pages gone with their connection. */
    fun leave(views: Set<String>) = playing.update { it - views }

    /** Suspends until no page plays [videoUrl], at most [timeoutMs]; immediate when none does. */
    suspend fun awaitYield(
        videoUrl: String,
        timeoutMs: Long,
    ) {
        val videoId = LocalServerMedia.getVideoId(videoUrl)
        withTimeoutOrNull(timeoutMs) { playing.first { videoId !in it.values } }
    }
}
