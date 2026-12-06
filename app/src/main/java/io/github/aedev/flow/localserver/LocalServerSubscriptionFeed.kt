package io.github.aedev.flow.localserver

import io.github.aedev.flow.content.InfoItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

private const val FEED_LIMIT = 60
private const val REFRESH_TIMEOUT_MS = 15_000L

/** App feed cache (all services) after bounded refresh; stale cache on timeout; newest first. */
internal fun RequestContext.subscriptionFeed(channels: List<InfoItem>?): List<InfoItem> {
    val avatars =
        channels
            .orEmpty()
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
        cached
            .filter { it.channelId in scope && !it.isUpcoming }
            .withoutExcluded(currentFeedExclusions())
            .sortedByDescending { it.timestamp }
            .take(FEED_LIMIT)
            .map { video ->
                video.toStreamInfoItem(video.serviceId).also {
                    if (it.uploaderAvatarUrl.isNullOrBlank()) it.uploaderAvatarUrl = avatars[video.channelId]?.takeIf(String::isNotBlank)
                }
            }
    }
}
