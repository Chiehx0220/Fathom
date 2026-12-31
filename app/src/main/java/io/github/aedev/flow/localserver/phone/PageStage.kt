package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.localserver.media.LocalServerMedia
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

internal val pageStage = PageStage()

/** Pages playing right now: view to video id. */
internal class PageStage {
    private val playing = MutableStateFlow(emptyMap<String, String>())

    fun enter(
        view: String,
        videoId: String,
    ) = playing.update { it + (view to videoId) }

    fun leave(view: String) = playing.update { it - view }

    /** Wait until no page plays [videoUrl]; silent for [timeoutMs]: gone, off the stage. */
    suspend fun awaitYield(
        videoUrl: String,
        timeoutMs: Long,
    ) {
        val videoId = LocalServerMedia.getVideoId(videoUrl)
        withTimeoutOrNull(timeoutMs) { playing.first { videoId !in it.values } }
            ?: playing.update { pages -> pages.filterValues { it != videoId } }
    }
}
