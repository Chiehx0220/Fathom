package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.content.ChannelInfoItem
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.StreamInfoItem
import io.github.aedev.flow.data.recommendation.FeedExclusions
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.source.toFlowVideo
import io.github.aedev.flow.player.PlayerRelatedVideosPolicy
import kotlinx.coroutines.flow.first

/** Per-surface list rules; playlist unfiltered; subscriptions: subscriptionFeed. */
internal class PhoneFilters(
    private val phone: PhoneData,
) {
    /** Shorts master switch, blocked channels, "Not interested". */
    suspend fun searchVisible(items: List<InfoItem>): List<InfoItem> {
        val exclusions = currentFeedExclusions()
        val hideShorts = phone.settings.isOn(PhoneToggle.HIDE_SHORTS)
        return items.filterNot { (hideShorts && it.isShort) || it.isHiddenBy(exclusions) }
    }

    /** Home, Trending: plus Home hide-watched. */
    suspend fun homeVisible(items: List<InfoItem>): List<InfoItem> =
        searchVisible(items).without(
            watchRule(emptySet()) {
                phone.watching
                    .homeHistory()
                    .first()
                    .watchedVideoIds
            },
        )

    /** Player suggestions: hide-watched alone. */
    suspend fun suggestionVisible(items: List<InfoItem>): List<InfoItem> =
        watchRule(items) {
            val videos = items.filterIsInstance<StreamInfoItem>().map { it.toFlowVideo() }
            val kept = PlayerRelatedVideosPolicy.withoutWatched(videos, phone.graph.watchedSuggestions())
            items.without(videos.mapTo(HashSet()) { it.id } - kept.mapTo(HashSet()) { it.id })
        }

    /** Channel page: "Not interested" alone; blocked channel's own page kept. */
    suspend fun channelVisible(items: List<InfoItem>): List<InfoItem> = items.without(currentFeedExclusions().suppressedVideoIds)
}

private fun List<InfoItem>.without(videoIds: Set<String>): List<InfoItem> =
    if (videoIds.isEmpty()) this else filterNot { it.videoId in videoIds }

private val InfoItem.videoId: String? get() = (this as? StreamInfoItem)?.let { LocalServerMedia.getVideoId(url) }

private val InfoItem.isShort: Boolean get() = this is StreamInfoItem && isShortFormContent

private fun InfoItem.isHiddenBy(exclusions: FeedExclusions): Boolean =
    when (this) {
        is StreamInfoItem -> {
            videoId in exclusions.suppressedVideoIds || exclusions.hidesChannel(channelUrlToId(uploaderUrl).orEmpty())
        }

        is ChannelInfoItem -> {
            exclusions.hidesChannel(channelUrlToId(url).orEmpty())
        }

        else -> {
            false
        }
    }

/** App graph or history unavailable: [fallback]. */
private suspend fun <T> watchRule(
    fallback: T,
    read: suspend () -> T,
): T = runCatching { read() }.getOrDefault(fallback)
