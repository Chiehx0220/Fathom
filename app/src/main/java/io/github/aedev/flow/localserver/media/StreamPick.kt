package io.github.aedev.flow.localserver.media

import io.github.aedev.flow.localserver.source.StreamLists
import io.github.aedev.flow.player.stream.model.VideoStream

/** Plain `/stream` URL from [lists]; null if none. */
internal suspend fun pickStreamUrl(
    lists: StreamLists,
    itag: Int,
    trackId: String?,
    mediaType: String?,
    targetQuality: suspend () -> String,
): String? {
    if (itag == NO_ITAG && mediaType != null) return pickByMediaType(lists, mediaType)
    if (itag != NO_ITAG) pickByItag(lists, itag, trackId)?.let { return it }

    val progressive = lists.videoStreams
    if (progressive.isNotEmpty()) {
        return progressive.bestFit(LocalServerMedia.getResolutionHeight(targetQuality())).content
    }
    lists.hlsOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }
    return lists.audioStreams
        .sortedWith(LocalServerMedia.audioTrackPriorityComparator())
        .firstOrNull()
        ?.content
}

internal const val NO_ITAG = -1

/** Itag-less services: manifest media-type tag. */
private fun pickByMediaType(
    lists: StreamLists,
    mediaType: String,
): String? =
    when (mediaType) {
        "audio" -> {
            lists.audioStreams.maxByOrNull { it.averageBitrate }?.content
        }

        "video" -> {
            lists.videoOnlyStreams
                .ifEmpty { lists.videoStreams }
                .firstOrNull()
                ?.content
        }

        else -> {
            null
        }
    }

private fun pickByItag(
    lists: StreamLists,
    itag: Int,
    trackId: String?,
): String? =
    lists.videoStreams.firstOrNull { it.itag == itag }?.content
        ?: lists.videoOnlyStreams.firstOrNull { it.itag == itag }?.content
        ?: lists.audioStreams.firstOrNull { it.itag == itag && (it.audioTrackId ?: "") == (trackId ?: "") }?.content

/** Tallest within [targetHeight], else tallest, else first. */
private fun List<VideoStream>.bestFit(targetHeight: Int): VideoStream {
    fun height(stream: VideoStream) = LocalServerMedia.getResolutionHeight(stream.resolution)

    fun tallest(candidates: List<VideoStream>) = candidates.filter { height(it) > -1 }.maxByOrNull(::height)
    return tallest(filter { height(it) <= targetHeight }) ?: tallest(this) ?: first()
}

private fun StreamLists.hlsOrNull(): String? =
    try {
        hlsUrl
    } catch (_: Exception) {
        null
    }
