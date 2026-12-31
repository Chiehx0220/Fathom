package io.github.aedev.flow.data.source

import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.repository.YouTubeRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YouTubeVideoSource
    @Inject
    constructor(
        private val repository: YouTubeRepository,
    ) : VideoSource {
        override val serviceId: Int = ServiceIds.YOUTUBE

        override suspend fun search(
            query: String,
            filter: SearchFilter,
        ): List<Video> = boundedOrEmpty(TIMEOUT_MS) { repository.searchVideos(query, params = filter.params).first }

        override suspend fun related(videoId: String): List<Video> = boundedOrEmpty(TIMEOUT_MS) { repository.getRelatedCandidates(videoId) }

        private companion object {
            const val TIMEOUT_MS = 6_000L
        }
    }
