package io.github.aedev.flow.localserver.phone

import android.content.Context
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.data.local.entity.NotificationEntity
import io.github.aedev.flow.data.model.toUiModel
import io.github.aedev.flow.localserver.api.VideoCard
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.videoIdToUrl
import io.github.aedev.flow.localserver.web.WebFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
internal fun RequestContext.handleApiNotifications(params: Query): InboxDto {
    val repository = localServerEntryPoint(dbHelper.appContext).notificationRepository()
    params["delete"]?.toIntOrNull()?.let { id ->
        runBlocking {
            repository.allNotifications
                .first()
                .firstOrNull { it.id == id }
                ?.let { repository.deleteNotifications(listOf(it)) }
        }
    }
    if (params.bool("clear") == true) runBlocking { repository.clearAll() }
    val rows = runBlocking { repository.allNotifications.first() }
    val unread = rows.count { !it.isRead }
    if (params.bool("count") == true) return InboxDto(unread, emptyList())
    val items = rows.filter { it.videoId.isNotBlank() }.map { it.toItem() }
    if (unread > 0) runBlocking { repository.markAllAsRead() }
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
    val channels: List<String>,
)

@Serializable
internal class GroupsDto(
    val groups: List<GroupDto>,
)

/** Groups with active subscription URLs. */
internal fun RequestContext.handleApiGroups(): GroupsDto {
    val groups =
        runBlocking {
            phoneChannelGroups(dbHelper.playerPreferences(), localServerEntryPoint(dbHelper.appContext).subscriptionGroupDao())
        }
    val urlById = dbHelper.subscriptions().associateBy({ channelUrlToId(it.url) }, { it.url })
    return GroupsDto(
        groups.map { entity ->
            GroupDto(entity.name, entity.toUiModel().channelIds.mapNotNull { urlById[it] })
        },
    )
}

/** Group [name] subscriptions; null or unknown: all. */
internal fun RequestContext.groupSubscriptions(name: String?): List<InfoItem> {
    val all = dbHelper.subscriptions()
    if (name.isNullOrEmpty()) return all
    val urls =
        handleApiGroups()
            .groups
            .firstOrNull { it.name == name }
            ?.channels
            ?.toSet() ?: return all
    return all.filter { it.url in urls }
}
