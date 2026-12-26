package io.github.aedev.flow.localserver.source

import io.github.aedev.flow.content.ChannelInfoItem
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.PlaylistInfoItem
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.paging.SearchResultItem
import io.github.aedev.flow.data.paging.toResultItems
import io.github.aedev.flow.data.paging.withoutHidden
import io.github.aedev.flow.innertube.YouTube
import io.github.aedev.flow.localserver.channelIdToUrl
import io.github.aedev.flow.localserver.loggedOrElse
import io.github.aedev.flow.localserver.phone.currentFeedExclusions
import io.github.aedev.flow.localserver.phone.thumbnailUrl
import io.github.aedev.flow.localserver.playlistIdToUrl

/** InnerTube search; continuation `yt:s:<token>`, unprefixed: extractor; shelves excluded. */
internal object LocalServerYouTubeSearch {
    private const val MORE = "yt:s:"
    private const val YOUTUBE = 0
    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
    private val PLAYLIST_ID = Regex("(PL|OLAK5uy_|RD|UU|FL)[A-Za-z0-9_-]+")

    /** Own continuation (not forwarded to extractor). */
    fun owns(page: Page?): Boolean = page?.url?.startsWith(MORE) == true

    /** Single page; null: extractor fallback (foreign page, failure, empty first). */
    suspend fun search(
        query: String,
        nextPage: Page?,
    ): ListPage? {
        if (nextPage != null && !owns(nextPage)) return null
        // Continuation failure: end; first-page failure: extractor.
        return loggedOrElse("InnerTube search", { if (owns(nextPage)) ListPage(emptyList(), null) else null }) {
            val page = YouTube.videoSearch(query, null, nextPage?.url?.removePrefix(MORE)).getOrThrow()
            val exclusions = currentFeedExclusions()
            val items =
                page
                    .toResultItems(shortsEnabled = true)
                    .withoutHidden(exclusions)
                    .mapNotNull { it.toInfoItem() }
            if (items.isEmpty() && nextPage == null) {
                null
            } else {
                ListPage(items, page.continuation?.let { Page(MORE + it) })
            }
        }
    }

    /** "Course" entry with playlist id: unplayable. */
    private fun Video.asPlaylist(): InfoItem? =
        if (PLAYLIST_ID.matches(id)) {
            PlaylistInfoItem(YOUTUBE, playlistIdToUrl(id), title).also {
                if (thumbnailUrl.isNotBlank()) it.thumbnailUrl = thumbnailUrl
                it.uploaderName = channelName
            }
        } else {
            null
        }

    private fun SearchResultItem.toInfoItem(): InfoItem? =
        when (this) {
            is SearchResultItem.VideoResult -> {
                if (VIDEO_ID.matches(video.id)) video.toStreamInfoItem(YOUTUBE) else video.asPlaylist()
            }

            is SearchResultItem.ChannelResult -> {
                ChannelInfoItem(YOUTUBE, channelIdToUrl(channel.id), channel.name).also {
                    if (channel.thumbnailUrl.isNotBlank()) it.thumbnailUrl = channel.thumbnailUrl
                    it.subscriberCount = channel.subscriberCount
                    if (channel.description.isNotBlank()) it.description = channel.description
                }
            }

            is SearchResultItem.PlaylistResult -> {
                PlaylistInfoItem(YOUTUBE, playlistIdToUrl(playlist.id), playlist.name).also {
                    if (playlist.thumbnailUrl.isNotBlank()) it.thumbnailUrl = playlist.thumbnailUrl
                    it.streamCount = playlist.videoCount.toLong()
                }
            }

            is SearchResultItem.ShelfResult -> {
                null
            }
        }
}
