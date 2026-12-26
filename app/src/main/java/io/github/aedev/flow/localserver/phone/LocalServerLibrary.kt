package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.PlaylistInfoItem
import io.github.aedev.flow.content.StreamInfoItem
import io.github.aedev.flow.data.local.LikedVideosRepository
import io.github.aedev.flow.data.local.PlaylistRepository
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.playlistIdToUrl
import io.github.aedev.flow.localserver.playlistUrlToId
import io.github.aedev.flow.localserver.source.toStreamInfoItem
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
        inPhoneListOrder(playerPreferences(), playlistRepository().getSavedVideoPlaylistsFlow().first()).map { info ->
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

internal fun HistoryDbHelper.addWatchLater(
    url: String,
    meta: ClientVideoMeta,
    durationSeconds: Int = 0,
) {
    val videoId = LocalServerMedia.getVideoId(url)
    if (videoId.isEmpty()) return
    val video = buildFlowVideoFromParams(videoId, meta, durationSeconds)
    runBlocking { localServerEntryPoint(appContext).videoFeedback().saveToWatchLater(video) }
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

fun HistoryDbHelper.likeState(videoUrl: String): String? {
    val videoId = LocalServerMedia.getVideoId(videoUrl)
    if (videoId.isEmpty()) return null
    return runBlocking { likedVideosRepository().getLikeState(videoId).first() }
}

private fun HistoryDbHelper.engagement() = localServerEntryPoint(appContext).videoEngagement()

internal fun HistoryDbHelper.likeVideo(
    url: String,
    meta: ClientVideoMeta,
    serviceId: Int,
    durationSeconds: Int = 0,
) {
    val videoId = LocalServerMedia.getVideoId(url)
    if (videoId.isEmpty()) return
    val video = buildFlowVideoFromParams(videoId, meta, durationSeconds)
    runBlocking { engagement().like(video, signalVideo = video) }
}

internal fun HistoryDbHelper.dislikeVideo(
    url: String,
    meta: ClientVideoMeta,
    durationSeconds: Int = 0,
) {
    val videoId = LocalServerMedia.getVideoId(url)
    if (videoId.isEmpty()) return
    runBlocking { engagement().dislike(videoId, signalVideo = buildFlowVideoFromParams(videoId, meta, durationSeconds)) }
}

fun HistoryDbHelper.removeLikeState(url: String) {
    val videoId = LocalServerMedia.getVideoId(url)
    if (videoId.isEmpty()) return
    runBlocking { engagement().removeLike(videoId) }
}
