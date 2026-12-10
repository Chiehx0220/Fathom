package io.github.aedev.flow.localserver

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.PlaylistInfoItem
import io.github.aedev.flow.content.StreamInfoItem
import io.github.aedev.flow.data.local.LikedVideoInfo
import io.github.aedev.flow.data.local.LikedVideosRepository
import io.github.aedev.flow.data.local.PlaylistRepository
import io.github.aedev.flow.data.recommendation.FlowNeuroEngine
import io.github.aedev.flow.data.recommendation.InteractionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import io.github.aedev.flow.data.model.Video as FlowVideo

internal fun HistoryDbHelper.playlistRepository() = localServerEntryPoint(appContext).playlistRepository()

/** Bookmarks and Watch Later via native PlaylistRepository (internal playlist). */
fun HistoryDbHelper.isPlaylistBookmarked(playlistUrl: String?): Boolean {
    val playlistId = playlistUrlToId(playlistUrl) ?: return false
    return runBlocking { playlistRepository().isExternalPlaylistSaved(playlistId) }
}

fun HistoryDbHelper.bookmarkPlaylist(
    playlistUrl: String,
    name: String?,
    thumbnailUrl: String?,
) {
    val playlistId = playlistUrlToId(playlistUrl) ?: return
    runBlocking { playlistRepository().saveExternalVideoPlaylist(playlistId, name ?: "", "", thumbnailUrl ?: "") }
}

fun HistoryDbHelper.unbookmarkPlaylist(playlistUrl: String) {
    val playlistId = playlistUrlToId(playlistUrl) ?: return
    runBlocking { playlistRepository().unsaveExternalPlaylist(playlistId) }
}

/** Bookmarks as [InfoItem]s; no uploader column. */
fun HistoryDbHelper.bookmarkedPlaylists(): List<InfoItem> =
    runBlocking {
        playlistRepository().getSavedVideoPlaylistsFlow().first().map { info ->
            val item = PlaylistInfoItem(0, playlistIdToUrl(info.id), info.name)
            if (info.thumbnailUrl.isNotEmpty()) {
                item.thumbnailUrl = info.thumbnailUrl
            }
            item
        }
    }

fun HistoryDbHelper.isWatchLater(videoUrl: String): Boolean {
    val videoId = LocalServerMedia.getVideoId(videoUrl)
    if (videoId.isEmpty()) return false
    return runBlocking { playlistRepository().isInWatchLater(videoId) }
}

/** Client-supplied card metadata (video unseen by server). */
internal data class ClientVideoMeta(
    val title: String,
    val uploader: String,
    val thumbnail: String?,
    val uploaderUrl: String?,
) {
    companion object {
        fun of(params: Query) =
            ClientVideoMeta(
                title = params["title"].takeUnless { it.isNullOrEmpty() } ?: "Shared Item",
                uploader = params["uploader"].orEmpty(),
                thumbnail = params["thumbnail"],
                uploaderUrl = params["uploaderUrl"],
            )
    }
}

/** Absent action params (duration, views, date): `-1`/empty. */
internal fun buildFlowVideoFromParams(
    videoId: String,
    meta: ClientVideoMeta,
    durationSeconds: Int = 0,
) = FlowVideo(
    id = videoId,
    title = meta.title,
    channelName = meta.uploader,
    channelId = channelUrlToId(meta.uploaderUrl) ?: "",
    thumbnailUrl = meta.thumbnail ?: "",
    duration = durationSeconds,
    viewCount = -1,
    uploadDate = "",
)

/** @mirrors VideoFeedbackUseCase.toggleWatchLater: also reports SAVED to FlowNeuroEngine, best-effort. */
internal fun HistoryDbHelper.addWatchLater(
    url: String,
    meta: ClientVideoMeta,
) {
    val videoId = LocalServerMedia.getVideoId(url)
    if (videoId.isEmpty()) return
    val video = buildFlowVideoFromParams(videoId, meta)
    runBlocking {
        playlistRepository().addToWatchLater(video)
        ensureFlowNeuroInitialized()
        try {
            FlowNeuroEngine.onVideoInteraction(video, InteractionType.SAVED)
        } catch (e: Exception) {
            serverLog("FlowNeuro SAVED signal error: " + e.message)
        }
    }
}

fun HistoryDbHelper.removeWatchLater(url: String) {
    val videoId = LocalServerMedia.getVideoId(url)
    if (videoId.isEmpty()) return
    runBlocking { playlistRepository().removeFromWatchLater(videoId) }
}

/** Watch Later [InfoItem]s; videos only. */
fun HistoryDbHelper.watchLaterItems(): List<InfoItem> =
    runBlocking {
        playlistRepository().getVideoOnlyWatchLaterFlow().first().map { it.toStreamInfoItem(0) }
    }

private fun HistoryDbHelper.likedVideosRepository() = localServerEntryPoint(appContext).likedVideosRepository()

/** @mirrors VideoPlayerViewModel.likeVideo, VideoPlayerViewModel.dislikeVideo: via `LikedVideosRepository` (DataStore). `-1`/empty as [addWatchLater]. */
fun HistoryDbHelper.likeState(videoUrl: String): String? {
    val videoId = LocalServerMedia.getVideoId(videoUrl)
    if (videoId.isEmpty()) return null
    return runBlocking { likedVideosRepository().getLikeState(videoId).first() }
}

internal fun HistoryDbHelper.likeVideo(
    url: String,
    meta: ClientVideoMeta,
    serviceId: Int,
) {
    val videoId = LocalServerMedia.getVideoId(url)
    if (videoId.isEmpty()) return
    runBlocking {
        likedVideosRepository().likeVideo(
            LikedVideoInfo(
                videoId = videoId,
                title = meta.title,
                thumbnail = meta.thumbnail ?: "",
                channelName = meta.uploader,
                serviceId = serviceId,
            ),
        )
        reportRatingSignal(videoId, meta, InteractionType.LIKED)
    }
}

internal fun HistoryDbHelper.dislikeVideo(
    url: String,
    meta: ClientVideoMeta,
) {
    val videoId = LocalServerMedia.getVideoId(url)
    if (videoId.isEmpty()) return
    runBlocking {
        likedVideosRepository().dislikeVideo(videoId)
        reportRatingSignal(videoId, meta, InteractionType.DISLIKED)
    }
}

fun HistoryDbHelper.removeLikeState(url: String) {
    val videoId = LocalServerMedia.getVideoId(url)
    if (videoId.isEmpty()) return
    runBlocking { likedVideosRepository().removeLikeState(videoId) }
}

private suspend fun HistoryDbHelper.reportRatingSignal(
    videoId: String,
    meta: ClientVideoMeta,
    type: InteractionType,
) {
    ensureFlowNeuroInitialized()
    try {
        val video = buildFlowVideoFromParams(videoId, meta)
        FlowNeuroEngine.onVideoInteraction(video, type)
    } catch (e: Exception) {
        serverLog("FlowNeuro $type signal error: " + e.message)
    }
}
