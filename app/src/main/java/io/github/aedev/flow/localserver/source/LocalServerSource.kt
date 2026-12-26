package io.github.aedev.flow.localserver.source

import android.content.Context
import io.github.aedev.flow.content.CommentsInfoItem
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.StreamInfo
import io.github.aedev.flow.localserver.api.Bullet
import io.github.aedev.flow.localserver.phone.PhoneData
import io.github.aedev.flow.player.stream.model.AudioStream
import io.github.aedev.flow.player.stream.model.VideoStream
import io.github.aedev.flow.utils.youtubeVideoIdFromUrl

internal class ListPage(
    val items: List<InfoItem>,
    val next: Page?,
)

/** Channel page info; nullable image urls. */
class ChannelHeader(
    val name: String,
    val url: String,
    val avatarUrl: String?,
    val bannerUrl: String?,
    val subscriberCount: Long,
    val description: String,
)

internal class ChannelPage(
    val header: ChannelHeader,
    val items: List<InfoItem>,
    val next: Page?,
)

class PlaylistHeader(
    val name: String,
    val url: String,
    val uploaderName: String,
    val streamCount: Long,
)

internal class PlaylistPage(
    val header: PlaylistHeader,
    val items: List<InfoItem>,
    val next: Page?,
)

internal class CommentsResult(
    val items: List<CommentsInfoItem>,
    val next: Page?,
    val disabled: Boolean = false,
)

/** Service-id routing to [LocalServerBackend]. */
internal object LocalServerSource {
    /** Unpersonalised home feed. */
    suspend fun home(
        context: Context,
        serviceId: Int,
        nextPage: Page?,
    ): ListPage = backendFor(serviceId).home(context, nextPage)

    suspend fun search(
        context: Context,
        serviceId: Int,
        query: String,
        nextPage: Page?,
    ): ListPage = backendFor(serviceId).search(context, query, nextPage)

    /** [sort]: YouTube channel videos tab only. */
    suspend fun channel(
        context: Context,
        serviceId: Int,
        channelUrl: String,
        tab: String,
        sort: String?,
        nextPage: Page?,
    ): ChannelPage = backendFor(serviceId).channel(context, channelUrl, tab, sort, nextPage)

    suspend fun playlist(
        context: Context,
        serviceId: Int,
        playlistUrl: String,
        nextPage: Page?,
    ): PlaylistPage = backendFor(serviceId).playlist(context, playlistUrl, nextPage)

    suspend fun comments(
        context: Context,
        serviceId: Int,
        videoUrl: String,
        nextPage: Page?,
    ): CommentsResult = backendFor(serviceId).comments(context, videoUrl, nextPage)

    /** Uploads only; empty where unsupported. */
    suspend fun danmaku(
        context: Context,
        serviceId: Int,
        mediaUrl: String,
    ): List<Bullet> = backendFor(serviceId).danmaku(context, mediaUrl)
}

/** Stream lists for proxy and DASH manifest. */
internal interface StreamLists {
    val length: Long
    val videoStreams: List<VideoStream>
    val videoOnlyStreams: List<VideoStream>
    val audioStreams: List<AudioStream>
    val hlsUrl: String?
}

internal class InfoStreams(
    private val info: StreamInfo,
) : StreamLists {
    override val length: Long get() = info.duration
    override val videoStreams: List<VideoStream> get() = info.videoStreams.orEmpty()
    override val videoOnlyStreams: List<VideoStream> get() = info.videoOnlyStreams.orEmpty()
    override val audioStreams: List<AudioStream> get() = info.audioStreams.orEmpty()
    override val hlsUrl: String? get() = info.hlsUrl
}

internal suspend fun LocalServerSource.streams(
    context: Context,
    serviceId: Int,
    mediaUrl: String,
    fresh: Boolean,
): StreamLists = backendFor(serviceId).streams(context, mediaUrl, fresh)

/** Video data: watch page, downloads, subtitles. */
internal suspend fun LocalServerSource.streamInfo(
    context: Context,
    serviceId: Int,
    mediaUrl: String,
): StreamInfo = backendFor(serviceId).streamInfo(context, mediaUrl)

/** [streamInfo] with first related page. */
internal suspend fun LocalServerSource.watchInfo(
    phone: PhoneData,
    serviceId: Int,
    mediaUrl: String,
): StreamInfo {
    val backend = backendFor(serviceId)
    val info = backend.streamInfo(phone.appContext, mediaUrl)
    backend.related(phone, info.url, serviceId, null)?.let {
        info.relatedItems = it.items
        info.relatedNextPage = it.next
    }
    return info
}

/** Related continuation page. */
internal suspend fun LocalServerSource.related(
    phone: PhoneData,
    serviceId: Int,
    videoUrl: String,
    nextPage: Page,
): ListPage = backendFor(serviceId).related(phone, videoUrl, serviceId, nextPage) ?: ListPage(emptyList(), null)
