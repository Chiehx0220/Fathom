package io.github.aedev.flow.localserver.api

import io.github.aedev.flow.bilibili.BilibiliDanmakuPosition
import io.github.aedev.flow.content.ChannelInfoItem
import io.github.aedev.flow.content.CommentsInfoItem
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.PlaylistInfoItem
import io.github.aedev.flow.content.StreamInfoItem
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.media.sameOriginImageUrl
import io.github.aedev.flow.localserver.phone.isNotifying
import io.github.aedev.flow.localserver.phone.isSubscribed
import io.github.aedev.flow.localserver.phone.thumbnailUrl
import io.github.aedev.flow.localserver.phone.toCard
import io.github.aedev.flow.localserver.phone.uploaderAvatarUrl
import io.github.aedev.flow.localserver.source.ChannelHeader
import io.github.aedev.flow.localserver.web.WebFormat
import io.github.aedev.flow.player.stream.model.StreamType
import kotlinx.serialization.json.JsonElement

// Extractor results to wire shapes; `channelId`: full channel URL.

internal fun BilibiliDanmakuPosition.webName() =
    when (this) {
        BilibiliDanmakuPosition.TOP -> "top"
        BilibiliDanmakuPosition.BOTTOM -> "bottom"
        BilibiliDanmakuPosition.SCROLL -> "scroll"
    }

private fun StreamType?.isLive() = this == StreamType.LIVE_STREAM

/** Empty without avatar (client initial). */
private fun realAvatar(
    hasAvatar: Boolean,
    url: () -> String,
) = if (hasAvatar) sameOriginImageUrl(url()) else ""

internal fun Page?.token(): String? = PageToken.encode(this)

internal fun InfoItem.toVideoCard(): VideoCard {
    val stream = this as? StreamInfoItem
    return VideoCard(
        id = LocalServerMedia.getVideoId(url),
        url = url,
        serviceId = serviceId,
        title = name,
        channelName = stream?.uploaderName ?: name,
        channelId = stream?.uploaderUrl ?: "",
        thumbnailUrl = WebFormat.getThumbnailUrl(thumbnailUrl),
        channelThumbnailUrl =
            realAvatar(WebFormat.hasThumbnail(stream?.uploaderAvatarUrl)) {
                WebFormat.getThumbnailUrl(stream?.uploaderAvatarUrl)
            },
        duration = stream?.duration?.coerceAtLeast(0)?.toInt() ?: 0,
        viewCount = stream?.viewCount?.coerceAtLeast(-1) ?: -1,
        uploadDate = stream?.textualUploadDate ?: "",
        isLive = stream?.streamType.isLive(),
        isShort = stream?.isShortFormContent == true,
    )
}

internal fun ChannelInfoItem.toCard() =
    ChannelCard(
        id = url,
        serviceId = serviceId,
        name = name,
        thumbnailUrl = sameOriginImageUrl(WebFormat.getThumbnailUrl(thumbnailUrl)),
        subscriberCount = subscriberCount.coerceAtLeast(-1),
        url = url,
    )

internal fun PlaylistInfoItem.toCard() =
    PlaylistCard(
        id = url,
        serviceId = serviceId,
        name = name,
        thumbnailUrl = WebFormat.getThumbnailUrl(thumbnailUrl),
        videoCount = streamCount.coerceAtLeast(0).toInt(),
        isLocal = false,
    )

/** Per-kind card mapping. */
internal fun List<InfoItem>.toCards(): List<JsonElement> =
    map {
        when (it) {
            is ChannelInfoItem -> ApiJson.encodeToJsonElement(ChannelCard.serializer(), it.toCard())
            is PlaylistInfoItem -> ApiJson.encodeToJsonElement(PlaylistCard.serializer(), it.toCard())
            else -> ApiJson.encodeToJsonElement(VideoCard.serializer(), it.toVideoCard())
        }
    }

internal fun List<InfoItem>.toSearchResult(
    next: Page?,
    hasMore: Boolean? = null,
    kind: String? = null,
    rev: Long? = null,
    pending: Boolean? = null,
): SearchResult =
    SearchResult(
        videos = filter { it !is ChannelInfoItem && it !is PlaylistInfoItem }.map { it.toVideoCard() },
        channels = filterIsInstance<ChannelInfoItem>().map { it.toCard() },
        playlists = filterIsInstance<PlaylistInfoItem>().map { it.toCard() },
        nextPage = next.token(),
        hasMore = hasMore,
        kind = kind,
        rev = rev,
        pending = pending,
    )

internal fun ChannelHeader.toDto(
    isSubscribed: Boolean,
    isNotifying: Boolean,
) = ChannelHeaderDto(
    id = url,
    name = name,
    thumbnailUrl = sameOriginImageUrl(WebFormat.getThumbnailUrl(avatarUrl)),
    subscriberCount = subscriberCount.coerceAtLeast(-1),
    description = description,
    isSubscribed = isSubscribed,
    isNotifying = isNotifying,
    url = url,
)

internal fun CommentsInfoItem.toDto() =
    CommentDto(
        id = commentId ?: "",
        author = uploaderName ?: "",
        authorThumbnail = realAvatar(WebFormat.hasThumbnail(uploaderAvatarUrl)) { WebFormat.getThumbnailUrl(uploaderAvatarUrl) },
        text = commentText.content,
        likeCount = likeCount.coerceAtLeast(0),
        publishedTime = textualUploadDate ?: "",
        isPinned = isPinned,
        authorChannelId = uploaderUrl ?: "",
        replyCount = replyCount.coerceAtLeast(0),
        continuationToken = replies.token(),
    )
