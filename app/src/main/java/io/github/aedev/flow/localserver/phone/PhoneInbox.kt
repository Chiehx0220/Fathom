package io.github.aedev.flow.localserver.phone

import android.content.Context
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.entity.NotificationEntity
import io.github.aedev.flow.localserver.api.VideoCard
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.videoIdToUrl
import io.github.aedev.flow.localserver.web.WebFormat
import io.github.aedev.flow.ui.screens.subscriptions.isUngrouped
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable

@Serializable
internal class InboxItem(
    val id: Int,
    val isNew: Boolean,
    val timestamp: Long,
    val video: VideoCard,
)

@Serializable
internal class InboxDto(
    val unread: Int,
    val items: List<InboxItem>,
)

/** `count`: unread count, else list (unread flagged) + mark read; `delete`, `clear` first. */
internal suspend fun RequestContext.handleApiNotifications(params: Query): InboxDto {
    val repository = phone.graph.notificationRepository()
    params["delete"]?.toIntOrNull()?.let { id ->
        repository.allNotifications
            .first()
            .firstOrNull { it.id == id }
            ?.let { repository.deleteNotifications(listOf(it)) }
    }
    if (params.bool("clear") == true) repository.clearAll()
    val rows = repository.allNotifications.first()
    val unread = rows.count { !it.isRead }
    if (params.bool("count") == true) return InboxDto(unread, emptyList())
    val items = rows.filter { it.videoId.isNotBlank() }.map { it.toItem() }
    if (unread > 0) repository.markAllAsRead()
    return InboxDto(unread, items)
}

private fun NotificationEntity.toItem(): InboxItem {
    val url = videoIdToUrl(videoId)
    return InboxItem(
        id = id,
        isNew = !isRead,
        timestamp = timestamp,
        video =
            VideoCard(
                id = LocalServerMedia.getVideoId(videoId),
                url = url,
                serviceId = LocalServerMedia.serviceIdOfUrl(url),
                title = title,
                channelName = channelName,
                channelId = "",
                thumbnailUrl = WebFormat.getThumbnailUrl(thumbnailUrl),
                channelThumbnailUrl = "",
                duration = 0,
                viewCount = -1,
                uploadDate = "",
                isLive = false,
                isShort = false,
            ),
    )
}

@Serializable
internal class GroupDto(
    val name: String,
    val label: String,
    val channels: List<String>,
)

@Serializable
internal class GroupsDto(
    val groups: List<GroupDto>,
)

/** Phone group chips with subscription URLs. */
internal suspend fun RequestContext.handleApiGroups(): GroupsDto {
    val urlById = phone.subscriptions.all().associateBy({ channelUrlToId(it.url) }, { it.url })
    return GroupsDto(
        phone.subscriptionsState().takeIf { it.groupsEnabled }?.groupChips().orEmpty().map { group ->
            GroupDto(
                name = group.name,
                label = if (group.isUngrouped()) phone.appContext.getString(R.string.group_ungrouped) else group.name,
                channels = group.channelIds.mapNotNull { urlById[it] },
            )
        },
    )
}
