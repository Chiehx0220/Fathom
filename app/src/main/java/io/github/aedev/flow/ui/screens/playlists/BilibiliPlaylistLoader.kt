package io.github.aedev.flow.ui.screens.playlists

import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.BilibiliApi
import io.github.aedev.flow.bilibili.BilibiliChannelVideo
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.data.model.Playlist
import io.github.aedev.flow.player.stream.BilibiliVideoMapper
import io.github.aedev.flow.utils.optional

/** Full series/season, 30/page. */
internal object BilibiliPlaylistLoader {
    private const val MAX_PAGES = 40

    suspend fun load(
        api: BilibiliApi,
        playlistId: String,
        ref: BilibiliRef.Series,
    ): Playlist {
        val uploader = optional("Uploader ${ref.mid}") { api.channelInfo(ref.mid) }
        val videos = mutableListOf<BilibiliChannelVideo>()
        var total = 0
        var page = 1
        while (page <= MAX_PAGES) {
            val result = api.playlistVideos(ref.kind, ref.mid, ref.seriesId, page)
            total = result.total
            if (result.videos.isEmpty()) break
            videos += result.videos
            if (total in 1..videos.size) break
            page++
        }
        val mapped =
            videos.distinctBy { it.bvid }.map { video ->
                BilibiliVideoMapper.videoFromChannel(video, ref.mid, uploader?.name.orEmpty(), uploader?.avatarUrl.orEmpty())
            }

        return Playlist(
            id = playlistId,
            name = ref.name,
            thumbnailUrl = mapped.firstOrNull()?.thumbnailUrl.orEmpty(),
            videoCount = mapped.size,
            videos = mapped,
            isLocal = false,
            serviceId = BILIBILI_SERVICE_ID,
        )
    }
}
