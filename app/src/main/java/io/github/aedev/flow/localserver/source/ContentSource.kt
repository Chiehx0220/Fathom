package io.github.aedev.flow.localserver.source

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.StreamInfo
import io.github.aedev.flow.localserver.api.Bullet
import io.github.aedev.flow.localserver.phone.BlockDto
import io.github.aedev.flow.localserver.phone.HistoryDbHelper
import io.github.aedev.flow.localserver.phone.LocalServerPlaybackBlock
import io.github.aedev.flow.localserver.phone.SponsorBlockClient
import io.github.aedev.flow.localserver.phone.fetchTrendingItems

/** API route content source; [AppContentSource] in app, fakes in tests. */
internal interface ContentSource {
    fun home(
        serviceId: Int,
        nextPage: Page?,
    ): ListPage

    /** YouTube home: unpaginated. */
    fun trending(serviceId: Int): List<InfoItem>

    fun search(
        serviceId: Int,
        query: String,
        nextPage: Page?,
    ): ListPage

    fun channel(
        serviceId: Int,
        channelUrl: String,
        tab: String,
        sort: String?,
        nextPage: Page?,
    ): ChannelPage

    fun playlist(
        serviceId: Int,
        playlistUrl: String,
        nextPage: Page?,
    ): PlaylistPage

    fun comments(
        serviceId: Int,
        videoUrl: String,
        nextPage: Page?,
    ): CommentsResult

    fun streamInfo(
        serviceId: Int,
        mediaUrl: String,
    ): StreamInfo

    /** [streamInfo] + first related page. */
    fun watchInfo(
        serviceId: Int,
        mediaUrl: String,
    ): StreamInfo

    /** Recorded refusal; null: playable or unexplained. */
    fun playbackBlock(
        serviceId: Int,
        mediaUrl: String,
        failure: Throwable?,
    ): BlockDto? = null

    fun forgetFailedPlayback(
        serviceId: Int,
        mediaUrl: String,
    ) = Unit

    fun resetPlaybackSession() = Unit

    fun related(
        serviceId: Int,
        videoUrl: String,
        nextPage: Page,
    ): ListPage

    fun danmaku(
        serviceId: Int,
        mediaUrl: String,
    ): List<Bullet>

    /** Room chat after [since] (null: position only): (position, lines). */
    fun liveChat(
        roomId: Long,
        since: Long?,
    ): Pair<Long, List<Bullet>>

    fun sponsorSegments(videoId: String): List<SponsorBlockClient.Segment>
}

internal class AppContentSource(
    private val dbHelper: HistoryDbHelper,
) : ContentSource {
    private val context get() = dbHelper.appContext

    override fun home(
        serviceId: Int,
        nextPage: Page?,
    ) = LocalServerSource.home(context, serviceId, nextPage)

    override fun trending(serviceId: Int) = dbHelper.fetchTrendingItems(serviceId)

    override fun search(
        serviceId: Int,
        query: String,
        nextPage: Page?,
    ) = LocalServerSource.search(context, serviceId, query, nextPage)

    override fun channel(
        serviceId: Int,
        channelUrl: String,
        tab: String,
        sort: String?,
        nextPage: Page?,
    ) = LocalServerSource.channel(context, serviceId, channelUrl, tab, sort, nextPage)

    override fun playlist(
        serviceId: Int,
        playlistUrl: String,
        nextPage: Page?,
    ) = LocalServerSource.playlist(context, serviceId, playlistUrl, nextPage)

    override fun comments(
        serviceId: Int,
        videoUrl: String,
        nextPage: Page?,
    ) = LocalServerSource.comments(context, serviceId, videoUrl, nextPage)

    override fun streamInfo(
        serviceId: Int,
        mediaUrl: String,
    ) = LocalServerSource.streamInfo(context, serviceId, mediaUrl)

    override fun watchInfo(
        serviceId: Int,
        mediaUrl: String,
    ) = LocalServerSource.watchInfo(dbHelper, serviceId, mediaUrl)

    override fun playbackBlock(
        serviceId: Int,
        mediaUrl: String,
        failure: Throwable?,
    ) = LocalServerPlaybackBlock.of(context, serviceId, mediaUrl, failure)

    override fun forgetFailedPlayback(
        serviceId: Int,
        mediaUrl: String,
    ) = LocalServerPlaybackBlock.forgetFailure(serviceId, mediaUrl)

    override fun resetPlaybackSession() = LocalServerPlaybackBlock.resetSession()

    override fun related(
        serviceId: Int,
        videoUrl: String,
        nextPage: Page,
    ) = LocalServerSource.related(dbHelper, serviceId, videoUrl, nextPage)

    override fun danmaku(
        serviceId: Int,
        mediaUrl: String,
    ) = LocalServerSource.danmaku(context, serviceId, mediaUrl)

    override fun liveChat(
        roomId: Long,
        since: Long?,
    ) = LocalServerBilibiliLive.chatSince(context, roomId, since)

    override fun sponsorSegments(videoId: String) = SponsorBlockClient.fetchSegments(videoId)
}
