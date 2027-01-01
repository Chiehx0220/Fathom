package io.github.aedev.flow.localserver.source

import android.content.Context
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.localserver.api.token
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.pageOrEnd
import io.github.aedev.flow.localserver.playlistUrlToId

/** App playlist repository; continuation `yt:l:<token>` (id in [Page.id]); first-page failure: throw, continuation failure: end. */
internal object LocalServerYouTubePlaylist {
    private const val MORE = "yt:l:"
    private const val UNKNOWN_COUNT = -1L

    suspend fun page(
        context: Context,
        playlistUrl: String,
        nextPage: Page?,
    ): PlaylistPage {
        val id = nextPage?.id ?: playlistUrlToId(playlistUrl) ?: throw IllegalArgumentException("Not a YouTube playlist: $playlistUrl")
        val repository = localServerEntryPoint(context).youTubePlaylistRepository()
        val carried = PlaylistHeader("", playlistUrl, "", UNKNOWN_COUNT)
        return pageOrEnd("InnerTube playlist", nextPage, { PlaylistPage(carried, emptyList(), null) }) {
            if (nextPage != null) {
                val more = repository.nextPage(id, nextPage.url.orEmpty().removePrefix(MORE))
                PlaylistPage(carried, items(more?.first.orEmpty()), more?.second?.let { cursor(id, it) })
            } else {
                val first = repository.firstPage(id) ?: throw IllegalStateException("Playlist $id unavailable")
                val count = first.videoCount?.toLong() ?: UNKNOWN_COUNT
                val header = PlaylistHeader(first.title, playlistUrl, first.ownerName.orEmpty(), count)
                PlaylistPage(header, items(first.videos), first.continuation?.let { cursor(id, it) })
            }
        }
    }

    private fun cursor(
        playlistId: String,
        token: String,
    ) = Page(url = MORE + token, id = playlistId)

    private fun items(videos: List<Video>): List<InfoItem> = videos.map { it.toStreamInfoItem(ServiceIds.YOUTUBE) }
}
