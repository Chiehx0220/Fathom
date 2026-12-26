package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.local.VideoHistoryEntry
import io.github.aedev.flow.localserver.api.VideoCard
import io.github.aedev.flow.localserver.channelIdToUrl
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.videoIdToUrl
import io.github.aedev.flow.localserver.web.WebFormat
import io.github.aedev.flow.player.PlaybackResumePolicy
import kotlinx.coroutines.flow.first

/** View history and resume positions. */
internal class PhoneHistory(
    private val phone: PhoneData,
) {
    fun viewHistory() = phone.graph.viewHistory()

    /** History upsert preserving position; `uploaderAvatar` dropped (no column). */
    suspend fun saveToHistory(
        title: String,
        url: String,
        uploader: String,
        thumbnailUrl: String,
        @Suppress("UNUSED_PARAMETER") serviceId: Int,
        uploaderUrl: String?,
        @Suppress("UNUSED_PARAMETER") uploaderAvatar: String?,
    ) {
        val videoId = LocalServerMedia.getVideoId(url)
        if (videoId.isEmpty()) return
        viewHistory().touchHistoryEntry(
            videoId = videoId,
            title = title,
            thumbnailUrl = thumbnailUrl,
            channelName = uploader,
            channelId = channelUrlToId(uploaderUrl) ?: "",
        )
    }

    /** Progress-only update (position, duration). */
    suspend fun updateWatchPosition(
        videoUrl: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        val videoId = LocalServerMedia.getVideoId(videoUrl)
        if (videoId.isEmpty()) return
        // Paused history, Deep Flow: rows untouched (`ViewHistory` writers' rule).
        if (!phone.playerPreferences().isWatchHistorySavingBlocked()) viewHistory().updatePlaybackProgress(videoId, positionMs, durationMs)
    }

    /** Phone resume rule; 0: from start. */
    suspend fun resumePosition(videoUrl: String): Long {
        val videoId = LocalServerMedia.getVideoId(videoUrl)
        if (videoId.isEmpty()) return 0L
        val entry = viewHistory().getVideoHistory(videoId).first() ?: return 0L
        return PlaybackResumePolicy.resolveStartPosition(entry.position, entry.duration, resumeAllowed = true)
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
