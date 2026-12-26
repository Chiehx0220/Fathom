package io.github.aedev.flow.localserver.api

import io.github.aedev.flow.bilibili.serviceIdOfVideo
import io.github.aedev.flow.localserver.http.BadRequestException
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.phone.ClientVideoMeta
import io.github.aedev.flow.localserver.phone.buildFlowVideoFromParams
import io.github.aedev.flow.localserver.phone.playlistChoices
import io.github.aedev.flow.localserver.phone.ref
import io.github.aedev.flow.data.model.Video as FlowVideo

private const val MAX_PLAYLIST_NAME = 100

/** `id`: video to save; marks containing playlists. */
internal suspend fun RequestContext.handleApiPlaylists(params: Query): PlaylistChoices {
    val containing = params["id"]?.let { phone.playlists.playlistIdsOf(it) }.orEmpty()
    return PlaylistChoices(playlistChoices(phone.playlists.userPlaylists(), containing))
}

internal suspend fun RequestContext.handleApiMyList(params: Query): MyPlaylistPage {
    val info = phone.playlists.userPlaylist(params["id"].orEmpty()) ?: throw BadRequestException("Unknown playlist")
    return MyPlaylistPage(info.ref(), phone.playlists.userPlaylistItems(info.id).toCards())
}

internal suspend fun RequestContext.handleApiLiked() = CardListing(phone.playlists.likedItems().toCards())

/** Actions: `create` (`name`); `add`, `remove`, `rename`, `delete` (`playlist`); `add`/`remove` (video `url`). */
internal suspend fun RequestContext.handlePlaylistAction(params: Query): Status {
    val url = params["url"].orEmpty()

    fun name() =
        params["name"]
            .orEmpty()
            .trim()
            .take(MAX_PLAYLIST_NAME)
            .ifEmpty { throw BadRequestException("Missing 'name' parameter") }

    suspend fun existing() =
        params["playlist"].orEmpty().also {
            if (phone.playlists.userPlaylist(it) ==
                null
            ) {
                throw BadRequestException("Unknown playlist")
            }
        }

    suspend fun addVideo(playlistId: String) {
        if (url.isNotEmpty()) phone.playlists.addToPlaylist(playlistId, videoOf(url, params))
    }
    val playlistId =
        when (params["action"]) {
            "create" -> phone.playlists.createPlaylist(name()).also { addVideo(it) }
            "add" -> existing().also { addVideo(it) }
            "remove" -> existing().also { phone.playlists.removeFromPlaylist(it, url) }
            "rename" -> existing().also { phone.playlists.renamePlaylist(it, name()) }
            "delete" -> existing().also { phone.playlists.deletePlaylist(it) }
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
