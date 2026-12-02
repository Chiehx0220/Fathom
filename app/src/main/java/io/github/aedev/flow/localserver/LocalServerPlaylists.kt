package io.github.aedev.flow.localserver

import io.github.aedev.flow.bilibili.serviceIdOfVideo
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.data.local.LikedVideosRepository
import io.github.aedev.flow.data.model.PlaylistInfo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import io.github.aedev.flow.data.model.Video as FlowVideo

/** User video playlists (Watch Later, saved and music excluded). */
fun HistoryDbHelper.userPlaylists(): List<PlaylistInfo> =
    runBlocking {
        playlistRepository().getUserCreatedVideoPlaylistsFlow().first()
    }

fun HistoryDbHelper.userPlaylist(playlistId: String): PlaylistInfo? = userPlaylists().firstOrNull { it.id == playlistId }

fun HistoryDbHelper.playlistIdsOf(videoUrl: String): Set<String> {
    val videoId = LocalServerMedia.getVideoId(videoUrl).ifEmpty { return emptySet() }
    return runBlocking { playlistRepository().getPlaylistIdsForVideo(videoId).toSet() }
}

fun HistoryDbHelper.userPlaylistItems(playlistId: String): List<InfoItem> =
    runBlocking {
        playlistRepository().getPlaylistVideosFlow(playlistId).first().map { it.toStreamInfoItem(serviceIdOfVideo(it.id, it.serviceId)) }
    }

/** App save-sheet id scheme. */
fun HistoryDbHelper.createPlaylist(name: String): String {
    val id = System.currentTimeMillis().toString()
    runBlocking { playlistRepository().createPlaylist(id, name, "", isPrivate = true) }
    return id
}

fun HistoryDbHelper.renamePlaylist(
    playlistId: String,
    name: String,
) = runBlocking { playlistRepository().updatePlaylistName(playlistId, name) }

fun HistoryDbHelper.deletePlaylist(playlistId: String) = runBlocking { playlistRepository().deletePlaylist(playlistId) }

fun HistoryDbHelper.addToPlaylist(
    playlistId: String,
    video: FlowVideo,
) = runBlocking { playlistRepository().addVideoToPlaylist(playlistId, video) }

fun HistoryDbHelper.removeFromPlaylist(
    playlistId: String,
    videoUrl: String,
) {
    val videoId = LocalServerMedia.getVideoId(videoUrl).ifEmpty { return }
    runBlocking { playlistRepository().removeVideoFromPlaylist(playlistId, videoId) }
}

/** Non-music likes, newest first. */
fun HistoryDbHelper.likedItems(): List<InfoItem> =
    runBlocking {
        LikedVideosRepository.getInstance(appContext).getLikedVideosFlow().first().map { like ->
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
internal fun PlaylistInfo.toCard() = PlaylistCard(id, LocalServerMedia.SERVICE_YOUTUBE, name, thumbnailUrl, videoCount, isLocal = true)

/** Picker rows; `contains`: holds the video. */
internal fun playlistChoices(
    playlists: List<PlaylistInfo>,
    containing: Set<String>,
): List<PlaylistChoice> = playlists.map { PlaylistChoice(it.id, it.name, it.videoCount, it.id in containing) }
