package io.github.aedev.flow.data.source

import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.serviceIdOfVideo
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.homeContentSourceFilter
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.isBilibiliServiceId
import io.github.aedev.flow.data.model.serviceId
import io.github.aedev.flow.data.repository.YouTubeRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Service dispatch per video; Home-filtered discovery. */
@Singleton
class VideoSources(
    private val sources: List<VideoSource>,
    private val homeFilter: suspend () -> HomeContentSourceFilter = { HomeContentSourceFilter.MIX },
) {
    @Inject
    constructor(youtube: YouTubeVideoSource, bilibili: BilibiliVideoSource, preferences: PlayerPreferences) :
        this(listOf(youtube, bilibili), { preferences.homeContentSourceFilter.first() })

    fun forFilter(filter: HomeContentSourceFilter): List<VideoSource> = sources.filter { filter.allows(it.serviceId) }

    /** Home source of the running build. */
    suspend fun homeSource(): HomeContentSourceFilter = homeFilter()

    /** Discovery search page, Home services; [youtube]: paged, others: first page only. */
    suspend fun searchPage(
        query: String,
        continuation: String?,
        youtube: suspend (query: String, continuation: String?) -> Result<Pair<List<Video>, String?>>,
    ): Result<Pair<List<Video>, String?>> =
        coroutineScope {
            val (youtubeSource, others) = forFilter(homeFilter()).partition { it.serviceId == ServiceIds.YOUTUBE }
            val found = others.filter { continuation == null }.map { source -> async { source.search(query) } }
            val page = if (youtubeSource.isEmpty()) Result.success(emptyList<Video>() to null) else youtube(query, continuation)
            val extra = found.awaitAll().flatten()
            page.map { (videos, next) -> videos + extra to next }
        }

    /** Searches over Home services; per-service query shape. */
    suspend fun searchAll(
        queries: List<String>,
        filter: SearchFilter,
    ): List<Video> =
        coroutineScope {
            forFilter(homeFilter())
                .flatMap { source -> source.queriesFor(queries, filter).map { query -> async { source.search(query, filter) } } }
                .awaitAll()
                .flatten()
        }

    fun forService(serviceId: Int): VideoSource? = sources.firstOrNull { it.serviceId == serviceId }

    /** Id shape over saved service id. */
    fun forVideo(
        videoId: String,
        savedServiceId: Int = ServiceIds.YOUTUBE,
    ): VideoSource? = forService(serviceIdOfVideo(videoId, savedServiceId))

    fun forVideo(video: Video): VideoSource? = forVideo(video.id, video.serviceId)

    /** Home related lane; non-YouTube: own source, else [youtube] feed candidates. */
    suspend fun related(
        videoId: String,
        youtube: YouTubeRepository,
    ): List<Video> =
        if (serviceIdOfVideo(videoId).isBilibiliServiceId) {
            forService(BILIBILI_SERVICE_ID)?.related(videoId).orEmpty()
        } else {
            youtube.getRelatedCandidates(videoId, forFeed = true)
        }
}
