package io.github.aedev.flow.localserver.source

import android.content.Context
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.StreamInfo
import io.github.aedev.flow.data.model.isBilibiliServiceId
import io.github.aedev.flow.localserver.api.Bullet
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.phone.PhoneData
import io.github.aedev.flow.utils.youtubeVideoIdFromUrl

/** Per-service lists, comments, streams; selected by [LocalServerSource]. */
internal interface LocalServerBackend {
    /** Watch-page related page; null: native list on [streamInfo], single page. */
    suspend fun related(
        phone: PhoneData,
        videoUrl: String,
        serviceId: Int,
        nextPage: Page?,
    ): ListPage? = null

    suspend fun home(
        context: Context,
        nextPage: Page?,
    ): ListPage

    suspend fun search(
        context: Context,
        query: String,
        nextPage: Page?,
    ): ListPage

    suspend fun channel(
        context: Context,
        channelUrl: String,
        tab: String,
        sort: String?,
        nextPage: Page?,
    ): ChannelPage

    suspend fun playlist(
        context: Context,
        playlistUrl: String,
        nextPage: Page?,
    ): PlaylistPage

    suspend fun comments(
        context: Context,
        videoUrl: String,
        nextPage: Page?,
    ): CommentsResult

    suspend fun danmaku(
        context: Context,
        mediaUrl: String,
    ): List<Bullet> = emptyList()

    suspend fun streams(
        context: Context,
        mediaUrl: String,
        fresh: Boolean,
    ): StreamLists

    suspend fun streamInfo(
        context: Context,
        mediaUrl: String,
    ): StreamInfo
}

internal fun backendFor(serviceId: Int): LocalServerBackend = if (serviceId.isBilibiliServiceId) BilibiliBackend else YouTubeBackend

/** Native Bilibili client. */
private object BilibiliBackend : LocalServerBackend {
    override suspend fun home(
        context: Context,
        nextPage: Page?,
    ) = LocalServerBilibili.home(context, nextPage)

    override suspend fun search(
        context: Context,
        query: String,
        nextPage: Page?,
    ) = LocalServerBilibili.search(context, query, nextPage)

    override suspend fun channel(
        context: Context,
        channelUrl: String,
        tab: String,
        sort: String?,
        nextPage: Page?,
    ) = LocalServerBilibili.channel(context, channelUrl, tab, nextPage)

    override suspend fun playlist(
        context: Context,
        playlistUrl: String,
        nextPage: Page?,
    ) = LocalServerBilibili.playlist(context, playlistUrl, nextPage)

    override suspend fun comments(
        context: Context,
        videoUrl: String,
        nextPage: Page?,
    ) = LocalServerBilibiliComments.comments(context, videoUrl, nextPage)

    override suspend fun danmaku(
        context: Context,
        mediaUrl: String,
    ) = LocalServerBilibiliComments.danmaku(context, mediaUrl)

    override suspend fun streams(
        context: Context,
        mediaUrl: String,
        fresh: Boolean,
    ): StreamLists = InfoStreams(LocalServerBilibiliStreams.streamInfo(context, mediaUrl))

    override suspend fun streamInfo(
        context: Context,
        mediaUrl: String,
    ) = LocalServerBilibiliStreams.streamInfo(context, mediaUrl)
}

/** InnerTube YouTube; unsupported requests throw. */
private object YouTubeBackend : LocalServerBackend {
    override suspend fun related(
        phone: PhoneData,
        videoUrl: String,
        serviceId: Int,
        nextPage: Page?,
    ) = phone.ranking.youTubeRelated(videoUrl, serviceId, nextPage)

    override suspend fun home(
        context: Context,
        nextPage: Page?,
    ): ListPage = throw IllegalArgumentException("YouTube has no plain home feed here")

    override suspend fun search(
        context: Context,
        query: String,
        nextPage: Page?,
    ): ListPage = LocalServerYouTubeSearch.search(query, nextPage) ?: ListPage(emptyList(), null)

    override suspend fun channel(
        context: Context,
        channelUrl: String,
        tab: String,
        sort: String?,
        nextPage: Page?,
    ): ChannelPage {
        require(tab == "videos" && sort == null) { "YouTube channel tab '$tab' (sort: $sort) is not supported" }
        return LocalServerYouTubeChannel.videos(channelUrl, tab, sort, nextPage)
            ?: throw IllegalStateException("YouTube channel $channelUrl unavailable")
    }

    override suspend fun playlist(
        context: Context,
        playlistUrl: String,
        nextPage: Page?,
    ): PlaylistPage = LocalServerYouTubePlaylist.page(context, playlistUrl, nextPage)

    override suspend fun comments(
        context: Context,
        videoUrl: String,
        nextPage: Page?,
    ): CommentsResult = LocalServerYouTubeComments.comments(context, videoUrl, nextPage)

    override suspend fun streams(
        context: Context,
        mediaUrl: String,
        fresh: Boolean,
    ): StreamLists {
        val videoId = youtubeVideoIdFromUrl(mediaUrl) ?: LocalServerMedia.getVideoId(mediaUrl)
        if (fresh) LocalServerYouTubeStreams.invalidate(videoId)
        return YouTubeStreamLists(LocalServerYouTubeStreams.extractionFor(videoId))
    }

    override suspend fun streamInfo(
        context: Context,
        mediaUrl: String,
    ): StreamInfo = LocalServerYouTubeInfo.streamInfo(context, mediaUrl)
}
