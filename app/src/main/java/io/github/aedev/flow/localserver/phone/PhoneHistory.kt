package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.local.VideoHistoryEntry
import io.github.aedev.flow.data.local.serviceId
import io.github.aedev.flow.localserver.api.VideoCard
import io.github.aedev.flow.localserver.channelIdToUrl
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.videoIdToUrl
import io.github.aedev.flow.localserver.web.WebFormat
import kotlinx.coroutines.flow.first

/** View history and resume positions. */
internal class PhoneHistory(
    private val phone: PhoneData,
) : WatchPositions {
    fun viewHistory() = phone.graph.viewHistory()

    suspend fun entry(videoId: String) = viewHistory().getVideoHistory(videoId).first()

    override suspend fun saved(videoUrl: String): Saved? {
        val videoId = LocalServerMedia.getVideoId(videoUrl)
        if (videoId.isEmpty()) return null
        val entry = entry(videoId) ?: return null
        return Saved(entry.position, entry.duration, entry.timestamp)
    }

    /** History upsert preserving position. */
    suspend fun saveToHistory(
        title: String,
        url: String,
        uploader: String,
        thumbnailUrl: String,
        uploaderUrl: String?,
        isShort: Boolean = false,
    ) {
        val videoId = LocalServerMedia.getVideoId(url)
        if (videoId.isEmpty()) return
        viewHistory().touchHistoryEntry(
            videoId = videoId,
            title = title,
            thumbnailUrl = thumbnailUrl,
            channelName = uploader,
            channelId = channelUrlToId(uploaderUrl) ?: "",
            isShort = isShort,
        )
    }

    /** Progress-only update (position, duration). */
    override suspend fun updateWatchPosition(
        videoUrl: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        val videoId = LocalServerMedia.getVideoId(videoUrl)
        if (videoId.isEmpty()) return
        val row = entry(videoId) ?: return
        viewHistory().savePlaybackPosition(
            videoId = videoId,
            position = positionMs,
            duration = durationMs,
            title = row.title,
            thumbnailUrl = row.thumbnailUrl,
            channelName = row.channelName,
            channelId = row.channelId,
            isMusic = row.isMusic,
            isShort = row.isShort,
            isLocal = row.isLocal,
        )
    }

    suspend fun removeFromHistory(videoUrl: String) {
        val videoId = LocalServerMedia.getVideoId(videoUrl)
        if (videoId.isEmpty()) return
        viewHistory().clearVideoHistory(videoId)
    }

    suspend fun clearHistory() {
        viewHistory().clearAllHistory()
    }

    /** History rows: video fields, progress (0-100). */
    suspend fun historyCards(): List<VideoCard> = viewHistory().getAllHistory().first().toVideoCards()
}

internal fun List<VideoHistoryEntry>.toVideoCards(): List<VideoCard> {
    // Duplicate rows (bare and whole-link ids): latest wins.
    val seen = HashSet<String>()
    return mapNotNull { entry ->
        val url = videoIdToUrl(entry.videoId, entry.serviceId)
        if (!seen.add(url)) return@mapNotNull null
        VideoCard(
            id = LocalServerMedia.getVideoId(entry.videoId),
            url = url,
            serviceId = entry.serviceId,
            title = entry.title,
            channelName = entry.channelName,
            channelId = if (entry.channelId.isNotEmpty()) channelIdToUrl(entry.channelId, entry.serviceId) else "",
            thumbnailUrl = WebFormat.getThumbnailUrl(entry.thumbnailUrl),
            channelThumbnailUrl = "",
            duration = (entry.duration / 1000).toInt(),
            viewCount = -1,
            uploadDate = "",
            isLive = false,
            isShort = entry.isShort,
            progress = entry.progressPercentage.toInt().coerceIn(0, 100),
        )
    }
}
