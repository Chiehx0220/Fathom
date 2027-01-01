package io.github.aedev.flow.localserver.api

import io.github.aedev.flow.localserver.http.ApiFailure
import io.github.aedev.flow.localserver.http.Reply
import io.github.aedev.flow.localserver.phone.thumbnailUrl
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

// `/api/v1/...` wire shapes (web `Models`); null omitted, explicit null: JsonNull.
internal val ApiJson =
    Json {
        encodeDefaults = true
        explicitNulls = false
    }

internal fun String?.orJsonNull(): JsonElement = this?.let(::JsonPrimitive) ?: JsonNull

/** Non-200 [code] response with [body]. */
internal inline fun <reified T> fail(
    code: Int,
    body: T,
): Nothing = throw ApiFailure(code, ApiJson.encodeToString(body))

internal inline fun <reified T> Reply.sendJson(body: T) = send(200, ApiJson.encodeToString(body), "application/json")

@Serializable
internal class VideoCard(
    val id: String,
    val url: String,
    val serviceId: Int,
    val title: String,
    val channelName: String,
    val channelId: String,
    val thumbnailUrl: String,
    val channelThumbnailUrl: String,
    val duration: Int,
    val viewCount: Long,
    val uploadDate: String,
    val isLive: Boolean,
    val isShort: Boolean,
    val progress: Int? = null,
    val local: Boolean? = null,
    val sizeBytes: Long? = null,
)

@Serializable
internal class ChannelCard(
    val id: String,
    val serviceId: Int,
    val name: String,
    val thumbnailUrl: String,
    val subscriberCount: Long,
    val url: String,
)

@Serializable
internal class PlaylistCard(
    val id: String,
    val serviceId: Int,
    val name: String,
    val thumbnailUrl: String,
    val videoCount: Int,
    val isLocal: Boolean,
)

@Serializable
internal class PlaylistChoice(
    val id: String,
    val name: String,
    val videoCount: Int,
    val contains: Boolean,
)

@Serializable
internal class PlaylistRef(
    val id: String,
    val name: String,
    val videoCount: Int,
)

@Serializable
internal class SearchResult(
    val videos: List<VideoCard>,
    val channels: List<ChannelCard>,
    val playlists: List<PlaylistCard>,
    val nextPage: String?,
    val hasMore: Boolean? = null,
    /** Recommendations: [KIND_TRENDING] marks a fallback list. */
    val kind: String? = null,
    /** Recommendations: revision of the applied snapshot. */
    val rev: Long? = null,
    /** Recommendations: a newer feed is held until accepted. */
    val pending: Boolean? = null,
    /** YouTube search naming Bilibili: the query to run there. */
    val bilibiliQuery: String? = null,
)

internal const val KIND_TRENDING = "trending"

/** Recommendations: no snapshot yet, the first is still being built. */
internal const val KIND_LOADING = "loading"

@Serializable
internal class Listing(
    val videos: List<VideoCard>,
)

/** Mixed-kind card array. */
@Serializable
internal class CardListing(
    val videos: List<JsonElement>,
)

@Serializable
internal class ChannelHeaderDto(
    val id: String,
    val name: String,
    val thumbnailUrl: String,
    val subscriberCount: Long,
    val description: String,
    val isSubscribed: Boolean,
    val isNotifying: Boolean,
    val url: String,
)

@Serializable
internal class ChannelPageDto(
    val channel: ChannelHeaderDto,
    val videos: List<JsonElement>,
    val nextPage: String?,
)

@Serializable
internal class PlaylistHeaderDto(
    val id: String,
    val name: String,
    val uploaderName: String,
    val videoCount: Long,
    val isBookmarked: Boolean,
)

@Serializable
internal class PlaylistPageDto(
    val playlist: PlaylistHeaderDto,
    val videos: List<JsonElement>,
    val nextPage: String?,
)

@Serializable
internal class MyPlaylistPage(
    val playlist: PlaylistRef,
    val videos: List<JsonElement>,
)

@Serializable
internal class PlaylistChoices(
    val playlists: List<PlaylistChoice>,
)

@Serializable
internal class LibraryDto(
    val channels: List<JsonElement>,
    val playlists: List<JsonElement>,
    val watchLater: List<JsonElement>,
    val mine: List<PlaylistCard>,
)

