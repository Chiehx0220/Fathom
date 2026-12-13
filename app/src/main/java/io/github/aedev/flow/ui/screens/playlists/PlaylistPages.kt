package io.github.aedev.flow.ui.screens.playlists

import android.content.Context
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.data.repository.RemotePlaylistPage
import io.github.aedev.flow.data.repository.YouTubePlaylistRepository

/** Remote playlist pages, Bilibili series or [youTube]. */
internal class PlaylistPages(
    private val context: Context,
    private val youTube: YouTubePlaylistRepository,
    private val playlistId: String,
) {
    private val isSeries = BilibiliRef.Series.ofId(playlistId) != null

    /** Whole list; null on failure. */
    suspend fun complete(): RemotePlaylistPage? = if (isSeries) bilibiliPlaylistPage(context, playlistId) else youTube.complete(playlistId)

    /** Cached or first page, failure cause kept. */
    suspend fun first(): Result<RemotePlaylistPage> =
        if (isSeries) {
            bilibiliPlaylistPage(context, playlistId)?.let { Result.success(it) } ?: Result.failure(NoSuchElementException(playlistId))
        } else {
            youTube.cachedComplete(playlistId)?.let { Result.success(it) } ?: youTube.firstPageResult(playlistId)
        }
}
