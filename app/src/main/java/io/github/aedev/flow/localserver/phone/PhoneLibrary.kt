package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.PlaylistInfoItem
import io.github.aedev.flow.content.StreamInfoItem
import io.github.aedev.flow.data.local.LikedVideosRepository
import io.github.aedev.flow.data.local.PlaylistRepository
import io.github.aedev.flow.data.playlist.inListOrder
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.playlistIdToUrl
import io.github.aedev.flow.localserver.playlistUrlToId
import io.github.aedev.flow.localserver.source.toStreamInfoItem
import kotlinx.coroutines.flow.first
import io.github.aedev.flow.data.model.Video as FlowVideo

/** Bookmarks, Watch Later, likes. */
internal class PhoneLibrary(
    private val phone: PhoneData,
) {
    fun playlistRepository() = phone.graph.playlistRepository()

    /** Bookmarks and Watch Later via native PlaylistRepository (internal playlist). */
    suspend fun isPlaylistBookmarked(playlistUrl: String?): Boolean {
        val playlistId = playlistUrlToId(playlistUrl) ?: return false
        return playlistRepository().isExternalPlaylistSaved(playlistId)
    }

    suspend fun bookmarkPlaylist(
        playlistUrl: String,
        name: String?,
        videos: List<FlowVideo>,
    ) {
        val playlistId = playlistUrlToId(playlistUrl) ?: return
        playlistRepository().saveExternalPlaylist(playlistId, name ?: "", "", "", isMusic = false, videos = videos)
    }

    suspend fun unbookmarkPlaylist(playlistUrl: String) {
        val playlistId = playlistUrlToId(playlistUrl) ?: return
        playlistRepository().unsaveExternalPlaylist(playlistId)
    }

    /** Bookmarks as [InfoItem]s; no uploader column. */
    suspend fun bookmarkedPlaylists(): List<InfoItem> =
        playlistRepository()
            .getSavedVideoPlaylistsFlow()
            .inListOrder(phone.playerPreferences().playlistListOrder)
            .first()
            .map { info ->
                val item = PlaylistInfoItem(0, playlistIdToUrl(info.id), info.name)
                if (info.thumbnailUrl.isNotEmpty()) {
                    item.thumbnailUrl = info.thumbnailUrl
                }
                item
            }

    suspend fun isWatchLater(videoUrl: String): Boolean {
        val videoId = LocalServerMedia.getVideoId(videoUrl)
        if (videoId.isEmpty()) return false
        return playlistRepository().isInWatchLater(videoId)
    }

    suspend fun addWatchLater(
        url: String,
        meta: ClientVideoMeta,
        durationSeconds: Int = 0,
    ) {
        val videoId = LocalServerMedia.getVideoId(url)
        if (videoId.isEmpty()) return
        val video = buildFlowVideoFromParams(videoId, meta, durationSeconds)
        phone.graph.videoFeedback().saveToWatchLater(video)
    }

    suspend fun removeWatchLater(url: String) {
        val videoId = LocalServerMedia.getVideoId(url)
        if (videoId.isEmpty()) return
        playlistRepository().removeFromWatchLater(videoId)
    }

    /** Watch Later [InfoItem]s; videos only. */
    suspend fun watchLaterItems(): List<InfoItem> = playlistRepository().getVideoOnlyWatchLaterFlow().first().map { it.toStreamInfoItem(0) }

    private fun likedVideosRepository() = phone.graph.likedVideosRepository()

    suspend fun likeState(videoUrl: String): String? {
        val videoId = LocalServerMedia.getVideoId(videoUrl)
        if (videoId.isEmpty()) return null
        return likedVideosRepository().getLikeState(videoId).first()
    }

    private fun engagement() = phone.graph.videoEngagement()

    suspend fun likeVideo(
        url: String,
        meta: ClientVideoMeta,
        serviceId: Int,
        durationSeconds: Int = 0,
    ) {
        val videoId = LocalServerMedia.getVideoId(url)
        if (videoId.isEmpty()) return
        val video = buildFlowVideoFromParams(videoId, meta, durationSeconds)
        engagement().like(video, signalVideo = video)
    }

    suspend fun dislikeVideo(
        url: String,
        meta: ClientVideoMeta,
        durationSeconds: Int = 0,
    ) {
        val videoId = LocalServerMedia.getVideoId(url)
        if (videoId.isEmpty()) return
        engagement().dislike(videoId, signalVideo = buildFlowVideoFromParams(videoId, meta, durationSeconds))
    }

    suspend fun removeLikeState(url: String) {
        val videoId = LocalServerMedia.getVideoId(url)
        if (videoId.isEmpty()) return
        engagement().removeLike(videoId)
    }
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
