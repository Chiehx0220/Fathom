package io.github.aedev.flow.localserver.source

import io.github.aedev.flow.content.ChannelInfoItem
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.PlaylistInfoItem
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.paging.SearchResultItem
import io.github.aedev.flow.data.paging.toResultItems
import io.github.aedev.flow.data.paging.withoutHidden
import io.github.aedev.flow.innertube.YouTube
import io.github.aedev.flow.localserver.channelIdToUrl
import io.github.aedev.flow.localserver.pageOrEnd
import io.github.aedev.flow.localserver.phone.currentFeedExclusions
import io.github.aedev.flow.localserver.phone.thumbnailUrl
import io.github.aedev.flow.localserver.playlistIdToUrl

/** InnerTube search; continuation `yt:s:<token>`; shelves excluded. */
internal object LocalServerYouTubeSearch {
    private const val MORE = "yt:s:"
    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
    private val PLAYLIST_ID = Regex("(PL|OLAK5uy_|RD|UU|FL)[A-Za-z0-9_-]+")

    suspend fun search(
        query: String,
        nextPage: Page?,
    ): ListPage =
        pageOrEnd("InnerTube search", nextPage, { ListPage.END }) {
            val page = YouTube.videoSearch(query, null, nextPage?.url?.removePrefix(MORE)).getOrThrow()
            val items =
                page
                    .toResultItems(shortsEnabled = true)
                    .withoutHidden(currentFeedExclusions())
                    .mapNotNull { it.toInfoItem() }
            ListPage(items, page.continuation?.let { Page(MORE + it) })
        }

    /** "Course" entry with playlist id: unplayable. */
    private fun Video.asPlaylist(): InfoItem? =
        if (PLAYLIST_ID.matches(id)) {
            PlaylistInfoItem(ServiceIds.YOUTUBE, playlistIdToUrl(id), title).also {
                if (thumbnailUrl.isNotBlank()) it.thumbnailUrl = thumbnailUrl
                it.uploaderName = channelName
            }
        } else {
            null
        }

    private fun SearchResultItem.toInfoItem(): InfoItem? =
        when (this) {
            is SearchResultItem.VideoResult -> {
                if (VIDEO_ID.matches(video.id)) video.toStreamInfoItem(ServiceIds.YOUTUBE) else video.asPlaylist()
            }

            is SearchResultItem.ChannelResult -> {
                ChannelInfoItem(ServiceIds.YOUTUBE, channelIdToUrl(channel.id), channel.name).also {
                    if (channel.thumbnailUrl.isNotBlank()) it.thumbnailUrl = channel.thumbnailUrl
                    it.subscriberCount = channel.subscriberCount
                    if (channel.description.isNotBlank()) it.description = channel.description
                }
            }

            is SearchResultItem.PlaylistResult -> {
                PlaylistInfoItem(ServiceIds.YOUTUBE, playlistIdToUrl(playlist.id), playlist.name).also {
                    if (playlist.thumbnailUrl.isNotBlank()) it.thumbnailUrl = playlist.thumbnailUrl
                    it.streamCount = playlist.videoCount.toLong()
                }
            }

            is SearchResultItem.ShelfResult -> {
                null
            }
        }
}
