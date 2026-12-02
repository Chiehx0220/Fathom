package io.github.aedev.flow.data.source

import io.github.aedev.flow.data.model.Video
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

enum class SearchFilter {
    ANY,
    UPLOADED_THIS_WEEK,
    LIVE,
}

/** Per-service video catalogue; timeout or failure yields empty. */
interface VideoSource {
    val serviceId: Int

    suspend fun search(
        query: String,
        filter: SearchFilter = SearchFilter.ANY,
    ): List<Video>

    suspend fun related(videoId: String): List<Video>

    /** Per-filter query selection (query-agnostic services: one). */
    fun queriesFor(
        queries: List<String>,
        filter: SearchFilter,
    ): List<String> = queries
}

internal suspend fun <T> boundedOrEmpty(
    timeoutMs: Long,
    fetch: suspend () -> List<T>,
): List<T> =
    try {
        withTimeoutOrNull(timeoutMs) { fetch() }.orEmpty()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        emptyList()
    }
