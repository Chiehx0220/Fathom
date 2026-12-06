package io.github.aedev.flow.localserver

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.StreamInfo
import io.github.aedev.flow.content.StreamInfoItem
import io.github.aedev.flow.data.model.isYouTubeServiceId
import io.github.aedev.flow.data.recommendation.FeedExclusions
import io.github.aedev.flow.data.recommendation.FlowNeuroEngine
import io.github.aedev.flow.data.recommendation.InteractionType
import io.github.aedev.flow.data.repository.WatchRelatedPages
import io.github.aedev.flow.player.PlayerRelatedVideosPolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Collections
import java.util.IdentityHashMap
import io.github.aedev.flow.data.model.Video as FlowVideo

/** FlowNeuro reorder; original order on failure. */
fun HistoryDbHelper.rankWithFlowNeuro(items: List<InfoItem>): List<InfoItem> {
    val streamItems = items.filterIsInstance<StreamInfoItem>()
    if (streamItems.isEmpty()) return items
    return try {
        runBlocking {
            ensureFlowNeuroInitialized()
            val userSubs = subscriptionRepository().getAllSubscriptionIds()

            val videoById = LinkedHashMap<String, StreamInfoItem>()
            val videos = ArrayList<FlowVideo>(streamItems.size)
            for (item in streamItems) {
                val video = item.toFlowVideo()
                if (video.id.isNotBlank() && !videoById.containsKey(video.id)) {
                    videoById[video.id] = item
                    videos.add(video)
                }
            }
            if (videos.isEmpty()) return@runBlocking items

            val ranked = FlowNeuroEngine.rank(videos, userSubs)
            val rankedItems: List<InfoItem> = ranked.mapNotNull { videoById[it.id] }

            val rankedSet = Collections.newSetFromMap(IdentityHashMap<InfoItem, Boolean>())
            rankedSet.addAll(rankedItems)
            val leftovers = items.filter { it !in rankedSet }

            rankedItems + leftovers
        }
    } catch (e: Exception) {
        serverLog("FlowNeuro ranking failed, falling back to original order: " + e.message)
        items
    }
}

/** Click/watch signal → FlowNeuroEngine. Best-effort. */
fun HistoryDbHelper.reportFlowNeuroInteraction(
    info: StreamInfo,
    type: InteractionType,
    percentWatched: Float = 0f,
) {
    try {
        runBlocking {
            ensureFlowNeuroInitialized()
            FlowNeuroEngine.onVideoInteraction(info.toFlowVideo(), type, percentWatched)
        }
    } catch (e: Exception) {
        serverLog("FlowNeuro interaction-signal error: " + e.message)
    }
}

private const val RELATED_MORE = "yt:rel:"

/**
 * YouTube watch-page related page: app lane paging ([WatchRelatedPages]), up-next first.
 * First-page candidate fallback; continuation failure: throw (client retry); foreign cursor: end.
 */
internal fun HistoryDbHelper.youTubeRelated(
    videoUrl: String,
    serviceId: Int,
    nextPage: Page?,
): ListPage {
    val end = ListPage(emptyList(), null)
    if (!serviceId.isYouTubeServiceId) return end
    val token = nextPage?.url.orEmpty()
    if (nextPage != null && !token.startsWith(RELATED_MORE)) return end
    val videoId = LocalServerMedia.getVideoId(videoUrl)
    val repo = youTubeRepository()
    // Collaborator avatar stacks: unused by the web client.
    val pages = WatchRelatedPages(repo, collabLookups = 0)
    val page = blockingWithin { if (nextPage == null) pages.firstPage(videoId) else pages.nextPage(token.removePrefix(RELATED_MORE)) }
    check(page != null || nextPage == null) { "YouTube related page unavailable" }
    val candidates = page?.videos ?: blockingWithin { repo.getRelatedCandidates(videoId) }.orEmpty()
    val exclusions = blockingWithin { currentFeedExclusions() } ?: FeedExclusions.NONE
    val videos =
        PlayerRelatedVideosPolicy
            .sanitize(videoId, candidates, shortsEnabled = !isOn(PhoneToggle.HIDE_SHORTS))
            .withoutExcluded(exclusions)
    return ListPage(
        PlayerRelatedVideosPolicy.upNextFirst(videos, page?.upNextVideoId).map { it.toStreamInfoItem(serviceId) },
        page?.continuation?.let { Page(RELATED_MORE + it) },
    )
}

/** Bounded related request; failure or timeout: null. */
private fun <T> blockingWithin(request: suspend () -> T): T? =
    runBlocking { runCatching { withTimeoutOrNull(RELATED_TIMEOUT_MS) { request() } }.getOrNull() }

private const val RELATED_TIMEOUT_MS = 10_000L
