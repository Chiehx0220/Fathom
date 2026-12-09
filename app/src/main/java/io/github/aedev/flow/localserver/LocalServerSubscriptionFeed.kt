package io.github.aedev.flow.localserver

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.toUiModel
import io.github.aedev.flow.data.subscriptions.allChipScope
import io.github.aedev.flow.ui.screens.subscriptions.SubscriptionFeedFilters
import io.github.aedev.flow.ui.screens.subscriptions.subscriptionFeedSections
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

private const val FEED_LIMIT = 60
private const val REFRESH_TIMEOUT_MS = 15_000L

/** App feed cache after bounded refresh (stale on timeout), phone Subscriptions sections, newest first. */
internal fun RequestContext.subscriptionFeed(group: String?): List<InfoItem> {
    val avatars =
        groupSubscriptions(group)
            .mapNotNull { channel ->
                channelUrlToId(channel.url)?.let { it to channel.thumbnailUrl.orEmpty() }
            }.toMap()
    if (avatars.isEmpty()) return emptyList()
    val repository = localServerEntryPoint(dbHelper.appContext).subscriptionFeedRepository()
    val scope = avatars.keys
    return runBlocking {
        runCatching {
            withTimeoutOrNull(REFRESH_TIMEOUT_MS) { repository.refresh(repository.planRefresh(force = false, scope = scope)).collect { } }
        }
        val cached = runCatching { repository.observeFeed(scope).first() }.getOrDefault(emptyList())
        dbHelper
            .visibleUploads(cached, scope, allChip = group.isNullOrEmpty())
            .take(FEED_LIMIT)
            .map { video ->
                video.toStreamInfoItem(video.serviceId).also {
                    if (it.uploaderAvatarUrl.isNullOrBlank()) it.uploaderAvatarUrl = avatars[video.channelId]?.takeIf(String::isNotBlank)
                }
            }
    }
}

/** [subscriptionFeedSections] with the phone's filters; single list; upcoming omitted (no web card state). */
private suspend fun HistoryDbHelper.visibleUploads(
    videos: List<Video>,
    scope: Set<String>,
    allChip: Boolean,
): List<Video> {
    ensureFlowNeuroInitialized()
    val preferences = PlayerPreferences(appContext)
    val watched = localServerEntryPoint(appContext).subscriptionWatchedVideos()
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
    return (sections.recentVideos + sections.shorts).sortedByDescending { it.timestamp }
}

/** "All" chip: groups hidden or kept out of All; null: every channel. */
private suspend fun HistoryDbHelper.allScope(
    preferences: PlayerPreferences,
    subscribed: Set<String>,
): Set<String>? =
    allChipScope(
        subscribedIds = subscribed,
        groups =
            appContext
                .inbox()
                .subscriptionGroupDao()
                .getAllGroupsOnce()
                .map { it.toUiModel() },
        hiddenGroups = preferences.subscriptionHiddenGroups.first(),
        groupsOutOfAll = preferences.subscriptionGroupsOutOfAll.first(),
    )
