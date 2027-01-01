package io.github.aedev.flow.content

import io.github.aedev.flow.player.stream.ResolvedCaption
import io.github.aedev.flow.player.stream.model.AudioStream
import io.github.aedev.flow.player.stream.model.StreamType
import io.github.aedev.flow.player.stream.model.VideoStream
import java.time.Instant
import java.time.OffsetDateTime

// Service-neutral item, page and stream-info models; data only.

/** Persisted service ids; Bilibili: [io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID]. */
object ServiceIds {
    const val YOUTUBE = 0
}

/** Paging cursor; source-defined fields. */
class Page(
    val url: String? = null,
    val id: String? = null,
    val ids: List<String>? = null,
    val cookies: Map<String, String>? = null,
    val body: ByteArray? = null,
) : java.io.Serializable

class Image(
    val url: String,
    val height: Int = HEIGHT_UNKNOWN,
    val width: Int = WIDTH_UNKNOWN,
) {
    companion object {
        const val HEIGHT_UNKNOWN = -1
        const val WIDTH_UNKNOWN = -1
    }
}

class Description(
    val content: String,
    val type: Int,
) {
    companion object {
        const val HTML = 1
        const val PLAIN_TEXT = 3
        val EMPTY_DESCRIPTION = Description("", PLAIN_TEXT)
    }

    override fun equals(other: Any?): Boolean = other is Description && other.content == content && other.type == type

    override fun hashCode(): Int = 31 * content.hashCode() + type
}

class DateWrapper(
    val instant: Instant,
    val isApproximation: Boolean = false,
) {
    constructor(date: OffsetDateTime, isApproximation: Boolean = false) : this(date.toInstant(), isApproximation)

    fun offsetDateTime(): OffsetDateTime = OffsetDateTime.ofInstant(instant, java.time.ZoneOffset.UTC)
}

sealed class InfoItem(
    val serviceId: Int,
    val url: String,
    val name: String,
) {
    var thumbnails: List<Image> = emptyList()
}

class StreamInfoItem(
    serviceId: Int,
    url: String,
    name: String,
    val streamType: StreamType,
) : InfoItem(serviceId, url, name) {
    var uploaderName: String? = null
    var viewCount: Long = -1
    var duration: Long = -1
    var uploaderUrl: String? = null
    var uploaderAvatars: List<Image> = emptyList()
    var shortDescription: String? = null
    var textualUploadDate: String? = null
    var uploadDate: DateWrapper? = null
    var isUploaderVerified: Boolean = false
    var isShortFormContent: Boolean = false
}

class ChannelInfoItem(
    serviceId: Int,
    url: String,
    name: String,
) : InfoItem(serviceId, url, name) {
    var description: String? = null
    var subscriberCount: Long = -1
    var streamCount: Long = -1
    var isVerified: Boolean = false
}

class PlaylistInfoItem(
    serviceId: Int,
    url: String,
    name: String,
) : InfoItem(serviceId, url, name) {
    var uploaderName: String? = null
    var uploaderUrl: String? = null
    var isUploaderVerified: Boolean = false
    var streamCount: Long = 0
    var description: Description? = null
}

class StreamSegment(
    var title: String?,
    var startTimeSeconds: Int,
) {
    var channelName: String? = null
    var url: String? = null
    var previewUrl: String? = null
}

/** Storyboard sheets for seek previews; [frameStartsMs]: uneven frames, [durationPerFrame] their mean. */
class Frameset(
    val urls: List<String>,
    val frameWidth: Int,
    val frameHeight: Int,
    val totalCount: Int,
    val durationPerFrame: Int,
    val framesPerPageX: Int,
    val framesPerPageY: Int,
    private val frameStartsMs: List<Long>? = null,
) {
    fun startMs(frame: Int): Long = frameStartsMs?.getOrNull(frame) ?: (frame.toLong() * durationPerFrame)

    /** Last frame starting at or before [positionMs]. */
    fun frameAt(positionMs: Long): Int {
        val found = frameStartsMs?.binarySearch(positionMs) ?: (positionMs / durationPerFrame).toInt()
        return (if (found < 0) -found - 2 else found).coerceIn(0, totalCount - 1)
    }
}

/** Full video details: watch page, downloads, subtitles. */
class StreamInfo(
    val serviceId: Int,
    val url: String,
    val originalUrl: String,
    var streamType: StreamType,
    val id: String,
    val name: String,
) {
    var thumbnails: List<Image> = emptyList()
    var textualUploadDate: String? = null
    var uploadDate: DateWrapper? = null
    var duration: Long = -1
    var description: Description = Description.EMPTY_DESCRIPTION
    var viewCount: Long = -1
    var likeCount: Long = -1
    var dislikeCount: Long = -1
    var uploaderName: String = ""
    var uploaderUrl: String = ""
    var uploaderAvatars: List<Image> = emptyList()
    var isUploaderVerified: Boolean = false
    var videoStreams: List<VideoStream> = emptyList()
    var audioStreams: List<AudioStream> = emptyList()
    var videoOnlyStreams: List<VideoStream> = emptyList()
    var dashMpdUrl: String = ""
    var hlsUrl: String = ""
    var relatedItems: List<InfoItem> = emptyList()
    var relatedNextPage: Page? = null
    var subtitles: List<ResolvedCaption> = emptyList()
    var category: String = ""
    var tags: List<String> = emptyList()
    var streamSegments: List<StreamSegment> = emptyList()
    var previewFrames: List<Frameset> = emptyList()
    var isShortFormContent: Boolean = false
}
