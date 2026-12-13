/*
 * Ported from PipePipeClient (GPL-3.0): app/src/main/java/org/schabi/newpipe/player/resolver/
 * PlaybackResolver.java, createBiliBiliDashManifest.
 */
package io.github.aedev.flow.player.stream

import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.source.MediaSource
import io.github.aedev.flow.player.resolver.MediaSourceBuilder
import io.github.aedev.flow.player.stream.model.AudioStream
import io.github.aedev.flow.player.stream.model.Stream
import io.github.aedev.flow.player.stream.model.VideoStream

/** Single-representation DASH manifest from init/index ranges (progressive: CDN throttling). */
object BilibiliDashManifest {
    private const val TAG = "BilibiliDashManifest"

    /** Own manifest source for Bilibili [stream]; null for other services. */
    fun videoSourceOrNull(
        dataSourceFactory: DataSource.Factory,
        stream: VideoStream,
        durationSeconds: Long,
        mediaItem: () -> MediaItem,
        fallback: (VideoStream) -> MediaSource,
    ): MediaSource? {
        if (!BilibiliStreamBridge.isBilibili(stream)) return null
        return videoSource(dataSourceFactory, stream, durationSeconds, mediaItem(), fallback)
    }

    /** Own manifest source for Bilibili [stream]; null for other services. */
    fun audioSourceOrNull(
        dataSourceFactory: DataSource.Factory,
        stream: AudioStream,
        durationSeconds: Long,
        mediaItem: () -> MediaItem,
        fallback: (AudioStream) -> MediaSource,
    ): MediaSource? {
        if (!BilibiliStreamBridge.isBilibili(stream)) return null
        return audioSource(dataSourceFactory, stream, durationSeconds, mediaItem(), fallback)
    }

    /** [buildVideoSource], else [fallback]. */
    fun videoSource(
        dataSourceFactory: DataSource.Factory,
        stream: VideoStream,
        durationSeconds: Long,
        mediaItem: MediaItem,
        fallback: (VideoStream) -> MediaSource,
    ): MediaSource = buildVideoSource(dataSourceFactory, stream, durationSeconds, mediaItem) ?: fallback(stream)

    /** [buildAudioSource], else [fallback]. */
    fun audioSource(
        dataSourceFactory: DataSource.Factory,
        stream: AudioStream,
        durationSeconds: Long,
        mediaItem: MediaItem,
        fallback: (AudioStream) -> MediaSource,
    ): MediaSource = buildAudioSource(dataSourceFactory, stream, durationSeconds, mediaItem) ?: fallback(stream)

    /** [forVideo] + [MediaSource]; null as [forVideo]. */
    fun buildVideoSource(
        dataSourceFactory: DataSource.Factory,
        stream: VideoStream,
        durationSeconds: Long,
        mediaItem: MediaItem,
    ): MediaSource? {
        val manifest = forVideo(stream, durationSeconds)
        if (manifest == null) {
            Log.w(TAG, "Bilibili DASH manifest generation failed, using raw progressive (may throttle)")
            return null
        }
        Log.d(TAG, "Generating Bilibili DASH manifest for ${VideoCodecUtils.qualityHeightFromStream(stream)}p")
        return MediaSourceBuilder.buildDashSource(dataSourceFactory, manifest, Uri.parse(stream.content), mediaItem)
    }

    /** [forAudio] + [MediaSource]; null as [forAudio]. */
    fun buildAudioSource(
        dataSourceFactory: DataSource.Factory,
        stream: AudioStream,
        durationSeconds: Long,
        mediaItem: MediaItem,
    ): MediaSource? {
        val manifest = forAudio(stream, durationSeconds)
        if (manifest == null) {
            Log.w(TAG, "Bilibili audio DASH manifest generation failed, using raw progressive")
            return null
        }
        Log.d(TAG, "Generating Bilibili DASH manifest for audio")
        return MediaSourceBuilder.buildDashSource(dataSourceFactory, manifest, Uri.parse(stream.content), mediaItem)
    }

    fun forVideo(
        stream: VideoStream,
        durationSeconds: Long,
    ): String? {
        val extra =
            (if (stream.width > 0) " width=\"${stream.width}\"" else "") +
                (if (stream.height > 0) " height=\"${stream.height}\"" else "") +
                (if (stream.fps > 0) " frameRate=\"${stream.fps}\"" else "")
        return build(
            stream = stream,
            contentType = "video",
            mimeType = "video/mp4",
            codecs = stream.codec,
            bandwidth = stream.bitrate,
            initStart = stream.initStart,
            initEnd = stream.initEnd,
            indexStart = stream.indexStart,
            indexEnd = stream.indexEnd,
            extraAttributes = extra,
            durationSeconds = durationSeconds,
        )
    }

    fun forAudio(
        stream: AudioStream,
        durationSeconds: Long,
    ): String? =
        build(
            stream = stream,
            contentType = "audio",
            mimeType = "audio/mp4",
            codecs = stream.codec,
            bandwidth = if (stream.bitrate > 0) stream.bitrate else stream.averageBitrate,
            initStart = stream.initStart,
            initEnd = stream.initEnd,
            indexStart = stream.indexStart,
            indexEnd = stream.indexEnd,
            extraAttributes = "",
            durationSeconds = durationSeconds,
        )

    /** Null without usable ranges (not a Bilibili DASH file). */
    @Suppress("LongParameterList")
    private fun build(
        stream: Stream,
        contentType: String,
        mimeType: String,
        codecs: String?,
        bandwidth: Int,
        initStart: Int,
        initEnd: Int,
        indexStart: Int,
        indexEnd: Int,
        extraAttributes: String,
        durationSeconds: Long,
    ): String? {
        if (initEnd <= initStart || indexEnd <= indexStart || bandwidth <= 0 || codecs.isNullOrEmpty()) return null
        val url = stream.content?.takeIf { it.isNotEmpty() } ?: return null
        val duration = maxOf(1L, durationSeconds)
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" type=\"static\" " +
            "profiles=\"urn:mpeg:dash:profile:isoff-on-demand:2011\" minBufferTime=\"PT1.5S\" " +
            "mediaPresentationDuration=\"PT${duration}S\">" +
            "<Period duration=\"PT${duration}S\">" +
            "<AdaptationSet contentType=\"$contentType\" mimeType=\"$mimeType\" subsegmentAlignment=\"true\">" +
            "<Representation id=\"${escapeXml(stream.id.orEmpty())}\" bandwidth=\"$bandwidth\" " +
            "codecs=\"${escapeXml(codecs)}\"$extraAttributes>" +
            "<BaseURL>${escapeXml(url)}</BaseURL>" +
            "<SegmentBase indexRange=\"$indexStart-$indexEnd\">" +
            "<Initialization range=\"$initStart-$initEnd\"/>" +
            "</SegmentBase>" +
            "</Representation></AdaptationSet></Period></MPD>"
    }

    private fun escapeXml(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
}
