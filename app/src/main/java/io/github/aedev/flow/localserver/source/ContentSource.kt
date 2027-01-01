package io.github.aedev.flow.localserver.source

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.StreamInfo
import io.github.aedev.flow.data.comments.CommentsPageResult
import io.github.aedev.flow.data.comments.VideoCommentsSource
import io.github.aedev.flow.data.comments.orBilibili
import io.github.aedev.flow.localserver.api.Bullet
import io.github.aedev.flow.localserver.api.CommentCursor
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.phone.BlockDto
import io.github.aedev.flow.localserver.phone.PhoneData
import io.github.aedev.flow.localserver.phone.PhonePlaybackBlock
import io.github.aedev.flow.localserver.phone.SponsorBlockClient

/** API route content source; [AppContentSource] in app, fakes in tests. */
internal interface ContentSource {
    suspend fun home(
        serviceId: Int,
        nextPage: Page?,
    ): ListPage

    /** YouTube home: unpaginated. */
    suspend fun trending(serviceId: Int): List<InfoItem>

    suspend fun search(
        serviceId: Int,
        query: String,
        nextPage: Page?,
    ): ListPage

    suspend fun channel(
        serviceId: Int,
        channelUrl: String,
        tab: String,
        sort: String?,
        nextPage: Page?,
    ): ChannelPage

    suspend fun playlist(
        serviceId: Int,
        playlistUrl: String,
        nextPage: Page?,
    ): PlaylistPage

    suspend fun comments(
        videoUrl: String,
        cursor: CommentCursor,
    ): CommentsPageResult

    suspend fun streamInfo(
        serviceId: Int,
        mediaUrl: String,
    ): StreamInfo

    /** [streamInfo] + first related page. */
    suspend fun watchInfo(
        serviceId: Int,
        mediaUrl: String,
    ): StreamInfo

    /** Recorded refusal; null: playable or unexplained. */
    suspend fun playbackBlock(
        serviceId: Int,
        mediaUrl: String,
        failure: Throwable?,
    ): BlockDto? = null

    suspend fun forgetFailedPlayback(
        serviceId: Int,
        mediaUrl: String,
    ) = Unit

    suspend fun resetPlaybackSession() = Unit

    suspend fun related(
        serviceId: Int,
        videoUrl: String,
        nextPage: Page,
    ): ListPage

    suspend fun danmaku(
        serviceId: Int,
        mediaUrl: String,
    ): List<Bullet>

    /** Room chat after [since] (null: position only): (position, lines). */
    suspend fun liveChat(
        roomId: Long,
        since: Long?,
    ): Pair<Long, List<Bullet>>

    suspend fun sponsorSegments(videoId: String): List<SponsorBlockClient.Segment>
}

internal class AppContentSource(
    private val phone: PhoneData,
) : ContentSource {
    private val context get() = phone.appContext

    override suspend fun home(
        serviceId: Int,
        nextPage: Page?,
    ) = LocalServerSource.home(context, serviceId, nextPage)

    override suspend fun trending(serviceId: Int) = phone.trending.fetchTrendingItems(serviceId)

    override suspend fun search(
        serviceId: Int,
        query: String,
        nextPage: Page?,
    ) = LocalServerSource.search(context, serviceId, query, nextPage)

    override suspend fun channel(
        serviceId: Int,
        channelUrl: String,
        tab: String,
        sort: String?,
        nextPage: Page?,
    ) = LocalServerSource.channel(context, serviceId, channelUrl, tab, sort, nextPage)

    override suspend fun playlist(
        serviceId: Int,
        playlistUrl: String,
        nextPage: Page?,
    ) = LocalServerSource.playlist(context, serviceId, playlistUrl, nextPage)

    override suspend fun comments(
        videoUrl: String,
        cursor: CommentCursor,
    ) = cursor.read(
        VideoCommentsSource(localServerEntryPoint(context).youTubeRepository()).orBilibili(context),
        LocalServerMedia.getVideoId(videoUrl),
    )

    override suspend fun streamInfo(
        serviceId: Int,
        mediaUrl: String,
    ) = LocalServerSource.streamInfo(context, serviceId, mediaUrl)

    override suspend fun watchInfo(
        serviceId: Int,
        mediaUrl: String,
    ) = LocalServerSource.watchInfo(phone, serviceId, mediaUrl)

    override suspend fun playbackBlock(
        serviceId: Int,
        mediaUrl: String,
        failure: Throwable?,
    ) = PhonePlaybackBlock.of(context, serviceId, mediaUrl, failure)

    override suspend fun forgetFailedPlayback(
        serviceId: Int,
        mediaUrl: String,
    ) = PhonePlaybackBlock.forgetFailure(serviceId, mediaUrl)

    override suspend fun resetPlaybackSession() = PhonePlaybackBlock.resetSession()

    override suspend fun related(
        serviceId: Int,
        videoUrl: String,
        nextPage: Page,
    ) = LocalServerSource.related(phone, serviceId, videoUrl, nextPage)

    override suspend fun danmaku(
        serviceId: Int,
        mediaUrl: String,
    ) = LocalServerSource.danmaku(context, serviceId, mediaUrl)

    override suspend fun liveChat(
        roomId: Long,
        since: Long?,
    ) = LocalServerBilibiliLive.chatSince(context, roomId, since)

    override suspend fun sponsorSegments(videoId: String) = SponsorBlockClient.fetchSegments(videoId)
}
