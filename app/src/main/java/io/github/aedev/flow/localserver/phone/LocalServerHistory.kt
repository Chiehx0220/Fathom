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
import kotlinx.coroutines.runBlocking

internal fun HistoryDbHelper.viewHistory() = localServerEntryPoint(appContext).viewHistory()

/** History upsert preserving position; `uploaderAvatar` dropped (no column). */
fun HistoryDbHelper.saveToHistory(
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
    runBlocking {
        viewHistory().touchHistoryEntry(
            videoId = videoId,
            title = title,
            thumbnailUrl = thumbnailUrl,
            channelName = uploader,
            channelId = channelUrlToId(uploaderUrl) ?: "",
        )
    }
}

/** Progress-only update (position, duration). */
fun HistoryDbHelper.updateWatchPosition(
    videoUrl: String,
    positionMs: Long,
    durationMs: Long,
) {
    val videoId = LocalServerMedia.getVideoId(videoUrl)
    if (videoId.isEmpty()) return
    runBlocking {
        // Paused history, Deep Flow: rows untouched (`ViewHistory` writers' rule).
        if (!playerPreferences().isWatchHistorySavingBlocked()) viewHistory().updatePlaybackProgress(videoId, positionMs, durationMs)
    }
}

/** Phone resume rule; 0: from start. */
internal fun HistoryDbHelper.resumePosition(videoUrl: String): Long {
    val videoId = LocalServerMedia.getVideoId(videoUrl)
    if (videoId.isEmpty()) return 0L
    val entry = runBlocking { viewHistory().getVideoHistory(videoId).first() } ?: return 0L
    return PlaybackResumePolicy.resolveStartPosition(entry.position, entry.duration, resumeAllowed = true)
}

fun HistoryDbHelper.removeFromHistory(videoUrl: String) {
    val videoId = LocalServerMedia.getVideoId(videoUrl)
    if (videoId.isEmpty()) return
    runBlocking { viewHistory().clearVideoHistory(videoId) }
}

fun HistoryDbHelper.clearHistory() {
    runBlocking { viewHistory().clearAllHistory() }
}

/** History rows: video fields, progress (0-100). */
internal fun HistoryDbHelper.historyCards(): List<VideoCard> = runBlocking { viewHistory().getAllHistory().first().toVideoCards() }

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
