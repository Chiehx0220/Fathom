package io.github.aedev.flow.localserver.source

import android.content.Context
import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.BilibiliChannelPageKey
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.bilibili.BilibiliSearchItem
import io.github.aedev.flow.bilibili.BilibiliSearchType
import io.github.aedev.flow.content.ChannelInfoItem
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.PlaylistInfoItem
import io.github.aedev.flow.di.bilibiliApi
import io.github.aedev.flow.localserver.phone.ref
import io.github.aedev.flow.localserver.phone.thumbnailUrl
import io.github.aedev.flow.utils.optional
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Bilibili lists as content-model items/pages; continuation [Page] url: page number or "<page>:<lastAid>". */
internal object LocalServerBilibili {
    private const val POPULAR_PAGES = 5
    private const val SEARCH_LIVES = 3

    val serviceId: Int get() = BILIBILI_SERVICE_ID

    fun videoUrl(id: String): String = BilibiliRef.ofVideoId(id)?.url ?: "https://www.bilibili.com/video/$id"

    fun channelUrl(mid: String): String = "https://space.bilibili.com/$mid"

    /** "https://www.bilibili.com/video/BV1xx?p=2" -> "BV1xx?p=2". */
    fun videoIdOf(url: String): String = BilibiliRef.Video.ofUrl(url)?.id ?: url

    // region Lists

    suspend fun home(
        context: Context,
        nextPage: Page?,
    ): ListPage {
        val page = nextPage.number
        val videos = bilibiliApi(context).popular(page)
        val items = videos.map { it.toVideoItem() }
        val lives = if (page == 1) LocalServerBilibiliLive.recommended(context) else emptyList()
        return ListPage(lives + items, pageAfter(page).takeIf { videos.isNotEmpty() && page < POPULAR_PAGES })
    }

    suspend fun search(
        context: Context,
        query: String,
        nextPage: Page?,
    ): ListPage {
        val page = nextPage.number
        val api = bilibiliApi(context)
        return coroutineScope {
            // First page only: live rooms, uploaders.
            val extras =
                listOf(BilibiliSearchType.LIVE, BilibiliSearchType.USER).takeIf { page == 1 }.orEmpty().map { type ->
                    async { optional("Bilibili ${type.apiValue} search") { api.search(query, type, 1) }?.items.orEmpty() }
                }
            val result = api.search(query, BilibiliSearchType.VIDEO, page)
            val found = extras.awaitAll().flatten()
            val items =
                found.filterIsInstance<BilibiliSearchItem.Live>().take(SEARCH_LIVES).map { bilibiliLiveItem(it.room) } +
                    found.filterIsInstance<BilibiliSearchItem.User>().map { it.toChannelItem() } +
                    result.items.filterIsInstance<BilibiliSearchItem.Video>().map {
                        bilibiliVideoItem(
                            "${it.bvid}?p=1",
                            it.title,
                            it.thumbnailUrl,
                            it.durationSec,
                            it.viewCount,
                            it.uploader.name,
                            it.uploader.mid,
                            it.uploader.avatarUrl,
                        )
                    }
            ListPage(items, pageAfter(page).takeIf { result.hasMore })
        }
    }

    private fun BilibiliSearchItem.User.toChannelItem() =
        ChannelInfoItem(serviceId, channelUrl(mid.toString()), name).also {
            it.thumbnailUrl = avatarUrl
            it.subscriberCount = followerCount
            it.streamCount = videoCount.toLong()
            it.description = description
        }

    suspend fun channel(
        context: Context,
        channelLink: String,
        tab: String,
        nextPage: Page?,
    ): ChannelPage {
        val mid = BilibiliRef.Uploader.ofLink(channelLink)?.mid ?: throw IllegalArgumentException("Not a Bilibili channel: $channelLink")
        val api = bilibiliApi(context)
        val info = api.channelInfo(mid)
        val url = channelUrl(mid.toString())
        val header = ChannelHeader(info.name, url, info.avatarUrl, info.bannerUrl, info.followerCount, info.description)

        if (tab == "playlists") {
            val page = nextPage.number
            val lists = api.channelPlaylists(mid, page)
            val items =
                lists.items.map { ref ->
                    PlaylistInfoItem(serviceId, BilibiliRef.Series(ref.kind, ref.mid, ref.id, ref.name).id, ref.name).apply {
                        thumbnailUrl = ref.coverUrl
                        uploaderName = info.name
                        streamCount = ref.videoCount.toLong()
                    }
                }
            return ChannelPage(header, items, pageAfter(page).takeIf { lists.hasMore })
        }

        val key =
            nextPage?.url?.split(':')?.let { BilibiliChannelPageKey(it[0].toIntOrNull() ?: 1, it.getOrNull(1)?.toLongOrNull() ?: 0L) }
                ?: BilibiliChannelPageKey(1, 0L)
        val videos = api.channelVideos(mid, key)
        val live = if (key.page == 1) listOfNotNull(LocalServerBilibiliLive.roomOf(context, mid)) else emptyList()
        val items = live + videos.videos.map { it.toStreamItem(info.name, info.avatarUrl, url) }
        val next = Page("${key.page + 1}:${videos.lastAid}").takeIf { videos.hasMore }
        return ChannelPage(header, items, next)
    }

    suspend fun playlist(
        context: Context,
        playlistUrl: String,
        nextPage: Page?,
    ): PlaylistPage {
        val parsed = BilibiliRef.Series.ofId(playlistUrl) ?: throw IllegalArgumentException("Not a Bilibili playlist: $playlistUrl")
        val api = bilibiliApi(context)
        val page = nextPage.number
        val result = api.playlistVideos(parsed.kind, parsed.mid, parsed.seriesId, page)
        val owner = optional("Uploader ${parsed.mid}") { api.channelInfo(parsed.mid) }
        val ownerUrl = channelUrl(parsed.mid.toString())
        val items = result.videos.map { it.toStreamItem(owner?.name.orEmpty(), owner?.avatarUrl.orEmpty(), ownerUrl) }
        val header = PlaylistHeader(parsed.name, playlistUrl, owner?.name.orEmpty(), result.total.toLong())
        return PlaylistPage(header, items, pageAfter(page).takeIf { page * PLAYLIST_PAGE_SIZE < result.total })
    }

    // endregion

    private val Page?.number: Int get() = this?.url?.toIntOrNull() ?: 1

    private fun pageAfter(page: Int) = Page((page + 1).toString())

    private const val PLAYLIST_PAGE_SIZE = 30
}
