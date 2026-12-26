package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.content.ChannelInfoItem
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.StreamInfoItem
import io.github.aedev.flow.data.recommendation.FeedExclusions
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.source.ensureFlowNeuroInitialized
import io.github.aedev.flow.localserver.source.toFlowVideo
import kotlinx.coroutines.runBlocking

// Per-surface list rules; playlist unfiltered; subscriptions: subscriptionFeed.

/** Shorts master switch, blocked channels, "Not interested". */
internal fun HistoryDbHelper.searchVisible(items: List<InfoItem>): List<InfoItem> {
    val exclusions = feedExclusions()
    val hideShorts = isOn(PhoneToggle.HIDE_SHORTS)
    return items.filterNot { (hideShorts && it.isShort) || it.isHiddenBy(exclusions) }
}

/** Home, Trending: plus Home hide-watched. */
internal fun HistoryDbHelper.homeVisible(items: List<InfoItem>): List<InfoItem> {
    val visible = searchVisible(items)
    if (!isOn(PhoneToggle.HIDE_WATCHED)) return visible
    return visible.without(watchRule(emptySet()) { watchedIds() })
}

/** Player suggestions: hide-watched alone. */
internal fun HistoryDbHelper.suggestionVisible(items: List<InfoItem>): List<InfoItem> =
    items.without(
        watchRule(emptySet()) {
            localServerEntryPoint(
                appContext,
            ).watchedSuggestions().watchedAmong(items.filterIsInstance<StreamInfoItem>().map { it.toFlowVideo() })
        },
    )

/** Channel page: "Not interested" alone; blocked channel's own page kept. */
internal fun HistoryDbHelper.channelVisible(items: List<InfoItem>): List<InfoItem> = items.without(feedExclusions().suppressedVideoIds)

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

private fun HistoryDbHelper.feedExclusions(): FeedExclusions =
    runBlocking {
        runCatching { ensureFlowNeuroInitialized() }
        currentFeedExclusions()
    }

/** App graph or history unavailable: [fallback]. */
private fun <T> watchRule(
    fallback: T,
    read: suspend () -> T,
): T = runBlocking { runCatching { read() }.getOrDefault(fallback) }
