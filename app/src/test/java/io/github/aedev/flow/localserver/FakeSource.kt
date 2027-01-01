package io.github.aedev.flow.localserver

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.StreamInfo
import io.github.aedev.flow.data.comments.CommentsPageResult
import io.github.aedev.flow.innertube.pages.VideoCommentSort
import io.github.aedev.flow.localserver.api.Bullet
import io.github.aedev.flow.localserver.api.CommentCursor
import io.github.aedev.flow.localserver.phone.SponsorBlockClient
import io.github.aedev.flow.localserver.source.ChannelHeader
import io.github.aedev.flow.localserver.source.ChannelPage
import io.github.aedev.flow.localserver.source.ContentSource
import io.github.aedev.flow.localserver.source.ListPage
import io.github.aedev.flow.localserver.source.PlaylistHeader
import io.github.aedev.flow.localserver.source.PlaylistPage
import io.github.aedev.flow.localserver.source.ServiceSource
import java.lang.reflect.Proxy

/** Default test source; any call fails. */
internal object NoNetwork : ContentSource {
    private fun refuse(): Nothing = error("network source used")

    private val refusing =
        Proxy.newProxyInstance(
            ServiceSource::class.java.classLoader,
            arrayOf(ServiceSource::class.java),
        ) { _, _, _ -> refuse() } as ServiceSource

    override fun of(serviceId: Int) = refusing

    override suspend fun comments(
        videoUrl: String,
        cursor: CommentCursor,
    ) = refuse()

    override suspend fun liveChat(
        roomId: Long,
        since: Long?,
    ) = refuse()

    override suspend fun sponsorSegments(videoId: String) = refuse()

    override suspend fun resetPlaybackSession() = refuse()
}

/** Fixed results; [calls] shows what the routes asked for. */
internal class FakeSource : ContentSource {
    val calls = mutableListOf<String>()

    override fun of(serviceId: Int) = FakeService(serviceId, calls)

    override suspend fun resetPlaybackSession() = Unit

    override suspend fun comments(
        videoUrl: String,
        cursor: CommentCursor,
    ): CommentsPageResult {
        calls += "comments url=$videoUrl cursor=$cursor"
        if ("disabled" in videoUrl) return CommentsPageResult.DISABLED
        val comments = listOf(comment("c1"), comment("c2", pinned = true))
        if (cursor != CommentCursor.FIRST) return CommentsPageResult(comments)
        return CommentsPageResult(
            comments = comments,
            continuation = "page-2",
            sortOptions = listOf(VideoCommentSort("Top", "top", selected = true), VideoCommentSort("", "new", selected = false)),
        )
    }

    override suspend fun liveChat(
        roomId: Long,
        since: Long?,
    ): Pair<Long, List<Bullet>> {
        calls += "liveChat room=$roomId since=$since"
        return 4L to listOf(Bullet("hello room", "#FFFFFF", "scroll"))
    }

    override suspend fun sponsorSegments(videoId: String): List<SponsorBlockClient.Segment> {
        calls += "sponsor video=$videoId"
        return listOf(
            SponsorBlockClient.Segment(0, 4_199, "intro"),
            SponsorBlockClient.Segment(10_000, 20_500, "interaction"),
            SponsorBlockClient.Segment(30_000, 31_000, "filler"),
            SponsorBlockClient.Segment(40_000, 50_000, "music_offtopic"),
        )
    }
}

internal class FakeService(
    private val serviceId: Int,
    private val calls: MutableList<String>,
) : ServiceSource {
    private val more = Page("more:2", "cursor")

    private fun items(): List<InfoItem> = listOf(stream("aaaaaaaaaaa"), channel(), playlist())

    override suspend fun search(
        query: String,
        nextPage: Page?,
    ): ListPage {
        calls += "search service=$serviceId q=$query next=${nextPage?.url}"
        return if (nextPage == null) ListPage(items(), more) else ListPage(listOf(stream("ddddddddddd")), null)
    }

    override suspend fun channel(
        channelUrl: String,
        nextPage: Page?,
    ): ChannelPage {
        calls += "channel service=$serviceId url=$channelUrl next=${nextPage?.url}"
        val header = ChannelHeader("Channel", channelUrl, "https://yt3.example/chan.jpg", null, 4200, "About")
        return ChannelPage(header, listOf(stream("ccccccccccc")), more.takeIf { nextPage == null })
    }

    override suspend fun playlist(
        playlistUrl: String,
        nextPage: Page?,
    ): PlaylistPage {
        calls += "playlist service=$serviceId url=$playlistUrl next=${nextPage?.url}"
        return PlaylistPage(
            PlaylistHeader("Playlist", playlistUrl, "Uploader", 12),
            listOf(stream("ppppppppppp")),
            more.takeIf {
                nextPage ==
                    null
            },
        )
    }

    override suspend fun streamInfo(mediaUrl: String): StreamInfo {
        calls += "streamInfo service=$serviceId url=$mediaUrl"
        return zooInfo()
    }

    override suspend fun watchInfo(mediaUrl: String): StreamInfo {
        calls += "watchInfo service=$serviceId url=$mediaUrl"
        return zooInfo().apply { relatedNextPage = Page("related-2") }
    }

    override suspend fun related(
        videoUrl: String,
        nextPage: Page,
    ): ListPage {
        calls += "related service=$serviceId url=$videoUrl next=${nextPage.url}"
        return ListPage(zooInfo().relatedItems, null)
    }

    override suspend fun danmaku(mediaUrl: String): List<Bullet> {
        calls += "danmaku service=$serviceId url=$mediaUrl"
        return if (serviceId == 5) {
            listOf(Bullet("hi", "#FFFFFF", "scroll", 2.5, 0.6f), Bullet("top", "#FF0000", "top", 3.0, 1.0f))
        } else {
            emptyList()
        }
    }

    override fun playbackBlock(
        mediaUrl: String,
        failure: Throwable?,
    ) = null
}
