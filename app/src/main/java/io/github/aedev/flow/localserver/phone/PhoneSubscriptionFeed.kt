package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.data.local.recentPlaybackFailures
import io.github.aedev.flow.data.model.serviceId
import io.github.aedev.flow.data.model.toUiModel
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.source.toStreamInfoItem
import io.github.aedev.flow.ui.screens.subscriptions.SubscriptionFeedFilters
import io.github.aedev.flow.ui.screens.subscriptions.SubscriptionsUiState
import io.github.aedev.flow.ui.screens.subscriptions.subscriptionFeedSections
import io.github.aedev.flow.ui.screens.subscriptions.toSubscribedChannels
import io.github.aedev.flow.ui.screens.subscriptions.withStreamsFirst
import io.github.aedev.flow.ui.screens.subscriptions.withSubscriptionAvatars
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val FEED_LIMIT = 60
private const val REFRESH_TIMEOUT_MS = 15_000L

/** Native Subscriptions state with [group] picked; null or unknown: All chip. */
internal suspend fun PhoneData.subscriptionsState(group: String? = null): SubscriptionsUiState {
    val preferences = playerPreferences()
    return SubscriptionsUiState(
        subscribedChannels =
            graph
                .subscriptionRepository()
                .getAllSubscriptions()
                .first()
                .toSubscribedChannels(),
        groups = graph.subscriptionGroupDao().getAllGroupsOnce().map { it.toUiModel() },
        selectedGroupName = group,
        groupsEnabled = preferences.subscriptionGroupsEnabled.first(),
        ungroupedEnabled = preferences.subscriptionUngroupedEnabled.first(),
        ungroupedPosition = preferences.subscriptionUngroupedPosition.first(),
        hiddenGroups = preferences.subscriptionHiddenGroups.first(),
        groupsOutOfAll = preferences.subscriptionGroupsOutOfAll.first(),
    )
}

/** Feed cache after bounded refresh (stale on timeout); phone sections; newest first. */
internal suspend fun RequestContext.subscriptionFeed(group: String?): List<InfoItem> {
    val state = phone.subscriptionsState(group)
    if (state.subscribedChannels.isEmpty()) return emptyList()
    val repository = phone.graph.subscriptionFeedRepository()
    val scope = state.selectedGroupScope()
    runCatching {
        withTimeoutOrNull(REFRESH_TIMEOUT_MS) {
            val all = state.selectedChip() == null
            repository
                .refresh(
                    if (all) repository.planAllRefresh(force = false) else repository.planRefresh(force = false, scope),
                ).collect { }
        }
    }
    val now = System.currentTimeMillis()
    val cached = runCatching { repository.observeFeed(scope).first() }.getOrDefault(emptyList())
    val sections = subscriptionFeedSections(cached.withSubscriptionAvatars(state.subscribedChannels), phone.feedFilters(scope, now), now)
    return (sections.recentVideos + sections.shorts)
        .sortedByDescending { it.timestamp }
        .withStreamsFirst(now)
        .take(FEED_LIMIT)
        .map { it.toStreamInfoItem(it.serviceId) }
}

/** Phone switches, hides and blocks; upcoming omitted. */
private suspend fun PhoneData.feedFilters(
    scope: Set<String>?,
    now: Long,
): SubscriptionFeedFilters {
    val preferences = playerPreferences()
    val watched = graph.subscriptionWatchedVideos()
    return SubscriptionFeedFilters(
        showVideos = preferences.subscriptionShowVideos.first(),
        showShorts = preferences.effectiveSubscriptionShowShorts.first(),
        showLive = preferences.subscriptionShowLive.first(),
        showUpcoming = false,
        watchedVideoIds = watched.ids.first(),
        watchedShortIds = watched.shortIds.first(),
        unplayableVideoIds =
            if (preferences.hideUnplayableVideosFromSubscriptions.first()) {
                preferences.unplayableVideoIds.first() + recentPlaybackFailures(preferences.failedPlaybackMarks.first(), now)
            } else {
                emptySet()
            },
        allowedChannelIds = scope,
        excludedShortsChannelIds = preferences.subscriptionShortsExcludedChannels.first(),
        exclusions = currentFeedExclusions(),
    )
}
