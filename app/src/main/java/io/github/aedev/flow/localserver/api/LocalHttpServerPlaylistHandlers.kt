package io.github.aedev.flow.localserver.api

import io.github.aedev.flow.bilibili.serviceIdOfVideo
import io.github.aedev.flow.localserver.http.BadRequestException
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.phone.ClientVideoMeta
import io.github.aedev.flow.localserver.phone.addToPlaylist
import io.github.aedev.flow.localserver.phone.buildFlowVideoFromParams
import io.github.aedev.flow.localserver.phone.createPlaylist
import io.github.aedev.flow.localserver.phone.deletePlaylist
import io.github.aedev.flow.localserver.phone.likedItems
import io.github.aedev.flow.localserver.phone.playlistChoices
import io.github.aedev.flow.localserver.phone.playlistIdsOf
import io.github.aedev.flow.localserver.phone.ref
import io.github.aedev.flow.localserver.phone.removeFromPlaylist
import io.github.aedev.flow.localserver.phone.renamePlaylist
import io.github.aedev.flow.localserver.phone.userPlaylist
import io.github.aedev.flow.localserver.phone.userPlaylistItems
import io.github.aedev.flow.localserver.phone.userPlaylists
import io.github.aedev.flow.data.model.Video as FlowVideo

private const val MAX_PLAYLIST_NAME = 100

/** `id`: video to save; marks containing playlists. */
internal fun RequestContext.handleApiPlaylists(params: Query): PlaylistChoices {
    val containing = params["id"]?.let { dbHelper.playlistIdsOf(it) }.orEmpty()
    return PlaylistChoices(playlistChoices(dbHelper.userPlaylists(), containing))
}

internal fun RequestContext.handleApiMyList(params: Query): MyPlaylistPage {
    val info = dbHelper.userPlaylist(params["id"].orEmpty()) ?: throw BadRequestException("Unknown playlist")
    return MyPlaylistPage(info.ref(), dbHelper.userPlaylistItems(info.id).toCards())
}

internal fun RequestContext.handleApiLiked() = CardListing(dbHelper.likedItems().toCards())

/** Actions: `create` (`name`); `add`, `remove`, `rename`, `delete` (`playlist`); `add`/`remove` (video `url`). */
internal fun RequestContext.handlePlaylistAction(params: Query): Status {
    val url = params["url"].orEmpty()

    fun name() =
        params["name"]
            .orEmpty()
            .trim()
            .take(MAX_PLAYLIST_NAME)
            .ifEmpty { throw BadRequestException("Missing 'name' parameter") }

    fun existing() =
        params["playlist"].orEmpty().also {
            if (dbHelper.userPlaylist(it) ==
                null
            ) {
                throw BadRequestException("Unknown playlist")
            }
        }

    fun addVideo(playlistId: String) {
        if (url.isNotEmpty()) dbHelper.addToPlaylist(playlistId, videoOf(url, params))
    }
    val playlistId =
        when (params["action"]) {
            "create" -> dbHelper.createPlaylist(name()).also(::addVideo)
            "add" -> existing().also(::addVideo)
            "remove" -> existing().also { dbHelper.removeFromPlaylist(it, url) }
            "rename" -> existing().also { dbHelper.renamePlaylist(it, name()) }
            "delete" -> existing().also { dbHelper.deletePlaylist(it) }
            else -> throw BadRequestException("Unknown action")
        }
    return Status("success", playlist = playlistId)
}

private fun videoOf(
    url: String,
    params: Query,
): FlowVideo {
    val videoId = LocalServerMedia.getVideoId(url).ifEmpty { throw BadRequestException("Not a video") }
    return buildFlowVideoFromParams(videoId, ClientVideoMeta.of(params))
}
