package io.github.aedev.flow.localserver.source

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.StreamInfo
import io.github.aedev.flow.data.comments.CommentsPageResult
import io.github.aedev.flow.data.comments.VideoCommentsSource
import io.github.aedev.flow.data.comments.orBilibili
import io.github.aedev.flow.data.model.isBilibiliServiceId
import io.github.aedev.flow.localserver.api.Bullet
import io.github.aedev.flow.localserver.api.CommentCursor
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.phone.BlockDto
import io.github.aedev.flow.localserver.phone.PhoneData
import io.github.aedev.flow.localserver.phone.SponsorBlockClient
import io.github.aedev.flow.player.stream.ResetYouTubeSession

/** API route content: [AppContentSource] in app, fakes in tests. */
internal interface ContentSource {
    fun of(serviceId: Int): ServiceSource

    suspend fun comments(
        videoUrl: String,
        cursor: CommentCursor,
    ): CommentsPageResult

    /** Room chat after [since] (null: position only): (position, lines). */
    suspend fun liveChat(
        roomId: Long,
        since: Long?,
    ): Pair<Long, List<Bullet>>

    suspend fun sponsorSegments(videoId: String): List<SponsorBlockClient.Segment>

    suspend fun resetPlaybackSession()
}

/** Per-platform lists, details, streams. */
internal interface ServiceSource {
    /** Home fallback list; empty: none. */
    suspend fun home(): List<InfoItem> = emptyList()

    suspend fun search(
        query: String,
        nextPage: Page?,
    ): ListPage

    suspend fun channel(
        channelUrl: String,
        nextPage: Page?,
    ): ChannelPage

    suspend fun playlist(
        playlistUrl: String,
        nextPage: Page?,
    ): PlaylistPage

    suspend fun streamInfo(mediaUrl: String): StreamInfo

    /** [streamInfo] + first related page. */
    suspend fun watchInfo(mediaUrl: String): StreamInfo = streamInfo(mediaUrl)

    suspend fun related(
        videoUrl: String,
        nextPage: Page,
    ): ListPage = ListPage.END

    suspend fun danmaku(mediaUrl: String): List<Bullet> = emptyList()

    /** [fresh]: cache bypass. */
    suspend fun streams(
        mediaUrl: String,
        fresh: Boolean,
    ): StreamLists = InfoStreams(streamInfo(mediaUrl))

    /** Recorded refusal; null: playable or unexplained. */
    fun playbackBlock(
        mediaUrl: String,
        failure: Throwable?,
    ): BlockDto?

    fun forgetFailedPlayback(mediaUrl: String) = Unit
}

internal class AppContentSource(
    private val phone: PhoneData,
) : ContentSource {
    private val context = phone.appContext
    private val youTube = YouTubeSource(phone)
    private val bilibili = BilibiliSource(context)

    override fun of(serviceId: Int): ServiceSource = if (serviceId.isBilibiliServiceId) bilibili else youTube

    override suspend fun comments(
        videoUrl: String,
        cursor: CommentCursor,
    ) = cursor.read(
        VideoCommentsSource(phone.youTubeRepository()).orBilibili(context),
        LocalServerMedia.getVideoId(videoUrl),
    )

    override suspend fun liveChat(
        roomId: Long,
        since: Long?,
    ) = LocalServerBilibiliLive.chatSince(context, roomId, since)

    override suspend fun sponsorSegments(videoId: String) = SponsorBlockClient.fetchSegments(videoId)

    override suspend fun resetPlaybackSession() = LocalServerYouTubeStreams.restartWith { ResetYouTubeSession()() }
}
