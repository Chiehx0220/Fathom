package io.github.aedev.flow.localserver.source

import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.recommendation.FeedExclusions
import io.github.aedev.flow.data.repository.WatchRelatedPages
import io.github.aedev.flow.localserver.phone.PhoneData
import io.github.aedev.flow.localserver.phone.PhoneToggle
import io.github.aedev.flow.localserver.phone.currentFeedExclusions
import io.github.aedev.flow.player.PlayerRelatedVideosPolicy
import io.github.aedev.flow.utils.optional
import kotlinx.coroutines.flow.first

/** Watch-page related lane: app paging ([WatchRelatedPages]), up-next first; continuation `yt:rel:<token>`. */
internal object LocalServerYouTubeRelated {
    private const val MORE = "yt:rel:"
    private const val TIMEOUT_MS = 10_000L

    /** First-page candidate fallback; continuation failure: throw (client retry). */
    suspend fun page(
        phone: PhoneData,
        videoId: String,
        nextPage: Page?,
    ): ListPage {
        val repo = phone.youTubeRepository()
        // Collaborator avatar stacks: unused by the web client.
        val pages = WatchRelatedPages(repo, collabLookups = 0)
        val token = nextPage?.url?.removePrefix(MORE)
        val page = boundedRequest { if (token == null) pages.firstPage(videoId) else pages.nextPage(token) }
        check(page != null || token == null) { "YouTube related page unavailable" }
        val candidates = page?.videos ?: boundedRequest { repo.getRelatedCandidates(videoId) }.orEmpty()
        val exclusions = boundedRequest { currentFeedExclusions() } ?: FeedExclusions.NONE
        val videos =
            PlayerRelatedVideosPolicy
                .sanitize(videoId, candidates, shortsEnabled = !phone.settings.isOn(PhoneToggle.HIDE_SHORTS), exclusions)
        return ListPage(
            PlayerRelatedVideosPolicy.upNextFirst(videos, page?.upNextVideoId).map { it.toStreamInfoItem(ServiceIds.YOUTUBE) },
            page?.continuation?.let { Page(MORE + it) },
        )
    }

    private suspend fun <T> boundedRequest(request: suspend () -> T): T? = optional("Related request", TIMEOUT_MS, request)
}
