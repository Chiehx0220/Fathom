package io.github.aedev.flow.localserver

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.StreamInfoItem

private const val SHORTS_MAX_SECONDS = 120L

/** [items] minus watched, shorts and blocked channels per settings. */
internal fun HistoryDbHelper.withoutHidden(items: List<InfoItem>): List<InfoItem> {
    val hideWatched = isOn(PhoneToggle.HIDE_WATCHED)
    val hideShorts = isOn(PhoneToggle.HIDE_SHORTS)
    val blockedChannelIds = blockedChannelIds()
    val watchedUrls: Set<String> = if (hideWatched) watchedUrls() else emptySet()

    return items.filterNot { item ->
        when {
            hideWatched && item.url in watchedUrls -> true
            item !is StreamInfoItem -> false
            hideShorts && item.duration in 1..SHORTS_MAX_SECONDS -> true
            blockedChannelIds.isEmpty() -> false
            else -> channelUrlToId(item.uploaderUrl)?.let { it in blockedChannelIds } == true
        }
    }
}