@Serializable
internal class CommentDto(
    val id: String,
    val author: String,
    val authorThumbnail: String,
    val text: String,
    val likeCount: Int,
    val publishedTime: String,
    val isPinned: Boolean,
    val authorChannelId: String,
    val replyCount: Int,
    val continuationToken: String?,
)

@Serializable
internal class RelatedDto(
    val videos: List<VideoCard>,
    val nextPage: String?,
)

@Serializable
internal class CommentsDto(
    val comments: List<CommentDto>,
    val nextPage: JsonElement?,
    val commentsDisabled: Boolean,
    val orders: List<CommentOrderDto>? = null,
)

/** [first]: `nextPage` token of the order's first page. */
@Serializable
internal class CommentOrderDto(
    val title: String,
    val first: String?,
    val selected: Boolean,
)

@Serializable
internal class QualityDto(
    val height: Int,
    val codecs: List<String>,
)

@Serializable
internal class FormatDto(
    val itag: Int,
    val kind: String,
    val resolution: String,
    val format: String,
    val bitrate: Int,
)

@Serializable
internal class PlaybackDto(
    val isAdaptive: Boolean,
    val hlsUrl: String? = null,
    val liveRoom: String? = null,
    val qualities: List<QualityDto>,
    val playlistUrl: String,
    val streamUrl: String,
    val formats: List<FormatDto>,
) {
    /** Phone start speed; omitted: browser rate. */
    var startSpeed: Float? = null
}

@Serializable
internal class SubtitleDto(
    val languageTag: String,
    val displayName: String,
    val isAutoGenerated: Boolean,
    val url: String,
    /** Label suffix: `auto`, `translated`; omitted when the name already says it. */
    val kind: String? = null,
) {
    /** Phone auto-captions pick; omitted when unset. */
    var autoShow: Boolean? = null
}

@Serializable
internal class ChapterDto(
    val s: Int,
    val t: String,
    val thumb: String,
)

@Serializable
internal class VideoDetail(
    val id: String,
    val url: String,
    val serviceId: Int,
    val title: String,
    val channelName: String,
    val channelId: String,
    val thumbnailUrl: String,
    val channelThumbnailUrl: String,
    val duration: Int,
    val viewCount: Long,
    val likeCount: Long,
    val uploadDate: String,
    val description: String,
    val isLive: Boolean,
    val isShort: Boolean,
    val relatedVideos: List<VideoCard>,
    val relatedNextPage: String?,
    val playback: PlaybackDto,
    val subtitles: List<SubtitleDto>,
    val chapters: List<ChapterDto>,
    val hasPreview: Boolean,
) {
    /** Phone watch-page switches; omitted when shown. */
    var hideComments: Boolean? = null
    var hideRelated: Boolean? = null
}

@Serializable
internal class ErrorBody(
    val status: String = "error",
    val error: String,
)

@Serializable
internal class Status(
    val status: String,
    val message: String? = null,
    @SerialName("release_code") val releaseCode: String? = null,
    val playlist: String? = null,
)

internal val SUCCESS = Status("success")

@Serializable
internal class ButtonState(
    val subscribed: Boolean,
    val notify: Boolean,
    val blocked: Boolean,
    val watchLater: Boolean,
    val like: JsonElement,
)

@Serializable
internal class SponsorSegment(
    val s: Double,
    val e: Double,
    val c: String,
    val l: String,
    val a: String,
)

@Serializable
internal class SponsorSegments(
    val segments: List<SponsorSegment>,
)

@Serializable
internal class CastDeviceDto(
    val name: String,
    val usn: String,
)

@Serializable
internal class CastState(
    val discovering: Boolean,
    val casting: JsonElement,
    val devices: List<CastDeviceDto>,
)

@Serializable
internal class DownloadState(
    val state: String,
    val progress: Int,
)

/** Danmaku/live-chat line; [time] (s) and [size] danmaku only. */
@Serializable
internal class Bullet(
    val text: String,
    val color: String,
    val position: String,
    val time: Double? = null,
    val size: Float? = null,
)

@Serializable
internal class DanmakuList(
    val danmaku: List<Bullet>,
)

@Serializable
internal class LiveChat(
    val seq: Long,
    val items: List<Bullet>,
)

@Serializable
internal class ResumeDto(
    val positionMs: Long,
    /** Moved by the phone or another view since this view last looked. */
    val elsewhere: Boolean,
    /** Echo as `since`; tracked views only. */
    val at: Long?,
)
