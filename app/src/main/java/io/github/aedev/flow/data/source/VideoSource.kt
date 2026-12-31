package io.github.aedev.flow.data.source

import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.innertube.YouTubeSearchParams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** [params]: InnerTube search token of the same filter. */
enum class SearchFilter(
    val params: String?,
) {
    ANY(null),
    UPLOADED_THIS_WEEK(
        YouTubeSearchParams.build(
            contentType = YouTubeSearchParams.ContentType.VIDEO,
            uploadDate = YouTubeSearchParams.UploadDate.THIS_WEEK,
        ),
    ),
    LIVE(
        YouTubeSearchParams.build(
            contentType = YouTubeSearchParams.ContentType.VIDEO,
            features = setOf(YouTubeSearchParams.Feature.LIVE),
        ),
    ),
    ;

    companion object {
        fun of(params: String?): SearchFilter = entries.first { it.params == params }
    }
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
