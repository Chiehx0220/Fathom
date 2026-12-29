package io.github.aedev.flow.data.source

import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.serviceIdOfVideo
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.homeContentSourceFilter
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.isBilibiliServiceId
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

    /** Discovery fan-out over Home-filter services; YouTube via [youtube]. */
    suspend fun search(
        query: String,
        youtube: suspend (String) -> List<Video>,
    ): List<Video> =
        coroutineScope {
            forFilter(homeFilter())
                .map { source ->
                    async { if (source.serviceId == ServiceIds.YOUTUBE) youtube(query) else source.search(query) }
                }.awaitAll()
                .flatten()
        }

    fun forService(serviceId: Int): VideoSource? = sources.firstOrNull { it.serviceId == serviceId }

    /** Id shape over saved service id. */
    fun forVideo(
        videoId: String,
        savedServiceId: Int = ServiceIds.YOUTUBE,
    ): VideoSource? = forService(serviceIdOfVideo(videoId, savedServiceId))

    fun forVideo(video: Video): VideoSource? = forVideo(video.id, video.serviceId)

    /** Home related lane: own source for non-YouTube ids, else the feed candidates of [youtube]. */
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
