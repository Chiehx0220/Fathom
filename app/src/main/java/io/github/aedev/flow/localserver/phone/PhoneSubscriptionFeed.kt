package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.toUiModel
import io.github.aedev.flow.data.subscriptions.allChipScope
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.source.toStreamInfoItem
import io.github.aedev.flow.ui.screens.subscriptions.SubscriptionFeedFilters
import io.github.aedev.flow.ui.screens.subscriptions.subscriptionFeedSections
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val FEED_LIMIT = 60
private const val REFRESH_TIMEOUT_MS = 15_000L

/** Feed cache after bounded refresh (stale on timeout); phone sections; newest first. */
internal suspend fun RequestContext.subscriptionFeed(group: String?): List<InfoItem> {
    val avatars =
        groupSubscriptions(group)
            .mapNotNull { channel ->
                channelUrlToId(channel.url)?.let { it to channel.thumbnailUrl.orEmpty() }
            }.toMap()
    if (avatars.isEmpty()) return emptyList()
    val repository = phone.graph.subscriptionFeedRepository()
    val scope = avatars.keys
    runCatching {
        withTimeoutOrNull(REFRESH_TIMEOUT_MS) { repository.refresh(repository.planRefresh(force = false, scope = scope)).collect { } }
    }
    val cached = runCatching { repository.observeFeed(scope).first() }.getOrDefault(emptyList())
    return phone
        .visibleUploads(cached, scope, allChip = group.isNullOrEmpty())
        .take(FEED_LIMIT)
        .map { video ->
            video.toStreamInfoItem(video.serviceId).also {
                if (it.uploaderAvatarUrl.isNullOrBlank()) it.uploaderAvatarUrl = avatars[video.channelId]?.takeIf(String::isNotBlank)
            }
        }
}

/** Phone filters over [subscriptionFeedSections]; upcoming omitted. */
private suspend fun PhoneData.visibleUploads(
    videos: List<Video>,
    scope: Set<String>,
    allChip: Boolean,
): List<Video> {
    ensureFlowNeuroInitialized()
    val preferences = graph.playerPreferences()
    val watched = graph.subscriptionWatchedVideos()
    val filters =
        SubscriptionFeedFilters(
            showVideos = preferences.subscriptionShowVideos.first(),
            showShorts = preferences.effectiveSubscriptionShowShorts.first(),
            showLive = preferences.subscriptionShowLive.first(),
            showUpcoming = false,
            watchedVideoIds = watched.ids.first(),
            watchedShortIds = watched.shortIds.first(),
            unplayableVideoIds =
                if (preferences.hideUnplayableVideosFromSubscriptions.first()) preferences.unplayableVideoIds.first() else emptySet(),
            allowedChannelIds = if (allChip) allScope(preferences, scope) else scope,
            excludedShortsChannelIds = preferences.subscriptionShortsExcludedChannels.first(),
            exclusions = currentFeedExclusions(),
        )
    val sections = subscriptionFeedSections(videos, filters, System.currentTimeMillis())
    return inPhoneFeedOrder(sections.recentVideos + sections.shorts, System.currentTimeMillis())
}

/** All-chip scope; null: every channel. */
private suspend fun PhoneData.allScope(
    preferences: PlayerPreferences,
    subscribed: Set<String>,
): Set<String>? =
    allChipScope(
        subscribedIds = subscribed,
        groups = phoneChannelGroups(preferences, graph.subscriptionGroupDao()).map { it.toUiModel() },
        hiddenGroups = preferences.subscriptionHiddenGroups.first(),
        groupsOutOfAll = preferences.subscriptionGroupsOutOfAll.first(),
    )
