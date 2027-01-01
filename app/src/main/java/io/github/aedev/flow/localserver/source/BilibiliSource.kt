package io.github.aedev.flow.localserver.source

import android.content.Context
import io.github.aedev.flow.bilibili.BilibiliChannelPageKey
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.bilibili.BilibiliSearchItem
import io.github.aedev.flow.bilibili.BilibiliSearchType
import io.github.aedev.flow.content.ChannelInfoItem
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.di.bilibiliApi
import io.github.aedev.flow.localserver.api.Bullet
import io.github.aedev.flow.localserver.phone.bilibiliBlockOf
import io.github.aedev.flow.localserver.phone.networkLabel
import io.github.aedev.flow.localserver.phone.thumbnailUrl
import io.github.aedev.flow.utils.optional
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Native Bilibili client; continuation [Page] url: page number or "<page>:<lastAid>". */
internal class BilibiliSource(
    private val context: Context,
) : ServiceSource {
    private val api get() = bilibiliApi(context)

    /** Live rooms, popular videos. */
    override suspend fun home(): List<InfoItem> =
        coroutineScope {
            val lives = async { LocalServerBilibiliLive.recommended(context) }
            val popular = api.popular().map { it.toVideoItem() }
            lives.await() + popular
        }

    override suspend fun search(
        query: String,
        nextPage: Page?,
    ): ListPage {
        val page = nextPage.number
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
        ChannelInfoItem(LocalServerBilibili.serviceId, LocalServerBilibili.channelUrl(mid.toString()), name).also {
            it.thumbnailUrl = avatarUrl
            it.subscriberCount = followerCount
            it.streamCount = videoCount.toLong()
            it.description = description
        }

    override suspend fun channel(
        channelUrl: String,
        nextPage: Page?,
    ): ChannelPage {
        val mid = requireNotNull(BilibiliRef.Uploader.ofLink(channelUrl)) { "Not a Bilibili channel: $channelUrl" }.mid
        val cursor = nextPage?.url.orEmpty().split(':')
        val key = BilibiliChannelPageKey(nextPage.number, cursor.getOrNull(1)?.toLongOrNull() ?: 0L)
        return coroutineScope {
            val owner = async { api.channelInfo(mid) }
            val live = async { if (key.page == 1) LocalServerBilibiliLive.roomOf(context, mid) else null }
            val videos = api.channelVideos(mid, key)
            val info = owner.await()
            val url = LocalServerBilibili.channelUrl(mid.toString())
            ChannelPage(
                ChannelHeader(info.name, url, info.avatarUrl, info.bannerUrl, info.followerCount, info.description),
                listOfNotNull(live.await()) + videos.videos.map { it.toStreamItem(info.name, info.avatarUrl, url) },
                Page("${key.page + 1}:${videos.lastAid}").takeIf { videos.hasMore },
            )
        }
    }

    override suspend fun playlist(
        playlistUrl: String,
        nextPage: Page?,
    ): PlaylistPage {
        val ref = requireNotNull(BilibiliRef.Series.ofId(playlistUrl)) { "Not a Bilibili playlist: $playlistUrl" }
        val page = nextPage.number
        return coroutineScope {
            val uploader = async { optional("Uploader ${ref.mid}") { api.channelInfo(ref.mid) } }
            val result = api.playlistVideos(ref.kind, ref.mid, ref.seriesId, page)
            val owner = uploader.await()
            val url = LocalServerBilibili.channelUrl(ref.mid.toString())
            PlaylistPage(
                PlaylistHeader(ref.name, playlistUrl, owner?.name.orEmpty(), result.total.toLong()),
                result.videos.map { it.toStreamItem(owner?.name.orEmpty(), owner?.avatarUrl.orEmpty(), url) },
                pageAfter(page).takeIf { page * PLAYLIST_PAGE_SIZE < result.total },
            )
        }
    }

    override suspend fun streamInfo(mediaUrl: String) = LocalServerBilibiliStreams.streamInfo(context, mediaUrl)

    override suspend fun danmaku(mediaUrl: String): List<Bullet> {
        val ref = BilibiliRef.Video.parse(LocalServerBilibili.videoIdOf(mediaUrl))
        return api.danmaku(api.videoInfo(ref.bvid, ref.part)).map { it.toBullet() }
    }

    /** Risk control refusal. */
    override fun playbackBlock(
        mediaUrl: String,
        failure: Throwable?,
    ) = bilibiliBlockOf(failure) { networkLabel(context) }

    private val Page?.number: Int get() = this?.url?.substringBefore(':')?.toIntOrNull() ?: 1

    private fun pageAfter(page: Int) = Page((page + 1).toString())

    private companion object {
        const val SEARCH_LIVES = 3
        const val PLAYLIST_PAGE_SIZE = 30
    }
}
