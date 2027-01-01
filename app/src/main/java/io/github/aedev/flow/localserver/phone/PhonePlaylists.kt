package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.bilibili.serviceIdOfVideo
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.local.serviceId
import io.github.aedev.flow.data.model.PlaylistInfo
import io.github.aedev.flow.data.model.serviceId
import io.github.aedev.flow.data.playlist.inListOrder
import io.github.aedev.flow.localserver.api.PlaylistCard
import io.github.aedev.flow.localserver.api.PlaylistChoice
import io.github.aedev.flow.localserver.api.PlaylistRef
import io.github.aedev.flow.localserver.api.toCard
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.source.toStreamInfoItem
import kotlinx.coroutines.flow.first
import io.github.aedev.flow.data.model.Video as FlowVideo

/** User playlists and liked list. */
internal class PhonePlaylists(
    private val phone: PhoneData,
) {
    /** User video playlists (Watch Later, saved and music excluded). */
    suspend fun userPlaylists(): List<PlaylistInfo> =
        phone.library
            .playlistRepository()
            .getUserCreatedVideoPlaylistsFlow()
            .inListOrder(phone.playerPreferences().playlistListOrder)
            .first()

    suspend fun userPlaylist(playlistId: String): PlaylistInfo? = userPlaylists().firstOrNull { it.id == playlistId }

    suspend fun playlistIdsOf(videoUrl: String): Set<String> {
        val videoId = LocalServerMedia.getVideoId(videoUrl).ifEmpty { return emptySet() }
        return phone.library
            .playlistRepository()
            .getPlaylistIdsForVideo(videoId)
            .toSet()
    }

    suspend fun userPlaylistItems(playlistId: String): List<InfoItem> =
        phone.library.playlistRepository().getPlaylistVideosFlow(playlistId).first().map {
            it.toStreamInfoItem(serviceIdOfVideo(it.id, it.serviceId))
        }

    /** App save-sheet id scheme. */
    suspend fun createPlaylist(name: String): String {
        val id = System.currentTimeMillis().toString()
        phone.library.playlistRepository().createPlaylist(id, name, "", isPrivate = true)
        return id
    }

    suspend fun renamePlaylist(
        playlistId: String,
        name: String,
    ) = phone.library.playlistRepository().updatePlaylistName(playlistId, name)

    suspend fun deletePlaylist(playlistId: String) = phone.library.playlistRepository().deletePlaylist(playlistId)

    suspend fun addToPlaylist(
        playlistId: String,
        video: FlowVideo,
    ) = phone.library.playlistRepository().addVideoToPlaylist(playlistId, video)

    suspend fun removeFromPlaylist(
        playlistId: String,
        videoUrl: String,
    ) {
        val videoId = LocalServerMedia.getVideoId(videoUrl).ifEmpty { return }
        phone.library.playlistRepository().removeVideoFromPlaylist(playlistId, videoId)
    }

    /** Non-music likes, newest first. */
    suspend fun likedItems(): List<InfoItem> =
        phone.graph.likedVideosRepository().getLikedVideosFlow().first().map { like ->
            FlowVideo(
                id = like.videoId,
                title = like.title,
                channelName = like.channelName,
                channelId = like.channelId.orEmpty(),
                thumbnailUrl = like.thumbnail,
                duration = like.durationSeconds,
                viewCount = -1,
                uploadDate = "",
            ).toStreamInfoItem(serviceIdOfVideo(like.videoId, like.serviceId))
        }
}

internal fun PlaylistInfo.ref() = PlaylistRef(id, name, videoCount)

/** Library card; `isLocal`: in-app playlist route. */
internal fun PlaylistInfo.toCard() = PlaylistCard(id, ServiceIds.YOUTUBE, name, thumbnailUrl, videoCount, isLocal = true)

/** Picker rows; `contains`: holds video. */
internal fun playlistChoices(
    playlists: List<PlaylistInfo>,
    containing: Set<String>,
): List<PlaylistChoice> = playlists.map { PlaylistChoice(it.id, it.name, it.videoCount, it.id in containing) }
